package dev.oneapp.data.action

import dev.oneapp.core.Ids
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.research.Corrections
import dev.oneapp.core.settings.Settings
import dev.oneapp.data.Store
import dev.oneapp.data.memoryStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OpportunityActionsTest {
    private val clock = TestClock()
    private val store: Store = memoryStore(clock)
    private val runner = ActionRunner(store, listOf(OpportunityActions()))

    @After fun close() = store.db.close()

    /** An opportunity is a finding of kind OPPORTUNITY with its own row, the same id. */
    private suspend fun offer(id: String, title: String, topicId: String? = null, kind: OppKind = OppKind.FUNDING, needs: List<Need> = emptyList()) {
        store.quiet {
            put(Tables.finding, Finding(id = id, kind = FindingKind.OPPORTUNITY, title = title, what = "A fund for small projects.", topicId = topicId,
                foundAt = now, deadline = "2027-02-01"))
            put(Tables.opportunity, Opportunity(id = id, oppKind = kind, deadline = "2027-02-01", needs = needs))
        }
    }

    private suspend fun tasksOf(findingId: String) = store.get(Tables.task, Ids.from("opptask|$findingId"))

    @Test fun interestedAloneMakesOneTaskWithItsStepsAndDeadline() = runTest {
        offer("f1", "Small Grants Fund", needs = listOf(Need("Writing sample"), Need("Budget note")))
        val out = runner.run(Action.SetOpportunity("f1", OppState.INTERESTED))
        val task = assertNotNull(store.get(Tables.task, Ids.from("opptask|f1")))
        assertEquals("Apply for Small Grants Fund", task.text)
        assertEquals("2027-02-01", task.dueOn)
        assertEquals(By.APP, task.by)
        assertEquals(2, store.db.task().many(androidx.room.RoomRawQuery("SELECT * FROM task WHERE parentId = ? AND deletedAt IS NULL") { it.bindText(1, task.id) }).size)
        assertEquals(OppState.INTERESTED, store.get(Tables.opportunity, "f1")?.state)
        assertEquals("Interested in Small Grants Fund", out.line)
    }

    @Test fun undoneAndTappedAgainStillMeansOneTask() = runTest {
        offer("f1", "Small Grants Fund", needs = listOf(Need("Writing sample")))
        val first = runner.run(Action.SetOpportunity("f1", OppState.INTERESTED))
        assertTrue(store.undo(first.logId!!).full)
        assertNull(store.get(Tables.task, Ids.from("opptask|f1")))
        runner.run(Action.SetOpportunity("f1", OppState.INTERESTED))
        val rows = store.db.task().many(androidx.room.RoomRawQuery("SELECT * FROM task WHERE fromId = ? AND deletedAt IS NULL") { it.bindText(1, "f1") })
        assertEquals(2, rows.size)
        assertEquals(1, rows.count { it.parentId == null })
    }

    @Test fun undoRestoresTheStateBeforeTheTap() = runTest {
        offer("f1", "Small Grants Fund")
        val out = runner.run(Action.SetOpportunity("f1", OppState.INTERESTED))
        store.undo(out.logId!!)
        assertEquals(OppState.NEW, store.get(Tables.opportunity, "f1")?.state)
    }

    @Test fun askModeAsksInsteadOfMakingATask() = runTest {
        store.write(By.ME, Action.ChangeSetting(Settings.aloneTasks.key, "ask")) { did = "Changed a setting"; put(Tables.setting, SettingRow(Settings.aloneTasks.key, Settings.aloneTasks.write("ask"))) }
        offer("f1", "Small Grants Fund")
        runner.run(Action.SetOpportunity("f1", OppState.INTERESTED))
        assertNull(tasksOf("f1"))
        val asks = store.db.ask().many(androidx.room.RoomRawQuery("SELECT * FROM ask WHERE kind = 'ADD_TASK'"))
        assertEquals(1, asks.size)
    }

    @Test fun notForMeDropsAnOpenTaskButNotAStartedOne() = runTest {
        offer("f1", "Small Grants Fund", needs = listOf(Need("Writing sample")))
        offer("f2", "Other Fund")
        runner.run(Action.SetOpportunity("f1", OppState.INTERESTED))
        runner.run(Action.SetOpportunity("f2", OppState.INTERESTED))
        store.write(By.ME, Action.AddProject("Started")) { did = "Started a task"; put(Tables.task, store.get(Tables.task, Ids.from("opptask|f2"))!!.copy(state = TaskState.STARTED)) }
        runner.run(Action.SetOpportunity("f1", OppState.NOT_FOR_ME), why = "Just not for me")
        runner.run(Action.SetOpportunity("f2", OppState.NOT_FOR_ME), why = "Just not for me")
        assertNull(store.get(Tables.task, Ids.from("opptask|f1")))
        assertEquals(TaskState.STARTED, store.get(Tables.task, Ids.from("opptask|f2"))?.state)
    }

    @Test fun twoCantGoesInOneTopicAskOnceForOnlyOnline() = runTest {
        store.write(By.ME, Action.AddProject("Photo book")) { did = "Started a topic"; put(Tables.topic, Topic(id = "t1", kind = TopicKind.OPPORTUNITY, title = "Photo book", sentence = "Photo book grants", stateSince = 0, createdAt = 0, updatedAt = 0)) }
        offer("f1", "Photo fund, in person", topicId = "t1")
        offer("f2", "Photo grant, on site", topicId = "t1")
        runner.run(Action.SetOpportunity("f1", OppState.NOT_FOR_ME), why = "Can't go")
        assertEquals(0, store.db.ask().many(androidx.room.RoomRawQuery("SELECT * FROM ask WHERE kind = 'KEEP_TOPIC'")).size)
        runner.run(Action.SetOpportunity("f2", OppState.NOT_FOR_ME), why = "Can't go")
        runner.run(Action.SetOpportunity("f1", OppState.NOT_FOR_ME), why = "Can't go")
        val asks = store.db.ask().many(androidx.room.RoomRawQuery("SELECT * FROM ask WHERE kind = 'KEEP_TOPIC'"))
        assertEquals(1, asks.size)
        assertEquals("Photo book grants, only online", asks.single().why)
    }

    @Test fun aProfileLineIsAddedToOnceAndUndoRestoresIt() = runTest {
        val writing = runner.run(Action.SetProfile("skills", "Skills", "writing"))
        assertEquals("Saved to your profile: Skills", writing.line)
        val first = runner.run(Action.SetProfile("skills", "Skills", "+Kotlin"))
        assertEquals("writing, Kotlin", store.get(Tables.profileFact, Ids.from("profile|skills"))?.value)
        val again = runner.run(Action.SetProfile("skills", "Skills", "+Kotlin"))
        assertEquals("writing, Kotlin", store.get(Tables.profileFact, Ids.from("profile|skills"))?.value)
        assertNull(again.logId)
        store.undo(first.logId!!)
        assertEquals("writing", store.get(Tables.profileFact, Ids.from("profile|skills"))?.value)
    }

    @Test fun aLineBroughtInFromAFileIsAddedToNotDoubled() = runTest {
        store.write(By.ME, Action.BackUp) {
            did = "Brought in 1 profile line"
            put(Tables.profileFact, ProfileFact(id = "brought", key = "skills", label = "Skills", value = "writing", updatedAt = now))
        }
        assertEquals(listOf("brought"), runner.run(Action.SetProfile("skills", "Skills", "+Kotlin")).ids)
        assertEquals("writing, Kotlin", store.get(Tables.profileFact, "brought")?.value)
    }

    @Test fun anEmptyValueRemovesTheLine() = runTest {
        runner.run(Action.SetProfile("city", "City", "Pune"))
        val out = runner.run(Action.SetProfile("city", "City", ""))
        assertEquals("Removed from City", out.line)
        assertNull(store.get(Tables.profileFact, Ids.from("profile|city")))
        assertNotNull(store.any(Tables.profileFact, Ids.from("profile|city"))?.deletedAt)
    }

    @Test fun aKeyOutsideMyProfileAndAPersonalLineAreRefused() = runTest {
        assertEquals("That isn't part of your profile.",
            assertFailsWith<CantDo> { runner.run(Action.SetProfile("zodiac", "Sign", "Leo")) }.message)
        assertEquals("Leave that out: no names, addresses or numbers.",
            assertFailsWith<CantDo> { runner.run(Action.SetProfile("skills", "Skills", "reach me at a@b.com")) }.message)
        assertEquals("Leave that out: no names, addresses or numbers.",
            assertFailsWith<CantDo> { runner.run(Action.SetProfile("skills", "Skills", "call 9876543210")) }.message)
    }

    @Test fun aReadOneDueInFiveDaysIsUrgentAndADeclinedOneIsNot() = runTest {
        offer("f1", "Small Grants Fund")
        offer("f2", "Other Fund")
        store.quiet { put(Tables.finding, get(Tables.finding, "f1")!!.copy(openedAt = now)) }
        runner.run(Action.SetOpportunity("f2", OppState.NOT_FOR_ME), why = "Just not for me")
        assertEquals(listOf("f1"), store.db.opportunityQueries().urgent("2027-01-27", "2027-02-03").first())
    }

    private suspend fun photoTopic(id: String = "t1") = store.write(By.ME, Action.AddProject("Photo book")) {
        did = "Started a topic"
        put(Tables.topic, Topic(id = id, kind = TopicKind.OPPORTUNITY, title = "Photo book", sentence = "Photo book grants", stateSince = 0, createdAt = 0, updatedAt = 0))
    }

    private suspend fun asksToChange() = store.db.ask().many(androidx.room.RoomRawQuery("SELECT * FROM ask WHERE kind = 'KEEP_TOPIC'"))

    @Test fun aReasonThatWasTakenBackDoesNotCount() = runTest {
        photoTopic()
        offer("f1", "Photo fund", topicId = "t1")
        offer("f2", "Photo grant", topicId = "t1")
        val first = runner.run(Action.SetOpportunity("f1", OppState.NOT_FOR_ME), why = "Can't go")
        store.undo(first.logId!!)
        runner.run(Action.SetOpportunity("f2", OppState.NOT_FOR_ME), why = "Can't go")
        assertEquals(0, asksToChange().size)
    }

    @Test fun theWordBothTitlesShareIsAskedAsWritten() = runTest {
        photoTopic()
        offer("f1", "Galleries fund", topicId = "t1")
        offer("f2", "Grant for Galleries", topicId = "t1")
        runner.run(Action.SetOpportunity("f1", OppState.NOT_FOR_ME), why = "Wrong subject")
        runner.run(Action.SetOpportunity("f2", OppState.NOT_FOR_ME), why = "Wrong subject")
        assertEquals("Photo book grants, less about galleries", asksToChange().single().why)
    }

    @Test fun everyChangeItSuggestsIsReadWithoutAi() = runTest {
        for (reason in listOf("Wrong subject", "Can't go", "Pays too little", "Not my level")) {
            photoTopic(reason)
            offer("1 $reason", "Senior fund for galleries", topicId = reason)
            offer("2 $reason", "Senior grant for galleries", topicId = reason)
            for (n in 1..2) runner.run(Action.SetOpportunity("$n $reason", OppState.NOT_FOR_ME), why = reason)
        }
        val changes = asksToChange().map { RowJson.decodeFromString(Action.serializer(), it.action) as Action.CorrectTopic }
        assertEquals(4, changes.size)
        for (it in changes) assertNotNull(Corrections.read(it.sentence, TopicPlan(), "Photo book", LocalDateTime.parse("2027-01-04T08:00")), it.sentence)
    }

    @Test fun aProfileLineHoldsAtMostTwoHundredLetters() = runTest {
        runner.run(Action.SetProfile("skills", "Skills", "a".repeat(150)))
        assertEquals("That's more than 200 letters.",
            assertFailsWith<CantDo> { runner.run(Action.SetProfile("skills", "Skills", "+" + "b".repeat(60))) }.message)
        assertEquals("a".repeat(150), store.get(Tables.profileFact, Ids.from("profile|skills"))?.value)
    }

    private suspend fun task(id: String) = store.get(Tables.task, Ids.from("opptask|$id"))
    private suspend fun allTasks(id: String) = store.db.task().many(androidx.room.RoomRawQuery("SELECT * FROM task WHERE fromId = ? AND deletedAt IS NULL") { it.bindText(1, id) })
    private val whole = ActionRunner(store, listOf(OpportunityActions(), TaskActions(), FindingActions()))

    @Test fun doneTicksItsTaskWithItsStepsAndUndoOpensThemAgain() = runTest {
        offer("f1", "Small Grants Fund", needs = listOf(Need("Writing sample"), Need("Budget note")))
        whole.run(Action.SetOpportunity("f1", OppState.INTERESTED))
        clock.forward(minutes = 1)
        val done = whole.run(Action.SetOpportunity("f1", OppState.DONE))
        assertEquals(3, allTasks("f1").size)
        assertTrue(allTasks("f1").all { it.state == TaskState.DONE })
        assertEquals(OppState.DONE, store.get(Tables.opportunity, "f1")?.state)
        assertTrue(store.undo(done.logId!!).full)
        assertTrue(allTasks("f1").all { it.state == TaskState.OPEN })
        assertEquals(OppState.INTERESTED, store.get(Tables.opportunity, "f1")?.state)
    }

    @Test fun closingDropsAnUntouchedTaskAndSaysSo() = runTest {
        offer("f1", "Small Grants Fund", needs = listOf(Need("Writing sample")))
        whole.run(Action.SetOpportunity("f1", OppState.INTERESTED))
        val out = whole.run(Action.SetOpportunity("f1", OppState.CLOSED))
        assertEquals("Closed: Small Grants Fund. Its task is gone.", out.line)
        assertTrue(allTasks("f1").isEmpty())
        assertTrue(store.undo(out.logId!!).full)
        assertEquals(2, allTasks("f1").size)
    }

    @Test fun closingKeepsATaskITouched() = runTest {
        offer("f1", "Small Grants Fund")
        whole.run(Action.SetOpportunity("f1", OppState.INTERESTED))
        clock.forward(minutes = 1)
        whole.run(Action.EditTask(task("f1")!!.id, doOn = "2027-01-20"))
        assertEquals("Closed: Small Grants Fund", whole.run(Action.SetOpportunity("f1", OppState.CLOSED)).line)
        assertNotNull(task("f1"))
    }

    @Test fun tickingTheLastOfItsTasksSaysImOnIt() = runTest {
        offer("f1", "Small Grants Fund", needs = listOf(Need("Writing sample"), Need("Budget note")))
        whole.run(Action.SetOpportunity("f1", OppState.INTERESTED))
        val steps = allTasks("f1").filter { it.parentId != null }
        whole.run(Action.SetTaskState(steps[0].id, TaskState.DONE))
        assertEquals(OppState.INTERESTED, store.get(Tables.opportunity, "f1")?.state)
        val last = whole.run(Action.SetTaskState(steps[1].id, TaskState.DONE))
        assertEquals(TaskState.DONE, task("f1")?.state)
        assertEquals(OppState.IN_PROGRESS, store.get(Tables.opportunity, "f1")?.state)
        assertTrue(store.db.ask().many(androidx.room.RoomRawQuery("SELECT * FROM ask")).isEmpty())
        store.undo(last.logId!!)
        assertEquals(OppState.INTERESTED, store.get(Tables.opportunity, "f1")?.state)
    }

    @Test fun dontShowThisAgainIsNotForMeWithNoQuestionAndBringingItBackShowsItAgain() = runTest {
        offer("f1", "Small Grants Fund")
        whole.run(Action.SetOpportunity("f1", OppState.INTERESTED))
        val out = whole.run(Action.DismissFinding("f1"))
        assertEquals(OppState.NOT_FOR_ME, store.get(Tables.opportunity, "f1")?.state)
        assertNull(task("f1"))
        assertTrue(store.db.ask().many(androidx.room.RoomRawQuery("SELECT * FROM ask")).isEmpty())
        store.undo(out.logId!!)
        assertEquals(OppState.INTERESTED, store.get(Tables.opportunity, "f1")?.state)
        assertNotNull(task("f1"))
        whole.run(Action.DismissFinding("f1"))
        whole.run(Action.SetOpportunity("f1", OppState.NEW))
        assertEquals(FindingState.READ, store.get(Tables.finding, "f1")?.state)
    }
}
