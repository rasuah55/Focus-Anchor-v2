package dev.oneapp.app.ui.opps

import kotlin.test.assertTrue
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.oneapp.app.checkRules
import dev.oneapp.app.shot
import dev.oneapp.core.digest.Filter
import dev.oneapp.core.digest.Sort
import dev.oneapp.core.model.OppKind
import dev.oneapp.core.model.OppState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class OpportunitiesScreenTest {
    @get:Rule val compose = createComposeRule()

    private val grant = OppItem(
        "1", "Data writing fellowship", OppKind.FUNDING, OppState.NEW, line = "about ₹42,000 a month (USD 450) · closes 1 February",
        muted = "Check: 2 things", what = "Writing about data for a general reader.", facts = listOf("Apply by 1 February"),
        asked = listOf(Asked("You meet this: Bachelor's degree", "You have a Bachelor's."), Asked("Not sure: Entry Fee: ₹200", "Your profile doesn't say.")),
        needed = listOf("Writing sample · by 25 January", "A reference · by 1 February"), missing = "Couldn't find out: cost.",
        url = "https://example.org/grant", mine = listOf("Ask a friend for the reference"),
    )
    private val full = OppsState(
        loading = false, today = LocalDate.of(2027, 1, 4),
        open = listOf(
            OppItem("2", "Print fellowship", OppKind.WORK, OppState.INTERESTED, line = "₹60,000 a month", muted = "You qualify · Interested",
                urgent = "closes Friday"),
            grant,
            OppItem("6", "Sort family photos without the cloud", OppKind.GAP, OppState.NEW, muted = "To build for"),
        ),
        notForMe = listOf(OppItem("3", "Senior editor role", OppKind.WORK, OppState.NEW, muted = "Short of: Master's degree required")),
        done = listOf(OppItem("4", "Old call", OppKind.FUNDING, OppState.DONE)),
        declined = listOf(OppItem("5", "Local meetup", OppKind.EVENT, OppState.NOT_FOR_ME, line = "Online")),
    )

    @Test fun openCard() {
        compose.shot("opps-card") { OpportunityScreen(grant, null) {} }
        compose.checkRules()
    }

    @Test fun openCardAtLargeText() = compose.shot("opps-card-200", textSize = 2f) { OpportunityScreen(grant, null) {} }

    @Test fun myOwnLineIsSentWithTheKeyboardsDone() {
        val events = mutableListOf<OppEvent>()
        compose.shot("opps-line") { OpportunityScreen(grant, null) { events += it } }
        compose.onNodeWithText("Add a line").performScrollTo().performClick()
        compose.onNode(hasSetTextAction()).performTextInput("Send it early")
        compose.onNode(hasSetTextAction()).performImeAction()
        assertEquals(listOf<OppEvent>(OppEvent.AddLine("1", "Send it early")), events)
    }

    @Test fun theSortChipOffersTheFiveOrders() {
        val events = mutableListOf<OppEvent>()
        compose.shot("opps-sort") { OpportunitiesScreen(full) { events += it } }
        compose.onNodeWithText("Best first").performClick()
        listOf("Fits best", "Matters most", "Like what I use").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        compose.onNodeWithText("Newest").performClick()
        assertEquals(listOf<OppEvent>(OppEvent.SetSort(Sort.NEWEST)), events)
    }

    @Test fun light() = compose.shot("opps-light") { OpportunitiesScreen(full) {} }
    @Test fun dark() = compose.shot("opps-dark", dark = true) { OpportunitiesScreen(full) {} }
    @Test fun largeText() = compose.shot("opps-200", textSize = 2f) { OpportunitiesScreen(full) {} }

    @Test fun theGroupsAreFoldedAndCountTheirCards() {
        compose.shot("opps-groups") { OpportunitiesScreen(full) {} }
        compose.onNodeWithText("Print fellowship").assertIsDisplayed()
        listOf("Not for me, as far as I can tell · 1", "Done and closed · 1", "You said no · 1").forEach {
            compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(it))
            compose.onNodeWithText(it).assertIsDisplayed()
        }
    }

    @Test fun anEmptyListSaysWhyItIsEmpty() {
        compose.shot("opps-empty") { OpportunitiesScreen(OppsState(loading = false)) {} }
        compose.onNodeWithText("Nothing yet that fits you.").assertIsDisplayed()
    }

    @Test fun withASearchRunningTheFirstLookIsStillToCome() {
        compose.shot("opps-searching") { OpportunitiesScreen(OppsState(loading = false, searching = true)) {} }
        compose.onNodeWithText("The first look is tonight.").assertIsDisplayed()
    }

    @Test fun aFilterThatMatchesNothingSaysSo() {
        compose.shot("opps-no-match") { OpportunitiesScreen(OppsState(loading = false, chip = OppChip.EVENTS, filter = Filter(deadline = 3))) {} }
        compose.onNodeWithText("Nothing matches these filters.").assertIsDisplayed()
    }

    @Test fun interestedMovesOnAndNotForMeAsksWhy() {
        val events = mutableListOf<OppEvent>()
        compose.shot("opps-open") { OpportunitiesScreen(full) { events += it } }
        compose.onNodeWithText("Print fellowship").performClick()
        compose.onNodeWithText("I'm on it").performClick()
        compose.onNodeWithText("Print fellowship").performClick()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Data writing fellowship"))
        compose.onNodeWithText("Data writing fellowship").performClick()
        compose.onNodeWithText("Not for me").performScrollTo().performClick()
        compose.onNodeWithText("Why not?").assertIsDisplayed()
        compose.onNodeWithText("Can't go").performClick()
        assertEquals(listOf<OppEvent>(OppEvent.Set("2", OppState.IN_PROGRESS), OppEvent.Set("1", OppState.NOT_FOR_ME, "Can't go")), events)
    }

    private val gap = OppItem("7", "Gap: watering plants while away", OppKind.GAP, OppState.NEW, muted = "To build for", what = "4 people in 90 days",
        quotes = listOf(
            Said("“My plants die every time I travel.”", "reddit.com", "https://reddit.com/r/plants/1"),
            Said("“Nothing waters them for two weeks without flooding the floor.”", "news.ycombinator.com", "https://news.ycombinator.com/item?id=2"),
        ))

    @Test fun aGapsQuoteOpensWhereItWasSaid() {
        val events = mutableListOf<OppEvent>()
        compose.shot("opps-gap") { OppCard(gap, open = true, onTap = {}, on = { events += it }) }
        compose.onNodeWithText("“My plants die every time I travel.”", substring = true).performClick()
        assertEquals(listOf<OppEvent>(OppEvent.OpenPage("https://reddit.com/r/plants/1")), events)
    }

    @Test fun aGapAtLargeText() {
        compose.shot("opps-gap-200", textSize = 2f) { OpportunityScreen(gap, null) {} }
        compose.checkRules()
    }

    // A feed decides what a link says: one no app opens throws, and that must not end the app.
    @Test fun aLinkNothingCanOpenDoesNotEndTheApp() {
        val events = mutableListOf<OppEvent>()
        val nothing = object : UriHandler { override fun openUri(uri: String): Unit = throw IllegalArgumentException("Can't open $uri.") }
        compose.shot("opps-bad-link") {
            CompositionLocalProvider(LocalUriHandler provides nothing) { OpportunityScreen(grant.copy(url = "javascript:void(0)"), null) { events += it } }
        }
        compose.onNodeWithText("Open the page").performScrollTo().performClick()
        compose.waitForIdle()
        assertTrue(OppEvent.OpenPage("javascript:void(0)") in events)
    }
}
