package dev.oneapp.app.ui.parts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.captureRoboImage
import dev.oneapp.app.checkRules
import dev.oneapp.app.testGraph
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.app.ui.theme.OneTheme
import dev.oneapp.core.TestClock
import dev.oneapp.core.model.*
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** RO-R3: what a video or episode's card says about its transcript. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class TranscriptCardTest {
    @get:Rule val compose = createComposeRule()

    private val clock = TestClock()
    private val graph = testGraph(clock)

    @After fun close() = graph.db.close()

    private val going = "Going by its description."
    private val none = "No transcript for this one. Going by its description."

    private suspend fun made(id: String, kind: FindingKind, url: String): Finding {
        val f = Finding(id = id, kind = kind, title = "A talk on gold", what = "An hour on gold.", url = url, foundAt = clock.now())
        graph.store.quiet { put(Tables.finding, f) }
        return f
    }

    private suspend fun card(f: Finding) = findingCard(graph, f, online = true).card

    @Test fun anEpisodeWithoutATranscriptFileHasNoButtonAndGoesByItsDescription(): Unit = runBlocking {
        val card = card(made("e1", FindingKind.EPISODE, "https://example.com/e1"))
        assertFalse(card.readForMe)
        assertEquals(going, card.going)
    }

    @Test fun aVideoHasTheButtonUntilItsCaptionsCouldNotBeHad(): Unit = runBlocking {
        val f = made("v1", FindingKind.VIDEO, "https://www.youtube.com/watch?v=dQw4w9WgXcQ")
        assertTrue(card(f).readForMe)
        assertEquals(going, card(f).going)
        graph.status.ok("long:v1", "none")
        assertFalse(card(f).readForMe)
        assertEquals(none, card(f).going)
        graph.status.ok("long:v1", "read")
        assertFalse(card(f).readForMe)
        assertEquals(null, card(f).going)
    }

    @Test fun anEpisodeWithATranscriptFileHasTheButton(): Unit = runBlocking {
        val f = made("e2", FindingKind.EPISODE, "https://example.com/e2")
        graph.db.item().add(Item(id = "i2", url = f.url!!, canonicalUrl = f.url!!, title = f.title, seenAt = clock.now(),
            transcriptUrl = "https://example.com/e2.srt", findingId = "e2"))
        assertTrue(card(f).readForMe)
    }

    @Test fun newsHasNeither(): Unit = runBlocking {
        val card = card(made("n1", FindingKind.NEWS, "https://example.com/n1"))
        assertFalse(card.readForMe)
        assertEquals(null, card.going)
    }

    private val video = FindingCardState(sensitive = false, id = "v", title = "A talk on gold", what = "An hour on gold.", muted = "youtube.com · today",
        worthTime = "From Gold Talk, which you follow.", minutes = "18 min", going = going, readForMe = true, url = "https://example.com/v")

    private fun show(state: FindingCardState, shot: String? = null, dark: Boolean = false) {
        compose.setContent { OneTheme(dark) { Frame { FindingCard(state, open = true, on = {}) } } }
        if (shot != null) {
            compose.onNodeWithText("Save").performScrollTo()
            compose.onRoot().captureRoboImage("build/shots/$shot.png")
        }
    }

    @Test fun theCardSaysItGoesByTheDescription() {
        show(video, "video-card")
        compose.onNodeWithText(going).assertExists()
        compose.onNodeWithText("Read it for me").assertExists()
        compose.checkRules()
    }

    @Test fun whileReadingItSaysSo() {
        show(video.copy(reading = true), "video-card-reading-dark", dark = true)
        compose.onNodeWithText("Reading it…").assertExists()
        compose.onNodeWithText("Read it for me").assertDoesNotExist()
    }

    @Test fun offlineItNeedsAConnection() {
        show(video.copy(online = false))
        compose.onNodeWithText("Needs a connection").assertExists()
        compose.onNodeWithText("Read it for me").assertDoesNotExist()
    }
}

@Composable private fun Frame(content: @Composable () -> Unit) =
    Column(Modifier.fillMaxSize().background(Look.colors.bg).verticalScroll(rememberScrollState()).padding(Look.space.side)) { content() }
