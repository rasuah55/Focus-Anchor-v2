package dev.oneapp.app.ui.following

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.oneapp.app.checkRules
import dev.oneapp.app.shot
import dev.oneapp.app.ui.theme.OneTheme
import dev.oneapp.core.action.Action
import dev.oneapp.core.mail.Way
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class NewsletterBlockTest {
    @get:Rule val compose = createComposeRule()

    private val address = "focus.reader.news@gmail.com"
    private val browser = NewsletterLine("n1", "The Browser", "Checked this morning", Action.StopSource("n1"))
    private val kitchen = NewsletterLine("n2", "Kitchen Table Weekly", "Checked yesterday", Action.StopSource("n2"))

    @Test fun withoutAMailboxTheBlockOffersSetUp() {
        compose.shot("newsletters-setup") { NewsletterBlock(NewsletterState(), on = {}) }
        compose.onNodeWithText("Set up the mailbox").assertHasClickAction()
        compose.checkRules()
    }

    @Test fun withAMailboxTheAddressHasCopyAndTheRefusedLineShows() {
        val state = NewsletterState(address, refused = "The mailbox didn't let me in. Check the app password.", lines = listOf(browser, kitchen))
        compose.shot("newsletters-address") { NewsletterBlock(state, on = {}) }
        compose.onNodeWithText(address).assertExists()
        compose.onNodeWithText("Copy").assertHasClickAction()
        compose.onNodeWithText("The mailbox didn't let me in. Check the app password.").assertExists()
        compose.checkRules()
    }

    @Test fun setUpSheetHasItsFourStepsAndCheckIt() {
        compose.shot("mail-setup-light") { MailSetupSheet(MailSetupState()) {} }
        listOf("1. Make a new Gmail account. Use it for newsletters only.", "4. Paste them here.").forEach { compose.onNodeWithText(it).assertExists() }
        compose.onNodeWithText("Check it").assertHasClickAction()
        compose.checkRules()
    }

    @Test fun setUpSheetShowsWhatTheCheckSaid() {
        compose.shot("mail-setup-refused", dark = true) {
            MailSetupSheet(MailSetupState(address, "••••", "The mailbox didn't let me in. Check the app password.")) {}
        }
        compose.onNodeWithText("The mailbox didn't let me in. Check the app password.").assertExists()
        compose.checkRules()
    }

    @Test fun anIssueShowsItsPartsAndPicturesOnlyWhenTapped() {
        val issue = IssueState("Gold, quietly", "The Browser", "12 March", listOf(
            IssuePiece.Heading("Central banks"), IssuePiece.Paragraph("Banks bought more gold this year."),
            IssuePiece.PictureSlot("A gold bar", "https://example.org/gold.png"), IssuePiece.LinkLine("Read the report", "https://example.org/report"),
        ))
        compose.shot("issue-light") { IssueView(issue, on = {}) }
        compose.onNodeWithText("Show picture").assertHasClickAction()
        compose.onNodeWithText("Read the report").assertHasClickAction()
        compose.checkRules()
    }

    @Test fun anIssueAt200PercentStillDrawsEverything() {
        val issue = IssueState("Gold, quietly", "The Browser", "12 March", listOf(IssuePiece.Paragraph("Banks bought more gold this year.")))
        compose.shot("issue-200", textSize = 2f) { IssueView(issue, on = {}) }
        compose.onNodeWithText("Banks bought more gold this year.").assertExists()
    }

    @Test fun confirmCardSaysWhatWaitsAndNotMineSendsStopSource() {
        var got: ConfirmEvent? = null
        compose.setContent { OneTheme { ConfirmCard(ConfirmState("n1", "The Browser"), on = { got = it }) } }
        compose.onNodeWithText("Confirm your sign-up for The Browser.").assertExists()
        compose.onNodeWithText("Nothing arrives until you do.").assertExists()
        compose.onNodeWithText("Not mine").performClick()
        assertEquals(ConfirmEvent.NotMine(Action.StopSource("n1")), got)
    }

    @Test fun confirmCardPicture() {
        compose.shot("confirm-card") { ConfirmCard(ConfirmState("n1", "The Browser"), on = {}) }
        compose.checkRules()
    }

    @Test fun aNewsletterStopsWithItsOwnStopSource() {
        var got: NewsletterEvent? = null
        compose.setContent { OneTheme { NewsletterBlock(NewsletterState(address, lines = listOf(browser)), on = { got = it }) } }
        compose.onNodeWithText("Stop").performClick()
        assertEquals(NewsletterEvent.Stop(Action.StopSource("n1")), got)
    }

    @Test fun thePasswordNeverShowsInAPrintedEvent() {
        val event = MailSetupEvent.Check("focus.reader.news@gmail.com", "abcd efgh ijkl mnop")
        assertFalse(event.toString().contains("abcd"))
        assertTrue(event.toString().contains("focus.reader.news@gmail.com"))
    }

    @Test fun stopSaysWhatTheUnsubscribeDid() {
        assertEquals("Stopped The Browser. Unsubscribe request sent.", stopLine("The Browser", Way.OneClick("https://x.example/u"), connected = true))
        assertEquals("Stopped The Browser. Finish on the page that opened.", stopLine("The Browser", Way.Browser("https://x.example/u"), connected = true))
        assertEquals("Stopped The Browser. It has no unsubscribe link.", stopLine("The Browser", Way.None, connected = true))
        assertEquals("Stopped. Tap Unsubscribe once you're connected.", stopLine("The Browser", Way.OneClick("https://x.example/u"), connected = false))
    }

    @Test fun theMailIsReadWhenTheLastReadWasOverTenMinutesAgo() {
        val now = 1_000_000_000L
        assertTrue(mailReadDue(null, now))
        assertFalse(mailReadDue(now - 10 * 60_000L, now))
        assertTrue(mailReadDue(now - 10 * 60_000L - 1, now))
    }
}
