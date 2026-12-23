package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.Ids
import dev.oneapp.core.feeds.FeedReader
import dev.oneapp.core.feeds.NotAFeed
import dev.oneapp.core.model.*
import dev.oneapp.core.net.Blocked
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import dev.oneapp.core.research.RepoFacts
import dev.oneapp.core.research.RepoNews
import dev.oneapp.core.research.RepoWatch
import dev.oneapp.core.today
import dev.oneapp.data.StatusBook
import dev.oneapp.data.Store
import java.io.IOException

/**
 * Weekly, the repositories I rely on are checked for big releases and signs of being abandoned (I1.2): those of an active "helps"
 * finding, and those a standing decision leans on. Each news is said once.
 */
class RepoStep(private val store: Store, private val status: StatusBook, private val http: Http, private val keys: Keys) {
    private val clock = store.clock

    suspend fun run(context: StepContext) {
        val last = status.get(DONE)
        if (last != null && clock.now() - last.at < EVERY_DAYS * DAY_MS) return
        for ((repo, project) in reliedOn()) {
            if (context.over()) return
            try {
                look(repo, project)
            } catch (e: Blocked) {
                return
            } catch (e: IOException) {
                continue
            } catch (e: NotAFeed) {
                continue
            }
        }
        status.ok(DONE)
    }

    /** owner/name to the project that relies on it, the first one when several do. */
    private suspend fun reliedOn(): Map<String, Project> {
        val repos = LinkedHashMap<String, Project>()
        suspend fun add(projectId: String, address: String) {
            val repo = repoOf(address) ?: return
            val project = store.get(Tables.project, projectId) ?: return
            if (project.state == ProjectState.ACTIVE || project.state == ProjectState.ASLEEP) repos.getOrPut(repo) { project }
        }
        for (link in many(Tables.link, "SELECT * FROM link WHERE role = 'HELPS' AND state = 'ACTIVE' AND deletedAt IS NULL")) {
            val finding = store.get(Tables.finding, link.fromId) ?: continue
            finding.url?.let { add(link.toId, it) }
        }
        for (decision in many(Tables.decision, "SELECT * FROM decision WHERE state = 'STANDS' AND deletedAt IS NULL")) {
            decision.leansOn.forEach { add(decision.projectId, it) }
        }
        return repos
    }

    private suspend fun <T : KeptRow> many(table: Table<T>, sql: String): List<T> = store.db.daoOf(table).many(RoomRawQuery(sql))

    private suspend fun look(repo: String, project: Project) {
        val key = keys.get(KeyName.GITHUB_READ)
        val headers = if (key.isNullOrBlank()) emptyMap() else mapOf("Authorization" to "Bearer $key")
        val details = http.get("https://api.github.com/repos/$repo", headers)
        if (!details.ok) return
        val info = RepoFacts.read(details.text) ?: return
        val feed = http.get("https://github.com/$repo/releases.atom")
        val releases = if (feed.ok) FeedReader.read(feed.bytes, feed.url, clock).items else emptyList()
        RepoWatch.judge(info, releases, clock.today())?.let { save(it, repo, project) }
    }

    private suspend fun save(news: RepoNews, repo: String, project: Project) {
        val id = Ids.from(news.key)
        val relies = "${project.title} relies on it."
        val url = "https://github.com/$repo"
        store.quiet {
            if (any(Tables.finding, id) != null) return@quiet
            put(Tables.finding, Finding(
                id = id, kind = FindingKind.RELEASE, title = news.title, what = news.whyMe ?: relies, whyMe = relies.takeIf { news.whyMe != null },
                url = url, foundAt = now, trust = 4, importance = 0.5, relevance = 1.0,
            ))
            put(Tables.findingSource, FindingSource(id = Ids.from("source|$id|0"), findingId = id, position = 0, url = url, canonicalUrl = url,
                title = repo, site = "github.com", trust = 4))
        }
    }

    /** "owner/name" from a GitHub address or from the two words themselves; null for anything else. */
    private fun repoOf(address: String): String? {
        val text = address.trim()
        val match = ADDRESS.find(text) ?: NAME.matchEntire(text) ?: return null
        return "${match.groupValues[1]}/${match.groupValues[2].removeSuffix(".git").trimEnd('.')}"
    }

    private companion object {
        const val DONE = "repos"
        const val EVERY_DAYS = 7L
        val ADDRESS = Regex("""(?i)github\.com/([\w.-]+)/([\w.-]+)""")
        val NAME = Regex("""([A-Za-z0-9][\w-]*)/([\w.-]+)""")
    }
}
