package dev.oneapp.app.ui.money

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import dev.oneapp.app.shot
import dev.oneapp.core.action.Action
import dev.oneapp.core.ai.ModelRow
import dev.oneapp.data.query.DayLine
import dev.oneapp.data.query.JobLine
import dev.oneapp.data.query.MonthLine
import dev.oneapp.data.query.MoneyMonth
import dev.oneapp.data.query.ServiceLine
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
class MoneyScreenTest {
    @get:Rule val compose = createComposeRule()

    private val month = MoneyMonth("2027-01", total = 148.0,
        byJob = listOf(JobLine("write_card", 100.0, 1), JobLine("search", 48.0, 1)),
        byService = listOf(ServiceLine("openrouter", 100.0, 1, providers = 9), ServiceLine("exa", 48.0, 1, providers = 0)),
        byDay = listOf(DayLine(LocalDate.of(2027, 1, 4), 148.0)),
        earlier = listOf(MonthLine("2026-12", 132.0)), aiRupees30 = 100.0, aiDays30 = 1)
    private val prefs = MoneyPrefs(aiOn = true, model = "model-a", spare = listOf("model-b"), off = emptyList(), limit = 2000, askAbove = 20)
    private val models = listOf(ModelRow("model-a", 0.05e-6, 0.30e-6), ModelRow("model-b", 0.10e-6, 0.60e-6))

    private val full = moneyStateOf(month, models, prefs)

    @Test fun theHeadlineAndTheTwoJobLines() {
        assertEquals("₹148 of ₹2,000 this month", full.headline)
        assertEquals(listOf("Writing cards" to "₹100 · 1 use", "Searches" to "₹48 · 1 use"), full.byJob.map { it.line to it.muted })
    }

    @Test fun aModelAtTwiceThePriceShowsTwiceTheFigureOnItsLine() {
        assertEquals("about ₹100 a month at your pace", full.models[0].muted)
        assertEquals("about ₹200 a month at your pace", full.models[1].muted)
    }

    @Test fun emptyMonthSaysSo() {
        val s = moneyStateOf(month.copy(total = 0.0, byJob = emptyList(), byService = emptyList(), byDay = emptyList(), earlier = emptyList()), models, prefs)
        assertEquals(true, s.nothing)
    }

    @Test fun unknownCurrentModelGivesUnknownNotAGuess() {
        val s = moneyStateOf(month, models, prefs.copy(model = "not-on-list"))
        assertEquals("Cost at your pace: unknown", s.models[0].muted)
    }

    @Test fun aLightPictureAndATextPicture() {
        compose.shot("money-light") { MoneyScreen(full) {} }
        compose.onNodeWithText("₹148 of ₹2,000 this month").assertIsDisplayed()
        // The limit stands right under what was spent of it; the models are further down.
        compose.onNodeWithText("Most the app may cost in a month, in rupees").assertIsDisplayed()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("about ₹100 a month at your pace"))
        compose.onNodeWithText("about ₹100 a month at your pace").assertIsDisplayed()
    }

    @Test fun darkPicture() = compose.shot("money-dark", dark = true) { MoneyScreen(full) {} }

    @Test fun largeTextPicture() = compose.shot("money-200", textSize = 2f) { MoneyScreen(full) {} }

    @Test fun emptyPicture() {
        compose.shot("money-empty") { MoneyScreen(moneyStateOf(month.copy(total = 0.0, byJob = emptyList(), byService = emptyList(), byDay = emptyList(), earlier = emptyList()), models, prefs)) {} }
        compose.onNodeWithText("Nothing spent this month.").assertIsDisplayed()
    }

    @Test fun changingTheModelSendsTheSettingOnce() {
        val events = mutableListOf<MoneyEvent>()
        compose.shot("money-models") { MoneyScreen(full) { events += it } }
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("model-b", substring = true))
        compose.onNodeWithText("Use").performScrollTo().performClick()
        assertEquals(listOf<MoneyEvent>(MoneyEvent.Change(Action.ChangeSetting("ai.model", "\"model-b\""))), events)
    }
}
