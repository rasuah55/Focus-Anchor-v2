package dev.oneapp.app.ui.opps

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.oneapp.app.shot
import dev.oneapp.core.digest.Filter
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

    private val full = OppsState(
        loading = false, today = LocalDate.of(2027, 1, 4),
        open = listOf(
            OppItem("1", "Small Grants Fund", OppKind.FUNDING, OppState.NEW, "Grants for small photo projects.", "Online · Closes 1 February", "You qualify", "Closes 1 February", "You qualify", "https://example.org/grant"),
            OppItem("2", "Writing fellowship", OppKind.WORK, OppState.INTERESTED, "A paid writing place.", "Pays ₹20,000 a month", "Check: 1 thing · Interested", null, "Check: 1 thing", null),
        ),
        notForMe = listOf(OppItem("3", "Senior editor role", OppKind.WORK, OppState.NEW, null, "Pays ₹90,000 a month", "Short of: Master's degree required", null, "Short of: Master's degree required", null)),
        done = listOf(OppItem("4", "Old call", OppKind.FUNDING, OppState.DONE, null, null, null, null, null, null)),
        declined = listOf(OppItem("5", "Local meetup", OppKind.EVENT, OppState.NOT_FOR_ME, null, "Online", null, null, null, null)),
    )

    @Test fun light() = compose.shot("opps-light") { OpportunitiesScreen(full) {} }
    @Test fun dark() = compose.shot("opps-dark", dark = true) { OpportunitiesScreen(full) {} }
    @Test fun largeText() = compose.shot("opps-200", textSize = 2f) { OpportunitiesScreen(full) {} }

    @Test fun theGroupsAreFoldedAndCountTheirCards() {
        compose.shot("opps-groups") { OpportunitiesScreen(full) {} }
        compose.onNodeWithText("Small Grants Fund").assertIsDisplayed()
        compose.onNodeWithText("Not for me, as far as I can tell · 1").assertIsDisplayed()
        compose.onNodeWithText("Done and closed · 1").assertIsDisplayed()
        compose.onNodeWithText("You said no · 1").assertIsDisplayed()
    }

    @Test fun emptyOffersALook() {
        val events = mutableListOf<OppEvent>()
        compose.shot("opps-empty") { OpportunitiesScreen(OppsState(loading = false)) { events += it } }
        compose.onNodeWithText("Nothing yet that fits you.").assertIsDisplayed()
        compose.onNodeWithText("Look for opportunities").performClick()
        assertEquals(listOf<OppEvent>(OppEvent.Look), events)
    }

    @Test fun aFilterThatMatchesNothingSaysSo() {
        compose.shot("opps-no-match") { OpportunitiesScreen(OppsState(loading = false, chip = OppChip.EVENTS, filter = Filter(deadline = 3))) {} }
        compose.onNodeWithText("Nothing matches these filters.").assertIsDisplayed()
    }

    @Test fun interestedMovesOnAndNotForMeAsksWhy() {
        val events = mutableListOf<OppEvent>()
        compose.shot("opps-open") { OpportunitiesScreen(full) { events += it } }
        compose.onNodeWithText("Writing fellowship").performClick()
        compose.onNodeWithText("I'm on it").performClick()
        compose.onNodeWithText("Small Grants Fund").performClick()
        compose.onNodeWithText("Not for me").performClick()
        compose.onNodeWithText("Why not?").assertIsDisplayed()
        compose.onNodeWithText("Can't go").performClick()
        assertEquals(listOf<OppEvent>(OppEvent.Set("2", OppState.IN_PROGRESS), OppEvent.Set("1", OppState.NOT_FOR_ME, "Can't go")), events)
    }
}
