package dev.oneapp.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertLeftPositionInRootIsEqualTo
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import dev.oneapp.app.ui.note.EarlierContent
import dev.oneapp.app.ui.note.EarlierItem
import dev.oneapp.app.ui.note.FilingContent
import dev.oneapp.app.ui.note.FilingState
import dev.oneapp.app.ui.note.MoreContent
import dev.oneapp.app.ui.note.NoteEvent
import dev.oneapp.app.ui.note.NoteText
import dev.oneapp.app.ui.note.PlaceChip
import dev.oneapp.app.ui.notes.NotesScreen
import dev.oneapp.app.ui.notes.NotesState
import dev.oneapp.app.ui.parts.Card
import dev.oneapp.app.ui.parts.SettingItem
import dev.oneapp.app.ui.parts.SettingRows
import dev.oneapp.app.ui.theme.OneTheme
import dev.oneapp.core.model.Kind
import dev.oneapp.core.settings.Settings
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.performFirstLinkClick
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.parts.FilterRow
import dev.oneapp.app.ui.parts.FilterPlaces
import dev.oneapp.core.digest.Filter
import dev.oneapp.core.digest.FilterKey
import dev.oneapp.core.digest.Listing
import java.time.LocalDate
import dev.oneapp.app.testGraph
import dev.oneapp.app.ui.note.NoteModel
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals

/** How the parts are used: Back, margins, what TalkBack hears, and buttons that stay on screen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class LookAuditTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun backClosesAnOpenCard() {
        var taps = 0
        compose.setContent { OneTheme { Card("Title", open = true, onTap = { taps++ }) } }
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals(1, taps)
    }

    @Test fun theSideMarginIsTwentyOnce() {
        compose.setContent { OneTheme { Shell(Route.Notes, go = {}, box = {}, content = { NotesScreen(NotesState(loading = false)) {} }) } }
        compose.onNodeWithText("Everything you add lands here.").assertLeftPositionInRootIsEqualTo(20.dp)
    }

    @Test fun theSensitiveSwitchSaysWhatItIs() {
        compose.setContent { OneTheme { MoreContent(true) {} } }
        compose.onNode(isToggleable() and hasText("Sensitive")).assertIsOn()
    }

    @Test fun aSettingSwitchSaysWhatItIs() {
        compose.setContent { OneTheme { SettingRows(listOf(SettingItem(Settings.notifyDigest, false)), {}) } }
        compose.onNode(isToggleable() and hasText(Settings.notifyDigest.label)).assertIsOff()
    }

    @Test fun minusAndPlusSayWhichSetting() {
        val number = Settings.all.first { it.default is Int }
        compose.setContent { OneTheme { SettingRows(listOf(SettingItem(number, number.default!!)), {}) } }
        compose.onNode(hasContentDescription("Less: ${number.label}")).assertIsDisplayed()
        compose.onNode(hasContentDescription("More: ${number.label}")).assertIsDisplayed()
    }

    @Test fun aCheckboxInANoteSaysWhetherItIsTicked() {
        var toggled = -1
        compose.setContent { OneTheme { NoteText("- [x] Order paper", false, {}, {}, {}, { toggled = it }) } }
        compose.onNode(isToggleable() and hasText("Order paper", substring = true)).assertIsOn().performClick()
        assertEquals(0, toggled)
    }

    @Test fun aPlaceInTheListIsOneTickedThing() {
        val photo = PlaceChip(Kind.PROJECT, "photo", "Photo book")
        val events = mutableListOf<NoteEvent>()
        compose.setContent { OneTheme { FilingContent(FilingState(emptyList(), listOf(photo), "", true, setOf(photo))) { events += it } } }
        compose.onNode(isToggleable() and hasText("Photo book")).assertIsOn().performClick()
        assertEquals(listOf<NoteEvent>(NoteEvent.Tick(photo, false)), events)
    }

    @Test fun aLongEarlierWordingLeavesRoomForItsButton() {
        val long = "Compared two printers and then a third one which has the better matte paper for five copies of the book"
        compose.setContent { OneTheme { Column { EarlierContent(listOf(EarlierItem(long, long, "yesterday"))) {} } } }
        compose.onNodeWithText("Bring this back").assertIsDisplayed().assertWidthIsAtLeast(96.dp)
    }

    @Test fun aLongEndLeavesTheTitleItsRoom() {
        compose.setContent { OneTheme { Line("What it's for", {}, end = "Herbs I can cook with all year, on the balcony") } }
        compose.onNodeWithText("What it's for", substring = true, useUnmergedTree = true).assertWidthIsAtLeast(80.dp)
    }

    @Test fun anEmptyNoteCanStillBeTappedToWrite() {
        var edits = 0
        compose.setContent { OneTheme { NoteText("", false, { edits++ }, {}, {}, {}) } }
        compose.onNode(hasClickAction()).assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, edits)
    }

    @Test fun aLinkInANoteOpens() {
        val opened = mutableListOf<String>()
        val uris = object : UriHandler { override fun openUri(uri: String) { opened += uri } }
        var edits = 0
        compose.setContent { OneTheme { CompositionLocalProvider(LocalUriHandler provides uris) { NoteText("[Printly](https://printly.example)", false, { edits++ }, {}, {}, {}) } } }
        compose.onNodeWithText("Printly", useUnmergedTree = true).performFirstLinkClick()
        assertEquals(listOf("https://printly.example"), opened)
        assertEquals(0, edits)
    }

    @Test fun aPickedDateIsWrittenInFull() {
        val filter = Filter(from = LocalDate.of(2026, 12, 3), to = LocalDate.of(2027, 1, 5))
        compose.setContent { OneTheme { FilterRow(filter, Listing.FINDINGS, FilterPlaces(), {}, LocalDate.of(2027, 1, 10), use = mapOf(FilterKey.DATE to 9)) } }
        compose.onNodeWithText("3 December 2026 to 5 January").assertIsDisplayed()
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MoreSheetClosesTest {
    private val graph = testGraph(TestClock("2027-01-04T10:00"))

    @Before fun open() = Dispatchers.setMain(Dispatchers.Unconfined)
    @After fun close() { Dispatchers.resetMain(); graph.db.close() }

    @Test fun makingATaskClosesMoreSoTheUndoLineShows() = runBlocking {
        graph.runner.run(Action.AddNote("Order the sample", id = "n1"))
        val model = NoteModel(graph, "n1")
        withTimeout(10_000) { model.state.first { !it.loading } }
        model.on(NoteEvent.More(true))
        model.on(NoteEvent.MakeTask)
        val done = withTimeout(10_000) { model.state.first { it.undo != null } }
        assertEquals(false, done.more)
    }
}
