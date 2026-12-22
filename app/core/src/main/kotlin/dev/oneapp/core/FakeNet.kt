package dev.oneapp.core

import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * The internet for tests: answers from what the test laid ready, and never leaves the computer. Lives here so that every module's tests can use it.
 *
 *     val net = FakeNet().on("news.google.com/rss", file("google-news.xml")).on("api.exa.ai", "{}", code = 429)
 *     val http = Http(net.client(), …)
 */
class FakeNet : Interceptor {
    private class Ready(val part: String, val body: ByteArray, val code: Int, val headers: Map<String, String>)
    private val ready = mutableListOf<Ready>()
    /** Every request so far, in order. */
    val asked = mutableListOf<Request>()
    /** While true, every request fails as it does without internet. */
    var offline = false
    /** While true, every request goes out and no answer comes back. */
    var silent = false

    /** part = any piece of the address. What was laid ready last wins, so a test can change an answer half-way. */
    fun on(part: String, body: String, code: Int = 200, headers: Map<String, String> = emptyMap()): FakeNet = on(part, body.toByteArray(), code, headers)
    fun on(part: String, body: ByteArray, code: Int = 200, headers: Map<String, String> = emptyMap()): FakeNet = apply { synchronized(ready) { ready.add(0, Ready(part, body, code, headers)) } }

    fun client(): OkHttpClient = OkHttpClient.Builder().addInterceptor(this).build()
    fun bodyOf(request: Request): String = Buffer().also { request.body?.writeTo(it) }.readUtf8()

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        synchronized(asked) { asked += request }
        if (offline) throw UnknownHostException("No internet in this test")
        if (silent) throw SocketTimeoutException("No answer in this test")
        val r = synchronized(ready) { ready.firstOrNull { it.part in request.url.toString() } } ?: Ready("", "nothing was laid ready for ${request.url}".toByteArray(), 404, emptyMap())
        val type = (r.headers.entries.firstOrNull { it.key.equals("Content-Type", ignoreCase = true) }?.value ?: "application/octet-stream").toMediaType()
        return Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(r.code).message("test").body(r.body.toResponseBody(type)).apply { r.headers.forEach { (k, v) -> header(k, v) } }.build()
    }
}
