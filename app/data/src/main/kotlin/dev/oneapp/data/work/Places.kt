package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.model.*
import dev.oneapp.core.notes.Place
import dev.oneapp.core.notes.placeWords
import dev.oneapp.core.text.Urls
import dev.oneapp.data.Store
import dev.oneapp.data.query.Sensitivity

/** A place with what the AI may be told about it. sensitive = never shown to AI. */
class PlaceRow(val place: Place, val purpose: String?, val sensitive: Boolean)

/**
 * The places a note can be filed under (05-rules.md, 2): each project that isn't dropped and each topic that isn't stopped.
 * Reads only. Each place's words come from its own texts: title and names 3, purpose, plan and decisions 2, notes I put there 2, notes the app filed there 1.
 */
class Places(private val store: Store, private val sensitivity: Sensitivity) {

    /** withDropped = dropped projects too: what another project taught counts whatever its state (X2.1). */
    suspend fun all(withDropped: Boolean = false): List<PlaceRow> {
        val projects = read(Tables.project, "SELECT * FROM project WHERE deletedAt IS NULL" + if (withDropped) "" else " AND state != 'DROPPED'")
        val topics = read(Tables.topic, "SELECT * FROM topic WHERE deletedAt IS NULL AND state != 'STOPPED'")
        val decisions = read(Tables.decision, "SELECT * FROM decision WHERE deletedAt IS NULL")
        val links = read(Tables.link, "SELECT * FROM link WHERE role = 'IN' AND state = 'ACTIVE' AND deletedAt IS NULL AND fromKind = 'NOTE'")
        val notes = read(Tables.note, "SELECT * FROM note WHERE deletedAt IS NULL AND filing IN ('BY_ME', 'SURE', 'UNSURE')").associateBy { it.id }
        val filedHere = links.groupBy({ it.toKind to it.toId }, { notes[it.fromId] }).mapValues { (_, list) -> list.filterNotNull().sortedByDescending { it.createdAt }.take(NOTES_PER_PLACE) }

        val candidates = projects.map { p ->
            val own = decisions.filter { it.projectId == p.id }.map { "${it.choice} ${it.reason.orEmpty()}" }
            Candidate(Kind.PROJECT, p.id, p.title, p.names, p.purpose, own, p.lastWorkAt, setOfNotNull(p.repoUrl?.let(Urls::canonical)), p.sensitive)
        } + topics.map { t ->
            // A topic's work is what I put there; a dig is the app's doing.
            val mine = filedHere[Kind.TOPIC to t.id].orEmpty().filter { it.filing == Filing.BY_ME }.maxOfOrNull { it.createdAt }
            Candidate(Kind.TOPIC, t.id, t.title, emptyList(), t.sentence, t.plan.lookFor, mine ?: 0L, emptySet(), t.sensitive)
        }
        val texts = candidates.map { c ->
            val own = listOf(c.title to 3) + c.names.map { it to 3 } + listOfNotNull(c.purpose?.let { it to 2 }) + c.texts.map { it to 2 }
            own + filedHere[c.kind to c.id].orEmpty().map { it.text to if (it.filing == Filing.BY_ME) 2 else 1 }
        }
        val words = placeWords(texts)
        return candidates.mapIndexed { i, c ->
            val place = Place(c.kind, c.id, c.title, c.names, words[i], c.links, c.lastWorkAt)
            PlaceRow(place, c.purpose, c.sensitive || sensitivity.of(c.kind, c.id))
        }
    }

    /** A goal's own search counts for the projects under that goal, as a project's watch does: project id to those topics. */
    suspend fun goalSearches(): Map<String, List<String>> {
        val goals = read(Tables.goal, "SELECT * FROM goal WHERE deletedAt IS NULL AND state = 'ACTIVE'").map { it.id }.toSet()
        val links = read(Tables.link, "SELECT * FROM link WHERE role IN ('FOR', 'UNDER') AND toKind = 'GOAL' AND state = 'ACTIVE' AND deletedAt IS NULL")
            .filter { it.toId in goals }
        val searches = links.filter { it.role == LinkRole.FOR && it.fromKind == Kind.TOPIC }.groupBy({ it.toId }, { it.fromId })
        return links.filter { it.role == LinkRole.UNDER && it.fromKind == Kind.PROJECT }
            .groupBy({ it.fromId }, { it.toId }).mapValues { (_, under) -> under.flatMap { searches[it].orEmpty() } }
    }

    private class Candidate(val kind: Kind, val id: String, val title: String, val names: List<String>, val purpose: String?, val texts: List<String>,
        val lastWorkAt: Long, val links: Set<String>, val sensitive: Boolean)

    private suspend fun <T : KeptRow> read(table: Table<T>, sql: String): List<T> = store.db.daoOf(table).many(RoomRawQuery(sql))

    private companion object {
        const val NOTES_PER_PLACE = 60
    }
}
