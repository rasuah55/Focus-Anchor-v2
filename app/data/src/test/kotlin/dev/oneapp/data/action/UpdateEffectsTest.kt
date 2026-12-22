package dev.oneapp.data.action

import androidx.room.Room
import androidx.room.RoomRawQuery
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.Decision
import dev.oneapp.core.model.Tables
import dev.oneapp.data.AppDatabase
import dev.oneapp.data.Store
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class UpdateEffectsTest {
    private val clock = TestClock()
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build()
    private val store = Store(db, clock)
    private val runner = ActionRunner(store, listOf(ProjectActions(), TaskActions(), NoteActions(), CommonActions()))
    private val effects = UpdateEffects(store, runner, clock)

    @After fun close() = db.close()

    private suspend fun newProject(): String = runner.run(Action.AddProject("Photo book")).ids.single()

    private suspend fun decisions(): List<Decision> = db.decision().many(RoomRawQuery("SELECT * FROM decision WHERE deletedAt IS NULL"))

    // P3.1, 1: the sample gives an open problem and a finished task, and no decision, step or new task.
    @Test fun theSampleGivesOneProblemAndOneFinishedTaskAndNothingWritten() = runTest {
        val project = newProject()
        runner.run(Action.AddTask("Write the intro", projectId = project))
        runner.run(Action.AddNote("finished the intro, stuck on the chart", projectId = project, id = "n1"))
        val got = effects.applyUpdate("n1")
        assertEquals(listOf("stuck on the chart"), got.openProblems)
        assertEquals(listOf("Write the intro"), got.looksFinished.map { it.text })
        assertEquals(emptyList(), got.outcomes)
        assertEquals(emptyList(), decisions())
        assertNull(store.get(Tables.project, project)?.nextStep)
        assertEquals(1, db.task().many(RoomRawQuery("SELECT * FROM task WHERE deletedAt IS NULL")).size)
    }

    // P3.1, 2: "because" gives the reason, "instead of" gives what was rejected.
    @Test fun aDecisionLineGivesItsChoiceItsRejectedThingAndItsReason() = runTest {
        val project = newProject()
        runner.run(Action.AddNote("going with matte paper instead of gloss because it hides marks", projectId = project, id = "n2"))
        effects.applyUpdate("n2")
        val d = decisions().single()
        assertEquals("matte paper", d.choice)
        assertEquals(listOf("gloss"), d.rejected)
        assertEquals("it hides marks", d.reason)
    }

    // P3.1, 3: running the effects twice on the same note adds one decision.
    @Test fun runningTheEffectsTwiceAddsOneDecision() = runTest {
        val project = newProject()
        runner.run(Action.AddNote("going with matte paper instead of gloss because it hides marks", projectId = project, id = "n3"))
        effects.applyUpdate("n3")
        val second = effects.applyUpdate("n3")
        assertEquals(1, decisions().size)
        assertEquals(emptyList(), second.outcomes)
    }

    @Test fun aNextStepLineWritesTheStepWithoutItsLeadingWords() = runTest {
        val project = newProject()
        runner.run(Action.AddNote("next time: order more clay", projectId = project, id = "n4"))
        effects.applyUpdate("n4")
        assertEquals("order more clay", store.get(Tables.project, project)?.nextStep)
    }

    // Limits: a note over two days old is never acted on.
    @Test fun aNoteOverTwoDaysOldWritesNothing() = runTest {
        val project = newProject()
        runner.run(Action.AddNote("going with matte paper instead of gloss because it hides marks", projectId = project, id = "n5"))
        clock.forward(days = 3)
        val got = effects.applyUpdate("n5")
        assertTrue(got.outcomes.isEmpty())
        assertEquals(emptyList(), decisions())
    }
}
