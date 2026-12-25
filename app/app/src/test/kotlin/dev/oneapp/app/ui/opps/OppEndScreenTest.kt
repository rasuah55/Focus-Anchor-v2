package dev.oneapp.app.ui.opps

import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import android.provider.CalendarContract
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.app.checkRules
import dev.oneapp.app.shot
import dev.oneapp.app.ui.parts.CardView
import dev.oneapp.app.ui.parts.DeckCard
import dev.oneapp.app.ui.parts.FindingCardState
import dev.oneapp.app.ui.parts.FindingEvent
import dev.oneapp.app.ui.parts.calendarEvent
import dev.oneapp.core.model.OppKind
import dev.oneapp.core.model.OppState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class OppEndScreenTest {
    @get:Rule val compose = createComposeRule()

    private val event = calendarEvent("Writers' meetup", "2027-03-12", "19:30", ZoneId.of("Asia/Kolkata"), "Online", "https://example.org/e")
    private val meetup = OppItem(
        "1", "Writers' meetup", OppKind.EVENT, OppState.NEW, line = "Online", muted = "You qualify", what = "An evening for people who write.",
        facts = listOf("12 March, 19:30 your time, Online", "Why it's worth it: Editors come to it."), url = "https://example.org/e", calendar = event,
    )
    private val on = OppItem(
        "2", "Print fellowship", OppKind.FUNDING, OppState.IN_PROGRESS, line = "about ₹50,000 a month (EUR 500) · Applications closed on 12 March.",
        muted = "On it", url = "https://example.org/f",
    )

    private fun calendarApp() {
        val info = ResolveInfo().apply {
            activityInfo = ActivityInfo().apply {
                packageName = "calendar"; name = "calendar.New"; applicationInfo = ApplicationInfo().apply { packageName = "calendar" }
            }
        }
        @Suppress("DEPRECATION")
        shadowOf(ApplicationProvider.getApplicationContext<android.app.Application>().packageManager)
            .addResolveInfoForIntent(Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI), info)
    }

    private fun started() = shadowOf(ApplicationProvider.getApplicationContext<android.app.Application>()).nextStartedActivity

    @Test fun moreOffersTheCalendarAndOpensItsNewEvent() {
        calendarApp()
        compose.shot("opps-event") { OpportunityScreen(meetup, null) {} }
        compose.checkRules()
        compose.onNodeWithText("More").performScrollTo().performClick()
        compose.onNodeWithText("Put it in my calendar").performClick()
        compose.waitForIdle()
        assertEquals("Writers' meetup", started().getStringExtra(CalendarContract.Events.TITLE))
    }

    @Test fun aSensitiveOneAsksBeforeTheCalendarOpens() {
        calendarApp()
        compose.shot("opps-event-sensitive") { OpportunityScreen(meetup.copy(calendar = event!!.copy(sensitive = true)), null) {} }
        compose.onNodeWithText("More").performScrollTo().performClick()
        compose.onNodeWithText("Put it in my calendar").performClick()
        compose.onNodeWithText("This is marked sensitive. Put it in your calendar anyway?").assertIsDisplayed()
        assertNull(started())
        compose.onNodeWithText("Put it in").performClick()
        compose.waitForIdle()
        assertEquals("Writers' meetup", started().getStringExtra(CalendarContract.Events.TITLE))
    }

    @Test fun withNoCalendarAppItIsNotOffered() {
        compose.shot("opps-event-no-calendar") { OpportunityScreen(meetup, null) {} }
        compose.onNodeWithText("More").performScrollTo().performClick()
        compose.onNodeWithText("Make it a goal").assertIsDisplayed()
        compose.onNodeWithText("Put it in my calendar").assertDoesNotExist()
    }

    @Test fun whatImOnOffersDoneAndNotForMe() {
        compose.shot("opps-on-200", textSize = 2f) { OpportunityScreen(on, null) {} }
        compose.checkRules()
        compose.onNodeWithText("Done").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Not for me").performScrollTo().assertIsDisplayed()
    }

    @Test fun aClosedOneIWasOnOffersDoneBesideBringItBack() {
        compose.shot("opps-closed", dark = true) { OpportunityScreen(on.copy(state = OppState.CLOSED, wasOn = true, muted = null), null) {} }
        compose.checkRules()
        compose.onNodeWithText("Done").assertIsDisplayed()
        compose.onNodeWithText("Bring it back").assertIsDisplayed()
    }

    private val view = CardView(FindingCardState("1", "Writers' meetup", "An evening.", "example.org", sensitive = false), today = LocalDate.of(2027, 1, 4), opp = meetup)

    @Test fun inAListItIsItsOwnCardWithDontShowThisAgainUnderMore() {
        val events = mutableListOf<FindingEvent>()
        compose.shot("opps-in-a-list") { DeckCard(view, open = true, on = { events += it }, onRemind = {}, go = {}) }
        compose.checkRules()
        compose.onNodeWithText("Interested").performClick()
        compose.onNodeWithText("More").performClick()
        compose.onNodeWithText("Don't show this again").performClick()
        assertEquals(listOf(FindingEvent.Opp(OppEvent.Set("1", OppState.INTERESTED)), FindingEvent.DontShowAgain), events)
    }

    @Test fun theProfileLineSaysWhatItNeeds() {
        val events = mutableListOf<OppEvent>()
        compose.shot("opps-profile-line") { OpportunitiesScreen(OppsState(loading = false, profileEmpty = true, open = listOf(on))) { events += it } }
        compose.checkRules()
        compose.onNodeWithText("Add your city and skills, so I can tell what fits.").performClick()
        assertEquals(listOf<OppEvent>(OppEvent.Profile), events)
    }
}
