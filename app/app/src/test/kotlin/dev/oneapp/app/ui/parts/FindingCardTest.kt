package dev.oneapp.app.ui.parts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performFirstLinkClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.captureRoboImage
import dev.oneapp.app.checkRules
import dev.oneapp.app.shot
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.app.ui.theme.OneTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** D3.2: sources sort best first and five sources give one card with "5 sources". Plus the pictures of the card. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class FindingCardTest {
    @get:Rule val compose = createComposeRule()

    private val blog = SourceLine(1, "asha.wordpress.com", "A personal blog", "this morning", 2, publishedAt = 300,
        tags = listOf(CardTag("Less trusted", "Nobody else has reported this yet.")), lessTrusted = true)
    private val bank = SourceLine(2, "rbi.org.in", "Official figures", "this morning", 5, publishedAt = 200)
    private val paper = SourceLine(3, "livemint.com", "Major newspaper", "today", 4, publishedAt = 250)

    private val gold = FindingCardState(sensitive = false, 
        id = "f1", title = "India’s central bank bought more gold",
        what = "It bought 12 tonnes in December, twice what traders expected.",
        muted = "rbi.org.in · this morning · Fits What moves gold",
        sources = listOf(blog, bank, paper),
        tags = listOf(CardTag("Not judged yet", "Nobody has checked this site yet.")),
        deadline = "Closes on Friday", deadlineSoon = true,
        waiting = Waiting("Might help Photo book", "mentions gold paper."),
        whyMe = "Fits What moves gold: central bank, gold price.",
        unclear = "whether it buys as much in January.",
        body = listOf(BodyPiece("India’s central bank bought 12 tonnes of gold in December.", fact = 2, quote = "Purchases were 12 tonnes."), BodyPiece("Traders had expected half of that.", fact = 3, guess = true)),
        worthTime = "a quick read", minutes = "18 min", byAi = true, checkWhy = "A personal blog. Nobody else has reported this yet.",
        url = "https://example.com/gold", online = true, lines = listOf("Ask Priya about the printer"),
    )
    private val one = FindingCardState(sensitive = false, id = "f2", title = "Small language models: where things stand", what = "", muted = "")

    private val fiveSources = (1..5).map { SourceLine(it, "site$it.example", "Official source", "today", 5 - it % 2, publishedAt = it.toLong()) }

    @Test fun sourcesSortBestFirstThenOldest() {
        assertEquals(listOf(5, 4, 2), sortedSources(listOf(SourceLine(1, "a", "", "", 2), SourceLine(2, "b", "", "", 5), SourceLine(3, "c", "", "", 4))).map { it.trust })
        // Same trust: the oldest first, a source with no date last.
        val sameTrust = listOf(SourceLine(1, "a", "", "", 4, 2L), SourceLine(2, "b", "", "", 4, null), SourceLine(3, "c", "", "", 4, 1L))
        assertEquals(listOf<Long?>(1L, 2L, null), sortedSources(sameTrust).map { it.publishedAt })
    }

    @Test fun trustTwoFiveFourListsFiveFourTwo() {
        compose.setContent { Frame { FindingCard(gold, open = true, on = {}) } }
        compose.onNodeWithText("1 more").performClick()
        val y = { text: String -> compose.onNodeWithText(text).fetchSemanticsNode().positionInRoot.y }
        val (top, middle, bottom) = Triple(y("rbi.org.in · Official figures · this morning"), y("livemint.com · Major newspaper · today"), y("asha.wordpress.com · A personal blog · this morning"))
        assertTrue(top < middle && middle < bottom, "order should be 5, 4, 2 but y = $top, $middle, $bottom")
    }

    @Test fun fiveSourcesGiveOneEntryWithFiveSources() {
        val five = gold.copy(sources = fiveSources, muted = "site1.example · today · Fits What moves gold", deadline = null)
        compose.setContent { Frame { FindingCard(five, open = false, on = {}) } }
        compose.onNodeWithText("site1.example · today · Fits What moves gold · 5 sources").assertIsDisplayed()
        compose.onAllNodesWithText(five.title).assertCountEquals(1)
    }

    @Test fun aTapOnTheCardAndItsButtonsAreEvents() {
        val events = mutableListOf<FindingEvent>()
        compose.setContent { Frame { FindingCard(gold, open = false, on = { events += it }) } }
        compose.onNodeWithText("India’s central bank bought more gold").performClick()
        compose.onNodeWithText("Link it").performClick()
        assertEquals(listOf<FindingEvent>(FindingEvent.Tap, FindingEvent.LinkIt), events)
    }

    @Test fun aTapOnAFactNumberShowsItsQuoteAndOpensThatSource() {
        val events = mutableListOf<FindingEvent>()
        compose.setContent { OneTheme { Frame { FindingCard(gold, open = true, on = { events += it }) } } }
        compose.onNodeWithText("bought 12 tonnes of gold", substring = true).performFirstLinkClick()
        compose.onNodeWithText("“Purchases were 12 tonnes.”").assertIsDisplayed()
        compose.onAllNodesWithText("Open the page")[1].performClick()
        assertEquals(listOf<FindingEvent>(FindingEvent.OpenSource(2)), events)
    }

    @Test fun whileTheCostIsAskedDigIsTheOneFilledButton() {
        compose.setContent { OneTheme { Frame { FindingCard(gold.copy(waiting = null, digAsk = "Digging deeper will cost about ₹17."), open = true, on = {}) } } }
        compose.onAllNodesWithTag("filled").assertCountEquals(1)
        compose.onNodeWithText("Dig deeper").assertDoesNotExist()
    }

    @Test fun closed() { compose.shot("finding-closed") { Frame { FindingCard(gold, open = false, on = {}) } } }
    @Test fun closedDark() { compose.shot("finding-closed-dark", dark = true) { Frame { FindingCard(gold, open = false, on = {}) } } }
    @Test fun closedLargeText() { compose.shot("finding-closed-200", textSize = 2f) { Frame { FindingCard(gold, open = false, on = {}) } } }
    @Test fun oneLine() { compose.shot("finding-one-line") { Frame { FindingCard(one, open = false, on = {}) } } }
    @Test fun open() { compose.shot("finding-open") { Frame { FindingCard(gold, open = true, on = {}) } }; compose.checkRules() }
    @Test fun openLargeText() { compose.shot("finding-open-200", textSize = 2f) { Frame { FindingCard(gold, open = true, on = {}) } } }

    /** The open card's buttons and lines are below the first screen: scroll to them and draw that part too. */
    @Test fun openScrolledToTheButtons() {
        compose.setContent { OneTheme { Frame { FindingCard(gold, open = true, on = {}) } } }
        compose.onNodeWithText("Save").performScrollTo()
        compose.onRoot().captureRoboImage("build/shots/finding-open-buttons.png")
        compose.onNodeWithText("Save").assertIsDisplayed()
    }
}

/** Puts the card on the page colour with the screen's side space, as on the digest; it scrolls like the digest does. */
@androidx.compose.runtime.Composable private fun Frame(content: @androidx.compose.runtime.Composable () -> Unit) =
    Column(Modifier.fillMaxSize().background(Look.colors.bg).verticalScroll(rememberScrollState()).padding(Look.space.side)) { content() }
