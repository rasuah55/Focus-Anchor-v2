package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import androidx.room.withTransaction
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.feeds.Change
import dev.oneapp.core.feeds.RepoBusy
import dev.oneapp.core.feeds.RepoReader
import dev.oneapp.core.feeds.RepoUnread
import dev.oneapp.core.model.*
import dev.oneapp.core.net.Blocked
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import dev.oneapp.core.text.ageWords
import dev.oneapp.data.StatusBook
import dev.oneapp.data.Store
import dev.oneapp.data.query.Sensitivity
import kotlinx.coroutines.CancellationException
import java.io.IOException
import java.time.ZoneId

private const val ANONYMOUS_PER_RUN = 20
private const val UNREAD = "Couldn't read the repository. A private one needs the reading key."

/**
 * N2.2: once a day, the last commit and the last release of each active project's repository. A sensitive project is not asked about.
 * The words read may be from a private repository, so they stay in `status` and are shown, never searched or given to AI.
 * A row's detail is "owner/name", a line break and the words, so that a reading is never shown for another repository.
 */
class ReposStep(private val store: Store, private val status: StatusBook, http: Http, private val keys: Keys, private val sensitivity: Sensitivity) {
    private val clock = store.clock
    private val reader = RepoReader(http)

    suspend fun run(c: StepContext) {
        if (!c.online) return
        val key = keys.get(KeyName.GITHUB_READ)?.takeIf { it.isNotBlank() }
        val due = due()
        for (project in if (key == null) due.take(ANONYMOUS_PER_RUN) else due) {
            if (c.over()) return
            try {
                look(project, key)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Blocked) {
                return
            } catch (e: RepoBusy) {
                return
            } catch (e: IOException) {
                continue      // never reached: the last reading stays and it is asked again next time
            }
        }
    }

    /** Active projects with a GitHub repository not checked for a day, the longest unchecked first. */
    private suspend fun due(): List<Project> {
        val sql = "SELECT * FROM project WHERE deletedAt IS NULL AND state = 'ACTIVE' AND repoUrl IS NOT NULL ORDER BY id"
        val waiting = mutableListOf<Pair<Project, Long>>()
        for (project in store.db.daoOf(Tables.project).many(RoomRawQuery(sql))) {
            val name = project.repoUrl?.let(RepoReader::name) ?: continue
            if (sensitivity.of(Kind.PROJECT, project.id)) continue
            // A repository set since the last check has never been looked at.
            val last = status.get("repo:${project.id}")?.takeIf { it.of(name) }?.lastOkAt
            if (last == null || clock.now() - last >= DAY_MS) waiting += project to (last ?: 0L)
        }
        return waiting.sortedBy { it.second }.map { it.first }
    }

    private suspend fun look(project: Project, key: String?) {
        val url = project.repoUrl ?: return
        val name = RepoReader.name(url) ?: return
        val commit = try {
            reader.commit(url, key)
        } catch (e: RepoUnread) {
            unread("repo:${project.id}", name)
            return
        }
        read("repo:${project.id}", name, commit)
        commit?.let { moved(project.id, it.at) }
        try {
            read("release:${project.id}", name, reader.release(url, key))
        } catch (e: RepoUnread) {
            unread("release:${project.id}", name)
        }
    }

    private suspend fun moved(projectId: String, at: Long) = store.quiet {
        val p = get(Tables.project, projectId) ?: return@quiet
        val worked = minOf(at, clock.now())
        if (p.deletedAt == null && p.state == ProjectState.ACTIVE && worked > p.lastWorkAt) put(Tables.project, p.copy(lastWorkAt = worked))
    }

    private suspend fun read(id: String, name: String, change: Change?) =
        save(id) { Status(id, ok = true, at = change?.at ?: clock.now(), lastOkAt = clock.now(), detail = "$name\n${change?.text.orEmpty()}") }

    /** The earlier reading of the same repository stays. */
    private suspend fun unread(id: String, name: String) = save(id) { old ->
        val kept = old?.takeIf { it.of(name) }
        Status(id, ok = false, at = kept?.at ?: clock.now(), lastOkAt = clock.now(), detail = kept?.detail ?: "$name\n", fails = (kept?.fails ?: 0) + 1)
    }

    private suspend fun save(id: String, make: (Status?) -> Status) = store.db.withTransaction {
        val old = status.get(id)
        if (old == null) store.db.status().add(make(null)) else store.db.status().change(make(old))
    }

    companion object {
        private fun Status.of(name: String) = detail?.substringBefore('\n') == name

        /** What a project's page says about its repository. */
        suspend fun lines(status: StatusBook, project: Project, now: Long, zone: ZoneId): List<String> {
            val name = project.repoUrl?.let(RepoReader::name) ?: return emptyList()
            val rows = listOf("repo" to "Last change in the repository", "release" to "Last release").map { (id, label) ->
                label to status.get("$id:${project.id}")?.takeIf { it.of(name) }
            }
            val read = rows.mapNotNull { (label, row) ->
                val text = row?.detail?.substringAfter('\n').orEmpty()
                if (row == null || text.isEmpty()) null else "$label: $text, ${ageWords(row.at, now, zone)}"
            }
            return read + listOfNotNull(UNREAD.takeIf { rows.any { it.second?.ok == false } })
        }
    }
}
