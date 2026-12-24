package dev.oneapp.app.ui.following

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.oneapp.app.checkRules
import dev.oneapp.app.shot
import dev.oneapp.app.testGraph
import dev.oneapp.app.ui.theme.OneTheme
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.feeds.Choice as FeedChoice
import dev.oneapp.core.feeds.Found
import dev.oneapp.core.model.Source
import dev.oneapp.core.model.SourceKind
import dev.oneapp.core.model.SourceState
import dev.oneapp.core.model.Tables
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class SourcesBlockTest {
    @get:Rule val compose = createComposeRule()

    private val clock = TestClock("2026-12-22T09:00")
    private val graph = testGraph(clock)
    @After fun close() = graph.db.close()

    private val three = listOf(
        SourceLine("s1", "Fireship", "Checked this morning"),
        SourceLine("s2", "The Hindu Business Line", "Checked yesterday"),
        SourceLine("s3", "Lex Fridman Podcast", "Checked 3 days ago"),
    )
    private val fiveChoices = (2..6).map { ChoiceLine("https://example.org/feed$it.xml", "Blog $it", "Blog · Last post ${it} days ago") }

    @Test fun emptyBlockSaysWhatWillBeHereAndOffersAdding() {
        compose.shot("sources-0") { SourcesBlock(SourcesState(emptyList()), on = {}) }
        compose.onNodeWithText("Sources you picked").assertExists()
        compose.onNodeWithText("Add a source").assertHasClickAction()
        compose.checkRules()
    }

    @Test fun pickedSourcesShowTheirAge() {
        compose.shot("sources-3") { SourcesBlock(SourcesState(three), on = {}) }
        compose.onNodeWithText("Checked this morning").assertExists()
        compose.onNodeWithText("Checked 3 days ago").assertExists()
        compose.checkRules()
    }

    @Test fun aTapOnASourceOpensIt() {
        var got: SourcesEvent? = null
        compose.setContent { OneTheme { SourcesBlock(SourcesState(three), on = { got = it }) } }
        compose.onNodeWithText("Fireship").performClick()
        assertEquals(SourcesEvent.Open("s1"), got)
    }

    @Test fun zeroChoicesShowTheMessageOnly() {
        val state = addSourceState("nothing here", Found(emptyList(), "I couldn't find a feed there."), clock)
        compose.shot("add-source-0-choices") { AddSourceSheet(state, on = {}) }
        compose.onNodeWithText("I couldn't find a feed there.").assertExists()
        compose.checkRules()
    }

    @Test fun fiveChoicesAreDrawnAsRows() {
        val state = AddSourceState(field = "blog", choices = fiveChoices)
        compose.shot("add-source-5-choices") { AddSourceSheet(state, on = {}) }
        fiveChoices.forEach { compose.onNodeWithText(it.title).assertExists() }
        compose.checkRules()
    }

    @Test fun aTapOnAChoiceSendsFollowSourceWithItsAddress() {
        var got: AddSourceEvent? = null
        compose.setContent { OneTheme { AddSourceSheet(AddSourceState(field = "blog", choices = fiveChoices), on = { got = it }) } }
        compose.onNodeWithText("Blog 3").performClick()
        assertEquals(AddSourceEvent.Follow(Action.FollowSource("https://example.org/feed3.xml")), got)
    }

    @Test fun choiceLinesSayKindAndLastPost() {
        val found = Found(listOf(FeedChoice("https://www.youtube.com/feeds/videos.xml?channel_id=UCx", "Fireship", SourceKind.YOUTUBE, clock.now() - 3 * DAY_MS)), null)
        val state = addSourceState("youtube.com/@fireship", found, clock)
        assertEquals("YouTube channel · Last post 3 days ago", state.choices.single().muted)
        assertNull(state.asTopic)
    }

    @Test fun aRedditNameOffersItAsATopic() {
        val state = addSourceState("reddit.com/r/LocalLLaMA", Found(emptyList(), "Reddit closed its feeds. I can look at it through web searches instead."), clock)
        assertEquals("what people say on r/LocalLLaMA", state.asTopic?.sentence)
        assertEquals(emptyList(), state.choices)
    }

    @Test fun pickedSourcesComeFromTheDatabaseByName(): Unit = runBlocking {
        graph.store.quiet {
            put(Tables.source, Source(id = "a", kind = SourceKind.FEED, title = "zeta blog", address = "https://z.example/feed", picked = true, createdAt = clock.now()))
            put(Tables.source, Source(id = "b", kind = SourceKind.FEED, title = "Alpha blog", address = "https://a.example/feed", picked = true, createdAt = clock.now()))
            put(Tables.source, Source(id = "c", kind = SourceKind.FEED, title = "Stopped one", address = "https://s.example/feed", picked = true,
                state = SourceState.STOPPED, createdAt = clock.now()))
            put(Tables.source, Source(id = "e", kind = SourceKind.NEWSLETTER, title = "A letter", address = "mail:a@x.com", picked = true, createdAt = clock.now()))
            put(Tables.source, Source(id = "d", kind = SourceKind.FEED, title = "Not mine", address = "https://n.example/feed", createdAt = clock.now()))
        }
        val rows = graph.db.channelQueries().picked().first()
        assertEquals(listOf("Alpha blog", "zeta blog"), rows.map { it.title })
        assertEquals(listOf("Not checked yet", "Not checked yet"), sourceLines(rows, clock).map { it.age })
    }
}
