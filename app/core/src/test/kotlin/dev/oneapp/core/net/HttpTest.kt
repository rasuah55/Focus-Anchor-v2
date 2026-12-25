package dev.oneapp.core.net

import dev.oneapp.core.AppClock
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.FakeNet
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.io.IOException
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HttpTest {
    private class Clock : AppClock {
        var at = 1_800_000_000_000L
        override fun now(): Long = at
        override fun zone(): ZoneId = ZoneId.of("Asia/Kolkata")
    }

    private class Rests : RestBook {
        val ends = mutableMapOf<String, Long>()
        override suspend fun until(host: String): Long? = ends[host]
        override suspend fun rest(host: String, until: Long) {
            this.ends[host] = until
        }
    }

    private class Rig {
        val net = FakeNet()
        val clock = Clock()
        val rests = Rests()
        val slept = mutableListOf<Long>()
        var afterPause: (Long) -> Unit = {}
        val http = Http(net.client(), Pacer(rests, clock) { ms ->
            slept += ms
            clock.at += ms
            afterPause(ms)
        })
    }

    @Test fun aSearchPaidByTheCallGoesOutOnceWhenNoAnswerComes() {
        runBlocking {
            val rig = Rig()
            rig.net.silent = true
            assertFailsWith<IOException> { rig.http.get("https://api.search.brave.com/res/v1/web/search?q=gold", mapOf("X-Subscription-Token" to "k")) }
            assertEquals(1, rig.net.asked.size)
        }
    }

    @Test fun retriesServerErrorsAfterTwoAndEightSeconds() {
        runBlocking {
            val rig = Rig()
            rig.net.on("example.com/feed", "", code = 500)
            rig.afterPause = { ms -> if (ms == 8_000L) rig.net.on("example.com/feed", "news") }
            val got = rig.http.get("https://example.com/feed")
            assertTrue(got.ok)
            assertEquals("news", got.text)
            assertEquals(listOf(2_000L, 8_000L), rig.slept)
            assertEquals(3, rig.net.asked.size)
        }
    }

    @Test fun givesUpAfterTwoRetriesAndKeepsTheLastAnswer() {
        runBlocking {
            val rig = Rig()
            rig.net.on("example.com/feed", "", code = 503)
            val got = rig.http.get("https://example.com/feed")
            assertEquals(503, got.code)
            assertFalse(got.ok)
            assertEquals(listOf(2_000L, 8_000L), rig.slept)
            assertEquals(3, rig.net.asked.size)
        }
    }

    @Test fun noAnswerIsRetriedThenThrown() {
        runBlocking {
            val rig = Rig()
            rig.net.offline = true
            assertFailsWith<IOException> { rig.http.get("https://example.com/feed") }
            assertEquals(listOf(2_000L, 8_000L), rig.slept)
            assertEquals(3, rig.net.asked.size)
        }
    }

    @Test fun aServiceIHaveAKeyForDoesntRestForADay() {
        runBlocking {
            val rig = Rig()
            rig.net.on("openrouter.ai", "slow down", code = 429)
            val asked = rig.http.post("https://openrouter.ai/api/v1/chat/completions", "{}", mapOf("Authorization" to "Bearer test"))
            assertEquals(429, asked.code)
            assertEquals(emptyMap(), rig.rests.ends)
            assertEquals(1, rig.net.asked.size)
        }
    }

    @Test fun aPostThatMayHaveBeenPaidForIsNeverSentTwice() {
        runBlocking {
            val rig = Rig()
            rig.net.silent = true
            val silence = assertFailsWith<IOException> { rig.http.post("https://openrouter.ai/api/v1/chat/completions", "{}") }
            assertFalse(silence.neverSent)
            rig.net.silent = false
            rig.net.on("openrouter.ai", "bad gateway", code = 502)
            assertEquals(502, rig.http.post("https://openrouter.ai/api/v1/chat/completions", "{}").code)
            assertEquals(2, rig.net.asked.size)
        }
    }

    @Test fun aPostThatNeverLeftThePhoneGoesAgain() {
        runBlocking {
            val rig = Rig()
            rig.net.offline = true
            rig.net.on("api.exa.ai", "{}")
            rig.afterPause = { rig.net.offline = false }
            assertEquals(200, rig.http.post("https://api.exa.ai/search", "{}").code)
            assertEquals(2, rig.net.asked.size)
        }
    }

    @Test fun a429WithoutRetryAfterRestsTheHostForADayAndNothingIsSent() {
        runBlocking {
            val rig = Rig()
            rig.net.on("example.com/x", "", code = 429)
            assertFailsWith<Blocked> { rig.http.get("https://example.com/x") }
            assertEquals(1, rig.net.asked.size)
            assertFailsWith<Blocked> { rig.http.get("https://example.com/y") }
            assertEquals(1, rig.net.asked.size)
            assertEquals(rig.clock.at + DAY_MS, rig.rests.ends["example.com"])
            rig.net.on("example.com", "ok")
            rig.clock.at += DAY_MS
            assertEquals("ok", rig.http.get("https://example.com/y").text)
            assertEquals(2, rig.net.asked.size)
        }
    }

    @Test fun retryAfterUpToSixtySecondsIsWaitedOnceThenRetried() {
        runBlocking {
            val rig = Rig()
            rig.net.on("example.com/x", "", code = 429, headers = mapOf("Retry-After" to "30"))
            rig.afterPause = { rig.net.on("example.com/x", "fine") }
            val got = rig.http.get("https://example.com/x")
            assertEquals("fine", got.text)
            assertEquals(listOf(30_000L), rig.slept)
            assertTrue(rig.rests.ends.isEmpty())
        }
    }

    @Test fun aSecond429AfterTheRetryRestsTheHost() {
        runBlocking {
            val rig = Rig()
            rig.net.on("example.com/x", "", code = 429, headers = mapOf("Retry-After" to "30"))
            assertFailsWith<Blocked> { rig.http.get("https://example.com/x") }
            assertEquals(listOf(30_000L), rig.slept)
            assertEquals(2, rig.net.asked.size)
            assertEquals(rig.clock.at + DAY_MS, rig.rests.ends["example.com"])
        }
    }

    @Test fun retryAfterOverSixtySecondsRestsForADayOrLongerIfTheServerSaysSo() {
        runBlocking {
            val short = Rig()
            short.net.on("example.com/x", "", code = 429, headers = mapOf("Retry-After" to "3600"))
            assertFailsWith<Blocked> { short.http.get("https://example.com/x") }
            assertEquals(short.clock.at + DAY_MS, short.rests.ends["example.com"])
            assertTrue(short.slept.isEmpty())

            val long = Rig()
            long.net.on("example.com/x", "", code = 429, headers = mapOf("Retry-After" to "172800"))
            assertFailsWith<Blocked> { long.http.get("https://example.com/x") }
            assertEquals(long.clock.at + 2 * DAY_MS, long.rests.ends["example.com"])
        }
    }

    @Test fun aCheckForPeopleRestsTheHost() {
        runBlocking {
            val rig = Rig()
            rig.net.on("cf.example.com", "", code = 403, headers = mapOf("cf-mitigated" to "challenge"))
            assertFailsWith<Blocked> { rig.http.get("https://cf.example.com/a") }
            rig.net.on("captcha.example.com", "<p>Please solve the CAPTCHA</p>", code = 503)
            assertFailsWith<Blocked> { rig.http.get("https://captcha.example.com/a") }
            rig.net.on("platform.example.com", "<script src=\"/challenge-platform/x\"></script>", code = 403)
            assertFailsWith<Blocked> { rig.http.get("https://platform.example.com/a") }
            assertEquals(3, rig.rests.ends.size)
        }
    }

    @Test fun aRedirectToALoginPageRestsTheHost() {
        runBlocking {
            val rig = Rig()
            rig.net.on("example.com/a", "", code = 302, headers = mapOf("Location" to "https://example.com/login?next=/a"))
            assertFailsWith<Blocked> { rig.http.get("https://example.com/a") }
            assertEquals(rig.clock.at + DAY_MS, rig.rests.ends["example.com"])
        }
    }

    @Test fun redirectsAreFollowedUpToFiveAndNoMore() {
        runBlocking {
            val rig = Rig()
            rig.net.on("a.com/r", "", code = 302, headers = mapOf("Location" to "https://a.com/r2"))
            assertFailsWith<IOException> { rig.http.get("https://a.com/r") }
            assertEquals(6, rig.net.asked.size)
        }
    }

    @Test fun aRedirectToAnotherHostTakesNoKeyWithIt() {
        runBlocking {
            val rig = Rig()
            rig.net.on("there.example.org", "ok")
            rig.net.on("here.example.com", "", code = 302, headers = mapOf("Location" to "https://there.example.org/x"))
            rig.http.get("https://here.example.com/a", mapOf("Authorization" to "Bearer test", "x-api-key" to "test", "Accept" to "text/html"))
            val second = rig.net.asked[1]
            assertEquals(null, second.header("Authorization"))
            assertEquals(null, second.header("x-api-key"))
            assertEquals("text/html", second.header("Accept"))
        }
    }

    @Test fun whatIsSentNeverGoesToAnotherHost() {
        runBlocking {
            val rig = Rig()
            rig.net.on("here.example.com", "", code = 307, headers = mapOf("Location" to "https://there.example.org/x"))
            assertEquals(307, rig.http.post("https://here.example.com/a", "{\"q\":1}").code)
            assertEquals(1, rig.net.asked.size)
        }
    }

    @Test fun anArticleAboutLoggingInIsNotALoginPage() {
        runBlocking {
            val rig = Rig()
            rig.net.on("example.com/new", "read me")
            rig.net.on("example.com/old", "", code = 301, headers = mapOf("Location" to "https://example.com/new/login-tips"))
            assertEquals("read me", rig.http.get("https://example.com/old").text)
            assertTrue(rig.rests.ends.isEmpty())
        }
    }

    @Test fun anAddressWithASpaceStillGoes() {
        runBlocking {
            val rig = Rig()
            rig.net.on("example.com", "ok")
            assertEquals("ok", rig.http.get("https://example.com/search?q=a b|c").text)
        }
    }

    @Test fun httpIsAskedAsHttps() {
        runBlocking {
            val rig = Rig()
            rig.net.on("example.com", "ok")
            assertEquals("ok", rig.http.get("http://example.com/x").text)
            assertEquals("https", rig.net.asked.single().url.scheme)
        }
    }

    @Test fun otherSchemesAreRefused() {
        runBlocking {
            val rig = Rig()
            assertFailsWith<IllegalArgumentException> { rig.http.get("ftp://example.com/x") }
            assertFailsWith<IllegalArgumentException> { rig.http.get("file:///data/notes") }
            assertTrue(rig.net.asked.isEmpty())
        }
    }

    @Test fun exportArxivCallsAreThreeSecondsApart() {
        runBlocking {
            val rig = Rig()
            rig.net.on("export.arxiv.org", "ok")
            rig.http.get("https://export.arxiv.org/api/query?a")
            val first = rig.clock.at
            rig.http.get("https://export.arxiv.org/api/query?b")
            assertEquals(listOf(3_000L), rig.slept)
            assertEquals(first + 3_000L, rig.clock.at)
        }
    }

    @Test fun githubSearchIsSevenSecondsApart() {
        runBlocking {
            val rig = Rig()
            rig.net.on("api.github.com", "{}")
            rig.http.get("https://api.github.com/search/code?q=a")
            rig.http.get("https://api.github.com/search/code?q=b")
            rig.http.get("https://api.github.com/repos/a/b")
            assertEquals(listOf(7_000L), rig.slept)
        }
    }

    @Test fun aBodyIsCutAtMaxBytes() {
        runBlocking {
            val rig = Rig()
            rig.net.on("example.com/big", "abcdefghij")
            assertEquals("abcd", rig.http.get("https://example.com/big", maxBytes = 4).text)
        }
    }

    @Test fun postSendsTheJsonAndTheAppIdentifiesItself() {
        runBlocking {
            val rig = Rig()
            rig.net.on("api.example.com", "{}")
            rig.http.post("https://api.example.com/a", "{\"a\":1}")
            val sent = rig.net.asked.single()
            assertEquals("POST", sent.method)
            assertEquals("{\"a\":1}", rig.net.bodyOf(sent))
            assertEquals("OneApp/1.0 (personal reader)", sent.header("User-Agent"))
        }
    }

    @Test fun notModifiedIsSuccess() {
        runBlocking {
            val rig = Rig()
            rig.net.on("example.com/c", "", code = 304)
            assertTrue(rig.http.get("https://example.com/c").ok)
        }
    }
}
