package dev.oneapp.data.action

import androidx.room.Room
import androidx.room.RoomRawQuery
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.Ids
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.at
import dev.oneapp.core.model.*
import dev.oneapp.core.study.Fsrs
import dev.oneapp.core.study.Memory
import dev.oneapp.data.AppDatabase
import dev.oneapp.data.Store
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StudyWorkTest {
    private val clock = TestClock("2026-12-22T10:00")
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build()
    private val store = Store(db, clock)
    private val runner = ActionRunner(store, listOf(StudyWork(), GrowthActions(), CommonActions()))

    @After fun close() = db.close()

    private suspend fun <T : KeptRow> rows(table: Table<T>) = store.db.daoOf(table).many(RoomRawQuery("SELECT * FROM ${table.name}"))

    private suspend fun subject(title: String = "Trade figures"): String = runner.run(Action.AddStudy(title)).ids.single()

    /** A card as the night step would have made it; the study actions are what is tested here. */
    private suspend fun seedCard(
        subjectId: String, id: String = "card-1", state: CardState = CardState.NEW, reps: Int = 0,
        stability: Double = 0.0, difficulty: Double = 0.0, lastReviewAt: Long? = null,
    ): String {
        store.write(By.ME, Action.AddStudy("Seed")) {
            did = "Added a study question"
            put(Tables.studyCard, StudyCard(
                id = id, subjectId = subjectId, question = "How much did India export?", answer = "1,045 tonnes",
                choices = listOf("1,045 tonnes", "980 tonnes", "1,200 tonnes", "76 tonnes"), state = state, stability = stability,
                difficulty = difficulty, dueAt = clock.now(), lastReviewAt = lastReviewAt, reps = reps,
            ))
        }
        return id
    }

    private suspend fun card(id: String) = store.get(Tables.studyCard, id)!!
    private suspend fun activeReviews(cardId: String) = rows(Tables.studyReview).filter { it.cardId == cardId && it.deletedAt == null }

    // ---- Answers (H3.1)

    @Test fun goodUndoneThenEasyLeavesOneReviewAsIfOnlyEasyWasAnswered() = runTest {
        val c = seedCard(subject())
        val good = runner.run(Action.AnswerCard(c, 3))
        runner.run(Action.UndoEntry(good.logId!!))
        runner.run(Action.AnswerCard(c, 4))
        assertEquals(listOf(4), activeReviews(c).map { it.rating })
        assertEquals(8.2956, card(c).stability, 1e-9)
        assertEquals(1, card(c).reps)
        assertEquals(CardState.REVIEW, card(c).state)
    }

    @Test fun firstGoodOnANewCardGivesStabilityDifficultyAndTheDayAfterTwo() = runTest {
        val c = seedCard(subject())
        runner.run(Action.AnswerCard(c, 3))
        val after = card(c)
        assertEquals(2.3065, after.stability, 1e-9)
        assertEquals(2.1181, after.difficulty, 0.001)
        assertEquals(clock.at(LocalDate.of(2026, 12, 24), LocalTime.MIDNIGHT), after.dueAt)
        assertEquals(clock.now(), after.lastReviewAt)
        assertEquals(0, after.lapses)
    }

    @Test fun aSecondAnswerWithinTwoSecondsChangesNothing() = runTest {
        val c = seedCard(subject())
        runner.run(Action.AnswerCard(c, 3))
        val before = card(c)
        val again = runner.run(Action.AnswerCard(c, 4))
        assertNull(again.logId)
        assertEquals(listOf(3), activeReviews(c).map { it.rating })
        assertEquals(before, card(c))
    }

    @Test fun aClockSetBackDoesNotLockTheCard() = runTest {
        val c = seedCard(subject())
        runner.run(Action.AnswerCard(c, 3))
        clock.set("2026-12-21T10:00")
        runner.run(Action.AnswerCard(c, 4))
        assertEquals(2, activeReviews(c).size)
    }

    @Test fun anAnswerAfterTheTwoSecondsCounts() = runTest {
        val c = seedCard(subject())
        runner.run(Action.AnswerCard(c, 3))
        clock.forward(minutes = 1)
        runner.run(Action.AnswerCard(c, 4))
        assertEquals(listOf(3, 4), activeReviews(c).sortedBy { it.at }.map { it.rating })
    }

    @Test fun goodUndoneThenGoodAgainIsOneGood() = runTest {
        val c = seedCard(subject())
        val first = runner.run(Action.AnswerCard(c, 3))
        runner.run(Action.UndoEntry(first.logId!!))
        runner.run(Action.AnswerCard(c, 3))
        assertEquals(listOf(3), activeReviews(c).map { it.rating })
        assertEquals(2.3065, card(c).stability, 1e-9)
    }

    @Test fun aLapseFromReviewIsRelearningAndCountsOnce() = runTest {
        val start = clock.now() - DAY_MS
        val c = seedCard(subject(), state = CardState.REVIEW, reps = 3, stability = 10.0, difficulty = 5.0, lastReviewAt = start)
        clock.forward(days = 1)
        runner.run(Action.AnswerCard(c, 1))
        assertEquals(CardState.RELEARNING, card(c).state)
        assertEquals(1, card(c).lapses)
        assertEquals(4, card(c).reps)
    }

    @Test fun aMissWhileNotInReviewIsLearningAndCountsNoLapse() = runTest {
        val c = seedCard(subject(), state = CardState.RELEARNING, reps = 4, stability = 1.0, difficulty = 6.0, lastReviewAt = clock.now() - DAY_MS)
        clock.forward(days = 1)
        runner.run(Action.AnswerCard(c, 1))
        assertEquals(CardState.LEARNING, card(c).state)
        assertEquals(0, card(c).lapses)
    }

    @Test fun daysAreCalendarDaysOfTheAppZone() = runTest {
        // 23:50 on 22 December and 00:10 on 23 December are one calendar day apart, not 20 minutes.
        val lastAt = clock.at(LocalDate.of(2026, 12, 22), LocalTime.of(23, 50))
        val c = seedCard(subject(), state = CardState.REVIEW, reps = 2, stability = 10.0, difficulty = 5.0, lastReviewAt = lastAt)
        clock.set("2026-12-23T00:10")
        runner.run(Action.AnswerCard(c, 3))
        assertEquals(Fsrs.next(Memory(10.0, 5.0), 3, 1).s, card(c).stability, 1e-9)
    }

    @Test fun aCardInTheBinIsNotAnsweredAndARatingOutsideFourIsRefused() = runTest {
        val s = subject()
        val c = seedCard(s)
        store.write(By.ME, Action.AddStudy("bin")) { did = "Binned a question"; bin(Tables.studyCard, card(c)) }
        assertFailsWith<CantDo> { runner.run(Action.AnswerCard(c, 3)) }
        val d = seedCard(s, id = "card-2")
        assertFailsWith<CantDo> { runner.run(Action.AnswerCard(d, 0)) }
        assertFailsWith<CantDo> { runner.run(Action.AnswerCard(d, 5)) }
        assertEquals(0, activeReviews(d).size)
    }

    // ---- Subjects

    @Test fun aSubjectNeedsAWordAndAKnownHome() = runTest {
        assertFailsWith<CantDo> { runner.run(Action.AddStudy("  ")) }
        assertFailsWith<CantDo> { runner.run(Action.AddStudy("Trade", forKind = Kind.PROJECT, forId = "nope")) }
        assertFailsWith<CantDo> { runner.run(Action.AddStudy("Trade", forKind = Kind.PROJECT, forId = null)) }
        val home = Ids.new()
        store.write(By.ME, Action.AddStudy("Project")) { did = "Started a project"; put(Tables.project, Project(id = home, title = "Export", stateSince = 0, lastWorkAt = 0, createdAt = 0, updatedAt = 0)) }
        val id = runner.run(Action.AddStudy("Trade", forKind = Kind.PROJECT, forId = home)).ids.single()
        assertEquals(home, store.get(Tables.studySubject, id)!!.forId)
    }

    @Test fun aSubjectAsksOneToTenADay() = runTest {
        val s = subject()
        assertEquals(3, store.get(Tables.studySubject, s)!!.perDay)
        assertFailsWith<CantDo> { runner.run(Action.EditStudy(s, perDay = 0)) }
        assertFailsWith<CantDo> { runner.run(Action.EditStudy(s, perDay = 11)) }
        runner.run(Action.EditStudy(s, perDay = 10))
        assertEquals(10, store.get(Tables.studySubject, s)!!.perDay)
    }

    @Test fun editingASubjectCanBeUndone() = runTest {
        val s = subject("Trade")
        val out = runner.run(Action.EditStudy(s, title = "Trade figures", on = false, remindAt = "18:00"))
        val now = store.get(Tables.studySubject, s)!!
        assertEquals("Trade figures", now.title)
        assertEquals(false, now.on)
        assertEquals("18:00", now.remindAt)
        runner.run(Action.UndoEntry(out.logId!!))
        val back = store.get(Tables.studySubject, s)!!
        assertEquals("Trade", back.title)
        assertEquals(true, back.on)
        assertNull(back.remindAt)
    }

    @Test fun aSubjectEditThatChangesNothingLogsNothing() = runTest {
        val s = subject()
        val same = runner.run(Action.EditStudy(s, title = store.get(Tables.studySubject, s)!!.title))
        assertNull(same.logId)
    }
}
