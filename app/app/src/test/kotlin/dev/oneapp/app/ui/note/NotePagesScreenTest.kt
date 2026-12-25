package dev.oneapp.app.ui.note

import android.content.ContentProvider
import android.content.Context
import android.content.pm.ProviderInfo
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.text.TextRange
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.app.checkRules
import dev.oneapp.app.phone.NotePhotos
import dev.oneapp.app.shot
import dev.oneapp.app.ui.theme.Look
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.PageState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNotNull

private val pages = listOf(
    PageView("a", "Clay pots that survive frost", "https://example.com/pots", "Cover them overnight.", PageState.OK),
    PageView("b", null, "https://news.example.org/kiln", null, PageState.WAITING),
    PageView("c", "Glaze prices", "https://shop.example.net/glaze", "The first lines.", PageState.PAYWALL),
)
private val pots = NoteState(loading = false, day = "3 January", text = "See https://example.com/pots. Then call", pages = pages,
    filed = listOf(PlaceChip(Kind.PROJECT, "photo", "Photo book")))
private val pictures = (1..3).map { PhotoView("p$it", File("none-$it"), if (it == 2) "Kiln opening hours" else null) }
private val long = NoteState(loading = false, day = "3 January", text = (1..60).joinToString("\n") { "line $it" })

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class NotePagesScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun open(title: String) = compose.onNodeWithText(title).performScrollTo().performClick()

    // RO-N1, check 2
    @Test fun threeAddressesShowThreeFoldsAndEachSaysWhereItStands() {
        compose.shot("note-pages") { NoteScreen(pots) {} }
        compose.onNodeWithText("Saved page").assertExists()
        compose.onNodeWithText("shop.example.net").assertExists()
        open("Saved page")
        compose.onNodeWithText("Not read yet. I'll try again.").assertExists()
        compose.onNodeWithText("Open the page").assertExists()
        compose.onNodeWithText("try:", substring = true).assertDoesNotExist()
        open("Glaze prices")
        compose.onNodeWithText("Only part of this page can be read.").assertExists()
        compose.onNodeWithText("The first lines.").assertExists()
        compose.checkRules()
    }

    @Test fun aFailedPageCanBeTriedAgainAndOfflineSaysSo() {
        val events = mutableListOf<NoteEvent>()
        compose.shot("note-page-failed-200", textSize = 2f) {
            NoteScreen(pots.copy(online = false, pages = listOf(PageView("f", null, "https://example.com/x", null, PageState.GONE)))) { events += it }
        }
        open("Saved page")
        compose.onNodeWithText("Needs a connection").assertExists()
        compose.onNodeWithText("Couldn't read that page. The link is saved.").assertExists()
        open("Try again")
        assertEquals(listOf<NoteEvent>(NoteEvent.RetryPage("f")), events)
    }

    @Test fun theSheetStartsWithTheWayToWhereItIsFiled() {
        val events = mutableListOf<NoteEvent>()
        val where = FilingState(emptyList(), emptyList(), "", false, emptySet(), open = pots.filed)
        compose.shot("note-where-open", dark = true) { Column(Modifier.background(Look.colors.surface).padding(Look.space.side)) { FilingContent(where) { events += it } } }
        compose.onNodeWithText("Open Photo book").performClick()
        assertEquals(listOf<NoteEvent>(NoteEvent.OpenPlace(pots.filed.single())), events)
    }

    // RO-N2, check 1
    @Test fun photoTwoOfThreeSwipesToThreeAndBackClosesIt() {
        val events = mutableListOf<NoteEvent>()
        compose.shot("note-photos") { NoteScreen(pots.copy(pages = emptyList(), photos = pictures)) { events += it } }
        compose.onNodeWithContentDescription("Photo 2").performScrollTo().performClick()
        compose.onNodeWithText("2 of 3").assertIsDisplayed()
        compose.onNodeWithContentDescription("Photo 2 of 3. Kiln opening hours").assertExists()
        compose.onNodeWithText("Copy the words").assertIsDisplayed()
        compose.onNodeWithContentDescription("Photo 2 of 3", substring = true).performTouchInput { swipeLeft() }
        compose.onNodeWithText("3 of 3").assertIsDisplayed()
        compose.onNodeWithText("Copy the words").assertDoesNotExist()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("3 of 3").assertDoesNotExist()
        assertEquals(emptyList<NoteEvent>(), events)
    }

    @Test fun removeSaysWhichPhoto() {
        val events = mutableListOf<NoteEvent>()
        compose.shot("note-viewer-200", textSize = 2f) { PhotoViewer(pictures, 1, false, {}, { events += NoteEvent.RemovePhoto(it) }) {} }
        compose.onNodeWithText("Remove").performClick()
        assertEquals(listOf<NoteEvent>(NoteEvent.RemovePhoto("p2")), events)
    }

    @Test fun thePhotoViewer() {
        compose.shot("note-viewer") { PhotoViewer(pictures, 1, false, {}, {}) {} }
        compose.onNodeWithContentDescription("Photo 2 of 3", substring = true).performTouchInput { doubleClick() }
        compose.onNodeWithText("2 of 3").assertIsDisplayed()
    }

    // RO-N2, check 2
    @Test fun theProviderHandsOutAPhotoAndNothingElse() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val authority = "${context.packageName}.share"
        val info = context.packageManager.resolveContentProvider(authority, android.content.pm.PackageManager.GET_META_DATA)
        assertNotNull(info)
        val photo = File(context.filesDir, "photos/aa.jpg").apply { parentFile!!.mkdirs(); writeText("x") }
        File(context.filesDir, "secret.txt").writeText("no")
        val uri = FileProvider.getUriForFile(context, authority, photo)
        assertFails { FileProvider.getUriForFile(context, authority, File(context.filesDir, "secret.txt")) }
        assertFails { FileProvider.getUriForFile(context, authority, File(context.filesDir, "photos/../secret.txt")) }
        val provider: ContentProvider = Robolectric.buildContentProvider(NotePhotos::class.java).create(info as ProviderInfo).get()
        provider.openFile(uri, "r")!!.close()
        assertFails { provider.openFile(Uri.parse("content://$authority/photos/..%2Fsecret.txt"), "r") }
        assertFails { provider.openFile(Uri.parse("content://$authority/photos/../secret.txt"), "r") }
    }

    // RO-N2, check 5
    @Test fun aTapOnTheLastLinePutsTheCursorThereWithTheButtonsOnScreen() {
        compose.shot("note-long") { NoteScreen(long) {} }
        compose.onNodeWithText("line 60", useUnmergedTree = true).performScrollTo().performTouchInput { click() }
        compose.waitForIdle()
        val selection = compose.onNode(hasSetTextAction()).fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange]
        assertEquals(TextRange(long.text.length), selection)
        compose.onNodeWithText("Bold").assertIsDisplayed()
    }

    @Test fun aTapOnAMiddleLinePutsTheCursorAtItsEnd() {
        compose.shot("note-writing") { NoteScreen(long.copy(text = "first\nsecond\nthird")) {} }
        compose.onNodeWithText("second", useUnmergedTree = true).performTouchInput { click() }
        compose.waitForIdle()
        val selection = compose.onNode(hasSetTextAction()).fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange]
        assertEquals(TextRange("first\nsecond".length), selection)
        compose.onNodeWithText("Checkbox").assertIsDisplayed()
    }
}
