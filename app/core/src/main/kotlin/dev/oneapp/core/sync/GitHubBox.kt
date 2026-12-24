package dev.oneapp.core.sync

import dev.oneapp.core.AppClock
import dev.oneapp.core.SystemClock
import dev.oneapp.core.net.Blocked
import dev.oneapp.core.net.Got
import dev.oneapp.core.net.Http
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import java.io.IOException
import java.net.URLEncoder
import java.time.Instant

/** The sentence shown to the person. It carries nothing else: never the token, never the address. */
class BoxFault(val sentence: String) : Exception(sentence)

/** One file of the mailbox release. `size` and `createdAt` (epoch millis) are null when GitHub gave none. */
data class BoxFile(val id: Long, val name: String, val size: Long?, val createdAt: Long?, val state: String)

/**
 * The "mailbox" release of a private repository: files go up and come down through it. The caller encrypts them.
 * Every failure is a BoxFault with the sentence N2.1 gives for it.
 */
class GitHubBox(
    private val http: Http,
    private val repo: String,
    token: String,
    private val api: String = "https://api.github.com",
    private val clock: AppClock = SystemClock,
) {
    private class Mailbox(val id: Long, val uploadUrl: String)

    private var mailbox: Mailbox? = null
    private val repoUrl = "$api/repos/$repo"
    private val headers = mapOf(
        "Authorization" to "Bearer $token",
        "Accept" to "application/vnd.github+json",
        "X-GitHub-Api-Version" to "2026-03-10",
    )

    /** Checks that the repository is private, then finds the mailbox release or makes it. */
    suspend fun open() {
        val repository = parseObject(checked(send("GET", repoUrl, null, null), repoLookup = true))
        val isPrivate = (repository["private"] as? JsonPrimitive)?.booleanOrNull ?: throw BoxFault(READ)
        if (!isPrivate) throw BoxFault(PUBLIC)
        mailbox = findOrMakeMailbox()
    }

    /**
     * Every file in the mailbox. A half-uploaded one (state not "uploaded") is left out, and deleted once it is an hour old: a younger one
     * may be the other side's upload that is still running.
     */
    suspend fun list(): List<BoxFile> {
        val all = everything()
        all.filter { f -> f.state != UPLOADED && f.createdAt.let { it == null || clock.now() - it >= HALF_DEAD_MS } }.forEach { remove(it) }
        return all.filter { it.state == UPLOADED }
    }

    private suspend fun everything(): List<BoxFile> {
        val box = ready()
        val all = mutableListOf<BoxFile>()
        var page = 1
        while (true) {
            val items = parseArray(checked(send("GET", "$repoUrl/releases/${box.id}/assets?per_page=$PER_PAGE&page=$page", null, null)))
            all += items.map { fileOf(it as? JsonObject ?: throw BoxFault(READ)) }
            if (items.size < PER_PAGE) break
            page++
        }
        return all
    }

    suspend fun get(f: BoxFile): ByteArray =
        checked(send("GET", "$repoUrl/releases/assets/${f.id}", null, null, mapOf("Accept" to "application/octet-stream"), TRANSFER_SECONDS, TRANSFER_BYTES)).bytes

    /** Uploads under this name. A file of the same name is replaced: GitHub refuses it with 422, so it goes, and this one goes up again. */
    suspend fun put(name: String, bytes: ByteArray) {
        val box = ready()
        val url = box.uploadUrl + "?name=" + URLEncoder.encode(name, Charsets.UTF_8).replace("+", "%20")
        var got = upload(url, bytes)
        if (got.code == 422 && !got.mentionsImmutable()) {
            everything().firstOrNull { it.name == name }?.let { remove(it) }
            got = upload(url, bytes)
        }
        checked(got, writing = true)
    }

    /** Deletes the file. A file that is already gone counts as deleted. */
    suspend fun remove(f: BoxFile) {
        val got = send("DELETE", "$repoUrl/releases/assets/${f.id}", null, null, seconds = TRANSFER_SECONDS, maxBytes = TRANSFER_BYTES)
        if (got.code == 404) return
        checked(got, writing = true)
    }

    private suspend fun ready(): Mailbox = mailbox ?: run {
        open()
        mailbox ?: throw BoxFault(READ)
    }

    private suspend fun findOrMakeMailbox(): Mailbox {
        val found = send("GET", "$repoUrl/releases/tags/$TAG", null, null)
        if (found.code != 404) return mailboxOf(parseObject(checked(found)))
        val made = send("POST", "$repoUrl/releases", """{"tag_name":"$TAG","name":"$TAG"}""".toByteArray(), "application/json")
        // A release rests on a tag, and a repository without any commit has nothing to rest on.
        if (made.code == 422) throw BoxFault(EMPTY)
        return mailboxOf(parseObject(checked(made)))
    }

    private suspend fun upload(url: String, bytes: ByteArray): Got =
        send("POST", url, bytes, "application/octet-stream", seconds = TRANSFER_SECONDS, maxBytes = TRANSFER_BYTES)

    private suspend fun send(
        method: String,
        url: String,
        body: ByteArray?,
        type: String?,
        extra: Map<String, String> = emptyMap(),
        seconds: Long = 30,
        maxBytes: Long = 5_000_000,
    ): Got = try {
        http.send(method, url, body, type, headers + extra, seconds, maxBytes)
    } catch (e: Blocked) {
        throw BoxFault(WAIT)
    } catch (e: IOException) {
        throw BoxFault(UNREACHABLE)
    } catch (e: IllegalArgumentException) {
        throw BoxFault(UNREACHABLE)
    }

    private fun checked(got: Got, writing: Boolean = false, repoLookup: Boolean = false): Got {
        if (got.ok) return got
        throw fault(got, writing, repoLookup)
    }

    private fun fault(got: Got, writing: Boolean, repoLookup: Boolean): BoxFault = when {
        got.code == 401 -> BoxFault(KEY)
        writing && got.mentionsImmutable() -> BoxFault(IMMUTABLE)
        repoLookup && got.code == 404 -> BoxFault(NOT_FOUND)
        got.code == 429 || (got.code == 403 && got.headers["x-ratelimit-remaining"] == "0") -> BoxFault(WAIT)
        else -> BoxFault("GitHub answered with an error (${got.code}).")
    }

    private fun Got.mentionsImmutable(): Boolean = text.contains("immutable", ignoreCase = true)

    private fun mailboxOf(o: JsonObject): Mailbox = Mailbox(
        id = number(o, "id") ?: throw BoxFault(READ),
        uploadUrl = text(o, "upload_url")?.substringBefore("{") ?: throw BoxFault(READ),
    )

    private fun fileOf(o: JsonObject): BoxFile = BoxFile(
        id = number(o, "id") ?: throw BoxFault(READ),
        name = text(o, "name") ?: throw BoxFault(READ),
        size = number(o, "size"),
        createdAt = text(o, "created_at")?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() },
        state = text(o, "state") ?: throw BoxFault(READ),
    )

    private fun number(o: JsonObject, key: String): Long? = (o[key] as? JsonPrimitive)?.longOrNull

    private fun text(o: JsonObject, key: String): String? = (o[key] as? JsonPrimitive)?.contentOrNull

    private fun parseObject(got: Got): JsonObject = try {
        Json.parseToJsonElement(got.text).jsonObject
    } catch (e: Exception) {
        throw BoxFault(READ)
    }

    private fun parseArray(got: Got): JsonArray = try {
        Json.parseToJsonElement(got.text).jsonArray
    } catch (e: Exception) {
        throw BoxFault(READ)
    }

    private companion object {
        const val TAG = "mailbox"
        const val UPLOADED = "uploaded"
        const val PER_PAGE = 100
        const val HALF_DEAD_MS = 3_600_000L
        const val TRANSFER_SECONDS = 120L
        const val TRANSFER_BYTES = 25_000_000L

        const val KEY = "GitHub won't accept the key any more. Make a new one."
        const val NOT_FOUND = "I can't find that repository with this key."
        const val PUBLIC = "That repository is public. Make it private."
        const val EMPTY = "That repository is empty. Add a README to it on GitHub, then try again."
        const val IMMUTABLE = "Turn off immutable releases for that repository."
        const val WAIT = "GitHub asked me to wait. I'll try again later."
        const val UNREACHABLE = "I can't reach GitHub right now. I'll try again later."
        const val READ = "GitHub sent an answer I can't read."
    }
}
