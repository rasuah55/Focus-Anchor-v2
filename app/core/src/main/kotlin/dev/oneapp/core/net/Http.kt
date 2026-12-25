package dev.oneapp.core.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.ConnectException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import javax.net.ssl.SSLHandshakeException

/** Put into the context of a request by whoever pays for it: [went] says whether it may have reached the host. */
class Sending : AbstractCoroutineContextElement(Key) {
    @Volatile var went = false

    companion object Key : CoroutineContext.Key<Sending>
}

/** One answer. `url` is the address after redirects. */
class Got(val code: Int, val bytes: ByteArray, val headers: Map<String, String>, val url: String) {
    /** 304 counts as success: the copy already held is still good. */
    val ok: Boolean get() = code in 200..299 || code == 304
    val text: String get() = bytes.toString(Charsets.UTF_8)
}

/** A check for people, a login page or "too many requests". The host rests; it is never worked around. */
class Blocked(val host: String, val why: String) : IOException("$host: $why")

/** A key or another header holds a character no request can carry. Nothing was sent, and the message never holds the value. */
class Unsendable : IOException("A key has a character that can't be sent")

/** The host was never reached, so nothing was done there and nothing was paid. */
val IOException.neverSent: Boolean get() = this is ConnectException || this is UnknownHostException || this is SSLHandshakeException || this is Unsendable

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

    /**
     * PUT, DELETE, uploads, forms. Only https. Follows up to 5 redirects; retries no answer and 500-504 after 2 s and 8 s.
     * A POST that got no answer may have been carried out, and paid for: it goes again only if it never reached the host.
     * A redirect to another host takes no key and nothing I send with it.
     */
    suspend fun send(
        method: String,
        url: String,
        body: ByteArray?,
        type: String?,
        headers: Map<String, String> = emptyMap(),
        seconds: Long = 30,
        maxBytes: Long = 5_000_000,
    ): Got {
        // Checked here: OkHttp's own refusal quotes the value, which may be a key.
        if (headers.values.any { value -> value.any { it != '\t' && it !in ' '..'~' } }) throw Unsendable()
        val call = net.newBuilder().callTimeout(seconds, TimeUnit.SECONDS).build()
        var at = secure(url)
        var verb = method
        var content = body
        var sent = headers
        var redirects = 0
        var pauses = 0
        var retriedTooMany = false
        // Brave is read with a GET and paid by the call, and the caller books one: like a POST it goes again only if it never arrived.
        val paid = headers.keys.any { it.lowercase() == "x-subscription-token" }
        while (true) {
            val host = at.host
            pacer.wait(host, laneOf(at))
            val got = try {
                exchange(call, verb, at, content, type, sent, maxBytes)
            } catch (e: IOException) {
                if (pauses < RETRY_MS.size && ((verb != "POST" && !paid) || e.neverSent)) {
                    pacer.pause(RETRY_MS[pauses++])
                    continue
                }
                throw e
            }
            val retryAfterMs = got.headers["retry-after"]?.trim()?.toLongOrNull()?.times(1_000L)
            if (got.code == 429) {
                // A service I have a key for answers me, not a crowd: the caller asks the next one, and tomorrow this one again.
                if (headers.keys.any { it.lowercase() in KEYS }) return got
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
                val next = secure(at.resolve(location)?.toString() ?: throw IOException("Bad redirect from $host"))
                if (isLogin(next)) pacer.rest(host, "a login page", retryAfterMs)
                if (++redirects > 5) throw IOException("More than 5 redirects from $host")
                // As browsers do: after 301-303 a form is fetched, not sent again.
                if (got.code <= 303 && verb == "POST") {
                    verb = "GET"
                    content = null
                }
                if (next.host != host) {
                    if (content != null) return got
                    sent = sent.filterKeys { it.lowercase() in SAFE_ELSEWHERE }
                }
                at = next
                continue
            }
            if (got.code in 500..504 && verb != "POST" && !paid && pauses < RETRY_MS.size) {
                pacer.pause(RETRY_MS[pauses++])
                continue
            }
            return got
        }
    }

    private suspend fun exchange(
        call: OkHttpClient,
        method: String,
        at: HttpUrl,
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
        val one = call.newCall(request.build())
        val sending = currentCoroutineContext()[Sending]
        coroutineScope {
            // Blocking I/O doesn't hear a coroutine being stopped: without this a call nobody waits for runs on, and is paid for.
            val stop = launch(Dispatchers.Unconfined) { try { awaitCancellation() } finally { one.cancel() } }
            try {
                ensureActive()
                sending?.went = true
                one.execute().use { response ->
                    val limit = minOf(maxBytes, Int.MAX_VALUE.toLong()).toInt()
                    val bytes = response.body?.byteStream()?.use { it.readNBytes(limit) } ?: ByteArray(0)
                    val seen = response.headers.names().associate { it.lowercase() to response.header(it).orEmpty() }
                    Got(response.code, bytes, seen, at.toString())
                }
            } catch (e: IOException) {
                if (e.neverSent) sending?.went = false
                ensureActive()
                throw e
            } finally {
                stop.cancel()
            }
        }
    }

    private companion object {
        const val USER_AGENT = "OneApp/1.0 (personal reader)"
        val RETRY_MS = listOf(2_000L, 8_000L)

        val KEYS = setOf("authorization", "x-api-key", "x-subscription-token")

        /** The only headers that go on to another host: none of them can hold a key. */
        val SAFE_ELSEWHERE = setOf("accept", "accept-language", "if-none-match", "if-modified-since")

        /** Only https. An http address is asked for as https. The message never holds the address: it may carry a query. */
        fun secure(url: String): HttpUrl {
            val parsed = requireNotNull(url.trim().toHttpUrlOrNull()) { "Not a web address" }
            return if (parsed.isHttps) parsed else parsed.newBuilder().scheme("https").build()
        }

        /** GitHub's search has its own, slower gap. */
        fun laneOf(url: HttpUrl): String =
            if (url.host == "api.github.com" && url.encodedPath.startsWith("/search")) Pacer.GITHUB_SEARCH else url.host

        /** `/login` or `/signin` as a whole step of the path, so an article about logins isn't one. */
        fun isLogin(url: HttpUrl): Boolean = url.pathSegments.any { it.substringBefore('.').lowercase() in setOf("login", "signin") }

        fun isChallenge(got: Got): Boolean {
            if (got.code == 403 && got.headers["cf-mitigated"].equals("challenge", ignoreCase = true)) return true
            if (got.code != 403 && got.code != 503) return false
            return got.text.contains("captcha", ignoreCase = true) || got.text.contains("challenge-platform", ignoreCase = true)
        }
    }
}
