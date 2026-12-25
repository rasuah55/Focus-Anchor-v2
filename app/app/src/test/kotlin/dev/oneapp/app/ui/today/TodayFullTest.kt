package dev.oneapp.app.ui.today

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.captureRoboImage
import dev.oneapp.app.AppGraph
import dev.oneapp.app.checkRules
import dev.oneapp.app.endModels
import dev.oneapp.app.mainInPlace
import dev.oneapp.app.testGraph
import dev.oneapp.app.ui.theme.OneTheme
import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.AskKind
import dev.oneapp.core.model.By
import dev.oneapp.core.model.CardState
import dev.oneapp.core.model.Digest
import dev.oneapp.core.model.DigestEntry
import dev.oneapp.core.model.DigestKind
import dev.oneapp.core.model.DigestPart
import dev.oneapp.core.model.Finding
import dev.oneapp.core.model.FindingKind
import dev.oneapp.core.model.Form
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.LinkRole
import dev.oneapp.core.model.LinkState
import dev.oneapp.core.model.Note
import dev.oneapp.core.model.Project
import dev.oneapp.core.model.ProjectState
import dev.oneapp.core.model.Source
import dev.oneapp.core.model.SourceKind
import dev.oneapp.core.model.StudyCard
import dev.oneapp.core.model.StudySubject
import dev.oneapp.core.model.Tables
import dev.oneapp.core.model.Task
import dev.oneapp.core.model.Timer
import dev.oneapp.core.model.TimerKind
import dev.oneapp.core.model.TimerState
import dev.oneapp.core.model.Topic
import dev.oneapp.core.model.TopicKind
import dev.oneapp.core.model.TopicState
import dev.oneapp.data.Store
import dev.oneapp.data.action.ask
import dev.oneapp.data.action.link
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val DAY = "2026-12-23"

/** Today put together (PK-AP17): the real app's parts over a real database, drawn and tapped. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class TodayFullTest {
    @get:Rule val compose = createComposeRule()
    private val clock = TestClock("${DAY}T08:04")
    private val graph = testGraph(clock)

    @Before fun open() = mainInPlace()
    @After fun close() { endModels(); graph.db.close() }

    private fun write(block: suspend Store.Tx.() -> Unit) = runBlocking {
        graph.store.write(By.APP, Action.CheckNow()) { did = "Set up"; block() }
    }

    private fun digest(kind: DigestKind = DigestKind.DAILY) = write {
        val top = listOf("Print fellowship closes on Friday", "India's central bank bought more gold").mapIndexed { i, t -> DigestEntry(Kind.FINDING, "f$i", Form.FULL, t, "thehindu.com · this morning") }
        val parts = listOf(DigestPart("top", "Top", top), DigestPart("m", "Markets", listOf(DigestEntry(Kind.FINDING, "f9", Form.ONE_LINE, "Another"))))
        val end = if (kind == DigestKind.CATCH_UP) listOf(DigestPart("end", "That's all. Today's digest will be here tomorrow morning.", emptyList())) else emptyList()
        put(Tables.digest, Digest(id = DAY, kind = kind, day = DAY, builtAt = clock.now(), standing = "Nothing urgent.", parts = parts + end))
    }

    private fun openedAt(): Long? = runBlocking { graph.store.get(Tables.digest, DAY)?.openedAt }

    private fun project(id: String, title: String, next: String? = null) = write {
        put(Tables.project, Project(id = id, title = title, nextStep = next, state = ProjectState.ACTIVE, stateSince = clock.now(),
            lastWorkAt = clock.now(), createdAt = clock.now(), updatedAt = clock.now()))
    }

    private fun photoBook() {
        project("p1", "Photo book")
        val old = clock.now() - 14 * 86_400_000L   // waited long enough to come before the garden's next step
        write { put(Tables.task, Task(id = "t1", text = "Order paper", projectId = "p1", minutes = 20, createdAt = old, updatedAt = old)) }
    }

    private fun balconyGarden() {
        project("p2", "Balcony garden", next = "move the mint to clay")
        write {
            put(Tables.note, Note(id = "n1", text = "Basil is fine, the mint died", createdAt = clock.now(), updatedAt = clock.now()))
            link(Kind.NOTE to "n1", Kind.PROJECT to "p2", LinkRole.IN, By.ME)
        }
    }

    private fun app(dark: Boolean = false, textSize: Float = 1f, on: AppGraph = graph) = compose.setContent {
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, textSize)) { OneTheme(dark) { TodayPlaced(on) {} } }
    }

    private fun see(text: String) = compose.waitUntil(30_000) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    private fun until(what: () -> Boolean) = compose.waitUntil(30_000) { what() }

    private fun picture(name: String) {
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/shots/$name.png")
    }

    // --- opened after 5 seconds, or at a tap ---

    private fun screenOfTheModel(change: (TodayState) -> TodayState = { it }): TodayModel {
        val model = TodayModel(graph)
        val state = change(runBlocking { withTimeout(30_000) { model.state.first { !it.loading && it.digest != null } } })
        compose.setContent { OneTheme { TodayScreen(state, model::on, {}) } }
        return model
    }

    @Test fun openedAtIsEmptyAfterFourSecondsAndSetAfterFive() {
        digest()
        compose.mainClock.autoAdvance = false
        screenOfTheModel()
        compose.mainClock.advanceTimeBy(4_000)
        Thread.sleep(300)   // a write that had started would be done by now
        assertNull(openedAt())
        compose.mainClock.advanceTimeBy(1_100)
        until { openedAt() != null }
    }

    @Test fun aTapOnACardOfTheDigestOpensItAtOnce() {
        digest()
        compose.mainClock.autoAdvance = false
        screenOfTheModel()
        compose.onNodeWithText("Print fellowship closes on Friday").performClick()
        compose.mainClock.advanceTimeBy(500)
        until { openedAt() != null }
    }

    @Test fun aTapOnASectionLineOpensItToo() {
        digest()
        compose.mainClock.autoAdvance = false
        screenOfTheModel()
        compose.onNodeWithText("Markets").performScrollTo().performClick()
        compose.mainClock.advanceTimeBy(500)
        until { openedAt() != null }
    }

    @Test fun aHiddenDigestIsNeverCountedAsSeen() {
        digest()
        val events = mutableListOf<TodayEvent>()
        val state = TodayState(loading = false, title = "Nothing urgent.", blocks = listOf("next"), digest = DigestView(DAY, false, false, emptyList(), emptyList()))
        compose.setContent { OneTheme { TodayScreen(state, { events += it }, {}) } }
        compose.mainClock.advanceTimeBy(10_000)
        assertTrue(events.isEmpty())
    }

    @Test fun aCatchUpThatShowsIsOpenedAndKeepsItsWelcomeAndLastLine() {
        digest(DigestKind.CATCH_UP)
        app()
        see("Welcome back. Here's what mattered.")
        see("That's all. Today's digest will be here tomorrow morning.")
        until { openedAt() != null }
        compose.checkRules()
    }

    // --- one question at a time ---

    private fun sleepQuestions() = listOf("p1" to "Photo book", "p2" to "Balcony garden", "p3" to "Kite").forEach { (id, title) ->
        project(id, title)
        write { ask(AskKind.SLEEP_PROJECT, "$title has been quiet. Put it to sleep?", "Nothing for 60 days", Action.SetProjectState(id, ProjectState.ASLEEP), about = Kind.PROJECT to id) }
    }

    private fun stateOf(id: String) = runBlocking { graph.store.get(Tables.project, id)!!.state }

    @Test fun threeQuietProjectsAreOneQuestionAndYesAnswersAll() {
        sleepQuestions()
        app()
        see("3 projects have been quiet. Put them to sleep?")
        see("Keep awake")
        compose.checkRules()
        picture("today-full-sleep")
        compose.onNodeWithText("Put to sleep").performClick()
        until { listOf("p1", "p2", "p3").all { stateOf(it) == ProjectState.ASLEEP } }
    }

    private fun pauseQuestion() = write {
        put(Tables.topic, Topic(id = "gold", kind = TopicKind.INTEREST, title = "gold", sentence = "gold", state = TopicState.ACTIVE,
            stateSince = clock.now(), createdAt = clock.now(), updatedAt = clock.now()))
        ask(AskKind.KEEP_TOPIC, "Pause gold?", "Nothing new for six weeks.", Action.PauseTopic("gold"), about = Kind.TOPIC to "gold")
    }

    private fun topic() = runBlocking { graph.store.get(Tables.topic, "gold")!!.state }

    @Test fun aPauseQuestionsYesPauses() {
        pauseQuestion()
        app()
        see("Pause gold?")
        compose.onNodeWithText("Pause it").performClick()
        until { topic() == TopicState.PAUSED }
    }

    @Test fun aPauseQuestionsNoLeavesTheTopicOn() {
        pauseQuestion()
        app()
        see("Pause gold?")
        compose.onNodeWithText("Keep it").performClick()
        until { compose.onAllNodesWithText("Pause gold?").fetchSemanticsNodes().isEmpty() }
        assertEquals(TopicState.ACTIVE, topic())
    }

    @Test fun severalOfAKindOpenAsOneListWithYesToAll() {
        write {
            ask(AskKind.ADD_TASK, "Add a task: Call the printer?", "From your note", Action.AddTask("Call the printer"))
            ask(AskKind.ADD_TASK, "Add a task: Buy clay pots?", "From your note", Action.AddTask("Buy clay pots"))
        }
        app()
        see("Two questions are waiting for a yes")
        compose.onNodeWithText("Two questions are waiting for a yes").performClick()
        see("Add a task: Buy clay pots?")
        compose.checkRules()
        compose.onNodeWithText("Yes to all").performScrollTo().performClick()
        until { runBlocking { graph.db.taskQueries().open().first().size == 2 } }
    }

    // --- suggested links ---

    private fun twoLinks() {
        gardenThenBook()
        write {
            listOf(Triple("a", "p1", "A tool that sorts photos by day"), Triple("b", "p2", "GreenDrop kit discontinued")).forEach { (id, projectId, what) ->
                put(Tables.finding, Finding(id = id, kind = FindingKind.NEWS, title = what, what = what, foundAt = clock.now()))
                link(Kind.FINDING to id, Kind.PROJECT to projectId, LinkRole.HELPS, By.APP, LinkState.SUGGESTED,
                    if (id == "a") "Mentions photo sorting" else "Touches your choice of GreenDrop", 4.0)
            }
        }
    }

    private fun linked() = runBlocking { graph.db.waitingQueries().links().first().isEmpty() }

    @Test fun twoLinksAreTheOneQuestionAboveNextAndYesToAllLinksBoth() {
        digest()
        twoLinks()
        write { ask(AskKind.ADD_TASK, "Add a task: Call the printer?", "From your note", Action.AddTask("Call the printer")) }
        app()
        see("Two links are waiting for a yes")
        see("Order paper")
        see("Touches your choice of GreenDrop")
        assertTrue(compose.onAllNodesWithText("Add a task: Call the printer?").fetchSemanticsNodes().isEmpty())
        compose.checkRules()
        picture("today-full-question")
        compose.onNodeWithText("Yes to all").performClick()
        until { linked() }
    }

    // --- the morning, with everything that has a part of its own ---

    private fun morning() {
        digest()
        gardenThenBook()
    }

    /** Balcony garden was worked on the day before Photo book, so Next is on Photo book. */
    private fun gardenThenBook() {
        clock.set("2026-12-22T08:04")
        balconyGarden()
        clock.set("${DAY}T08:04")
        photoBook()
    }

    @Test fun theMorningOfTheDrawing() {
        morning()
        app()
        see("Order paper")
        see("Left off: Basil is fine, the mint died")
        see("Next: move the mint to clay")
        compose.onNodeWithText("All tasks").assertIsDisplayed()
        compose.checkRules()
        picture("today-full-morning")
    }

    @Test fun theMorningInTheDark() {
        morning()
        app(dark = true)
        see("Order paper")
        picture("today-full-dark")
    }

    private fun everything() {
        morning()
        write {
            put(Tables.source, Source(id = "s1", kind = SourceKind.NEWSLETTER, title = "The Browser", address = "hello@thebrowser.com",
                confirmUrl = "https://thebrowser.com/confirm", createdAt = clock.now()))
            put(Tables.studySubject, StudySubject(id = "s", title = "Japanese", createdAt = clock.now()))
            (1..3).forEach { put(Tables.studyCard, StudyCard(id = "c$it", subjectId = "s", question = "Q$it", answer = "A", state = CardState.NEW, dueAt = clock.now() - 1)) }
        }
        runBlocking { graph.runner.run(Action.AddHabit("Read ten pages")) }
    }

    @Test fun theSignUpSitsAboveNextAndHabitsAndStudyComeLast() {
        everything()
        app()
        see("Confirm your sign-up for The Browser.")
        see("Read ten pages")
        see("3 study questions")
        see("Order paper")
        val top = { text: String -> compose.onNodeWithText(text, substring = true).fetchSemanticsNode().positionInRoot.y }
        assertTrue(top("Confirm your sign-up") < top("Order paper"))
        assertTrue(top("Balcony garden") < top("Read ten pages"))
        assertTrue(top("Read ten pages") < top("3 study questions"))
        compose.checkRules()
        picture("today-full-signup")
        compose.onNodeWithText("3 study questions").performScrollTo()
        picture("today-full-habits")
    }

    @Test fun everythingAtLargeText() {
        everything()
        app(textSize = 2f)
        see("Confirm your sign-up for The Browser.")
        see("Order paper")
        picture("today-full-200")
        compose.onNodeWithText("3 study questions").performScrollTo()
        picture("today-full-200-end")
    }

    @Test fun underARunningTimerNothingIsFilledAndTheSignUpWaitsBelow() {
        everything()
        twoLinks2()
        write {
            put(Tables.timer, Timer(id = "c", kind = TimerKind.COUNTDOWN, label = "Order paper", targetKind = Kind.TASK, targetId = "t1", projectId = "p1",
                state = TimerState.RUNNING, startedAt = clock.now(), fireAt = clock.now() + 720_000L, lengthMs = 720_000L, createdAt = clock.now()))
        }
        app()
        see("12 minutes left")
        see("Yes to all")
        see("Confirm your sign-up for The Browser.")
        val top = { text: String -> compose.onNodeWithText(text, substring = true).fetchSemanticsNode().positionInRoot.y }
        assertTrue(top("12 minutes left") < top("Confirm your sign-up"))
        assertTrue(compose.onAllNodes(androidx.compose.ui.test.hasTestTag("filled")).fetchSemanticsNodes().isEmpty())
        assertNotNull(compose.onNodeWithText("Pause").fetchSemanticsNode())
        picture("today-full-timer")
    }

    private fun twoLinks2() = write {
        put(Tables.finding, Finding(id = "a", kind = FindingKind.NEWS, title = "Sorter", what = "A tool that sorts photos by day", foundAt = clock.now()))
        link(Kind.FINDING to "a", Kind.PROJECT to "p1", LinkRole.HELPS, By.APP, LinkState.SUGGESTED, "Mentions photo sorting", 4.0)
    }

    // --- the digest's cards are the digest's own ---

    private fun foundToday() {
        morning()
        write {
            put(Tables.finding, Finding(id = "f0", kind = FindingKind.NEWS, title = "Print fellowship closes on Friday", what = "A fellowship for photo books is open.",
                url = "https://thehindu.com/a", deadline = "2026-12-25", publishedAt = clock.now(), foundAt = clock.now()))
            put(Tables.finding, Finding(id = "f1", kind = FindingKind.NEWS, title = "India's central bank bought more gold", what = "It bought 12 tonnes.",
                url = "https://rbi.org.in/a", publishedAt = clock.now(), foundAt = clock.now()))
            put(Tables.finding, Finding(id = "old", kind = FindingKind.NEWS, title = "An older print fellowship", what = "A print fellowship.", foundAt = clock.now()))
            link(Kind.FINDING to "f1", Kind.PROJECT to "p1", LinkRole.HELPS, By.APP, LinkState.SUGGESTED, "Mentions gold", 4.0)
        }
    }

    @Test fun aCardOfTodaySaysItsDeadlineAndOffersTheLink() {
        foundToday()
        app()
        see("Closes on Friday")
        see("Might help Photo book")
        compose.onNodeWithText("A fellowship for photo books is open.").assertDoesNotExist()
        compose.checkRules()
        picture("today-full-cards")
        compose.onNodeWithText("Link it").performScrollTo().performClick()
        until { runBlocking { graph.db.waitingQueries().links().first().isEmpty() } }
    }

    @Test fun theCardsAtLargeTextAndInTheDark() {
        foundToday()
        app(dark = true, textSize = 2f)
        see("Might help Photo book")
        compose.onNodeWithText("Link it").performScrollTo()
        picture("today-full-cards-200-dark")
    }

    @Test fun beforeADigFromTodayWhatIsAlreadyFoundShows() {
        foundToday()
        runBlocking { graph.runner.run(Action.ChangeSetting("money.askAboveInr", "1")) }
        app(on = object : AppGraph(graph.context, clock, graph.db, FakeNet().client()) { override val connected = { true } })
        see("Closes on Friday")
        compose.onNodeWithText("Print fellowship closes on Friday").performScrollTo().performClick()
        see("Dig deeper")
        compose.onNodeWithText("Dig deeper").performScrollTo().performClick()
        see("Already found")
        see("An older print fellowship")
        compose.checkRules()
    }

    @Test fun aHabitHasABoxAndTheDigestHasTheSpaceOfASection() {
        everything()
        app()
        see("Read ten pages")
        compose.onNode(isToggleable() and hasText("Read ten pages", substring = true)).assertExists()
        val tasks = compose.onNodeWithText("All tasks").fetchSemanticsNode().boundsInRoot
        val digest = compose.onNodeWithText("Today's digest").fetchSemanticsNode().boundsInRoot
        assertTrue(digest.bottom - tasks.bottom > 32 * 3)
        compose.onNodeWithText("Read ten pages").performScrollTo().performClick()
        until { compose.onAllNodesWithText("Read ten pages").fetchSemanticsNodes().isEmpty() }
    }
}
