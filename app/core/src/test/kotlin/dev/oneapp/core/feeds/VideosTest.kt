package dev.oneapp.core.feeds

import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.core.net.Blocked
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.Pacer
import dev.oneapp.core.net.RestBook
import kotlinx.coroutines.runBlocking
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VideosTest {
    private val clock = TestClock()
    private val net = FakeNet()
    private val noRest = object : RestBook {
        override suspend fun until(host: String): Long? = null
        override suspend fun rest(host: String, until: Long) {}
    }
    private val http = Http(net.client(), Pacer(noRest, clock) { })
    private val video = "dQw4w9WgXcQ"

    private fun srt(text: String) = text.toByteArray(Charsets.UTF_8)

    // I7.2, 2: the words of an SRT file, cue numbers and times left out

    @Test fun anSrtFileOfTwoCuesGivesItsWords() {
        val bytes = srt(
            """
            1
            00:00:01,000 --> 00:00:03,000
            Gold rose.

            2
            00:00:03,500 --> 00:00:05,000
            Banks bought.
            """.trimIndent(),
        )
        assertEquals("Gold rose. Banks bought.", Videos.transcript(bytes, "application/x-subrip"))
    }

    @Test fun aCueOfTwoLinesIsOneSentenceAndTheSrtTypeCanBeEitherName() {
        val bytes = srt("1\r\n00:00:01,000 --> 00:00:03,000\r\nGold rose\r\nsharply.\r\n\r\n2\r\n00:00:03,500 --> 00:00:05,000\r\nBanks bought.\r\n")
        assertEquals("Gold rose sharply. Banks bought.", Videos.transcript(bytes, "application/srt"))
    }

    @Test fun aWebVttFileGivesItsWordsWithoutHeaderNotesOrMarkup() {
        val bytes = """
            WEBVTT

            NOTE made by hand

            00:00:01.000 --> 00:00:03.000 align:start
            <v Anchor>Gold rose.</v>

            00:00:03.500 --> 00:00:05.000
            <00:00:04.000><c>Banks &amp; funds</c> bought.
        """.trimIndent().toByteArray(Charsets.UTF_8)
        assertEquals("Gold rose. Banks & funds bought.", Videos.transcript(bytes, "text/vtt"))
    }

    @Test fun plainTextKeepsItsWordsWithSpacesMadeOne() {
        val bytes = "Gold rose.\n\nBanks   bought.\n".toByteArray(Charsets.UTF_8)
        assertEquals("Gold rose. Banks bought.", Videos.transcript(bytes, "text/plain"))
    }

    // I7.2: the length of the video comes from its player answer

    @Test fun theLengthIsReadFromThePlayerAnswerInTheWatchPage() {
        val html = """<script>var ytInitialPlayerResponse = {"videoDetails":{"title":"A } brace \" quote","lengthSeconds":"319"},"playabilityStatus":{"status":"OK"}};var x = 1;</script>"""
        assertEquals(319, Videos.seconds(html))
    }

    @Test fun aPageWithoutALengthGivesNull() {
        assertNull(Videos.seconds("<html></html>"))
        assertNull(Videos.seconds("""var ytInitialPlayerResponse = {"videoDetails":{"title":"x"}};"""))
    }

    // I7.2, 3: captions, and a sign-in demand is a block

    private fun player(status: String, tracks: String? = null): String {
        val captions = tracks?.let { ""","captions":{"playerCaptionsTracklistRenderer":{"captionTracks":[$it]}}""" }.orEmpty()
        return """{"playabilityStatus":{"status":"$status"}$captions}"""
    }

    private fun track(path: String, language: String, automatic: Boolean = false): String {
        val kind = if (automatic) ""","kind":"asr"""" else ""
        return """{"baseUrl":"https://www.youtube.com/api/timedtext/$path?v=$video","languageCode":"$language"$kind}"""
    }

    private fun timed(text: String) = "<transcript><text start=\"1\" dur=\"2\">$text</text></transcript>"

    private fun watchPage(key: String = "key-123") = """<script>{"INNERTUBE_API_KEY":"$key"}</script>"""

    private fun laidReady(answer: String) {
        net.on("youtube.com/watch", watchPage())
        net.on("youtubei/v1/player", answer)
    }

    @Test fun aSignInDemandIsABlockAndTheDescriptionIsLeft() {
        laidReady(player("LOGIN_REQUIRED", track("manual", "en")))
        net.on("timedtext/manual", timed("Never read."))
        assertFailsWith<Blocked> { runBlocking { Videos.captions(http, video) } }
    }

    @Test fun aManualEnglishTrackIsTakenBeforeAnAutomaticOne() {
        laidReady(player("OK", track("auto", "en", automatic = true) + "," + track("manual", "en")))
        net.on("timedtext/manual", timed("Manual words."))
        net.on("timedtext/auto", timed("Auto words."))
        assertEquals("Manual words.", runBlocking { Videos.captions(http, video) })
    }

    @Test fun anAutomaticEnglishTrackIsTakenBeforeAnyOther() {
        laidReady(player("OK", track("fr", "fr") + "," + track("auto", "en", automatic = true)))
        net.on("timedtext/fr", timed("Mots."))
        net.on("timedtext/auto", timed("Auto words."))
        assertEquals("Auto words.", runBlocking { Videos.captions(http, video) })
    }

    @Test fun withNoEnglishTheFirstTrackIsTaken() {
        laidReady(player("OK", track("fr", "fr")))
        net.on("timedtext/fr", timed("Mots."))
        assertEquals("Mots.", runBlocking { Videos.captions(http, video) })
    }

    @Test fun markupInsideTheTextIsLeftOutAndEntitiesAreRead() {
        laidReady(player("OK", track("manual", "en")))
        net.on("timedtext/manual", "<transcript><text start=\"1\" dur=\"2\"><s>Gold</s><s> &amp; silver rose.</s></text></transcript>")
        assertEquals("Gold & silver rose.", runBlocking { Videos.captions(http, video) })
    }

    @Test fun aVideoWithoutCaptionsGivesNull() {
        laidReady(player("OK"))
        assertNull(runBlocking { Videos.captions(http, video) })
    }

    @Test fun aVideoThatIsUnavailableGivesNull() {
        laidReady(player("ERROR"))
        assertNull(runBlocking { Videos.captions(http, video) })
    }

    @Test fun aConsentPageIsABlock() {
        net.on("youtube.com/watch", """<form action="https://consent.youtube.com/s" method="POST"></form>""")
        assertFailsWith<Blocked> { runBlocking { Videos.captions(http, video) } }
    }

    @Test fun anAddressThatIsNotAVideoIsNeverRequested() {
        assertNull(runBlocking { Videos.captions(http, "../etc") })
        assertTrue(net.asked.isEmpty())
    }

    @Test fun anEntityWrittenTwiceOverIsRead() {
        laidReady(player("OK", track("manual", "en")))
        net.on("timedtext/manual", "<transcript><text start=\"1\" dur=\"2\">It&amp;#39;s gold.</text></transcript>")
        assertEquals("It's gold.", runBlocking { Videos.captions(http, video) })
    }
}
