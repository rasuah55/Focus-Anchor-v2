package dev.oneapp.core.feeds

import dev.oneapp.core.net.Got
import dev.oneapp.core.net.Http
import dev.oneapp.core.projects.OutsideCheck
import dev.oneapp.core.research.search.field
import dev.oneapp.core.research.search.isoMillis
import dev.oneapp.core.research.search.obj
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.io.IOException

/** What changed last: [text] = a commit's first line or a release's tag. */
data class Change(val text: String, val at: Long)

/** GitHub answered, but not with a reading. */
class RepoUnread : IOException("GitHub didn't give a reading")

/** The quota is used up: nothing more is asked this time. */
class RepoBusy : IOException("GitHub asked to wait")

/**
 * What changed last in a GitHub repository. Only ever GET; the key stands in the header and nowhere else.
 * A transport fault comes through as it is, an answer that is no reading as [RepoUnread] or [RepoBusy].
 */
class RepoReader(private val http: Http) {
    /** The last commit of the default branch. Null: there is none yet, or the address is not GitHub's. */
    suspend fun commit(url: String, key: String?): Change? {
        val name = name(url) ?: return null
        val got = ask("$name/commits?per_page=1", key)
        if (got.code == 409) return null
        val list = parsed(got) as? JsonArray ?: throw RepoUnread()
        if (list.isEmpty()) return null
        val commit = (list.first() as? JsonObject)?.obj("commit")
        val text = commit?.field("message")?.lineSequence()?.firstOrNull()?.trim()
        val at = commit?.obj("committer")?.field("date")?.let(::isoMillis)
        return Change(text ?: throw RepoUnread(), at ?: throw RepoUnread())
    }

    /** The last release. Null: there is none, or the address is not GitHub's. Ask only for a repository whose commits were read. */
    suspend fun release(url: String, key: String?): Change? {
        val name = name(url) ?: return null
        val got = ask("$name/releases/latest", key)
        if (got.code == 404) return null
        val release = parsed(got) as? JsonObject
        val tag = release?.field("tag_name")
        val at = release?.field("published_at")?.let(::isoMillis)
        return Change(tag ?: throw RepoUnread(), at ?: throw RepoUnread())
    }

    private suspend fun ask(path: String, key: String?): Got {
        val headers = buildMap {
            put("Accept", "application/vnd.github+json")
            if (!key.isNullOrBlank()) put("Authorization", "Bearer $key")
        }
        val got = http.get("https://api.github.com/repos/$path", headers)
        if (got.code == 429 || got.code == 403 && got.headers["x-ratelimit-remaining"] == "0") throw RepoBusy()
        return got
    }

    private fun parsed(got: Got): JsonElement {
        if (!got.ok) throw RepoUnread()
        return runCatching { Json.parseToJsonElement(got.text) }.getOrNull() ?: throw RepoUnread()
    }

    companion object {
        /** "owner/name" for a GitHub address; null for anything else. */
        fun name(url: String): String? = OutsideCheck.repoName(url)
    }
}
