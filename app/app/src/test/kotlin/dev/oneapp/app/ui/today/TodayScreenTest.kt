package dev.oneapp.app.ui.today

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.app.AppGraph
import dev.oneapp.app.checkRules
import dev.oneapp.app.shot
import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.By
import dev.oneapp.core.model.Digest
import dev.oneapp.core.model.DigestEntry
import dev.oneapp.core.model.DigestKind
import dev.oneapp.core.model.DigestPart
import dev.oneapp.core.model.Form
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.Tables
import dev.oneapp.core.model.Topic
import dev.oneapp.core.model.TopicKind
import dev.oneapp.core.model.TopicState
import dev.oneapp.data.AppDatabase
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val FIRST_SENTENCE = "Your first digest will be here tomorrow morning."
private const val MONEY_USED_UP = "This month's money is used up. The digest keeps coming, in plainer words."

/** Today's screen as it is drawn: the pictures, and the checks every screen keeps (one filled button, one question). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class TodayScreenTest {
    @get:Rule val compose = createComposeRule()
    private val noop: (TodayEvent) -> Unit = {}

    private val morning = TodayState(
        loading = false,
        title = "Nothing urgent. One deadline on Friday.",
        notice = NoticeView("Searching hasn't worked for a week. Have a look.", "search"),
        digest = DigestView("2026-12-23", stale = false, quiet = false,
            top = listOf(EntryView(Kind.FINDING, "1", "Print fellowship closes on Friday", "thehindu.com · this morning"), EntryView(Kind.FINDING, "2", "India's central bank bought more gold", "rbi.org.in · this morning")),
            parts = listOf(PartView("Photo book", 4), PartView("Balcony garden", 2))),
        resume = ResumeView("p1", "Photo book", "Compared two printers", "Order paper"),
    )

    @Test fun morning() { compose.shot("today-morning") { TodayScreen(morning, noop, {}) }; compose.checkRules() }
    @Test fun morningDark() = compose.shot("today-dark", dark = true) { TodayScreen(morning, noop, {}) }
    @Test fun morningLargeText() = compose.shot("today-large", textSize = 2f) { TodayScreen(morning, noop, {}) }

    @Test fun firstDayShowsTheSentenceAndOneButton() {
        val first = TodayState(loading = false, title = FIRST_SENTENCE, firstDay = true, addSomething = true)
        compose.shot("today-first-day") { TodayScreen(first, noop, {}) }
        compose.onNodeWithText(FIRST_SENTENCE, substring = true).assertIsDisplayed()
        compose.onNodeWithText("Add something to follow").assertIsDisplayed()
        compose.checkRules()
    }

    @Test fun aRunningTimerComesFirstWithPlainButtonsAndNoFilledOne() {
        val timer = morning.copy(timer = TimerView("t1", "Choose 12 photos", "Photo book · 12 minutes left", paused = false),
            question = QuestionView("a1", "Confirm your sign-up for The Browser.", "Nothing arrives until you do."))
        compose.shot("today-timer") { TodayScreen(timer, noop, {}) }
        compose.onNodeWithText("Choose 12 photos").assertIsDisplayed()
        compose.onNodeWithText("Photo book · 12 minutes left").assertIsDisplayed()
        compose.checkRules()
    }

    @Test fun noDigestYetAndNoMoney() {
        val quiet = morning.copy(digest = DigestView("2026-12-23", stale = true, quiet = true, top = emptyList(), parts = emptyList()), resume = null,
            notice = NoticeView(MONEY_USED_UP, "money"))
        compose.shot("today-no-money") { TodayScreen(quiet, noop, {}) }
        compose.onNodeWithText("A quiet day. Nothing new worth your time.").assertIsDisplayed()
        compose.onNodeWithText("Today's will be ready in a few minutes.").assertIsDisplayed()
        compose.checkRules()
    }

    @Test fun thePlaceForNextIsEmptyWhileATimerRuns() {
        val slot = morning.copy(timer = TimerView("t1", "Choose 12 photos", "Photo book · 12 minutes left", paused = true))
        compose.setContent { TodayScreen(slot, noop, {}, next = { startFilled -> androidx.compose.material3.Text(if (startFilled) "Start filled" else "Start plain") }) }
        compose.onAllNodesWithText("Start filled").assertCountEquals(0)
        compose.onNodeWithText("All tasks").assertIsDisplayed()
        compose.onNodeWithText("Resume").performClick()
    }
}

/** Today's state, from a real graph on a database in memory. Each test moves the clock and waits for the state it expects. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TodayModelTest {
    private val clock = TestClock("2026-12-23T08:04")
    private val graph = phone(clock, online = true)
    private val ran = mutableListOf<Action>()
    private val model by lazy { TodayModel(graph) { ran += it } }

    /** A graph in memory whose phone is online or not: the one thing a test pretends about the phone. */
    private fun phone(clock: TestClock, online: Boolean): AppGraph = object : AppGraph(ApplicationProvider.getApplicationContext(), clock,
        Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build(), FakeNet().client()) {
        override val connected: () -> Boolean = { online }
    }

    @Before fun open() = Dispatchers.setMain(Dispatchers.Unconfined)
    @After fun close() { Dispatchers.resetMain(); graph.db.close() }

    private fun waitFor(what: (TodayState) -> Boolean): TodayState = runBlocking { withTimeout(10_000) { model.state.first { !it.loading && what(it) } } }

    /** A daily digest for today, with `entries` things in its top part: "Story 1", "Story 2", and so on. */
    private fun putDigest(day: String, entries: Int) = runBlocking {
        val now = clock.now()
        graph.store.write(By.APP, Action.CheckNow()) {
            did = "Built the digest"
            put(Tables.digest, Digest(id = day, kind = DigestKind.DAILY, day = day, builtAt = now, standing = "Nothing urgent.",
                parts = listOf(DigestPart("top", "Top", (1..entries).map { DigestEntry(Kind.FINDING, "f$it", Form.FULL, "Story $it") }))))
        }
    }

    @Test fun fiveTopEntriesGiveThreeCards() {
        putDigest("2026-12-23", 5)
        val s = waitFor { it.digest != null }
        assertEquals(listOf("Story 1", "Story 2", "Story 3"), s.digest!!.top.map { it.line })
    }

    @Test fun moneyUsedUpAndOfflineTwentyHoursShowsOnlyTheMoneyLine() {
        runBlocking { graph.runner.run(Action.ChangeSetting("money.monthLimitInr", "0")) }
        clock.set("2026-12-22T08:00"); runBlocking { graph.status.ok("net") }
        clock.set("2026-12-23T04:00"); runBlocking { graph.status.bad("net", "No connection") }
        val s = waitFor { it.notice != null }
        assertEquals(MONEY_USED_UP, s.notice!!.text)
        assertEquals("money", s.notice!!.part)
    }

    @Test fun backupFortyNineHoursOldWithAFolderSaysNoBackupSince() {
        runBlocking { graph.runner.run(Action.ChangeSetting("backup.folder", "\"/storage/Backups\"")) }
        clock.set("2026-12-21T08:00"); runBlocking { graph.status.ok("backup") }
        clock.set("2026-12-23T09:00")
        val s = waitFor { it.notice != null }
        assertTrue(s.notice!!.text.startsWith("No backup since "), s.notice!!.text)
    }

    @Test fun neverPickedFolderGivesNoBackupLine() {
        clock.set("2026-12-21T08:00"); runBlocking { graph.status.ok("backup") }
        clock.set("2026-12-23T09:00")
        val s = waitFor { true }
        assertNull(s.notice)
    }

    @Test fun moneyUsedUpInDecemberAndNormalOnFirstOfJanuarySaysMoneyIsBack() {
        runBlocking { graph.runner.run(Action.ChangeSetting("money.monthLimitInr", "0")) }
        clock.set("2026-12-22T09:00")
        waitFor { it.notice?.text == MONEY_USED_UP }
        clock.set("2027-01-01T08:00")
        runBlocking { graph.runner.run(Action.ChangeSetting("money.monthLimitInr", "2000")) }
        val s = waitFor { it.notice?.text == "There's money again." }
        assertEquals("There's money again.", s.notice!!.text)
    }

    @Test fun anEmptyDatabaseShowsTheFirstDaySentenceAndAddSomethingToFollow() {
        val s = waitFor { it.firstDay }
        assertEquals(FIRST_SENTENCE, s.title)
        assertTrue(s.addSomething)
        assertNull(s.lookNow)
    }

    @Test fun oneActiveTopicWithNoDigestRunsCheckNowOnceOnLookNow() {
        runBlocking {
            graph.store.write(By.ME, Action.CheckNow()) {
                did = "Started a topic"
                put(Tables.topic, Topic(id = "t1", kind = TopicKind.INTEREST, title = "Photo books", sentence = "photo books",
                    state = TopicState.ACTIVE, stateSince = clock.now(), createdAt = clock.now(), updatedAt = clock.now()))
            }
        }
        val s = waitFor { it.lookNow != null }
        assertEquals("Look now", s.lookNow!!.label)
        assertTrue(!s.addSomething)
        model.on(TodayEvent.LookNow)
        assertEquals(listOf<Action>(Action.CheckNow()), ran)
    }

    @Test fun offlineLookNowSaysNeedsAConnectionAndRunsNothing() {
        val offline = phone(clock, online = false)
        try {
            runBlocking {
                offline.store.write(By.ME, Action.CheckNow()) {
                    did = "Started a topic"
                    put(Tables.topic, Topic(id = "t1", kind = TopicKind.INTEREST, title = "Photo books", sentence = "photo books",
                        state = TopicState.ACTIVE, stateSince = clock.now(), createdAt = clock.now(), updatedAt = clock.now()))
                }
            }
            val calls = mutableListOf<Action>()
            val m = TodayModel(offline) { calls += it }
            val s = runBlocking { withTimeout(10_000) { m.state.first { !it.loading && it.lookNow != null } } }
            assertEquals("Needs a connection", s.lookNow!!.label)
            m.on(TodayEvent.LookNow)
            assertTrue(calls.isEmpty())
        } finally { offline.db.close() }
    }
}
