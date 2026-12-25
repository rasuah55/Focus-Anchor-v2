package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.projects.FindingForGuess
import dev.oneapp.core.projects.LinkCandidate
import dev.oneapp.core.projects.LinkGuess
import dev.oneapp.core.projects.LinkSuggestion
import dev.oneapp.core.projects.OutsideCheck
import dev.oneapp.core.today
import dev.oneapp.data.Store
import dev.oneapp.data.action.ActionRunner
import dev.oneapp.data.action.link
import dev.oneapp.data.action.linkId

private const val NEW_DAYS = 7L
private const val PER_NIGHT = 3

/**
 * The night's step "links" (X1.1): new findings are suggested to the projects they may help, three a project a night at most, and a finding
 * that says something a decision leans on has changed is linked to that decision at once.
 */
class LinkStep(private val store: Store, private val places: Places, private val runner: ActionRunner) {
    private val now get() = store.clock.now()

    private class Found(val findingId: String, val suggestion: LinkSuggestion)

    suspend fun run() {
        val projects = read(Tables.project, "SELECT * FROM project WHERE deletedAt IS NULL AND state IN ('ACTIVE', 'ASLEEP')").associateBy { it.id }
        val findings = read(Tables.finding, "SELECT * FROM finding WHERE deletedAt IS NULL AND state != 'DISMISSED' AND foundAt >= ${now - NEW_DAYS * DAY_MS}")
        if (projects.isEmpty() || findings.isEmpty()) return
        val decisions = read(Tables.decision, "SELECT * FROM decision WHERE deletedAt IS NULL AND state = 'STANDS'").filter { it.projectId in projects }
        changes(findings, decisions)
        suggest(findings, projects, decisions)
    }

    private suspend fun changes(findings: List<Finding>, decisions: List<Decision>) {
        for (finding in findings) for (decision in decisions) {
            val name = decision.leansOn.firstOrNull { OutsideCheck.isChange("${finding.title}. ${finding.what}", it) } ?: continue
            runner.run(Action.LinkFinding(finding.id, emptyList(), decision.id), By.APP, "Touches your choice of $name")
        }
    }

    private suspend fun suggest(findings: List<Finding>, projects: Map<String, Project>, decisions: List<Decision>) {
        val watches = read(Tables.link, "SELECT * FROM link WHERE role = 'FOR' AND fromKind = 'TOPIC' AND toKind = 'PROJECT' AND deletedAt IS NULL")
        val goals = places.goalSearches()
        val candidates = places.all().map { it.place }.filter { it.kind == Kind.PROJECT && it.id in projects }.map { place ->
            LinkCandidate(place, decisions.filter { it.projectId == place.id }.flatMap { it.leansOn }, (watches.filter { it.toId == place.id }.map { it.fromId } + goals[place.id].orEmpty()).toSet())
        }
        // Every link a finding ever had, taken away ones included: that pair is not suggested again.
        val linked = read(Tables.link, "SELECT * FROM link WHERE role = 'HELPS'")
        val found = findings.flatMap { finding ->
            val guess = FindingForGuess(finding.id, "${finding.title} ${finding.what} ${finding.keep.names.joinToString(" ")}",
                listOfNotNull(finding.url), finding.topicId)
            LinkGuess.suggest(guess, candidates, linked.filter { it.fromId == finding.id }.map { it.toId }.toSet(), now).map { Found(finding.id, it) }
        }
        val todayStart = store.clock.today().atStartOfDay(store.clock.zone()).toInstant().toEpochMilli()
        val picked = found.groupBy { it.suggestion.projectId }.flatMap { (projectId, list) ->
            val already = linked.count { it.toId == projectId && it.by == By.APP && it.createdAt >= todayStart }
            list.sortedByDescending { it.suggestion.score }.take((PER_NIGHT - already).coerceAtLeast(0))
        }
        save(picked)
    }

    /** One line in the log for the night's suggestions, so one Undo takes them all back. */
    private suspend fun save(picked: List<Found>) {
        val first = picked.firstOrNull() ?: return
        store.write(By.APP, Action.LinkFinding(first.findingId, listOf(first.suggestion.projectId))) {
            var added = 0
            for (f in picked) {
                if (any(Tables.link, linkId(f.findingId, f.suggestion.projectId, LinkRole.HELPS)) != null) continue
                link(Kind.FINDING to f.findingId, Kind.PROJECT to f.suggestion.projectId, LinkRole.HELPS, By.APP,
                    LinkState.SUGGESTED, f.suggestion.why, f.suggestion.score)
                added++
            }
            did = "Suggested $added ${if (added == 1) "link" else "links"}"
            about = Kind.FINDING to first.findingId
        }
    }

    private suspend fun <T : KeptRow> read(table: Table<T>, sql: String): List<T> = store.db.daoOf(table).many(RoomRawQuery(sql))
}
