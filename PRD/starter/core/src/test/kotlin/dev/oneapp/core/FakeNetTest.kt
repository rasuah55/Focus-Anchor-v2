package dev.oneapp.core

import okhttp3.Request
import org.junit.Test
import java.io.IOException
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class FakeNetTest {
    private fun FakeNet.get(url: String) = client().newCall(Request.Builder().url(url).build()).execute().use { it.code to it.body.string() }

    @Test fun answersFromWhatWasLaidReady() {
        val net = FakeNet().on("example.com/feed", "<rss/>").on("example.com", "page")
        net.on("example.com/feed", "", code = 429)
        assertEquals(429 to "", net.get("https://example.com/feed"))
        assertEquals(200 to "page", net.get("https://example.com/other"))
        assertEquals(404, net.get("https://elsewhere.org/").first)
        assertEquals(listOf("example.com", "example.com", "elsewhere.org"), net.asked.map { it.url.host })
        net.offline = true
        assertFailsWith<IOException> { net.get("https://example.com/other") }
    }
}
