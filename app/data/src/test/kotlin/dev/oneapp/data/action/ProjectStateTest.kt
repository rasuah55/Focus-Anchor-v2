package dev.oneapp.data.action

import androidx.room.Room
import androidx.room.RoomRawQuery
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.Ids
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.data.AppDatabase
import dev.oneapp.data.Store
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProjectStateTest {
    private val clock = TestClock()
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build()
    private val store = Store(db, clock)
    private val runner = ActionRunner(store, listOf(ProjectActions(), NoteActions(), TaskActions(), CommonActions()))
    private val timers = ActionRunner(store, listOf(TimerActions(), CommonActions()))

    @After fun close() = db.close()

    private suspend fun linksFrom(id: String, role: LinkRole): List<Link> =
        db.link().many(RoomRawQuery("SELECT * FROM link WHERE fromId = ? AND role = ?") { s -> s.bindText(1, id); s.bindText(2, role.name) })

    private suspend fun changesOf(projectId: String): List<ProjectChange> =
        db.projectChange().many(RoomRawQuery("SELECT * FROM project_change WHERE projectId = ?") { it.bindText(1, projectId) })

    private suspend fun addNote(text: String, projectId: String): String = runner.run(Action.AddNote(text, projectId = projectId)).ids.single()

    private suspend fun addWatch(projectId: String): String {
        val id = Ids.new()
        store.write(By.ME, Action.AddProject("Photo book watch")) {
            did = "Set up the watch"
            put(Tables.topic, Topic(id = id, kind = TopicKind.PROJECT_WATCH, title = "Photo book watch", sentence = "watch", state = TopicState.ACTIVE,
                stateSince = clock.now(), createdAt = clock.now(), updatedAt = clock.now(), nextCheckAt = clock.now()))
            link(Kind.TOPIC to id, Kind.PROJECT to projectId, LinkRole.FOR, By.ME)
        }
        return id
    }

    // P1.3, 3: a split moves exactly the ticked notes and tasks, adds SPLIT_FROM, and records the split.
    @Test fun aSplitMovesExactlyTheTickedNotesAndTasks() = runTest {
        val old = runner.run(Action.AddProject("Balcony garden")).ids.single()
        val pipes = addNote("drip irrigation pipes", old)
        val timer = addNote("drip irrigation timer", old)
        val other = addNote("tomatoes need sun", old)
        val ticked = runner.run(Action.AddTask("Buy drip tape", projectId = old)).ids.single()
        val kept = runner.run(Action.AddTask("Water the ferns", projectId = old)).ids.single()

        val split = runner.run(Action.SplitProject(old, "Drip irrigation", listOf(pipes, timer), listOf(ticked)))
        val newId = split.ids.single()

        assertEquals("Made Drip irrigation from Balcony garden", split.line)
        assertEquals("Drip irrigation", assertNotNull(store.get(Tables.project, newId)).title)
        assertEquals(newId, assertNotNull(store.get(Tables.link, linkId(pipes, newId, LinkRole.IN))).toId)
        assertEquals(newId, assertNotNull(store.get(Tables.link, linkId(timer, newId, LinkRole.IN))).toId)
        assertNull(store.get(Tables.link, linkId(pipes, old, LinkRole.IN)))
        assertNull(store.get(Tables.link, linkId(timer, old, LinkRole.IN)))
        assertEquals(LinkState.ACTIVE, assertNotNull(store.get(Tables.link, linkId(other, old, LinkRole.IN))).state)
        assertNull(store.get(Tables.link, linkId(other, newId, LinkRole.IN)))
        assertEquals(newId, assertNotNull(store.get(Tables.task, ticked)).projectId)
        assertEquals(old, assertNotNull(store.get(Tables.task, kept)).projectId)
        val splitFrom = assertNotNull(store.get(Tables.link, linkId(newId, old, LinkRole.SPLIT_FROM)))
        assertEquals(LinkState.ACTIVE, splitFrom.state)
        assertEquals(ChangeKind.SPLIT, changesOf(old).single().what)
    }

    @Test fun aNoteThatIsNotFiledInTheProjectIsNotMoved() = runTest {
        val old = runner.run(Action.AddProject("Balcony garden")).ids.single()
        val elsewhere = runner.run(Action.AddNote("loose thought")).ids.single()
        val split = runner.run(Action.SplitProject(old, "Drip irrigation", listOf(elsewhere), emptyList())).ids.single()
        assertNull(store.get(Tables.link, linkId(elsewhere, split, LinkRole.IN)))
        assertNull(store.get(Tables.link, linkId(elsewhere, old, LinkRole.IN)))
    }

    @Test fun aSplitThatAGivenNameAlreadyHasChangesNothing() = runTest {
        val old = runner.run(Action.AddProject("Balcony garden")).ids.single()
        runner.run(Action.AddProject("Drip irrigation"))
        assertFailsWith<CantDo> { runner.run(Action.SplitProject(old, "drip irrigation", emptyList(), emptyList())) }
        assertTrue(changesOf(old).isEmpty())
    }

    @Test fun aWaitingSplitQuestionForTheseNotesBecomesYes() = runTest {
        val old = runner.run(Action.AddProject("Balcony garden")).ids.single()
        val pipes = addNote("drip irrigation pipes", old)
        val action = Action.SplitProject(old, "Drip irrigation", listOf(pipes), emptyList())
        store.quiet { ask(AskKind.SPLIT_PROJECT, "Make \"Drip irrigation\" its own project?", "24 notes here are about it.", action, Kind.PROJECT to old, old) }
        runner.run(action)
        val asked = db.ask().many(RoomRawQuery("SELECT * FROM ask WHERE kind = 'SPLIT_PROJECT'"))
        assertEquals(AskState.YES, asked.single().state)
    }

    // P1.4, 1: finishing with a reason keeps the reason as endReason and as one note, ends the watch, stops the timer and keeps the tasks.
    @Test fun finishingKeepsTheReasonEndsTheWatchAndStopsTheTimer() = runTest {
        val id = runner.run(Action.AddProject("Photo book")).ids.single()
        val task = runner.run(Action.AddTask("Choose paper", projectId = id)).ids.single()
        val watch = addWatch(id)
        val started = runner.run(Action.StartWork(id)).ids.single()
        clock.forward(minutes = 5)

        val notesBefore = db.note().many(RoomRawQuery("SELECT * FROM note")).size
        val done = runner.run(Action.SetProjectState(id, ProjectState.FINISHED, "Printed 20 copies"))
        val project = assertNotNull(store.get(Tables.project, id))

        assertEquals("Finished Photo book", done.line)
        assertEquals(ProjectState.FINISHED, project.state)
        assertEquals("Printed 20 copies", project.endReason)
        val notes = db.note().many(RoomRawQuery("SELECT * FROM note"))
        assertEquals(notesBefore + 1, notes.size)
        val reasonNote = notes.single { it.text == "Printed 20 copies" }
        assertEquals(id, assertNotNull(store.get(Tables.link, linkId(reasonNote.id, id, LinkRole.IN))).toId)
        assertEquals(ChangeKind.ENDED, changesOf(id).single().what)
        assertEquals(TopicState.ENDED, assertNotNull(store.get(Tables.topic, watch)).state)
        assertEquals(By.APP, store.get(Tables.topic, watch)!!.stateBy)
        assertEquals(TimerState.DONE, assertNotNull(store.get(Tables.timer, started)).state)
        assertNotNull(store.get(Tables.timeEntry, Ids.from("time|$started")))
        assertEquals(5, store.get(Tables.timeEntry, Ids.from("time|$started"))!!.minutes)
        assertEquals(TaskState.OPEN, assertNotNull(store.get(Tables.task, task)).state)
        assertEquals(id, store.get(Tables.task, task)!!.projectId)
    }

    @Test fun theSameStateTwiceChangesNothing() = runTest {
        val id = runner.run(Action.AddProject("Photo book")).ids.single()
        runner.run(Action.SetProjectState(id, ProjectState.DROPPED))
        assertNull(runner.run(Action.SetProjectState(id, ProjectState.DROPPED)).logId)
        assertEquals(1, changesOf(id).size)
    }

    @Test fun finishingWithoutAReasonAddsNoNote() = runTest {
        val id = runner.run(Action.AddProject("Photo book")).ids.single()
        val notesBefore = db.note().many(RoomRawQuery("SELECT * FROM note")).size
        runner.run(Action.SetProjectState(id, ProjectState.FINISHED, "  "))
        assertNull(store.get(Tables.project, id)!!.endReason)
        assertEquals(notesBefore, db.note().many(RoomRawQuery("SELECT * FROM note")).size)
    }

    // P1.4, 1: undo restores the state, the watch and the timer together.
    @Test fun undoRestoresStateWatchAndTimer() = runTest {
        val id = runner.run(Action.AddProject("Photo book")).ids.single()
        val watch = addWatch(id)
        val started = runner.run(Action.StartWork(id)).ids.single()
        clock.forward(minutes = 2)
        val done = runner.run(Action.SetProjectState(id, ProjectState.DROPPED, "Not needed"))

        runner.run(Action.UndoEntry(done.logId!!))

        assertEquals(ProjectState.ACTIVE, store.get(Tables.project, id)!!.state)
        assertNull(store.get(Tables.project, id)!!.endReason)
        assertEquals(TopicState.ACTIVE, store.get(Tables.topic, watch)!!.state)
        assertEquals(TimerState.RUNNING, store.get(Tables.timer, started)!!.state)
    }

    // P1.4, 2: reopening makes it active again with REOPENED, and the notes it had are still found.
    @Test fun reopeningMakesItActiveAndTheNotesStillFindIt() = runTest {
        val id = runner.run(Action.AddProject("Photo book")).ids.single()
        val note = addNote("paper for the photo book", id)
        val watch = addWatch(id)
        runner.run(Action.SetProjectState(id, ProjectState.FINISHED, "Printed 20 copies"))
        assertEquals(TopicState.ENDED, store.get(Tables.topic, watch)!!.state)

        runner.run(Action.SetProjectState(id, ProjectState.ACTIVE))

        assertEquals(ProjectState.ACTIVE, store.get(Tables.project, id)!!.state)
        assertEquals(TopicState.ACTIVE, store.get(Tables.topic, watch)!!.state)
        assertNull(store.get(Tables.project, id)!!.endReason)
        assertEquals(ChangeKind.REOPENED, changesOf(id).last().what)
        assertTrue(db.search().find("paper", 10).any { it.refId == note })
    }

    @Test fun aWatchThatIWhoEndedStaysEnded() = runTest {
        val id = runner.run(Action.AddProject("Photo book")).ids.single()
        val watch = addWatch(id)
        store.write(By.ME, Action.AddProject("Watch change")) {
            did = "Ended the watch"
            put(Tables.topic, get(Tables.topic, watch)!!.copy(state = TopicState.ENDED, stateBy = By.ME))
        }
        runner.run(Action.SetProjectState(id, ProjectState.FINISHED))
        runner.run(Action.SetProjectState(id, ProjectState.ACTIVE))
        assertEquals(TopicState.ENDED, store.get(Tables.topic, watch)!!.state)
    }

    // X1.1, 2: linking one finding to two projects makes two active links and marks the finding used.
    @Test fun linkingAFindingToTwoProjectsMakesTwoActiveLinks() = runTest {
        val a = runner.run(Action.AddProject("Photo book")).ids.single()
        val b = runner.run(Action.AddProject("Balcony garden")).ids.single()
        val finding = addFinding("f1")

        val linked = runner.run(Action.LinkFinding(finding, listOf(a, b)))

        assertEquals("Linked a finding to Photo book and Balcony garden", linked.line)
        assertEquals(LinkState.ACTIVE, assertNotNull(store.get(Tables.link, linkId(finding, a, LinkRole.HELPS))).state)
        assertEquals(LinkState.ACTIVE, assertNotNull(store.get(Tables.link, linkId(finding, b, LinkRole.HELPS))).state)
        assertEquals(FindingState.USED, assertNotNull(store.get(Tables.finding, finding)).state)
    }

    @Test fun theAppMayOnlyLinkAFindingToAChange() = runTest {
        val a = runner.run(Action.AddProject("Photo book")).ids.single()
        val finding = addFinding("f1")
        assertFailsWith<CantDo> { runner.run(Action.LinkFinding(finding, listOf(a)), by = By.APP) }
        assertNull(store.get(Tables.link, linkId(finding, a, LinkRole.HELPS)))
    }

    // X1.1, 3: "No" to a suggestion declines it; it is not suggested again.
    @Test fun saysNoToASuggestionDeclinesIt() = runTest {
        val a = runner.run(Action.AddProject("Photo book")).ids.single()
        val finding = addFinding("f1")
        store.write(By.APP, Action.LinkFinding(finding, listOf(a))) {
            did = "Suggested a link"
            link(Kind.FINDING to finding, Kind.PROJECT to a, LinkRole.HELPS, By.APP, state = LinkState.SUGGESTED)
        }

        val declined = runner.run(Action.UnlinkFinding(finding, a))

        assertEquals("Didn't link a finding to Photo book", declined.line)
        val link = assertNotNull(store.get(Tables.link, linkId(finding, a, LinkRole.HELPS)))
        assertEquals(LinkState.DECLINED, link.state)
        assertNull(runner.run(Action.UnlinkFinding(finding, a)).logId)
    }

    @Test fun takingAnApprovedLinkAwayBinsIt() = runTest {
        val a = runner.run(Action.AddProject("Photo book")).ids.single()
        val finding = addFinding("f1")
        runner.run(Action.LinkFinding(finding, listOf(a)))
        runner.run(Action.UnlinkFinding(finding, a))
        assertNull(store.get(Tables.link, linkId(finding, a, LinkRole.HELPS)))
        assertNotNull(store.any(Tables.link, linkId(finding, a, LinkRole.HELPS)))
    }

    @Test fun linkingAFindingToAChangeMakesAChangesLink() = runTest {
        val a = runner.run(Action.AddProject("Photo book")).ids.single()
        val decision = runner.run(Action.AddDecision(a, choice = "Printly")).ids.single()
        val finding = addFinding("f1")
        runner.run(Action.LinkFinding(finding, emptyList(), decisionId = decision), by = By.APP)
        assertEquals(LinkState.ACTIVE, assertNotNull(store.get(Tables.link, linkId(finding, decision, LinkRole.CHANGES))).state)
        assertTrue(linksFrom(finding, LinkRole.HELPS).isEmpty())
    }

    @Test fun aPlannedWatchAndOneIPausedAreNotStartedByReopening() = runTest {
        val id = runner.run(Action.AddProject("Photo book")).ids.single()
        val planned = addWatch(id)
        val paused = Ids.new()
        store.write(By.ME, Action.AddProject("Watch change")) {
            did = "Set the watches"
            val watch = get(Tables.topic, planned)!!
            put(Tables.topic, watch.copy(state = TopicState.PLANNED))
            put(Tables.topic, watch.copy(id = paused, state = TopicState.PAUSED, stateBy = By.ME))
            link(Kind.TOPIC to paused, Kind.PROJECT to id, LinkRole.FOR, By.ME)
        }
        runner.run(Action.SetProjectState(id, ProjectState.FINISHED))
        assertEquals(TopicState.PLANNED, store.get(Tables.topic, planned)!!.state)
        assertEquals(TopicState.ENDED, store.get(Tables.topic, paused)!!.state)
        runner.run(Action.SetProjectState(id, ProjectState.ACTIVE))
        assertEquals(TopicState.PLANNED, store.get(Tables.topic, planned)!!.state)
        assertEquals(TopicState.ENDED, store.get(Tables.topic, paused)!!.state)
    }

    @Test fun aFinishedProjectCannotBePutToSleep() = runTest {
        val id = runner.run(Action.AddProject("Photo book")).ids.single()
        runner.run(Action.SetProjectState(id, ProjectState.FINISHED))
        assertNull(runner.run(Action.SetProjectState(id, ProjectState.ASLEEP), by = By.APP).logId)
        assertEquals(ProjectState.FINISHED, store.get(Tables.project, id)!!.state)
    }

    @Test fun finishingASleeperWithAPausedTimerUndoesCompletely() = runTest {
        val id = runner.run(Action.AddProject("Photo book")).ids.single()
        val timer = runner.run(Action.StartWork(id)).ids.single()
        clock.forward(minutes = 3)
        runner.run(Action.PauseTimer(timer))
        runner.run(Action.SetProjectState(id, ProjectState.ASLEEP))
        val before = store.get(Tables.project, id)!!
        clock.forward(minutes = 1)
        val done = runner.run(Action.SetProjectState(id, ProjectState.FINISHED, "Done"))
        runner.run(Action.UndoEntry(done.logId!!))
        val after = store.get(Tables.project, id)!!
        assertEquals(before.copy(rev = after.rev), after)
        assertEquals(TimerState.PAUSED, store.get(Tables.timer, timer)!!.state)
        assertNull(store.get(Tables.timeEntry, Ids.from("time|$timer")))
    }

    @Test fun whatIsSplitOffASensitiveProjectStaysSensitive() = runTest {
        val old = runner.run(Action.AddProject("Tax papers")).ids.single()
        store.write(By.ME, Action.AddProject("Tag")) { did = "Tagged"; put(Tables.project, get(Tables.project, old)!!.copy(sensitive = true)) }
        val split = runner.run(Action.SplitProject(old, "Refunds", emptyList(), emptyList())).ids.single()
        assertTrue(store.get(Tables.project, split)!!.sensitive)
    }

    @Test fun aChangeTheAppNoticesLeavesTheFindingNewAndALinkITookAwayStaysAway() = runTest {
        val a = runner.run(Action.AddProject("Photo book")).ids.single()
        val decision = runner.run(Action.AddDecision(a, choice = "Printly")).ids.single()
        val finding = addFinding("f1")
        val noticed = runner.run(Action.LinkFinding(finding, emptyList(), decisionId = decision), by = By.APP)
        assertEquals(FindingState.NEW, store.get(Tables.finding, finding)!!.state)
        assertNull(store.get(Tables.signal, Ids.from("signal|LINKED|$finding|${clock.now() / DAY_MS}")))
        runner.run(Action.UndoEntry(noticed.logId!!))
        assertNull(runner.run(Action.LinkFinding(finding, emptyList(), decisionId = decision), by = By.APP).logId)
        assertNull(store.get(Tables.link, linkId(finding, decision, LinkRole.CHANGES)))
    }

    @Test fun aSecondYesOnALaterDayIsNoNews() = runTest {
        val a = runner.run(Action.AddProject("Photo book")).ids.single()
        val finding = addFinding("f1")
        runner.run(Action.LinkFinding(finding, listOf(a)))
        clock.forward(minutes = 2 * 24 * 60)
        assertNull(runner.run(Action.LinkFinding(finding, listOf(a))).logId)
    }

    // X2.1: a project that taught another one is linked, and the link can be taken away.
    @Test fun oneProjectLearningFromAnotherIsLinkedAndUnlinked() = runTest {
        val balcony = runner.run(Action.AddProject("Balcony garden")).ids.single()
        val photo = runner.run(Action.AddProject("Photo book")).ids.single()

        val linked = runner.run(Action.LinkProjects(balcony, photo))
        assertEquals("Linked Photo book to Balcony garden", linked.line)
        assertEquals(LinkState.ACTIVE, assertNotNull(store.get(Tables.link, linkId(balcony, photo, LinkRole.TEACHES))).state)
        assertNull(runner.run(Action.LinkProjects(balcony, photo)).logId)

        runner.run(Action.LinkProjects(balcony, photo, on = false))
        assertNull(store.get(Tables.link, linkId(balcony, photo, LinkRole.TEACHES)))
    }

    private suspend fun addFinding(id: String): String {
        store.quiet { put(Tables.finding, Finding(id = id, kind = FindingKind.NEWS, title = "Printly prices", what = "Prices fell", foundAt = clock.now())) }
        return id
    }

    @Test fun aSplitTakesTheTimersOfItsTasksAlongAndUndoBringsBothBack() = runTest {
        val old = runner.run(Action.AddProject("Balcony garden")).ids.single()
        val task = runner.run(Action.AddTask("Buy drip tape", projectId = old)).ids.single()
        val spent = timers.run(Action.StartCountdown(25, "Buy drip tape", Kind.TASK, task)).ids.single()
        clock.forward(minutes = 25)
        timers.run(Action.StopTimer(spent))
        val running = timers.run(Action.StartCountdown(25, "Buy drip tape", Kind.TASK, task)).ids.single()
        val planned = timers.run(Action.SetReminder(clock.now() + 3_600_000, "Buy drip tape", Kind.TASK, task)).ids.single()

        val split = runner.run(Action.SplitProject(old, "Drip irrigation", emptyList(), listOf(task)))
        val new = split.ids.single()
        suspend fun at(id: String) = store.get(Tables.timer, id)!!.projectId
        assertEquals(listOf(new, new), listOf(at(running), at(planned)))
        assertEquals(old, at(spent))
        clock.forward(minutes = 10)
        val byStop = timers.run(Action.StopTimer(running))
        assertEquals("Stopped. 10 minutes on Drip irrigation", byStop.line)
        timers.run(Action.UndoEntry(byStop.logId!!))

        runner.run(Action.UndoEntry(split.logId!!))
        assertEquals(listOf(old, old), listOf(at(running), at(planned)))
        assertEquals(old, store.get(Tables.task, task)!!.projectId)
    }
}
