package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.action.ActionRunner
import dev.oneapp.data.action.AppActions
import dev.oneapp.data.action.CommonActions
import dev.oneapp.data.action.NOTE_LIMIT
import dev.oneapp.data.action.NoteActions
import dev.oneapp.data.action.TaskActions
import dev.oneapp.data.action.TaskFromNote
import dev.oneapp.data.memoryStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** What I erase is gone: the log, the questions and the copies of it too. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TidyErasedTest {
    private val clock = TestClock()
    private val store = memoryStore(clock)
    private val settings = SettingsBook(store)
    private val runner: ActionRunner by lazy {
        ActionRunner(store, listOf(NoteActions(), CommonActions(), TaskActions(), AppActions { a, by, why -> runner.run(a, by, why) }))
    }
    private val fromNote by lazy { TaskFromNote(runner, store, settings) }
    private val tidy = TidyStep(store, settings)

    @After fun close() = store.db.close()

    private suspend fun lines() = store.db.logEntry().many(RoomRawQuery("SELECT * FROM log ORDER BY rev"))
    private suspend fun asks() = store.db.ask().many(RoomRawQuery("SELECT * FROM ask"))

    /** Everything any table holds that has these words in it. */
    private suspend fun holding(words: String): List<String> = withContext(Dispatchers.IO) {
        fun names(sql: String, column: Int) = store.db.query(sql, null).use { c -> buildList { while (c.moveToNext()) add(c.getString(column)) } }
        names("SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'search_fts%'", 0).filter { table ->
            store.db.query("SELECT * FROM `$table`", null).use { c ->
                var found = false
                while (c.moveToNext()) found = found || (0 until c.columnCount).any { c.getType(it) == android.database.Cursor.FIELD_TYPE_STRING && words in c.getString(it) }
                found
            }
        }
    }

    private suspend fun binAndErase(kind: Kind, id: String) {
        runner.run(Action.Delete(kind, id))
        clock.forward(days = 31)
        tidy.run()
    }

    @Test fun theLinesAboutAnErasedThingLoseItsWords(): Unit = runBlocking {
        val id = runner.run(Action.AddTask("Ring the zebra man")).ids.single()
        runner.run(Action.SetTaskState(id, TaskState.DONE))
        val at = lines().map { it.at to it.by }
        binAndErase(Kind.TASK, id)
        assertEquals(listOf("Added a task", "Done", "Deleted a task"), lines().map { it.did })
        assertEquals(at, lines().take(2).map { it.at to it.by })
        assertEquals(emptyList(), holding("zebra"))
    }

    @Test fun aLineWithoutAColonBecomesThePlainSentenceAndLosesItsWhy(): Unit = runBlocking {
        store.write(By.APP, Action.SetProjectState("p1", ProjectState.ASLEEP), why = "Nothing on zebra since May") {
            did = "Put Zebra book to sleep"; about = Kind.PROJECT to "p1"
            put(Tables.project, Project(id = "p1", title = "Zebra book", state = ProjectState.ASLEEP, stateSince = 0, lastWorkAt = 0, createdAt = 0, updatedAt = 0))
        }
        binAndErase(Kind.PROJECT, "p1")
        val line = lines().first()
        assertEquals("Changed a project's state", line.did)
        assertNull(line.why)
        assertEquals(emptyList(), holding("Zebra"))
    }

    @Test fun aLineAboutAnotherThingThatQuotesItStays(): Unit = runBlocking {
        val id = runner.run(Action.AddNote("zebra crossing photos")).ids.single()
        val task = runner.run(Action.AddTask("Print zebra crossing photos", fromKind = Kind.NOTE, fromId = id), By.APP).ids.single()
        binAndErase(Kind.NOTE, id)
        assertEquals("Added a task: Print zebra crossing photos", lines().single { it.aboutId == task }.did)
        assertNotNull(store.get(Tables.task, task))
    }

    @Test fun aLineThatOnlyChangedTheErasedThingKeepsItsWordsAndLosesItsUndo(): Unit = runBlocking {
        store.write(By.ME, Action.AddProject("Zebra book")) {
            did = "Started Zebra book"; about = Kind.PROJECT to "p1"
            put(Tables.project, Project(id = "p1", title = "Zebra book", stateSince = 0, lastWorkAt = 0, createdAt = 0, updatedAt = 0))
        }
        val note = runner.run(Action.AddNote("stripes", projectId = "p1")).ids.single()
        binAndErase(Kind.PROJECT, "p1")
        val line = lines().single { it.aboutId == note }
        assertEquals("Saved a note", line.did)
        assertEquals(true, "stripes" in line.action)
        assertEquals(Undo.NEVER, line.undo)
    }

    @Test fun aColonInANameLetsNothingOfItThrough(): Unit = runBlocking {
        store.write(By.APP, Action.SetProjectState("p1", ProjectState.ASLEEP)) {
            did = "Put Zebra: a book to sleep"; about = Kind.PROJECT to "p1"
            put(Tables.project, Project(id = "p1", title = "Zebra: a book", state = ProjectState.ASLEEP, stateSince = 0, lastWorkAt = 0, createdAt = 0, updatedAt = 0))
        }
        binAndErase(Kind.PROJECT, "p1")
        assertEquals("Changed a project's state", lines().first().did)
        assertEquals(emptyList(), holding("Zebra"))
    }

    @Test fun questionsAboutAnErasedNoteGoWithItAnsweredOrOpen(): Unit = runBlocking {
        val id = runner.run(Action.AddNote("todo: feed the zebra\ntodo: wash the zebra")).ids.single()
        fromNote.run(id, listOf("todo: feed the zebra", "todo: wash the zebra"))
        assertEquals(2, asks().size)
        runner.run(Action.AnswerAsk(listOf(asks().first().id), yes = false))
        binAndErase(Kind.NOTE, id)
        assertEquals(0, asks().size)
        assertEquals(emptyList(), holding("zebra"))
        assertEquals(2, lines().count { it.did == "Asked whether to add a task" })
        assertEquals(1, lines().count { it.did == "Said no" })
    }

    @Test fun aQuestionWhoseChangesWereLetGoOfStillLosesItsWords(): Unit = runBlocking {
        val id = runner.run(Action.AddNote("todo: feed the zebra")).ids.single()
        fromNote.run(id, listOf("todo: feed the zebra"))
        clock.forward(days = 401); tidy.run()
        binAndErase(Kind.NOTE, id)
        assertEquals(emptyList(), holding("zebra"))
    }

    @Test fun nothingKeepsACopyOfAnErasedPartOfALongNote(): Unit = runBlocking {
        val tail = "the zebra stripes are the last thing I wrote down here"
        val ids = runner.run(Action.AddNote("a".repeat(NOTE_LIMIT - 2) + "\n\n" + tail)).ids
        assertEquals(2, ids.size)
        clock.forward(days = 401); tidy.run()          // only the line that saved the whole still ties the parts together
        binAndErase(Kind.NOTE, ids[1])
        assertEquals(emptyList(), holding("zebra"))
        assertNotNull(store.get(Tables.note, ids[0]))
    }

    @Test fun thePageOfAnErasedNoteGoesUnlessSomethingElseHasIt(): Unit = runBlocking {
        val id = runner.run(Action.AddNote("https://example.com/zebra and https://example.com/horse")).ids.single()
        runner.run(Action.AddNote("again https://example.com/horse"))
        store.quiet {
            many(Tables.page, "SELECT * FROM page").forEach { put(Tables.page, it.copy(title = "About ${it.url}", text = "Read ${it.url}", fetchedAt = now)) }
        }
        binAndErase(Kind.NOTE, id)
        assertEquals(emptyList(), holding("zebra"))
        assertEquals(listOf("https://example.com/horse"), store.db.daoOf(Tables.page).many(RoomRawQuery("SELECT * FROM page")).map { it.url })
    }

    @Test fun aKeptAnswerStays(): Unit = runBlocking {
        val id = runner.run(Action.AddNote("zebra food")).ids.single()
        store.quiet {
            put(Tables.chatTurn, ChatTurn(id = "c1", askedAt = now, question = "food?", answer = "zebra food", sources = listOf(AnswerSource("zebra food", Kind.NOTE, id))))
        }
        binAndErase(Kind.NOTE, id)
        assertEquals("zebra food", store.get(Tables.chatTurn, "c1")!!.answer)
    }

    @Test fun cutOffHalfwayItIsFinishedByTheNextRunAndASecondOneChangesNothing(): Unit = runBlocking {
        val id = runner.run(Action.AddNote("todo: feed the zebra")).ids.single()
        fromNote.run(id, listOf("todo: feed the zebra"))
        runner.run(Action.Delete(Kind.NOTE, id))
        clock.forward(days = 31)
        val sql = store.db.openHelper.writableDatabase
        sql.execSQL("CREATE TRIGGER cut BEFORE DELETE ON note BEGIN SELECT RAISE(ABORT, 'cut off'); END")
        val before = lines()
        assertFails { tidy.run() }
        assertEquals(before, lines())                  // nothing of the row is half done
        assertEquals(1, asks().size)
        sql.execSQL("DROP TRIGGER cut")
        tidy.run()
        assertEquals(emptyList(), holding("zebra"))
        val after = lines()
        tidy.run()
        assertEquals(after, lines())
    }
}
