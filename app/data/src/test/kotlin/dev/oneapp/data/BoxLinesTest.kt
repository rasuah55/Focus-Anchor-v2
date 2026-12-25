package dev.oneapp.data

import dev.oneapp.core.action.Action
import dev.oneapp.core.assistant.DayAsk
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Settings
import dev.oneapp.data.query.SearchBook
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** RO-A1 and RO-A2 on the real store and handlers. Tuesday, 5 January 2027. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BoxLinesTest {
    @get:Rule val folder = TemporaryFolder()

    private val rig by lazy { AssistantRig(folder.root) }
    private val assistant get() = rig.assistant
    private val answers by lazy { Answers(rig.store, SearchBook(rig.store.db, rig.clock), rig.desk, rig.sensitivity) }

    @After fun close() = rig.store.db.close()


    private suspend fun book() = rig.put { put(Tables.project, rig.project("book", "Photo book")) }

    private fun decision(id: String, choice: String, reason: String, at: Long, state: DecisionState = DecisionState.STANDS) =
        Decision(id = id, projectId = "book", choice = choice, reason = reason, decidedAt = at, state = state)

    private fun task(id: String, text: String, dueOn: String?) = Task(id = id, text = text, dueOn = dueOn, createdAt = rig.clock.now(), updatedAt = rig.clock.now())

    private suspend fun turn(state: AnswerState): ChatTurn = rig.store.get(Tables.chatTurn, (state as AnswerState.Shown).turnId)!!

    @Test fun nothingIsDeletedByTypingWithoutAYes() = runBlocking {
        book()
        rig.put { put(Tables.topic, rig.topic("gold", "What moves gold")) }
        val project = assertIs<BoxReply.DeleteProject>(assistant.submit("delete photo book", null))
        assertEquals("book" to "Photo book", project.projectId to project.title)
        val topic = assertIs<BoxReply.Confirm>(assistant.submit("delete gold", null))
        assertEquals(listOf("Delete What moves gold?", "Delete", "Keep it"), listOf(topic.question, topic.yes, topic.no))
        assertEquals(1, rig.live(Tables.project).size)
        assertEquals(1, rig.live(Tables.topic).size)
        // Walking away is not a question that waits.
        assistant.leave(topic.id)
        assertEquals(0, rig.live(Tables.ask).size)
        val again = assertIs<BoxReply.Confirm>(assistant.submit("delete gold", null))
        assertIs<BoxReply.Did>(assistant.confirm(again.id, yes = true))
        assertEquals(0, rig.live(Tables.topic).size)
    }

    @Test fun aDigShowsItsPriceWhereTheSettingsAskForThat() = runBlocking {
        rig.put { put(Tables.topic, rig.topic("gold", "What moves gold")) }
        rig.runner.run(Action.ChangeSetting(Settings.askAboveInr.key, "0"))
        val asked = assertIs<BoxReply.Confirm>(assistant.submit("dig deeper", Kind.TOPIC to "gold"))
        assertTrue(asked.question.startsWith("This costs about ₹"), asked.question)
    }

    @Test fun myDecisionsComeFromTheTableWithAiOffAndOn() = runBlocking {
        book()
        rig.put {
            put(Tables.decision, decision("d1", "Matte paper", "It doesn't glare.", 1_000))
            put(Tables.decision, decision("d2", "Printly", "Cheapest of three.", 2_000))
            put(Tables.decision, decision("d0", "Gloss paper", "Brighter.", 3_000, DecisionState.REPLACED))
        }
        for (key in listOf(null, "sk-test")) {
            rig.key = key
            val turn = turn(answers.answer("what did I decide about this?", Kind.PROJECT to "book", null))
            assertEquals(listOf("d2", "d1", "d0"), turn.sources.map { it.id })
            assertTrue("Why: Cheapest of three." in turn.answer && "Why: It doesn't glare." in turn.answer, turn.answer)
        }
        assertEquals(0, rig.requests())
        val named = turn(answers.answer("what did I decide for the photo book?", null, null))
        assertEquals(3, named.sources.size)
    }

    @Test fun aFollowUpIsAskedWithTheQuestionBeforeIt() = runBlocking {
        rig.key = null
        rig.put { put(Tables.note, rig.note("n1", "Paper for the book should be 170 g matte.")) }
        val first = turn(answers.answer("how heavy is the paper?", null, null))
        val why = turn(answers.answer("why?", null, null, listOf(first.id)))
        assertTrue("170 g" in why.answer, why.answer)
        val fresh = turn(answers.answer("why?", null, null))
        assertTrue("170 g" !in fresh.answer, fresh.answer)
    }

    @Test fun whatIsDueThisWeekByDayWithoutARequest() = runBlocking {
        rig.put {
            put(Tables.task, task("t3", "Post the form", "2027-01-09"))
            put(Tables.task, task("t1", "Pay the rent", "2027-01-05"))
            put(Tables.task, task("t2", "Order paper", "2027-01-06"))
            put(Tables.task, task("t4", "Renew the passport", "2027-02-01"))
        }
        val listed = assertIs<BoxReply.Listed>(assistant.submit("what's due this week", null)).answer
        assertEquals(listOf("t1" to "Today", "t2" to "Tomorrow", "t3" to "Saturday, 9 January"), listed.rows.map { it.id to it.line })
        assertEquals("Due this week", listed.title)
        assertEquals(0, rig.requests())
        assertEquals(listOf("t1"), assertIs<BoxReply.Listed>(assistant.submit("what's due today", null)).answer.rows.map { it.id })
        assertEquals(4, rig.store.dayAnswer(DayAsk.TASKS, 3).rows.size)
    }

    @Test fun pausingWhatIHaveNotReadIsOneLineWithOneUndo() = runBlocking {
        val old = rig.clock.now() - 60 * 86_400_000L
        rig.put {
            for ((id, title) in listOf("gold" to "Gold", "slm" to "Small models", "new" to "New one")) {
                put(Tables.topic, rig.topic(id, title).copy(createdAt = if (id == "new") rig.clock.now() else old))
                put(Tables.finding, Finding(id = "f-$id", kind = FindingKind.entries.first(), title = "x", what = "y", topicId = id, foundAt = old))
            }
        }
        assertEquals(listOf("Gold", "Small models"), assertIs<BoxReply.TooMuch>(assistant.submit("this is too much", null)).unread)
        val before = rig.log().size
        val out = assistant.pauseUnread()
        assertEquals("Paused Gold and Small models", out.line)
        assertEquals(before + 1, rig.log().size)
        assertEquals(2, rig.live(Tables.topic).count { it.state == TopicState.PAUSED })
        rig.runner.run(Action.UndoEntry(out.logId!!))
        assertEquals(0, rig.live(Tables.topic).count { it.state == TopicState.PAUSED })
    }

    @Test fun habitsSubjectsAndMilestonesAreFound() = runBlocking {
        rig.put {
            put(Tables.habit, Habit(id = "h", title = "Sketch daily", createdOn = "2027-01-04"))
            put(Tables.studySubject, StudySubject(id = "s", title = "Sketch anatomy", createdAt = rig.clock.now()))
            put(Tables.milestone, Milestone(id = "m", goalId = "g", title = "Sketch ten pages"))
        }
        val found = SearchBook(rig.store.db, rig.clock).find("sketch")
        assertEquals(setOf("h", "s", "m"), found.map { it.refId }.toSet())
    }

    @Test fun addingAndRemovingByTyping() = runBlocking {
        assertIs<BoxReply.Saved>(assistant.submit("add a task to buy milk", null))
        assertIs<BoxReply.Did>(assistant.submit("remind me tomorrow at 5 call mum", null))
        assertEquals(listOf("call mum"), rig.live(Tables.timer).map { it.label })
        assertIs<BoxReply.Did>(assistant.submit("cancel the reminder", null))
        assertEquals(0, rig.live(Tables.timer).size)
        assertEquals(listOf("buy milk"), rig.live(Tables.task).map { it.text })
        assertNull(assertIs<BoxReply.Go>(assistant.submit("open tasks", null)).thing)
    }
}
