package dev.oneapp.app.ui.today

import androidx.compose.ui.test.performScrollTo
import androidx.compose.material3.Text
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.app.endModels
import dev.oneapp.app.mainInPlace
import dev.oneapp.app.AppGraph
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.parts.Answers
import dev.oneapp.core.model.Ask
import dev.oneapp.core.model.AskKind
import dev.oneapp.core.model.Note
import dev.oneapp.data.action.Outcome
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
import dev.oneapp.core.model.Project
import dev.oneapp.core.model.ProjectState
import dev.oneapp.core.model.Task
import dev.oneapp.core.model.TaskState
import dev.oneapp.core.model.Timer
import dev.oneapp.core.model.TimerKind
import dev.oneapp.core.model.TimerState
import dev.oneapp.core.settings.Settings
import kotlinx.serialization.json.Json
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.Tables
import dev.oneapp.core.model.Topic
import dev.oneapp.core.model.TopicKind
import dev.oneapp.core.model.TopicState
import dev.oneapp.data.AppDatabase
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
        val timer = morning.copy(timers = listOf(TimerView("t1", "Choose 12 photos", "Photo book · 12 minutes left", paused = false)),
            question = QuestionView("a1", "Might help Photo book?", "It mentions photo sorting.", Answers("Link", "Not this")))
        compose.shot("today-timer") { TodayScreen(timer, noop, {}) }
        compose.onNodeWithText("Choose 12 photos").assertIsDisplayed()
        compose.onNodeWithText("Photo book · 12 minutes left").assertIsDisplayed()
        compose.checkRules()
    }

    @Test fun pickUpAgainLeadsToTheProjectAndIsNotACardThatOpens() {
        val went = mutableListOf<Route>()
        compose.setContent { TodayScreen(morning.copy(digest = null), noop, { went += it }) }
        compose.onNodeWithText("Left off: Compared two printers").assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription)).performClick()
        assertEquals(listOf<Route>(Route.ProjectOf("p1")), went)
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
        val slot = morning.copy(timers = listOf(TimerView("t1", "Choose 12 photos", "Photo book · 12 minutes left", paused = true)))
        compose.setContent { TodayScreen(slot, noop, {}, next = { startFilled -> androidx.compose.material3.Text(if (startFilled) "Start filled" else "Start plain") }) }
        compose.onAllNodesWithText("Start filled").assertCountEquals(0)
        compose.onNodeWithText("All tasks").assertIsDisplayed()
        compose.onNodeWithText("Resume").performClick()
    }

    @Test fun catchUpEndsWithItsLastLineAndNoPickUpAgain() {
        val catchUp = morning.copy(catchUp = true, title = "Welcome back. Here's what mattered.", notice = null, resume = null)
        compose.shot("today-catch-up") { TodayScreen(catchUp, noop, {}) }
        compose.onNodeWithText("That's all. Today's digest will be here tomorrow morning.").assertIsDisplayed()
        compose.onAllNodesWithText("Pick up again").assertCountEquals(0)
        compose.checkRules()
    }

    @Test fun blocksSheetUpMovesTheDigestAboveNextAndSaysSo() {
        val calls = mutableListOf<TodayEvent>()
        compose.setContent { TodayScreen(morning, { calls += it }, {}) }
        compose.onNodeWithText("Today's digest").performTouchInput { longClick() }
        compose.onAllNodesWithText("Up")[0].performClick()        // the digest row's Up
        assertEquals(TodayEvent.SetBlocks(listOf("digest", "next", "resume", "habits")), calls.last())
    }

    @Test fun blocksSheetSwitchHidesTheFirstBlock() {
        val calls = mutableListOf<TodayEvent>()
        compose.setContent { TodayScreen(morning, { calls += it }, {}) }
        compose.onNodeWithText("Today's digest").performTouchInput { longClick() }
        compose.onAllNodes(isToggleable())[0].performClick()      // Next's switch
        assertEquals(TodayEvent.SetBlocks(listOf("digest", "resume", "habits")), calls.last())
    }

    @Test fun aSlippingQuestionHasThreeButtonsAndItsFirstTwoLeadToTheTask() {
        val calls = mutableListOf<TodayEvent>()
        val routes = mutableListOf<Route>()
        val slipping = morning.copy(question = QuestionView("a1", "“Call the printer” has moved three times.", "Making it smaller often helps.",
            Answers("Make it smaller", "Pick a day", "Let it go"), taskId = "t1"))
        compose.setContent { TodayScreen(slipping, { calls += it }, { routes += it }) }
        compose.onNodeWithText("Make it smaller").performClick()
        assertEquals<List<TodayEvent>>(listOf(TodayEvent.Answer("a1", false)), calls)
        assertEquals<List<Route>>(listOf(Route.OneThing(Kind.TASK, "t1")), routes)
        compose.onNodeWithText("Let it go").performClick()
        assertEquals(TodayEvent.Answer("a1", true), calls.last())
        assertEquals(1, routes.size)
        compose.checkRules()
    }

    @Test fun onTheFirstDayAQuestionLeavesTheOneFilledButtonToTheStart() {
        val first = TodayState(loading = false, title = FIRST_SENTENCE, firstDay = true, addSomething = true,
            question = QuestionView("a1", "Add a task?", "From your note.", Answers("Add it", "No")))
        compose.setContent { TodayScreen(first, noop, {}) }
        compose.onNodeWithText("Add it").assertIsDisplayed()
        compose.checkRules()
    }

    @Test fun holdingTheFirstLineOpensTheBlocksEvenWithEveryBlockHidden() {
        compose.setContent { TodayScreen(morning.copy(blocks = emptyList()), noop, {}) }
        compose.onNodeWithText("Nothing urgent.", substring = true).performTouchInput { longClick() }
        compose.onNodeWithText("Blocks on Today").assertIsDisplayed()
    }

    @Test fun hidingHabitsAndStudyKeepsThatItWasHidden() {
        val calls = mutableListOf<TodayEvent>()
        compose.setContent { TodayScreen(morning, { calls += it }, {}) }
        compose.onNodeWithText("Today's digest").performTouchInput { longClick() }
        compose.onNodeWithText("Habits and study").performScrollTo().performClick()
        assertEquals(TodayEvent.SetBlocks(listOf("next", "digest", "resume", HABITS_HIDDEN)), calls.last())
    }

    @Test fun hiddenHabitsAndStudyAreNotOnToday() {
        compose.setContent {
            TodayScreen(morning.copy(blocks = listOf("next"), study = StudyLine("5 study questions", "s")), noop, {}, habits = { Text("Sketch") })
        }
        compose.onAllNodesWithText("Sketch").assertCountEquals(0)
        compose.onAllNodesWithText("5 study questions").assertCountEquals(0)
    }

    @Test fun habitsAndStudyStandWhereTheOrderPutsThem() {
        compose.setContent {
            TodayScreen(morning.copy(blocks = listOf("habits", "resume"), study = StudyLine("5 study questions", "s")), noop, {}, habits = { Text("Sketch") })
        }
        assertTrue(compose.onNodeWithText("Sketch").fetchSemanticsNode().positionInRoot.y < compose.onNodeWithText("Pick up again").fetchSemanticsNode().positionInRoot.y)
    }

    @Test fun anOrderSavedBeforeHasHabitsAtTheEndUnlessHidden() {
        assertEquals(listOf("digest", "next", "habits"), shownBlocks(listOf("digest", "next")))
        assertEquals(listOf("habits", "next"), shownBlocks(listOf("habits", "next")))
        assertEquals(listOf("next"), shownBlocks(listOf("next", HABITS_HIDDEN)))
    }

    @Test fun theBlocksSheetAtLargeText() {
        compose.shot("today-blocks-200", textSize = 2f) { TodayScreen(morning, noop, {}) }
        compose.onNodeWithText("Today's digest").performTouchInput { longClick() }
        compose.onNodeWithText("Blocks on Today").assertIsDisplayed()
    }

    @Test fun waitingCardsSitUnderTheQuestionWithPlainButtons() {
        val waiting = morning.copy(
            rung = listOf(RungView("r1", "This was for 14:00: Call the printer")),
            stillWorking = StillView("w1", "Still working on Photo book?"),
            checkBacks = listOf(CheckBackView("c1", "Check back: Balcony garden", Kind.PROJECT, "p1")),
        )
        compose.shot("today-waiting") { TodayScreen(waiting, noop, {}) }
        compose.onNodeWithText("This was for 14:00: Call the printer").assertIsDisplayed()
        compose.onNodeWithText("Still working on Photo book?").assertIsDisplayed()
        compose.onNodeWithText("Check back: Balcony garden").assertIsDisplayed()
        compose.onNodeWithText("Still on it").assertIsDisplayed()
        compose.checkRules()
    }
}

/** Today's state, from a real graph on a database in memory. Each test moves the clock and waits for the state it expects. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TodayModelTest {
    private val clock = TestClock("2026-12-23T08:04")
    private val phones = mutableListOf<AppGraph>()
    private val graph = phone(clock, online = true)
    private val ran = mutableListOf<Action>()
    private val model by lazy { TodayModel(graph) { ran += it; Outcome("") } }

    /** A graph in memory whose phone is online or not: the one thing a test pretends about the phone. */
    private fun phone(clock: TestClock, online: Boolean): AppGraph = object : AppGraph(ApplicationProvider.getApplicationContext(), clock,
        Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build(), FakeNet().client()) {
        override val connected: () -> Boolean = { online }
    }.also { phones += it }

    @Before fun open() = mainInPlace()
    @After fun close() { endModels(); phones.forEach { it.db.close() } }

    private fun waitFor(what: (TodayState) -> Boolean): TodayState = runBlocking { withTimeout(30_000) { model.state.first { !it.loading && what(it) } } }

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
        // The limit first, and seen: with the clock first, a list drawn in between would say "used up" for January too.
        runBlocking { graph.runner.run(Action.ChangeSetting("money.monthLimitInr", "2000")) }
        waitFor { it.notice == null }
        clock.set("2027-01-01T08:00")
        runBlocking { graph.status.ok("step:tidy") }   // anything that has it drawn again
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
        runBlocking {
            offline.store.write(By.ME, Action.CheckNow()) {
                did = "Started a topic"
                put(Tables.topic, Topic(id = "t1", kind = TopicKind.INTEREST, title = "Photo books", sentence = "photo books",
                    state = TopicState.ACTIVE, stateSince = clock.now(), createdAt = clock.now(), updatedAt = clock.now()))
            }
        }
        val calls = mutableListOf<Action>()
        val m = TodayModel(offline) { calls += it; Outcome("") }
        val s = runBlocking { withTimeout(30_000) { m.state.first { !it.loading && it.lookNow != null } } }
        assertEquals("Needs a connection", s.lookNow!!.label)
        m.on(TodayEvent.LookNow)
        assertTrue(calls.isEmpty())
    }

    private fun project(id: String, title: String, lastWork: Long) = Project(id = id, title = title, state = ProjectState.ACTIVE,
        stateSince = clock.now(), lastWorkAt = lastWork, createdAt = clock.now(), updatedAt = clock.now())

    @Test fun resumeLeavesOutTheProjectThatNextIsOn() {
        runBlocking {
            graph.store.write(By.ME, Action.CheckNow()) {
                did = "Made two projects and a task"
                put(Tables.project, project("p1", "Photo book", clock.now()))
                put(Tables.project, project("p2", "Balcony garden", clock.now() - 86_400_000L))
                put(Tables.task, Task(id = "t1", text = "Order paper", projectId = "p1", createdAt = clock.now(), updatedAt = clock.now()))
            }
        }
        val s = waitFor { it.resume != null }
        assertEquals("p2", s.resume!!.id)
    }

    @Test fun aWorkTimerSaysWhatIAmDoingAndMinutesSoFar() {
        runBlocking {
            graph.store.write(By.ME, Action.CheckNow()) {
                did = "Started work on a project"
                put(Tables.project, project("p1", "Photo book", clock.now()))
                put(Tables.timer, Timer(id = "w1", kind = TimerKind.WORK, label = "Work", projectId = "p1", state = TimerState.RUNNING,
                    startedAt = clock.now() - 25 * 60_000L, leftMs = 0L, createdAt = clock.now()))
            }
        }
        val s = waitFor { it.timers.isNotEmpty() }
        assertEquals("Photo book", s.timers.single().label)
        assertEquals("25 minutes so far", s.timers.single().muted)
    }

    @Test fun aCountdownOnATaskSaysTheTaskAndMinutesLeft() {
        runBlocking {
            graph.store.write(By.ME, Action.CheckNow()) {
                did = "Started a countdown on a task"
                put(Tables.project, project("p1", "Photo book", clock.now()))
                put(Tables.task, Task(id = "t1", text = "Choose 12 photos", projectId = "p1", state = TaskState.STARTED, createdAt = clock.now(), updatedAt = clock.now()))
                put(Tables.timer, Timer(id = "c1", kind = TimerKind.COUNTDOWN, label = "Choose 12 photos", targetKind = Kind.TASK, targetId = "t1", projectId = "p1",
                    state = TimerState.RUNNING, startedAt = clock.now(), fireAt = clock.now() + 12 * 60_000L, lengthMs = 12 * 60_000L, createdAt = clock.now()))
            }
        }
        val s = waitFor { it.timers.isNotEmpty() }
        assertEquals("Choose 12 photos", s.timers.single().label)
        assertEquals("Photo book · 12 minutes left", s.timers.single().muted)
    }

    @Test fun catchUpShowsTheCatchUpItemsAndItsWelcome() {
        runBlocking {
            graph.store.write(By.APP, Action.CheckNow()) {
                did = "Built the catch-up"
                put(Tables.digest, Digest(id = "2026-12-23", kind = DigestKind.CATCH_UP, day = "2026-12-23", builtAt = clock.now(), standing = "Welcome back.",
                    parts = listOf(DigestPart("top", "Top", (1..10).map { DigestEntry(Kind.FINDING, "f$it", Form.FULL, "Story $it") }))))
            }
        }
        val s = waitFor { it.catchUp }
        assertEquals("Welcome back. Here's what mattered.", s.title)
        assertEquals(runBlocking { graph.settings.get(Settings.catchUpItems) }, s.digest!!.top.size)
    }

    @Test fun savingTheBlocksWritesTodayBlocks() {
        val order = listOf("digest", "next", "resume")
        model.on(TodayEvent.SetBlocks(order))
        assertEquals(listOf<Action>(Action.ChangeSetting(Settings.todayBlocks.key, Json.encodeToString(order))), ran)
    }

    private fun timerRow(id: String, kind: TimerKind, state: TimerState, label: String, fireAt: Long?, startedAt: Long? = null,
        targetKind: Kind? = null, targetId: String? = null, projectId: String? = null) = Timer(id = id, kind = kind, label = label, state = state,
        fireAt = fireAt, startedAt = startedAt, targetKind = targetKind, targetId = targetId, projectId = projectId, createdAt = clock.now())

    private fun putTimer(t: Timer, project: Project? = null) = runBlocking {
        graph.store.write(By.ME, Action.CheckNow()) {
            did = "Made a timer for Today"
            project?.let { put(Tables.project, it) }
            put(Tables.timer, t)
        }
    }

    @Test fun aRungReminderSaysWhenItWasForAndDoneStopsIt() {
        putTimer(timerRow("r1", TimerKind.REMINDER, TimerState.RANG, "Call the printer", fireAt = LocalDate.parse("2026-12-23").atTime(14, 0).atZone(clock.zone()).toInstant().toEpochMilli()))
        val s = waitFor { it.rung.isNotEmpty() }
        assertEquals("This was for 14:00: Call the printer", s.rung.single().text)
        model.on(TodayEvent.Finish("r1"))
        assertEquals(listOf<Action>(Action.StopTimer("r1")), ran)
    }

    @Test fun aWorkTimerOverFourHoursIsAskedOnceAndAnsweredStaysAnswered() {
        putTimer(
            timerRow("w1", TimerKind.WORK, TimerState.RUNNING, "Work", fireAt = null, startedAt = clock.now() - 4 * 3_600_000L - 60_000L, projectId = "p1"),
            project("p1", "Photo book", clock.now()),
        )
        val s = waitFor { it.stillWorking != null }
        assertEquals("Still working on Photo book?", s.stillWorking!!.title)
        model.on(TodayEvent.Asked("w1"))
        waitFor { it.stillWorking == null }
        assertTrue(ran.isEmpty(), "Still on it keeps the timer running")
    }

    @Test fun aDueCheckBackShowsItsLabelAndDoneEndsIt() {
        putTimer(timerRow("c1", TimerKind.CHECK_BACK, TimerState.WAITING, "Balcony garden", fireAt = clock.now() - 60_000L,
            targetKind = Kind.PROJECT, targetId = "p2"), project("p2", "Balcony garden", clock.now()))
        val s = waitFor { it.checkBacks.isNotEmpty() }
        assertEquals("Check back: Balcony garden", s.checkBacks.single().label)
        model.on(TodayEvent.Finish("c1"))
        assertEquals(listOf<Action>(Action.StopTimer("c1")), ran)
    }

    @Test fun aQuestionHasTheButtonsOfItsKind() {
        runBlocking {
            graph.store.write(By.APP, Action.CheckNow()) {
                did = "Asked"
                put(Tables.ask, Ask(id = "a1", kind = AskKind.SLEEP_PROJECT, title = "Put Balcony garden to sleep?", why = "Quiet.", action = "{}",
                    createdAt = clock.now(), fadesAt = clock.now() + 86_400_000L))
            }
        }
        val s = waitFor { it.question != null }
        assertEquals(Answers("Put to sleep", "Keep awake"), s.question!!.answers)
    }

    @Test fun aCheckBackShowsFromTheMorningOfItsDay() {
        putTimer(timerRow("c1", TimerKind.CHECK_BACK, TimerState.WAITING, "Balcony garden", fireAt = clock.now() + 4 * 3_600_000L))
        assertEquals("Check back: Balcony garden", waitFor { it.checkBacks.isNotEmpty() }.checkBacks.single().label)
    }

    @Test fun aReminderOnABinnedNoteSaysNothing() {
        runBlocking {
            graph.store.write(By.ME, Action.CheckNow()) {
                did = "Made a binned note"
                put(Tables.note, Note(id = "n1", text = "Printer", createdAt = clock.now(), updatedAt = clock.now(), deletedAt = clock.now()))
            }
        }
        putTimer(timerRow("r1", TimerKind.REMINDER, TimerState.RANG, "Printer", fireAt = clock.now() - 60_000L, targetKind = Kind.NOTE, targetId = "n1"))
        putTimer(timerRow("r2", TimerKind.REMINDER, TimerState.RANG, "Paper", fireAt = clock.now() - 60_000L))
        assertEquals(listOf("r2"), waitFor { it.rung.isNotEmpty() }.rung.map { it.timerId })
    }

    @Test fun aCountdownThatRangYesterdaySaysSo() {
        putTimer(timerRow("c1", TimerKind.COUNTDOWN, TimerState.RANG, "Call the printer",
            fireAt = LocalDate.parse("2026-12-22").atTime(14, 0).atZone(clock.zone()).toInstant().toEpochMilli()))
        assertEquals("This was for yesterday, 14:00: Call the printer", waitFor { it.rung.isNotEmpty() }.rung.single().text)
    }

    @Test fun pickUpAgainLeavesOutTheProjectWhoseTimerRuns() {
        putTimer(timerRow("w1", TimerKind.WORK, TimerState.RUNNING, "Work", fireAt = null, startedAt = clock.now(), projectId = "p2"),
            project("p2", "Balcony garden", clock.now()))
        runBlocking {
            graph.store.write(By.ME, Action.CheckNow()) {
                did = "Made a project with a task"
                put(Tables.project, project("p1", "Photo book", clock.now() - 86_400_000L))
                put(Tables.task, Task(id = "t1", text = "Order paper", projectId = "p1", dueOn = "2026-12-23", createdAt = clock.now(), updatedAt = clock.now()))
            }
        }
        assertEquals("p1", waitFor { it.resume?.id == "p1" }.resume!!.id)
    }

    @Test fun aWorkTimerPausedAndResumedIsAskedAfterFourHoursInAll() {
        putTimer(Timer(id = "w1", kind = TimerKind.WORK, label = "Work", projectId = "p1", state = TimerState.RUNNING,
            startedAt = clock.now() - 3_600_000L, leftMs = 3 * 3_600_000L, createdAt = clock.now()), project("p1", "Photo book", clock.now()))
        assertEquals("Still working on Photo book?", waitFor { it.stillWorking != null }.stillWorking!!.title)
    }

    @Test fun twoTimersBothShow() {
        putTimer(timerRow("w1", TimerKind.WORK, TimerState.RUNNING, "Photo book", fireAt = null, startedAt = clock.now() - 60_000L))
        putTimer(timerRow("c1", TimerKind.COUNTDOWN, TimerState.RUNNING, "Call the printer", fireAt = clock.now() + 600_000L, startedAt = clock.now()))
        val s = waitFor { it.timers.size == 2 }
        assertEquals(listOf("c1", "w1"), s.timers.map { it.id })
        assertEquals("1 minute so far", s.timers[1].muted)
    }
}
