package dev.oneapp.data.action

import androidx.room.Room
import androidx.room.RoomRawQuery
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.ai.FoundDecision
import dev.oneapp.core.model.Decision
import dev.oneapp.core.model.NoteOrigin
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

    @Test fun aDecisionIUndidDoesNotComeBack() = runTest {
        val project = newProject()
        runner.run(Action.AddNote("going with matte paper", projectId = project, id = "u1"))
        val written = effects.applyUpdate("u1").outcomes.single()
        store.undo(written.logId!!)
        effects.applyUpdate("u1")
        assertEquals(emptyList(), decisions())
    }

    @Test fun whatTheAiFindsReplacesTheRulesDecision() = runTest {
        val project = newProject()
        runner.run(Action.AddNote("going with matte", projectId = project, id = "a1"))
        effects.applyUpdate("a1")
        effects.applyUpdate("a1", FoundDecision("Matte paper", listOf("gloss"), "it hides marks"))
        assertEquals("Matte paper", decisions().single().choice)
    }

    @Test fun aStepIWroteLaterStays() = runTest {
        val project = newProject()
        runner.run(Action.AddNote("next: order clay", projectId = project, id = "s1"))
        clock.forward(minutes = 5)
        runner.run(Action.SetNextStep(project, "paint the rail"))
        effects.applyUpdate("s1")
        assertEquals("paint the rail", store.get(Tables.project, project)?.nextStep)
    }

    @Test fun aSavedFindingSetsNothingOff() = runTest {
        val project = newProject()
        runner.run(Action.AddNote("going with matte paper", projectId = project, origin = NoteOrigin.FINDING, id = "f1"))
        assertTrue(effects.applyUpdate("f1").outcomes.isEmpty())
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

    @Test fun aNextStepITookBackStaysAwayWhenTheNoteIsFiledAgain() = runTest {
        val project = newProject()
        runner.run(Action.AddNote("next time: order more clay", projectId = project, id = "n1"))
        val written = effects.applyUpdate("n1").outcomes.single()
        runner.run(Action.UndoEntry(written.logId!!))
        assertEquals(emptyList(), effects.applyUpdate("n1").outcomes)
        assertNull(store.get(Tables.project, project)?.nextStep)

        // A note written after that says it again: that is news.
        clock.forward(minutes = 5)
        runner.run(Action.AddNote("next time: order more clay", projectId = project, id = "n2"))
        effects.applyUpdate("n2")
        assertEquals("order more clay", store.get(Tables.project, project)?.nextStep)
    }

    @Test fun aDecisionWithNoChoiceFromTheAiIsNoDecision() = runTest {
        val project = newProject()
        runner.run(Action.AddNote("talked about paper", projectId = project, id = "n1"))
        effects.applyUpdate("n1", FoundDecision("  ", emptyList(), null))
        assertEquals(emptyList(), decisions())
    }
}
