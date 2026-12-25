package dev.oneapp.data.query

import androidx.room.Room
import androidx.room.RoomRawQuery
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.core.Ids
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.at
import dev.oneapp.core.model.*
import dev.oneapp.data.AppDatabase
import dev.oneapp.data.Store
import dev.oneapp.data.action.ActionRunner
import dev.oneapp.data.action.CommonActions
import dev.oneapp.data.action.GrowthActions
import dev.oneapp.data.action.StudyWork
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GrowthQueriesTest {
    private val clock = TestClock("2026-12-22T10:00")
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build()
    private val store = Store(db, clock)
    private val runner = ActionRunner(store, listOf(StudyWork(), GrowthActions(), CommonActions()))
    private val queries = db.growthQueries()

    @After fun close() = db.close()

    private suspend fun <T : KeptRow> rows(table: Table<T>) = store.db.daoOf(table).many(RoomRawQuery("SELECT * FROM ${table.name}"))

    private suspend fun seed(did: String, block: suspend Store.Tx.() -> Unit) = store.write(By.ME, Action.AddStudy(did)) { this.did = did; block() }

    private suspend fun subject(perDay: Int = 3): String {
        val id = runner.run(Action.AddStudy("Trade figures")).ids.single()
        if (perDay != 3) runner.run(Action.EditStudy(id, perDay = perDay))
        return id
    }

    /** A card as the night step makes it. dueAt is when it is asked; a NEW card is asked as soon as it's made. */
    private suspend fun card(subjectId: String, id: String, dueAt: Long, state: CardState = CardState.REVIEW, fromKind: Kind? = null, fromId: String? = null): String {
        seed("Added a study question") {
            put(Tables.studyCard, StudyCard(id = id, subjectId = subjectId, question = "How much $id?", answer = "1,045 tonnes",
                choices = listOf("1,045 tonnes", "980 tonnes", "1,200 tonnes", "76 tonnes"), state = state, fromKind = fromKind, fromId = fromId,
                dueAt = dueAt, reps = if (state == CardState.NEW) 0 else 1, stability = 5.0, difficulty = 5.0))
        }
        return id
    }

    private suspend fun answer(cardId: String, at: Long): String {
        val id = Ids.new()
        seed("Answered a study question") { put(Tables.studyReview, StudyReview(id = id, cardId = cardId, at = at, rating = 3)) }
        return id
    }

    private suspend fun questions(): List<QuestionRow> = queries.dueQuestions(clock.now()).first()
    private suspend fun answersSince(days: Long = 28): List<AnswerRow> = queries.answers(clock.now() - days * 86_400_000L).first()
    private fun today(cards: List<QuestionRow>, answers: List<AnswerRow>) = pickToday(cards, answers, clock.now(), clock.zone())

    // ---- Today's questions (H3.1)

    @Test fun threeAPerDayWithFiveDueAndOneAnsweredTodayAsksTwoOldestDueFirst() = runTest {
        val s = subject(perDay = 3)
        val due = (1..5).map { card(s, "due-$it", dueAt = clock.at(LocalDate.of(2026, 12, 20 + (it % 2)), LocalTime.of(8, 0)) + it) }
        val answeredToday = card(s, "answered", dueAt = clock.now() + 86_400_000L)
        answer(answeredToday, clock.at(LocalDate.of(2026, 12, 22), LocalTime.of(9, 0)))
        val picked = today(questions(), answersSince())
        assertEquals(2, picked.size)
        assertEquals(listOf("due-2", "due-4"), picked.map { it.cardId })
        assertTrue(picked.all { it.cardId in due })
    }

    @Test fun aBinnedAnswerDoesNotCountTowardTheDay() = runTest {
        val s = subject(perDay = 3)
        val c = card(s, "one", dueAt = clock.now() - 1)
        val r = answer(c, clock.now() - 1_000)
        store.write(By.ME, Action.AddStudy("bin")) { did = "Took back an answer"; bin(Tables.studyReview, rows(Tables.studyReview).single { it.id == r }) }
        for (i in 2..4) card(s, "due-$i", dueAt = clock.now() - i.toLong())
        assertEquals(3, today(questions(), answersSince()).size)
    }

    @Test fun notThisOneAfterAnAnswerAsksNoExtraQuestion() = runTest {
        val s = subject(perDay = 3)
        for (i in 1..5) card(s, "due-$i", dueAt = clock.now() - 10 + i)
        answer("due-1", clock.now() - 1_000)
        store.write(By.ME, Action.AddStudy("bin")) { did = "Binned a question"; bin(Tables.studyCard, rows(Tables.studyCard).single { it.id == "due-1" }) }
        assertEquals(listOf("due-2", "due-3"), queries.today(clock.now(), clock.zone()).first().map { it.cardId })
    }

    @Test fun aQuestionCarriesWhatItWasMadeFrom() = runTest {
        val s = subject()
        seed("Added a note") { put(Tables.note, Note(id = "n", text = "1,045 tonnes", createdAt = 42, updatedAt = 42)) }
        card(s, "q", dueAt = clock.now() - 1, fromKind = Kind.NOTE, fromId = "n")
        val q = questions().single()
        assertEquals(Kind.NOTE to "n", q.fromKind to q.fromId)
        assertEquals(42L, q.fromAt)
        assertNull(q.fromTitle)
    }

    @Test fun newCardsComeAfterDueOnes() = runTest {
        val s = subject(perDay = 3)
        card(s, "new", dueAt = clock.now() - 10, state = CardState.NEW)
        card(s, "old-due", dueAt = clock.now() - 100)
        assertEquals(listOf("old-due", "new"), today(questions(), answersSince()).map { it.cardId })
    }

    @Test fun cardsNotYetDueWaitAndSuspendedOrOffAreNotAsked() = runTest {
        val s = subject()
        card(s, "later", dueAt = clock.now() + 1)
        card(s, "held", dueAt = clock.now() - 1, state = CardState.SUSPENDED)
        card(s, "ready", dueAt = clock.now() - 1)
        assertEquals(listOf("ready"), today(questions(), answersSince()).map { it.cardId })
        runner.run(Action.EditStudy(s, on = false))
        assertEquals(emptyList(), today(questions(), answersSince()))
    }

    @Test fun aCardWhoseSourceIsGoneIsNotAsked() = runTest {
        val s = subject()
        card(s, "from-nothing-there", dueAt = clock.now() - 1, fromKind = Kind.NOTE, fromId = "no-such-note")
        card(s, "no-source", dueAt = clock.now() - 1)
        assertEquals(listOf("no-source"), today(questions(), answersSince()).map { it.cardId })
    }

    @Test fun questionsShowFromTheUsualTimeOfStudy() = runTest {
        val s = subject(perDay = 3)
        val c = card(s, "q", dueAt = clock.at(LocalDate.of(2026, 12, 20), LocalTime.of(6, 0)))
        for (t in listOf(LocalTime.of(19, 0), LocalTime.of(19, 30), LocalTime.of(20, 0), LocalTime.of(9, 0), LocalTime.of(18, 0)))
            answer(c, clock.at(LocalDate.of(2026, 12, 20), t))
        clock.set("2026-12-22T17:00")
        assertEquals(emptyList(), today(questions(), answersSince()))
        clock.set("2026-12-22T18:00")
        assertEquals(listOf("q"), today(questions(), answersSince()).map { it.cardId })
    }

    // ---- Goals (H1.1)

    @Test fun threeOfFiveMilestonesShowAsDone() = runTest {
        val g = runner.run(Action.AddGoal("Print the photo book", milestones = listOf("Pick", "Order", "Print", "Post", "Thank"))).ids.single()
        val ms = rows(Tables.milestone).filter { it.goalId == g }.sortedBy { it.position }
        for (m in ms.take(3)) runner.run(Action.TickMilestone(m.id, done = true))
        store.write(By.ME, Action.AddGoal("bin")) { did = "Binned a milestone"; bin(Tables.milestone, ms[4]) }
        val row = queries.goals().first().single { it.id == g }
        assertEquals(4, row.total)
        assertEquals(3, row.done)
        store.write(By.ME, Action.AddGoal("bin")) { did = "Binned a milestone"; bin(Tables.milestone, ms[3]) }
        assertEquals(3, queries.goals().first().single { it.id == g }.total)
    }

    @Test fun aProjectUnderOneGoalShowsOnlyThere() = runTest {
        val a = runner.run(Action.AddGoal("A")).ids.single()
        val b = runner.run(Action.AddGoal("B")).ids.single()
        val p = Ids.new()
        store.write(By.ME, Action.AddGoal("p")) { did = "Started Photo book"; put(Tables.project, Project(id = p, title = "Photo book", stateSince = 0, lastWorkAt = 0, createdAt = 0, updatedAt = 0)) }
        runner.run(Action.PutUnderGoal(a, Kind.PROJECT, p))
        runner.run(Action.PutUnderGoal(b, Kind.PROJECT, p))
        assertEquals(emptyList(), queries.under(a).first())
        val under = queries.under(b).first()
        assertEquals(listOf(UnderRow(Kind.PROJECT, p, "Photo book", null)), under)
    }

    @Test fun keepLeavesAGoalActiveAndPutAwayIsReached() = runTest {
        val g = runner.run(Action.AddGoal("Photo book")).ids.single()
        assertEquals(GoalState.ACTIVE, queries.goal(g).first()!!.state)
        runner.run(Action.EditGoal(g, state = GoalState.REACHED))
        assertEquals(GoalState.REACHED, queries.goal(g).first()!!.state)
        assertEquals(GoalState.REACHED, queries.goals().first().single().state)
    }

    // ---- Habits (H2.1)

    private suspend fun habit(createdOn: String = "2026-01-01", goal: String? = null): String {
        val id = Ids.new()
        seed("Added a habit: Walk") { put(Tables.habit, Habit(id = id, title = "Walk", times = 4, windowDays = 7, createdOn = createdOn)) }
        if (goal != null) runner.run(Action.PutUnderGoal(goal, Kind.HABIT, id))
        return id
    }

    private suspend fun nowOf(id: String) = queries.habits("2026-11-19").first().single { it.id == id }.now(LocalDate.of(2026, 12, 22))

    @Test fun noTicksIsZeroOfFourAndDue() = runTest {
        val h = habit()
        val now = nowOf(h)
        assertEquals(0, now.done); assertEquals(4, now.need); assertTrue(now.dueToday); assertEquals(0, now.strength)
    }

    @Test fun fourTicksOfFourAreOnTrack() = runTest {
        val h = habit()
        for (d in listOf("2026-12-16", "2026-12-18", "2026-12-20", "2026-12-22")) runner.run(Action.TickHabit(h, d, done = true))
        val now = nowOf(h)
        assertEquals(4, now.done); assertEquals(4, now.need); assertTrue(!now.dueToday); assertEquals(69, now.strength)
    }

    @Test fun threeOfFourIsDueUntilTodayIsTicked() = runTest {
        val h = habit()
        for (d in listOf("2026-12-17", "2026-12-19", "2026-12-21")) runner.run(Action.TickHabit(h, d, done = true))
        assertEquals(50, nowOf(h).strength)
        assertTrue(nowOf(h).dueToday)
        runner.run(Action.TickHabit(h, "2026-12-22", done = true))
        assertTrue(!nowOf(h).dueToday)
        assertEquals(76, nowOf(h).strength)
    }

    @Test fun aBreakHoldsDaysAndMissingThemBreaksNothing() = runTest {
        val h = habit()
        runner.run(Action.TickHabit(h, "2026-12-16", done = true))
        runner.run(Action.TickHabit(h, "2026-12-17", done = true))
        runner.run(Action.BreakHabit(h, "2026-12-18", "2026-12-21"))
        val now = nowOf(h)
        assertEquals(2, now.need); assertTrue(!now.dueToday); assertEquals(42, now.strength)
    }

    @Test fun anUndoneTickAndAnUndoneBreakDoNotCount() = runTest {
        val h = habit()
        val tick = runner.run(Action.TickHabit(h, "2026-12-22", done = true))
        runner.run(Action.UndoEntry(tick.logId!!))
        assertEquals(0, nowOf(h).done)
        val brk = runner.run(Action.BreakHabit(h, "2026-12-18", "2026-12-21"))
        assertEquals(2, nowOf(h).need)
        runner.run(Action.UndoEntry(brk.logId!!))
        assertNull(nowOf(h).onBreakUntil)
        assertEquals(4, nowOf(h).need)
    }

    @Test fun aBinnedGoalIsNotCarriedAndUndoBringsItBack() = runTest {
        val g = runner.run(Action.AddGoal("Fit")).ids.single()
        val h = habit(goal = g)
        val gone = store.write(By.ME, Action.AddGoal("bin")) { did = "Deleted a goal"; bin(Tables.goal, rows(Tables.goal).single()) }
        assertNull(queries.habits("2026-11-18").first().single { it.id == h }.goalId)
        store.undo(gone!!)
        assertEquals(g, queries.habits("2026-11-18").first().single { it.id == h }.goalId)
    }

    @Test fun aHabitUnderAGoalCarriesItsGoal() = runTest {
        val g = runner.run(Action.AddGoal("Fit")).ids.single()
        val h = habit(goal = g)
        assertEquals(g, queries.habits("2026-11-19").first().single { it.id == h }.goalId)
    }

    @Test fun whatHasEndedIsNotOfferedForAGoal() = runTest {
        val g = runner.run(Action.AddGoal("Photo book")).ids.single()
        seed("Projects and topics") {
            ProjectState.entries.forEach { put(Tables.project, Project(id = "p$it", title = "p$it", state = it, stateSince = 0, lastWorkAt = 0, createdAt = 0, updatedAt = 0)) }
            TopicState.entries.forEach { put(Tables.topic, Topic(id = "t$it", kind = TopicKind.INTEREST, title = "t$it", sentence = "s", state = it, stateSince = 0, createdAt = 0, updatedAt = 0)) }
            OppState.entries.forEach {
                put(Tables.finding, Finding(id = "o$it", kind = FindingKind.OPPORTUNITY, title = "o$it", what = "", foundAt = 0))
                put(Tables.opportunity, Opportunity(id = "o$it", oppKind = OppKind.FUNDING, state = it))
            }
        }
        assertEquals(
            setOf("pACTIVE", "pASLEEP", "tPLANNED", "tACTIVE", "tPAUSED", "oNEW", "oINTERESTED", "oIN_PROGRESS"),
            queries.forGoal(g).first().map { it.id }.toSet(),
        )
    }
}
