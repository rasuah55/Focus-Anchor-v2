package dev.oneapp.data.action

import androidx.room.Room
import androidx.room.RoomRawQuery
import androidx.test.core.app.ApplicationProvider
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProjectActionsTest {
    private val clock = TestClock()
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build()
    private val store = Store(db, clock)
    private val runner = ActionRunner(store, listOf(ProjectActions(), CommonActions()))

    @After fun close() = db.close()

    private suspend fun projects(): List<Project> = db.project().many(RoomRawQuery("SELECT * FROM project"))

    // P1.1, 1: a name is trimmed, and the same name in any case is not added twice.
    @Test fun aNameIsTrimmedAndNotAddedTwice() = runTest {
        runner.run(Action.AddProject("  Photo book "))
        assertFailsWith<CantDo> { runner.run(Action.AddProject("photo book")) }.also {
            assertEquals("You already have a project called Photo book.", it.message)
        }
        assertEquals(listOf("Photo book"), projects().map { it.title })
    }

    @Test fun anAddedProjectStartsWithItsPurposeAndWorkTime() = runTest {
        val made = runner.run(Action.AddProject("Photo book", purpose = "Sell prints", asleep = true))
        val p = assertNotNull(store.get(Tables.project, made.ids.single()))
        assertEquals("Started Photo book", made.line)
        assertEquals("Sell prints", p.purpose)
        assertEquals(ProjectState.ASLEEP, p.state)
        assertEquals(clock.now(), p.lastWorkAt)
    }

    @Test fun theSameOutsideThingTwiceAddsNothing() = runTest {
        val first = runner.run(Action.AddProject("Photo book", outsideKey = "fa:1"))
        val again = runner.run(Action.AddProject("Photo book", outsideKey = "fa:1"))
        assertEquals(first.ids, again.ids)
        assertNull(again.logId)
        assertEquals(1, projects().size)
    }

    // P1.3, 2: a changed purpose is kept with what it was, the new one and the reason.
    @Test fun aChangedPurposeIsKeptWithItsReason() = runTest {
        val id = runner.run(Action.AddProject("Balcony garden", purpose = "A")).ids.single()
        runner.run(Action.EditProject(id, purpose = "B", purposeReason = "R"))
        assertEquals("B", store.get(Tables.project, id)!!.purpose)
        val changes = db.projectChange().many(RoomRawQuery("SELECT * FROM project_change"))
        val change = changes.single()
        assertEquals(ChangeKind.PURPOSE, change.what)
        assertEquals("A", change.before)
        assertEquals("B", change.after)
        assertEquals("R", change.reason)
        assertEquals(id, change.projectId)
    }

    @Test fun replacingTwiceMakesOneNewDecision() = runTest {
        val id = runner.run(Action.AddProject("Photo book")).ids.single()
        val old = runner.run(Action.AddDecision(id, choice = "Printly")).ids.single()
        val replace = Action.EditDecision(old, choice = "Blurb", state = DecisionState.REPLACED)
        val first = runner.run(replace)
        val again = runner.run(replace)
        assertNull(again.logId)
        assertEquals(first.ids, again.ids)
        assertEquals(2, db.decision().many(RoomRawQuery("SELECT * FROM decision")).size)
    }

    @Test fun nextStepIsSetAndEmptied() = runTest {
        val id = runner.run(Action.AddProject("Photo book")).ids.single()
        val set = runner.run(Action.SetNextStep(id, "order paper"))
        assertEquals("Next step for Photo book: order paper", set.line)
        assertEquals("order paper", store.get(Tables.project, id)!!.nextStep)
        assertNull(runner.run(Action.SetNextStep(id, "order paper")).logId)
        runner.run(Action.SetNextStep(id, ""))
        assertNull(store.get(Tables.project, id)!!.nextStep)
    }

    // P2.2, 1: no reason given, so what it leans on is worked out from the choice.
    @Test fun aDecisionNeedsWhatWasChosenAndLeansOnWhatItNames() = runTest {
        val id = runner.run(Action.AddProject("Photo book")).ids.single()
        val made = runner.run(Action.AddDecision(id, choice = "Printly")).ids.single()
        val decision = assertNotNull(store.get(Tables.decision, made))
        assertNull(decision.reason)
        assertEquals(listOf("Printly"), decision.leansOn)
        assertEquals(DecisionState.STANDS, decision.state)
        assertFailsWith<CantDo> { runner.run(Action.AddDecision(id, choice = "")) }.also {
            assertEquals("Write what you chose.", it.message)
        }
    }

    // P2.2, 2: replacing keeps the old decision and makes a new standing one; withdrawing only marks it.
    @Test fun replacingKeepsTheOldOneAndWithdrawingMarksIt() = runTest {
        val projectId = runner.run(Action.AddProject("Photo book")).ids.single()
        val old = runner.run(Action.AddDecision(projectId, choice = "Printly")).ids.single()

        val replaced = runner.run(Action.EditDecision(old, choice = "Blurb", state = DecisionState.REPLACED))
        val newId = replaced.ids.first()
        val fresh = assertNotNull(store.get(Tables.decision, newId))
        assertEquals("Blurb", fresh.choice)
        assertEquals(DecisionState.STANDS, fresh.state)
        assertEquals(projectId, fresh.projectId)
        val kept = assertNotNull(store.get(Tables.decision, old))
        assertEquals(DecisionState.REPLACED, kept.state)
        assertEquals(newId, kept.replacedById)
        assertEquals("Printly", kept.choice)

        val other = runner.run(Action.AddDecision(projectId, choice = "Clay pots")).ids.single()
        runner.run(Action.EditDecision(other, state = DecisionState.WITHDRAWN))
        assertEquals(DecisionState.WITHDRAWN, store.get(Tables.decision, other)!!.state)
        assertEquals(3, db.decision().many(RoomRawQuery("SELECT * FROM decision")).size)
    }

    @Test fun aProjectFromSomethingSensitiveIsTaggedInTheSameWrite() = runTest {
        store.write(By.ME, Action.BackUp) {
            did = "Set up a test"
            put(Tables.topic, Topic(id = "t1", kind = TopicKind.OPPORTUNITY, title = "Grants", sentence = "grants", stateSince = now, sensitive = true, createdAt = now, updatedAt = now))
            put(Tables.finding, Finding(id = "f1", kind = FindingKind.OPPORTUNITY, title = "A grant", what = "A grant.", foundAt = now, topicId = "t1"))
        }
        val made = runner.run(Action.AddProject("Tax papers", madeFromKind = Kind.FINDING, madeFromId = "f1"))
        assertEquals("Started Tax papers. Sensitive, like the opportunity.", made.line)
        assertEquals(true, assertNotNull(store.get(Tables.project, made.ids.single())).sensitive)
        runner.run(Action.UndoEntry(assertNotNull(made.logId)))
        assertEquals(emptyList(), projects().filter { it.deletedAt == null })
    }
}
