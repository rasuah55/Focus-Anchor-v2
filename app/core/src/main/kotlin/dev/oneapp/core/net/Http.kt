package dev.oneapp.core.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.URI
import java.util.concurrent.TimeUnit

/** One answer. `url` is the address after redirects. */
class Got(val code: Int, val bytes: ByteArray, val headers: Map<String, String>, val url: String) {
    /** 304 counts as success: the copy already held is still good. */
    val ok: Boolean get() = code in 200..299 || code == 304
    val text: String get() = bytes.toString(Charsets.UTF_8)
}

/** A check for people, a login page or "too many requests". The host rests; it is never worked around. */
class Blocked(val host: String, val why: String) : IOException("$host: $why")

/** Every request in the app goes through this one object. */
class Http(client: OkHttpClient, private val pacer: Pacer) {
    private val net: OkHttpClient = client.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    suspend fun get(url: String, headers: Map<String, String> = emptyMap(), maxBytes: Long = 5_000_000): Got =
        send("GET", url, null, null, headers, 30, maxBytes)

    suspend fun post(url: String, json: String, headers: Map<String, String> = emptyMap(), seconds: Long = 30): Got =
        send("POST", url, json.toByteArray(), "application/json", headers, seconds, 5_000_000)

    /** PUT, DELETE, uploads, forms. Only https. Follows up to 5 redirects; retries no answer and 500-504 after 2 s and 8 s. */
    suspend fun send(
        method: String,
        url: String,
        body: ByteArray?,
        type: String?,
        headers: Map<String, String> = emptyMap(),
        seconds: Long = 30,
        maxBytes: Long = 5_000_000,
    ): Got {
        val call = net.newBuilder().callTimeout(seconds, TimeUnit.SECONDS).build()
        var at = secure(url)
        var redirects = 0
        var pauses = 0
        var retriedTooMany = false
        while (true) {
            val host = hostOf(at)
            pacer.wait(host, laneOf(at))
            val got = try {
                exchange(call, method, at, body, type, headers, maxBytes)
            } catch (e: IOException) {
                if (pauses < RETRY_MS.size) {
                    pacer.pause(RETRY_MS[pauses++])
                    continue
                }
                throw e
            }
            val retryAfterMs = got.headers["retry-after"]?.trim()?.toLongOrNull()?.times(1_000L)
            if (got.code == 429) {
                if (retryAfterMs != null && retryAfterMs <= 60_000L && !retriedTooMany) {
                    retriedTooMany = true
                    pacer.pause(retryAfterMs)
                    continue
                }
                pacer.rest(host, "too many requests", retryAfterMs)
            }
            if (isChallenge(got)) pacer.rest(host, "a check for people", retryAfterMs)
            if (got.code in 300..399) {
                val location = got.headers["location"] ?: return got
                val next = secure(resolve(at, location))
                if (isLogin(next)) pacer.rest(host, "a login page", retryAfterMs)
                if (++redirects > 5) throw IOException("More than 5 redirects from $url")
                at = next
                continue
            }
            if (got.code in 500..504 && pauses < RETRY_MS.size) {
                pacer.pause(RETRY_MS[pauses++])
                continue
            }
            return got
        }
    }

    private suspend fun exchange(
        call: OkHttpClient,
        method: String,
        at: String,
        body: ByteArray?,
        type: String?,
        headers: Map<String, String>,
        maxBytes: Long,
    ): Got = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(at)
            .method(method, body?.toRequestBody(type?.toMediaTypeOrNull()))
            .header("User-Agent", USER_AGENT)
        headers.forEach { (name, value) -> request.header(name, value) }
        call.newCall(request.build()).execute().use { response ->
            val limit = minOf(maxBytes, Int.MAX_VALUE.toLong()).toInt()
            val bytes = response.body?.byteStream()?.use { it.readNBytes(limit) } ?: ByteArray(0)
            val seen = response.headers.names().associate { it.lowercase() to response.header(it).orEmpty() }
            Got(response.code, bytes, seen, at)
        }
    }

    private companion object {
        const val USER_AGENT = "OneApp/1.0 (personal reader)"
        val RETRY_MS = listOf(2_000L, 8_000L)

        /** Only https. An http address is asked for as https. */
        fun secure(url: String): String {
            val https = Regex("^http://", RegexOption.IGNORE_CASE).replaceFirst(url, "https://")
            require(https.startsWith("https://", ignoreCase = true)) { "Only https: $url" }
            return https
        }

        fun resolve(from: String, location: String): String =
            try {
                URI(from).resolve(location).toString()
            } catch (e: Exception) {
                throw IOException("Bad redirect to $location", e)
            }

        fun hostOf(url: String): String = URI(url).host.orEmpty()

        /** GitHub's search has its own, slower gap. */
        fun laneOf(url: String): String {
            val uri = URI(url)
            return if (uri.host == "api.github.com" && uri.path.orEmpty().startsWith("/search")) Pacer.GITHUB_SEARCH else uri.host.orEmpty()
        }

        fun isLogin(url: String): Boolean {
            val path = URI(url).path.orEmpty()
            return path.startsWith("/login") || path.startsWith("/signin")
        }

        fun isChallenge(got: Got): Boolean {
            if (got.code == 403 && got.headers["cf-mitigated"].equals("challenge", ignoreCase = true)) return true
            if (got.code != 403 && got.code != 503) return false
            return got.text.contains("captcha", ignoreCase = true) || got.text.contains("challenge-platform", ignoreCase = true)
        }
    }
}
