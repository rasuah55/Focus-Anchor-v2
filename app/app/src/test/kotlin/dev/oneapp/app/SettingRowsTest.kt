package dev.oneapp.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.oneapp.app.ui.finetuning.FineTuningScreen
import dev.oneapp.app.ui.finetuning.FineTuningState
import dev.oneapp.app.ui.parts.SettingItem
import dev.oneapp.app.ui.parts.SettingRows
import dev.oneapp.app.ui.parts.storedValue
import dev.oneapp.app.ui.theme.OneTheme
import dev.oneapp.core.action.Action
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.settings.Where
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.performTextInput
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** S2.1: a setting is stored with its own writer (text in quotes), Back to normal goes to the default, and each FINE setting has a row. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class SettingRowsTest {
    @get:Rule val compose = createComposeRule()
    private val graph = testGraph()
    @After fun close() = graph.db.close()

    private val fine = Settings.all.filter { it.where == Where.FINE }
    private val alone = listOf(Settings.aloneFile, Settings.aloneRhythm, Settings.aloneLearn, Settings.aloneSleep, Settings.alonePause, Settings.aloneTasks)

    @Test fun savingA0730StoresQuotedText() {
        assertEquals("\"07:30\"", storedValue(Settings.digestReadyAt, "07:30"))
        runBlocking { graph.runner.run(Action.ChangeSetting(Settings.digestReadyAt.key, storedValue(Settings.digestReadyAt, "07:30"))) }
        assertEquals("07:30", runBlocking { graph.settings.get(Settings.digestReadyAt) })
    }

    @Test fun aTextSettingIsSavedWhenILeaveItsField() {
        val events = mutableListOf<Action.ChangeSetting>()
        var shown by mutableStateOf(true)
        compose.setContent {
            OneTheme { if (shown) SettingRows(listOf(SettingItem(Settings.desktopRepo, ""), SettingItem(Settings.backupFolder, "")), { events += it }) }
        }
        compose.onNodeWithText(Settings.desktopRepo.label).performTextInput("me/sync")
        assertTrue(events.isEmpty(), "not at each letter")
        compose.onNodeWithText(Settings.backupFolder.label).performClick()
        compose.waitForIdle()
        assertEquals(listOf(Action.ChangeSetting(Settings.desktopRepo.key, Settings.desktopRepo.write("me/sync"))), events)
        compose.onNodeWithText(Settings.backupFolder.label).performTextInput("Photos")
        shown = false   // the screen or its group is closed
        compose.waitForIdle()
        assertEquals(Action.ChangeSetting(Settings.backupFolder.key, Settings.backupFolder.write("Photos")), events.last())
        assertEquals(2, events.size, "nothing saved twice")
    }

    @Test fun backToNormalOnDigestTopAtEightGivesFive() {
        val events = mutableListOf<Action.ChangeSetting>()
        compose.setContent { OneTheme { SettingRows(listOf(SettingItem(Settings.digestTop, 8)), { events += it }) } }
        compose.onNodeWithText("8").assertIsDisplayed()
        compose.onNodeWithText("Back to normal").performClick()
        assertEquals(listOf(Action.ChangeSetting("digest.top", "5")), events)
    }

    @Test fun oneTapIsASmallStepEvenForAShortRange() {
        val events = mutableListOf<Action.ChangeSetting>()
        compose.setContent { OneTheme { SettingRows(listOf(SettingItem(Settings.topicShareMax, 0.4)), { events += it }) } }
        compose.onNodeWithText("+").performClick()
        assertEquals("0.45", events.single().value)
    }

    @Test fun aSettingAtItsDefaultHasNoBackToNormal() {
        compose.setContent { OneTheme { SettingRows(listOf(SettingItem(Settings.digestTop, Settings.digestTop.default)), {}) } }
        assertTrue(compose.onAllNodesWithText("Back to normal").fetchSemanticsNodes().isEmpty())
    }

    @Test fun aloneRhythmOffersAloneAndOffOnly() {
        compose.setContent { OneTheme { SettingRows(listOf(SettingItem(Settings.aloneRhythm, "alone")), {}) } }
        compose.onNodeWithText("Alone").assertIsDisplayed()
        compose.onNodeWithText("Off").assertIsDisplayed()
        assertTrue(compose.onAllNodesWithText("Ask first").fetchSemanticsNodes().isEmpty())
    }

    @Test fun eachFineSettingHasARow() {
        val items = fine.map { SettingItem(it, it.default!!) }
        compose.setContent { OneTheme { FineTuningScreen(FineTuningState(false, items)) {} } }
        fine.forEach { s -> assertTrue(compose.onAllNodesWithText(s.label).fetchSemanticsNodes().isNotEmpty(), "no row for ${s.key}") }
    }

    @Test fun aloneSettingsPicture() = compose.shot("setting-rows-alone") { OneTheme { SettingRows(alone.map { SettingItem(it, it.default!!) }, {}) } }

    private val fineItems get() = fine.map { SettingItem(it, it.default!!) }

    @Test fun fineTuningLight() = compose.shot("fine-tuning-light") { FineTuningScreen(FineTuningState(false, fineItems)) {} }
    @Test fun fineTuningDark() = compose.shot("fine-tuning-dark", dark = true) { FineTuningScreen(FineTuningState(false, fineItems)) {} }
    @Test fun fineTuningLargeText() = compose.shot("fine-tuning-200", textSize = 2f) { FineTuningScreen(FineTuningState(false, fineItems)) {} }
}
