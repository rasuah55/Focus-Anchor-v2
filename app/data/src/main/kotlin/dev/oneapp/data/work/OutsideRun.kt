package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.Ids
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.projects.OutsideCheck
import dev.oneapp.core.projects.OutsideQuery
import dev.oneapp.core.research.SearchDesk
import dev.oneapp.core.research.search.Hit
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.text.Urls
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.StatusBook
import dev.oneapp.data.Store
import dev.oneapp.data.action.link
import dev.oneapp.data.action.linkId
import dev.oneapp.data.query.Sensitivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val OPEN_DAYS = 7L
private const val FIRST_LOOK_DAYS = 90L
private const val PER_NAME = 2

/**
 * The outside check (P2.2): what a project's standing decisions lean on, looked up on free places only.
 * What changed becomes a finding linked CHANGES to the decision. A sensitive project or decision sends nothing.
 */
class OutsideRun(
    private val store: Store,
    private val desk: SearchDesk,
    private val judge: JudgeStep,
    private val settings: SettingsBook,
    private val status: StatusBook,
    private val sensitivity: Sensitivity,
    private val connected: () -> Boolean,
) {
    private val clock get() = store.clock
    /** The night and an open page never check the same project side by side. */
    private val one = Mutex()
    private val busy = MutableStateFlow(emptySet<String>())

    /** The projects being checked right now: "Checking what changed outside…". */
    val checking: StateFlow<Set<String>> = busy.asStateFlow()

    /** A project's page was opened: checked when the last good check is over 7 days old, or there is none. */
    suspend fun opened(projectId: String) {
        if (connected()) check(projectId) { since -> since > OPEN_DAYS * DAY_MS }
    }

    /** The last good check, when it is over 7 days old and there is no connection to make another; else null. */
    suspend fun missedSince(projectId: String): Long? = lastCheck(projectId)?.takeIf { !connected() && clock.now() - it > OPEN_DAYS * DAY_MS }

    /** The night's step "outside": the sleeping projects whose turn it is, the longest unchecked first. */
    suspend fun run(c: StepContext) {
        if (!c.online) return
        val days = settings.get(Settings.outsideCheckDays)
        val asleep = store.db.daoOf(Tables.project).many(RoomRawQuery("SELECT * FROM project WHERE deletedAt IS NULL AND state = 'ASLEEP'"))
        for ((project, _) in asleep.map { it to (lastCheck(it.id) ?: 0L) }.sortedBy { it.second }) {
            if (c.over()) return
            check(project.id) { since -> since >= days * DAY_MS }
        }
    }

    private suspend fun lastCheck(projectId: String) = status.get("outside:$projectId")?.lastOkAt

    /** due = whether this long since the last good check is long enough. It counts as checked only when every search was answered. */
    private suspend fun check(projectId: String, due: (Long) -> Boolean) = one.withLock {
        val project = store.get(Tables.project, projectId) ?: return@withLock
        if (sensitivity.of(Kind.PROJECT, projectId)) return@withLock
        val last = lastCheck(projectId)
        if (last != null && !due(clock.now() - last)) return@withLock
        val decisions = decisions(projectId)
        // My repository is read by ReposStep; searched for by name, nothing about it ever counts.
        val queries = OutsideCheck.queries(decisions, null)
        if (queries.isEmpty()) return@withLock
        busy.update { it + projectId }
        try {
            val since = last ?: (clock.now() - FIRST_LOOK_DAYS * DAY_MS)
            val found = mutableListOf<Pair<String, String>>()
            var answered = true
            for (query in queries) {
                val looked = desk.look(PlanQuery(query.text, query.place), since, freeOnly = true)
                if (looked.items.isEmpty() && looked.failed.isNotEmpty()) answered = false
                found += changes(query, looked.items, decisions)
            }
            save(project, found)
            if (answered) status.ok("outside:$projectId")
        } finally {
            busy.update { it - projectId }
        }
    }

    /** Standing decisions that may be searched for: one made from a sensitive note is left out. */
    private suspend fun decisions(projectId: String): List<Decision> = store.db.projectQueries().decisions(projectId)
        .filter { d -> d.state == DecisionState.STANDS && d.noteId?.let { sensitivity.of(Kind.NOTE, it) } != true }

    /** finding to decision, for the newest two results for a name that say something changed and are not linked yet. */
    private suspend fun changes(query: OutsideQuery, hits: List<Hit>, decisions: List<Decision>): List<Pair<String, String>> {
        val targets = query.decisionId?.let(::listOf)
            ?: decisions.filter { d -> d.leansOn.any { it.contains(query.text, ignoreCase = true) } }.map { it.id }
        if (targets.isEmpty()) return emptyList()
        val found = mutableListOf<Pair<String, String>>()
        var count = 0
        for (hit in hits.filter { OutsideCheck.isChange(it.title, query.text) }.sortedByDescending { it.publishedAt ?: 0L }) {
            if (count == PER_NAME) break
            val canonical = Urls.canonical(hit.url)
            // A link that was there, taken away ones included, is not made again.
            val known = Ids.from("finding|$canonical")
            val open = targets.filter { store.any(Tables.link, linkId(known, it, LinkRole.CHANGES)) == null }
            if (open.isEmpty()) continue
            val findingId = judge.findingFrom(Item(id = "", url = hit.url, canonicalUrl = canonical, title = hit.title, summary = hit.summary,
                publishedAt = hit.publishedAt, seenAt = clock.now(), language = hit.language)) ?: continue
            open.forEach { found += findingId to it }
            count++
        }
        return found
    }

    /** All the links of one check in one write, so that a check cut off halfway leaves either all of them or none. */
    private suspend fun save(project: Project, found: List<Pair<String, String>>) {
        val (findingId, decisionId) = found.firstOrNull() ?: return
        store.write(By.APP, Action.LinkFinding(findingId, emptyList(), decisionId)) {
            found.forEach { (finding, decision) -> link(Kind.FINDING to finding, Kind.DECISION to decision, LinkRole.CHANGES, By.APP) }
            val changes = found.map { it.first }.distinct().size
            did = "Found $changes ${if (changes == 1) "change" else "changes"} for ${project.title}"
            about = Kind.PROJECT to project.id
            undo = Undo.NEVER
        }
    }
}
