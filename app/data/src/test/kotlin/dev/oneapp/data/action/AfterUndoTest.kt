package dev.oneapp.data.action

import androidx.room.RoomRawQuery
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.log.Diary
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Settings
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.Store
import dev.oneapp.data.memoryDb
import kotlinx.coroutines.flow.first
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
class AfterUndoTest {
    private val clock = TestClock()
    private val db = memoryDb()
    private val store = Store(db, clock)
    private val settings = SettingsBook(store)
    private val runner: ActionRunner by lazy { ActionRunner(store, listOf(CommonActions(), AppActions { action, by, why -> runner.run(action, by, why) })) }

    @After fun close() = db.close()

    private suspend fun note(id: String) = store.write(By.ME, Action.AddNote("Photo book note $id")) {
        did = "Added a note"
        put(Tables.note, Note(id = id, text = "Photo book note $id", createdAt = now, updatedAt = now))
    }

    /** Files a note under Photo book. Returns the log line's id, which Undo takes back. */
    private suspend fun filed(id: String, by: By = By.APP): String = store.write(by, Action.FileNote(id, listOf("p1"))) {
        did = "Filed $id under Photo book"
        about = Kind.NOTE to id
        put(Tables.note, get(Tables.note, id)!!.copy(filing = Filing.SURE))
    }!!

    private suspend fun undo(logId: String) = runner.run(Action.UndoEntry(logId))

    private suspend fun repeatedAsks() = db.ask().many(RoomRawQuery("SELECT * FROM ask WHERE kind = 'REPEATED_UNDO'"))

    private suspend fun aloneFiles() = settings.get(Settings.aloneFile)

    @Test fun undoingAnAppFilingTwiceTheSameDayTurnsItOffWithOneQuestion() = runTest {
        note("n1"); note("n2")
        undo(filed("n1"))
        undo(filed("n2"))
        assertEquals("off", aloneFiles())
        assertEquals(1, repeatedAsks().size)
    }

    @Test fun twoUndosTwentyNineDaysApartStillCount() = runTest {
        note("n1"); note("n2")
        undo(filed("n1"))
        clock.forward(days = 29)
        undo(filed("n2"))
        assertEquals("off", aloneFiles())
        assertEquals(1, repeatedAsks().size)
    }

    @Test fun twoUndosThirtyOneDaysApartDoNot() = runTest {
        note("n1"); note("n2")
        undo(filed("n1"))
        clock.forward(days = 31)
        undo(filed("n2"))
        assertEquals("alone", aloneFiles())
        assertEquals(0, repeatedAsks().size)
    }

    @Test fun undoingTwoNextStepsWrittenFromNotesMakesItAskFirst() = runTest {
        suspend fun step(id: String): String {
            note(id)
            return store.write(By.APP, Action.SetNextStep("p1", "order clay")) {
                did = "Set the next step"
                put(Tables.note, get(Tables.note, id)!!.copy(filing = Filing.SURE))
            }!!
        }
        undo(step("n1"))
        undo(step("n2"))
        assertEquals("ask", settings.get(Settings.aloneFromNotes))
        assertEquals(1, repeatedAsks().size)
    }

    @Test fun noGoOnByYourselfPutsAloneBack() = runTest {
        note("n1"); note("n2")
        undo(filed("n1"))
        undo(filed("n2"))
        val question = repeatedAsks().single()
        runner.run(Action.AnswerAsk(listOf(question.id), yes = true))
        assertEquals("alone", aloneFiles())
    }

    @Test fun fineKeepsItOff() = runTest {
        note("n1"); note("n2")
        undo(filed("n1"))
        undo(filed("n2"))
        val question = repeatedAsks().single()
        runner.run(Action.AnswerAsk(listOf(question.id), yes = false))
        assertEquals("off", aloneFiles())
    }

    @Test fun aFilingThatHadChangedSinceStillCounts() = runTest {
        note("n1"); note("n2")
        for (id in listOf("n1", "n2")) {
            val log = filed(id)
            store.write(By.ME, Action.FileNote(id)) { did = "Filed it myself"; put(Tables.note, get(Tables.note, id)!!.copy(filing = Filing.BY_ME)) }
            undo(log)
        }
        assertEquals("off", aloneFiles())
    }

    @Test fun afterGoingOnItTakesTwoNewUndosAndAsksAgain() = runTest {
        note("n1"); note("n2"); note("n3"); note("n4")
        undo(filed("n1")); undo(filed("n2"))
        runner.run(Action.AnswerAsk(listOf(repeatedAsks().single().id), yes = true))
        clock.forward(days = 1)
        val third = filed("n3")
        undo(third); undo(third)
        assertEquals("alone", aloneFiles())
        undo(filed("n4"))
        assertEquals("off", aloneFiles())
        assertEquals(2, repeatedAsks().size)
    }

    private suspend fun task(id: String, made: Boolean): String = store.write(By.APP, Action.AddTask("Order $id")) {
        did = if (made) "Added a task" else "Asked whether to add a task: Order $id"
        if (made) about = Kind.TASK to id
        put(Tables.task, Task(id = id, text = "Order $id", createdAt = now, updatedAt = now))
    }!!

    @Test fun twoTasksTheAppAddedMakeItAskButTwoQuestionsDoNot() = runTest {
        undo(task("t1", made = false)); undo(task("t2", made = false))
        assertEquals("alone", settings.get(Settings.aloneTasks))
        undo(task("t3", made = true)); undo(task("t4", made = true))
        assertEquals("ask", settings.get(Settings.aloneTasks))
    }

    @Test fun aDeletedAnswerIsListedToo() = runTest {
        store.quiet { put(Tables.chatTurn, ChatTurn(id = "c1", askedAt = now, question = "paper?", answer = "Yes.")) }
        runner.run(Action.Delete(Kind.CHAT_TURN, "c1"))
        assertEquals(listOf("c1"), db.logQueries().deleted(clock.now() - 30 * DAY_MS).first().map { it.aboutId })
    }

    @Test fun undoingMyOwnActionsChangesNothing() = runTest {
        note("n1"); note("n2")
        undo(filed("n1", By.ME))
        undo(filed("n2", By.ME))
        assertEquals("alone", aloneFiles())
        assertEquals(0, repeatedAsks().size)
    }

    @Test fun aSettingThatIsAlreadyAskOrOffIsLeftAlone() = runTest {
        runner.run(Action.ChangeSetting(Settings.aloneFile.key, Settings.aloneFile.write("ask")))
        note("n1"); note("n2")
        undo(filed("n1"))
        undo(filed("n2"))
        assertEquals("ask", aloneFiles())
        assertEquals(0, repeatedAsks().size)
    }

    @Test fun threeAppFilingsAreOneDiaryLineAndUndoAllRestoresThree() = runTest {
        note("n1"); note("n2"); note("n3")
        filed("n1"); filed("n2"); filed("n3")
        val entries = db.logQueries().page("", By.APP, 50).first()
        val row = Diary.days(entries, clock.zone()).single().rows.single()
        assertEquals("Filed 3 notes", row.line)
        val lines = row.entries.map { undo(it.id).line }
        assertEquals(listOf("Undone", "Undone", "Undone"), lines)
        assertEquals(3, db.logEntry().many(RoomRawQuery("SELECT * FROM log WHERE undo = 'DONE'")).size)
    }

    @Test fun aFilingFourteenMonthsOldIsFoundByItsWords() = runTest {
        note("n1")
        filed("n1")
        clock.forward(days = 425)
        assertTrue(db.logQueries().page("Photo book", null, 50).first().any { it.did.contains("Photo book") })
        assertEquals(0, db.logQueries().page("Tax", null, 50).first().size)
    }

    private suspend fun project(id: String) = store.write(By.ME, Action.AddProject("Photo book")) {
        did = "Started Photo book"
        put(Tables.project, Project(id = id, title = "Photo book", state = ProjectState.ACTIVE, stateSince = 0, lastWorkAt = 0, createdAt = 0, updatedAt = 0))
    }

    @Test fun aBinnedNoteComesBackWithItsFiling() = runTest {
        note("n1")
        filed("n1")
        runner.run(Action.Delete(Kind.NOTE, "n1"))
        assertEquals(listOf("n1"), db.logQueries().deleted(clock.now() - 30 * DAY_MS).first().map { it.aboutId })
        runner.run(Action.BringBack(Kind.NOTE, "n1"))
        assertEquals(Filing.SURE, store.get(Tables.note, "n1")!!.filing)
        assertEquals(emptyList(), db.logQueries().deleted(clock.now() - 30 * DAY_MS).first())
    }

    @Test fun aDeletionFromThirtyOneDaysAgoIsNotListed() = runTest {
        note("n1")
        runner.run(Action.Delete(Kind.NOTE, "n1"))
        clock.forward(days = 31)
        assertEquals(emptyList(), db.logQueries().deleted(clock.now() - 30 * DAY_MS).first())
    }

    @Test fun aDeletedProjectAndItsOwnNotesAreListed() = runTest {
        project("p1"); note("n1")
        filed("n1")
        runner.run(Action.Delete(Kind.PROJECT, "p1"))
        runner.run(Action.Delete(Kind.NOTE, "n1"))
        val listed = db.logQueries().deleted(clock.now() - 30 * DAY_MS).first().map { it.aboutId }.toSet()
        assertEquals(setOf("p1", "n1"), listed)
    }
}
