package dev.oneapp.core.sync

import dev.oneapp.core.AppClock
import dev.oneapp.core.FakeNet
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.Pacer
import dev.oneapp.core.net.RestBook
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GitHubBoxTest {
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

    /** The real Http, the FakeNet answers, and a hook that runs before each request (to change an answer half-way). */
    private class Rig {
        val net = FakeNet()
        val clock = Clock()
        var beforeEach: (Request) -> Unit = {}
        private val client: OkHttpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                beforeEach(chain.request())
                net.intercept(chain)
            }
            .build()
        val box = GitHubBox(Http(client, Pacer(Rests(), clock) { ms -> clock.at += ms }), "me/box", TOKEN, API)

        /** The usual repository: private, with its mailbox release (id 7) already there. */
        fun mailbox(isPrivate: Boolean = true, files: String = "[]"): Rig = apply {
            net.on("$API/repos/me/box", """{"private": $isPrivate}""")
            net.on("$API/repos/me/box/releases/tags/mailbox", RELEASE)
            net.on("$API/repos/me/box/releases/7/assets?per_page=100&page=1", files)
            net.on("uploads.github.com/repos/me/box/releases/7/assets", "{}", 201)
            net.on("$API/repos/me/box/releases/assets/5", "", 204)
        }
    }

    private companion object {
        const val TOKEN = "ghp_test_token_value"
        const val API = "https://api.github.com"
        const val RELEASE = """{"id": 7, "upload_url": "https://uploads.github.com/repos/me/box/releases/7/assets{?name,label}"}"""

        fun asset(id: Long, name: String, state: String = "uploaded", size: Long = 12): String =
            """{"id": $id, "name": "$name", "size": $size, "created_at": "2026-12-20T10:00:00Z", "state": "$state"}"""

        fun assets(vararg items: String): String = "[" + items.joinToString(",") + "]"

        fun sentenceOf(block: suspend () -> Unit): String = runBlocking {
            assertFailsWith<BoxFault> { block() }.sentence
        }
    }

    @Test fun openFindsTheMailboxAndSendsTheHeadersOfN21() {
        runBlocking {
            val rig = Rig().mailbox()
            rig.box.open()
            val repoCall = rig.net.asked.first { it.url.toString() == "$API/repos/me/box" }
            assertEquals("Bearer $TOKEN", repoCall.header("Authorization"))
            assertEquals("application/vnd.github+json", repoCall.header("Accept"))
            assertEquals("2026-03-10", repoCall.header("X-GitHub-Api-Version"))
            assertEquals(0, rig.net.asked.count { it.method == "POST" })
        }
    }

    @Test fun openMakesTheReleaseWhenItIsNotThereYet() {
        runBlocking {
            val rig = Rig().mailbox()
            rig.net.on("$API/repos/me/box/releases", RELEASE)
            rig.net.on("$API/repos/me/box/releases/tags/mailbox", "{}", 404)
            rig.box.open()
            val made = rig.net.asked.single { it.method == "POST" }
            assertEquals("$API/repos/me/box/releases", made.url.toString())
            assertEquals("""{"tag_name":"mailbox","name":"mailbox"}""", rig.net.bodyOf(made))
        }
    }

    @Test fun aPublicRepositoryIsRefused() {
        assertEquals("That repository is public. Make it private.", sentenceOf { Rig().mailbox(isPrivate = false).box.open() })
    }

    @Test fun anEmptyRepositoryIsSaidSo() {
        assertEquals(
            "That repository is empty. Add a README to it on GitHub, then try again.",
            sentenceOf {
                val rig = Rig().mailbox()
                rig.net.on("$API/repos/me/box/releases", """{"message": "Validation Failed"}""", 422)
                rig.net.on("$API/repos/me/box/releases/tags/mailbox", "{}", 404)
                rig.box.open()
            },
        )
    }

    @Test fun aKeyGitHubRefusesAsksForANewOne() {
        assertEquals("GitHub won't accept the key any more. Make a new one.", sentenceOf {
            val rig = Rig().mailbox()
            rig.net.on("$API/repos/me/box", """{"message": "Bad credentials"}""", 401)
            rig.box.open()
        })
    }

    @Test fun aRepositoryNotFoundWithThisKeyIsSaid() {
        assertEquals("I can't find that repository with this key.", sentenceOf {
            val rig = Rig().mailbox()
            rig.net.on("$API/repos/me/box", """{"message": "Not Found"}""", 404)
            rig.box.open()
        })
    }

    @Test fun aRateLimitOrACheckForPeopleAsksToWait() {
        assertEquals("GitHub asked me to wait. I'll try again later.", sentenceOf {
            val rig = Rig().mailbox()
            rig.net.on("$API/repos/me/box", "{}", 429)
            rig.box.open()
        })
        assertEquals("GitHub asked me to wait. I'll try again later.", sentenceOf {
            val rig = Rig().mailbox()
            rig.net.on("$API/repos/me/box", "<html>captcha</html>", 403)
            rig.box.open()
        })
    }

    @Test fun noInternetSaysSoAndNoFaultCarriesTheTokenOrTheAddress() {
        val rig = Rig().mailbox()
        rig.net.offline = true
        val fault = assertFailsWith<BoxFault> { runBlocking { rig.box.open() } }
        assertEquals("I can't reach GitHub right now. I'll try again later.", fault.sentence)
        assertFalse(fault.message.orEmpty().contains(TOKEN))
        assertFalse(fault.message.orEmpty().contains("api.github.com"))
    }

    @Test fun anOtherErrorBecomesAPlainSentenceWithoutTheTokenOrAddress() {
        val rig = Rig().mailbox()
        rig.net.on("$API/repos/me/box", "{}", 500)
        val fault = assertFailsWith<BoxFault> { runBlocking { rig.box.open() } }
        assertEquals("GitHub answered with an error (500).", fault.sentence)
        assertFalse(fault.sentence.contains(TOKEN))
        assertFalse(fault.sentence.contains("github.com"))
    }

    @Test fun listReadsEveryPage() {
        runBlocking {
            val first = (1L..100L).joinToString(",", "[", "]") { asset(it, "f$it.bin") }
            val rig = Rig().mailbox(files = first)
            rig.net.on("$API/repos/me/box/releases/7/assets?per_page=100&page=2", assets(asset(101, "f101.bin"), asset(102, "f102.bin"), asset(103, "f103.bin")))
            val files = rig.box.list()
            assertEquals(103, files.size)
            assertEquals("f103.bin", files.last().name)
            assertEquals(Instant.parse("2026-12-20T10:00:00Z").toEpochMilli(), files.first().createdAt)
            assertEquals(12L, files.first().size)
            assertTrue(rig.net.asked.any { it.url.queryParameter("page") == "2" })
        }
    }

    @Test fun aHalfUploadedFileIsDeletedAndLeftOut() {
        runBlocking {
            val rig = Rig().mailbox(files = assets(asset(5, "a.bin"), asset(9, "b.bin", state = "starter")))
            rig.net.on("$API/repos/me/box/releases/assets/9", "", 204)
            val files = rig.box.list()
            assertEquals(listOf("a.bin"), files.map { it.name })
            assertEquals(1, rig.net.asked.count { it.method == "DELETE" && it.url.toString().endsWith("/assets/9") })
            assertEquals(0, rig.net.asked.count { it.method == "DELETE" && it.url.toString().endsWith("/assets/5") })
        }
    }

    @Test fun aHalfUploadedFileThatMayStillBeGoingUpStays() {
        runBlocking {
            val half = """{"id": 9, "name": "b.bin", "size": 1, "created_at": "${java.time.Instant.now()}", "state": "starter"}"""
            val rig = Rig().mailbox(files = assets(half))
            assertEquals(emptyList(), rig.box.list())
            assertEquals(0, rig.net.asked.count { it.method == "DELETE" })
        }
    }

    @Test fun aFileWithoutSizeOrTimeHasNulls() {
        runBlocking {
            val rig = Rig().mailbox(files = assets("""{"id": 5, "name": "a.bin", "state": "uploaded"}"""))
            val only = rig.box.list().single()
            assertNull(only.size)
            assertNull(only.createdAt)
        }
    }

    @Test fun getReturnsTheWholeFileEvenWhenItIsBig() {
        runBlocking {
            val rig = Rig().mailbox()
            val big = ByteArray(6_000_000) { (it % 251).toByte() }
            rig.net.on("$API/repos/me/box/releases/assets/5", big)
            val got = rig.box.get(BoxFile(5, "a.bin", 6_000_000, null, "uploaded"))
            assertEquals(6_000_000, got.size)
            assertTrue(got.contentEquals(big))
            assertEquals("application/octet-stream", rig.net.asked.last { it.url.toString().endsWith("/assets/5") }.header("Accept"))
        }
    }

    @Test fun putUploadsRawBytesToTheReleaseWithTheName() {
        runBlocking {
            val rig = Rig().mailbox()
            rig.box.put("a b.bin", byteArrayOf(1, 2, 3))
            val upload = rig.net.asked.single { it.method == "POST" }
            assertEquals("https://uploads.github.com/repos/me/box/releases/7/assets?name=a%20b.bin", upload.url.toString())
            assertEquals("application/octet-stream", upload.body?.contentType()?.toString())
            assertEquals(3L, upload.body?.contentLength())
        }
    }

    @Test fun aSameNameRefusedWith422IsDeletedAndUploadedAgain() {
        runBlocking {
            val rig = Rig().mailbox(files = assets(asset(5, "a.bin")))
            rig.net.on("uploads.github.com/repos/me/box/releases/7/assets?name=a.bin", """{"message": "already_exists"}""", 422)
            var uploads = 0
            rig.beforeEach = { request ->
                if (request.method == "POST" && request.url.host == "uploads.github.com" && ++uploads == 2) {
                    rig.net.on("uploads.github.com/repos/me/box/releases/7/assets?name=a.bin", "{}", 201)
                }
            }
            rig.box.put("a.bin", byteArrayOf(9))
            assertEquals(2, uploads)
            assertEquals(1, rig.net.asked.count { it.method == "DELETE" && it.url.toString().endsWith("/assets/5") })
        }
    }

    @Test fun aSecond422AfterTheRetryIsAFault() {
        assertEquals("GitHub answered with an error (422).", sentenceOf {
            val rig = Rig().mailbox(files = assets(asset(5, "a.bin")))
            rig.net.on("uploads.github.com/repos/me/box/releases/7/assets?name=a.bin", """{"message": "already_exists"}""", 422)
            rig.box.put("a.bin", byteArrayOf(9))
        })
    }

    @Test fun anUploadRefusedBecauseTheReleasesAreImmutableSaysSo() {
        assertEquals("Turn off immutable releases for that repository.", sentenceOf {
            val rig = Rig().mailbox()
            rig.net.on("uploads.github.com/repos/me/box/releases/7/assets?name=a.bin", """{"message": "Cannot modify assets of an immutable release"}""", 422)
            rig.box.put("a.bin", byteArrayOf(9))
        })
    }

    @Test fun aDeleteRefusedBecauseTheReleasesAreImmutableSaysSo() {
        assertEquals("Turn off immutable releases for that repository.", sentenceOf {
            val rig = Rig().mailbox()
            rig.net.on("$API/repos/me/box/releases/assets/5", """{"message": "immutable release"}""", 422)
            rig.box.remove(BoxFile(5, "a.bin", 12, null, "uploaded"))
        })
    }

    @Test fun anUploadThatFailsOnTheServerIsNotSentTwice() {
        assertEquals("GitHub answered with an error (502).", sentenceOf {
            val rig = Rig().mailbox()
            rig.net.on("uploads.github.com/repos/me/box/releases/7/assets?name=a.bin", "", 502)
            rig.box.put("a.bin", byteArrayOf(9))
        })
    }

    @Test fun removeDeletesAndAFileThatIsAlreadyGoneCountsAsDeleted() {
        runBlocking {
            val rig = Rig().mailbox()
            rig.box.remove(BoxFile(5, "a.bin", 12, null, "uploaded"))
            rig.net.on("$API/repos/me/box/releases/assets/5", "", 404)
            rig.box.remove(BoxFile(5, "a.bin", 12, null, "uploaded"))
            assertEquals(2, rig.net.asked.count { it.method == "DELETE" })
        }
    }

    @Test fun removeOfAFileThatStaysIsAFault() {
        assertEquals("GitHub answered with an error (500).", sentenceOf {
            val rig = Rig().mailbox()
            rig.net.on("$API/repos/me/box/releases/assets/5", "", 500)
            rig.box.remove(BoxFile(5, "a.bin", 12, null, "uploaded"))
        })
    }

    @Test fun aRepositoryGivenAsPublicStaysRefusedForEveryCall() {
        assertEquals("That repository is public. Make it private.", sentenceOf {
            val rig = Rig().mailbox(isPrivate = false)
            rig.box.list()
        })
    }
}
