package dev.oneapp.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import dev.oneapp.app.ui.money.KeysModel
import dev.oneapp.app.ui.money.KeysScreen
import dev.oneapp.app.ui.money.KeysState
import dev.oneapp.app.ui.money.MoneyScreen
import dev.oneapp.app.ui.money.MoneyState
import dev.oneapp.app.ui.money.ServiceRow
import dev.oneapp.app.ui.money.MoneyRow
import dev.oneapp.app.ui.parts.SensitiveTag
import dev.oneapp.app.ui.parts.SettingItem
import dev.oneapp.app.ui.status.DesktopRows
import dev.oneapp.app.ui.status.DesktopState
import dev.oneapp.app.ui.status.Need
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.app.ui.theme.OneTheme
import dev.oneapp.app.ui.today.TodayScreen
import dev.oneapp.app.ui.today.TodayState
import dev.oneapp.core.settings.Settings
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals

/** RO-U1 and RO-U2 as drawn: the keys page, the desktop's rows, the model list, the tag and "All tasks" on Today. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class TruthScreensTest {
    @get:Rule val compose = createComposeRule()

    private fun rows() = KeysState(KeysModel.PAGE.map { p -> ServiceRow(p.name, p.title, p.forAndCost, p.getAt, false, null, p.name in KeysModel.TESTABLE, steps = p.steps) })

    @Test fun eachServiceHasThreeOrFourStepsAndEachBareFieldOneLine() {
        KeysModel.PAGE.forEach { p ->
            if (p.getAt != null) assertEquals(true, p.steps.size in 3..4, p.title)
            assertEquals(false, p.forAndCost.isNullOrBlank(), p.title)
        }
    }

    @Test fun theLinkOpensTheAddressShownAndTheStepsAreFolded() {
        val opened = mutableListOf<String>()
        val browser = object : UriHandler { override fun openUri(uri: String) { opened += uri } }
        compose.shot("keys-without") { CompositionLocalProvider(LocalUriHandler provides browser) { KeysScreen(rows()) {} } }
        compose.onNodeWithText("Everything works without keys. An AI key makes the cards read better and lets me answer in whole sentences. A search key finds more.").assertIsDisplayed()
        compose.onNodeWithText("Get a key at openrouter.ai/settings/keys").performClick()
        assertEquals(listOf("https://openrouter.ai/settings/keys"), opened)
        assertEquals(0, compose.onAllNodesWithText("1. Make an account and buy some credit first.").fetchSemanticsNodes().size)
        compose.onAllNodesWithText("How to get one")[0].performClick()
        compose.onNodeWithText("1. Make an account and buy some credit first.").assertIsDisplayed()
        compose.checkRules()
    }

    @Test fun keysAtLargeText() = compose.shot("keys-without-200", textSize = 2f) { KeysScreen(rows()) {} }

    private val desk = DesktopState(listOf(SettingItem(Settings.desktopOn, true), SettingItem(Settings.desktopRepo, "me/copy")), needs = listOf(Need.PASSPHRASE))

    @Test fun onlyWhatIsMissingIsSaidAndItOpensWhereItIsTyped() {
        var toKeys = 0
        compose.shot("desktop-needs") { Box(Modifier.background(Look.colors.bg).padding(Look.space.side)) { DesktopRows(desk, {}, toKeys = { toKeys++ }) } }
        compose.onNodeWithText("Still needed: the passphrase.").assertIsDisplayed()
        compose.onNodeWithText("How to set it up").performClick()
        compose.onNodeWithText("1. Make one private repository on GitHub with a README, and write its name here.").assertExists()
        compose.checkRules()
    }

    @Test fun afterSendingItSaysThereIsNoCopyYet() {
        compose.shot("desktop-waiting-200", textSize = 2f) {
            Box(Modifier.background(Look.colors.bg).padding(Look.space.side)) {
                DesktopRows(desk.copy(needs = emptyList(), ready = true, waiting = true, line = "Sent. Your desktop takes it from here."), {})
            }
        }
        compose.onNodeWithText("Sent. No copy on the desktop yet.").assertExists()
        assertEquals(0, compose.onAllNodesWithText("Sent. Your desktop takes it from here.").fetchSemanticsNodes().size)
    }

    private val tag = "Sent to AI only alone, and kept out of notifications."

    @Test fun aTapOnTheTagSaysWhatItMeansAndWhy() {
        compose.shot("tag") { Column(Modifier.background(Look.colors.bg).padding(Look.space.side)) { SensitiveTag("Tax papers") } }
        assertEquals(0, compose.onAllNodesWithText(tag).fetchSemanticsNodes().size)
        compose.onNodeWithText("Sensitive").performClick()
        compose.onNodeWithText(tag).assertIsDisplayed()
        compose.onNodeWithText("Sensitive, because Tax papers is.").assertIsDisplayed()
    }

    private val money = MoneyState(
        loading = false, headline = "₹1,800 of ₹2,000 this month", off = "Digs, paid searches and long reading are off until the 1st.",
        models = listOf(MoneyRow("model-a", "about ₹100 a month at your pace", tag = "In use")),
        settings = listOf(SettingItem(Settings.aiProvidersOff, listOf("Alpha"), listOf("Alpha", "Zeta"))),
    )

    @Test fun moneySaysWhatIsOffAndListsTheProviders() {
        compose.shot("money-off") { MoneyScreen(money) {} }
        compose.onNodeWithText("Digs, paid searches and long reading are off until the 1st.").assertIsDisplayed()
        compose.onNodeWithText("Zeta").assertExists()
        compose.checkRules()
    }

    @Test fun moneyAtLargeText() = compose.shot("money-off-200", textSize = 2f) { MoneyScreen(money) {} }

    @Test fun allTasksStandsOnTheFirstDayOnceThereIsATask() {
        compose.shot("today-first-task") { TodayScreen(TodayState(loading = false, title = "Your first digest will be here tomorrow morning.", firstDay = true, addSomething = true, hasTasks = true), {}, {}) }
        compose.onNodeWithText("All tasks").performScrollTo().assertIsDisplayed()
        compose.checkRules()
    }

    @Test fun allTasksStaysWhenNextIsHidden() {
        compose.setContent { OneTheme { TodayScreen(TodayState(loading = false, title = "Quiet.", blocks = listOf("digest"), hasTasks = true), {}, {}) } }
        compose.onNodeWithText("All tasks").assertIsDisplayed()
    }
}
