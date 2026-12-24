package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Settings
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.action.ActionRunner
import dev.oneapp.data.action.AppActions
import dev.oneapp.data.action.CommonActions
import dev.oneapp.data.action.NoteActions
import dev.oneapp.data.action.ProjectActions
import dev.oneapp.data.action.TaskActions
import dev.oneapp.data.action.ask
import dev.oneapp.data.action.link
import dev.oneapp.data.memoryStore
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProjectsStepTest {
    private val clock = TestClock()
    private val store = memoryStore(clock)
    private val runner: ActionRunner by lazy {
        ActionRunner(store, listOf(CommonActions(), NoteActions(), ProjectActions(), TaskActions(), AppActions { action, by, why -> runner.run(action, by, why) }))
    }
    private val step = ProjectsStep(store, SettingsBook(store))

    @After fun close() = store.db.close()

    private suspend fun project(name: String) = runner.run(Action.AddProject(name)).ids.single()
    private suspend fun state(id: String) = store.get(Tables.project, id)!!.state
    private suspend fun lines() = store.db.logEntry().many(RoomRawQuery("SELECT * FROM log WHERE \"by\" = 'APP' ORDER BY at"))
    private suspend fun asks(kind: AskKind) = store.db.daoOf(Tables.ask).many(RoomRawQuery("SELECT * FROM ask WHERE kind = '${kind.name}'"))
    private suspend fun set(key: String, value: String) = runner.run(Action.ChangeSetting(key, value))

    @Test fun thirtyOneQuietDaysPutsItToSleepInOneLine() = runTest {
        val a = project("Photo book")
        val b = project("Tax papers")
        clock.forward(days = 31)
        step.run()
        assertEquals(ProjectState.ASLEEP, state(a))
        assertEquals(ProjectState.ASLEEP, state(b))
        val line = lines().single()
        assertEquals("Photo book and Tax papers fell asleep", line.did)
        assertEquals("Nothing for 30 days", line.why)
        step.run()
        assertEquals(1, lines().size)
    }

    @Test fun twentyNineDaysAreNotEnough() = runTest {
        val id = project("Photo book")
        clock.forward(days = 29)
        step.run()
        assertEquals(ProjectState.ACTIVE, state(id))
    }

    @Test fun aTaskDueInThreeDaysKeepsItAwake() = runTest {
        val id = project("Photo book")
        clock.forward(days = 31)
        // The clock starts on 4 January 2027, so 31 days on is 4 February.
        runner.run(Action.AddTask("Order paper", projectId = id, dueOn = "2027-02-07"))
        store.quiet { get(Tables.project, id)!!.let { p -> store.db.daoOf(Tables.project).change(p.copy(lastWorkAt = p.stateSince)) } }
        step.run()
        assertEquals(ProjectState.ACTIVE, state(id))
    }

    @Test fun openingItKeepsItAwakeTheNextNight() = runTest {
        val id = project("Photo book")
        clock.forward(days = 31); step.run()
        runner.run(Action.SetProjectState(id, ProjectState.ACTIVE), By.APP, "You opened it")
        clock.forward(days = 1); step.run()
        assertEquals(ProjectState.ACTIVE, state(id))
    }

    @Test fun undoingTheLineKeepsItAwakeForThirtyDays() = runTest {
        val id = project("Photo book")
        clock.forward(days = 31); step.run()
        store.undo(lines().single().id)
        assertEquals(ProjectState.ACTIVE, state(id))
        clock.forward(days = 1); step.run()
        assertEquals(ProjectState.ACTIVE, state(id))
        clock.forward(days = 30); step.run()
        assertEquals(ProjectState.ASLEEP, state(id))
    }

    @Test fun offDoesNothing() = runTest {
        val id = project("Photo book")
        set(Settings.aloneSleep.key, Settings.aloneSleep.write("off"))
        clock.forward(days = 31); step.run()
        assertEquals(ProjectState.ACTIVE, state(id))
        assertEquals(0, asks(AskKind.SLEEP_PROJECT).size)
    }

    @Test fun askFirstAsksOnceAndChangesNothing() = runTest {
        val id = project("Photo book")
        set(Settings.aloneSleep.key, Settings.aloneSleep.write("ask"))
        clock.forward(days = 31); step.run(); step.run()
        assertEquals(ProjectState.ACTIVE, state(id))
        assertEquals("Photo book has been quiet. Put it to sleep?", asks(AskKind.SLEEP_PROJECT).single().title)
    }

    @Test fun aWaitingQuestionSleepsWithItsProjectAndComesBack() = runTest {
        val id = project("Photo book")
        store.quiet { ask(AskKind.ADD_TASK, "Add it?", "Because", Action.AddTask("Order paper", projectId = id), about = Kind.PROJECT to id) }
        clock.forward(days = 31); step.run()
        assertEquals(AskState.HELD, asks(AskKind.ADD_TASK).single().state)
        clock.forward(days = 20)
        runner.run(Action.SetProjectState(id, ProjectState.ACTIVE), By.APP, "You opened it")
        step.run()
        val back = asks(AskKind.ADD_TASK).single()
        assertEquals(AskState.WAITING, back.state)
        assertEquals(clock.now() + 14 * DAY_MS, back.fadesAt)
    }

    private suspend fun suggestion(finding: String, project: String) {
        store.write(By.APP, Action.LinkFinding(finding, listOf(project))) {
            did = "Suggested 1 link"
            link(Kind.FINDING to finding, Kind.PROJECT to project, LinkRole.HELPS, By.APP, LinkState.SUGGESTED)
        }
    }

    private suspend fun linkStates() = store.db.daoOf(Tables.link).many(RoomRawQuery("SELECT * FROM link WHERE role = 'HELPS'")).map { it.state }

    @Test fun fifteenDaysOldFadesInAnActiveProjectAndWaitsInASleepingOne() = runTest {
        val active = project("Photo book")
        val asleep = project("Tax papers")
        runner.run(Action.SetProjectState(asleep, ProjectState.ASLEEP))
        set(Settings.aloneSleep.key, Settings.aloneSleep.write("off"))
        suggestion("f1", active); suggestion("f2", asleep)
        clock.forward(days = 13); step.run()
        assertEquals(listOf(LinkState.SUGGESTED, LinkState.SUGGESTED), linkStates())
        clock.forward(days = 2); step.run(); step.run()
        assertEquals(setOf(LinkState.FADED, LinkState.SUGGESTED), linkStates().toSet())
        assertEquals("Let 1 suggestion fade", lines().last().did)
        assertEquals(1, lines().count { it.did.startsWith("Let ") })
    }

    @Test fun justWokenAfterSixtyDaysStillShowsItsSuggestion() = runTest {
        val id = project("Photo book")
        suggestion("f1", id)
        runner.run(Action.SetProjectState(id, ProjectState.ASLEEP))
        clock.forward(days = 60)
        runner.run(Action.SetProjectState(id, ProjectState.ACTIVE), By.APP, "You opened it")
        step.run()
        assertEquals(listOf(LinkState.SUGGESTED), linkStates())
    }

    @Test fun aFadeITookBackIsNotDoneAgain() = runTest {
        val id = project("Photo book")
        set(Settings.aloneSleep.key, Settings.aloneSleep.write("off"))
        suggestion("f1", id)
        clock.forward(days = 15); step.run()
        store.undo(lines().last().id)
        clock.forward(days = 1); step.run()
        assertEquals(listOf(LinkState.SUGGESTED), linkStates())
    }

    private suspend fun notes(projectId: String, about: Int) {
        // 60 notes; the first [about] say "drip irrigation", 8 of those are recent. Every other word occurs once.
        clock.set("2026-09-01T09:00")
        for (i in 0 until 60) {
            if (i == 52) clock.set("2027-01-03T09:00")
            val own = "zq" + ('a' + i / 26) + ('a' + i % 26)
            val recent = i >= 52
            val drip = if (recent) true else i < about - 8
            val note = runner.run(Action.AddNote(if (drip) "drip irrigation $own" else own)).ids.single()
            runner.run(Action.FileNote(note, projectIds = listOf(projectId)))
        }
        clock.set("2027-01-04T07:30")
    }

    @Test fun twentyFourOfSixtyNotesOfferASplitOnce() = runTest {
        val id = project("Balcony garden")
        notes(id, about = 24)
        step.run()
        val ask = asks(AskKind.SPLIT_PROJECT).single()
        assertEquals("Make \"Drip irrigation\" its own project?", ask.title)
        assertEquals("24 notes here are about it.", ask.why)
        step.run()
        assertEquals(1, asks(AskKind.SPLIT_PROJECT).size)
        runner.run(Action.AnswerAsk(listOf(ask.id), false))
        val more = runner.run(Action.AddNote("drip irrigation again")).ids.single()
        runner.run(Action.FileNote(more, projectIds = listOf(id)))
        step.run()
        assertEquals(1, asks(AskKind.SPLIT_PROJECT).size)
    }

    @Test fun nineteenNotesOfferNothing() = runTest {
        val id = project("Balcony garden")
        notes(id, about = 19)
        step.run()
        assertTrue(asks(AskKind.SPLIT_PROJECT).isEmpty())
    }
}
