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
class GrowthActionsTest {
    private val clock = TestClock("2026-12-22T10:00")
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build()
    private val store = Store(db, clock)
    private val runner = ActionRunner(store, listOf(GrowthActions(), CommonActions()))

    @After fun close() = db.close()

    private suspend fun <T : KeptRow> rows(table: Table<T>) = store.db.daoOf(table).many(RoomRawQuery("SELECT * FROM ${table.name}"))

    private suspend fun project(id: String, title: String) = store.write(By.ME, Action.AddProject(title)) {
        did = "Started $title"; put(Tables.project, Project(id = id, title = title, stateSince = 0, lastWorkAt = 0, createdAt = 0, updatedAt = 0))
    }

    private suspend fun goal(title: String, milestones: List<String> = emptyList()): String = runner.run(Action.AddGoal(title, milestones = milestones)).ids.single()

    private suspend fun habit(title: String = "Walk", goal: String? = null, project: String? = null, times: Int = 4, windowDays: Int = 7, remindAt: String? = null): String =
        runner.run(Action.AddHabit(title, times = times, windowDays = windowDays, remindAt = remindAt, goalId = goal, projectId = project)).ids.single()

    private suspend fun activeUnder(fromId: String) = rows(Tables.link).filter { it.fromId == fromId && it.role == LinkRole.UNDER && it.deletedAt == null }

    // ---- Goals (H1.1)

    @Test fun aGoalHoldsItsMilestonesInOrder() = runTest {
        val g = goal("Print the photo book", listOf("Pick photos", "Order", "Print", "Post", "Thank"))
        val ms = rows(Tables.milestone).filter { it.goalId == g }.sortedBy { it.position }
        assertEquals(listOf("Pick photos", "Order", "Print", "Post", "Thank"), ms.map { it.title })
        assertEquals(listOf(0, 1, 2, 3, 4), ms.map { it.position })
        for (m in ms.take(3)) runner.run(Action.TickMilestone(m.id, done = true))
        assertEquals(3, rows(Tables.milestone).count { it.goalId == g && it.doneAt != null })
    }

    @Test fun aMilestoneAddedLateGoesLast() = runTest {
        val g = goal("Photo book", listOf("One", "Two"))
        runner.run(Action.AddMilestone(g, "Three"))
        val last = rows(Tables.milestone).single { it.goalId == g && it.title == "Three" }
        assertEquals(2, last.position)
    }

    @Test fun aProjectGoesUnderOneGoalOnly() = runTest {
        project("p1", "Photo book")
        val a = goal("A"); val b = goal("B")
        runner.run(Action.PutUnderGoal(a, Kind.PROJECT, "p1"))
        val out = runner.run(Action.PutUnderGoal(b, Kind.PROJECT, "p1"))
        assertEquals("Put Photo book under B", out.line)
        val active = activeUnder("p1")
        assertEquals(listOf(b), active.map { it.toId })
        assertEquals(LinkState.ACTIVE, active.single().state)
        assertEquals(Kind.GOAL, active.single().toKind)
        runner.run(Action.UndoEntry(out.logId!!))
        assertEquals(listOf(a), activeUnder("p1").map { it.toId })
    }

    @Test fun puttingSomethingOutTakesItOff() = runTest {
        project("p1", "Photo book")
        val g = goal("A")
        runner.run(Action.PutUnderGoal(g, Kind.PROJECT, "p1"))
        val out = runner.run(Action.PutUnderGoal(g, Kind.PROJECT, "p1", on = false))
        assertEquals("Took Photo book out of A", out.line)
        assertEquals(0, activeUnder("p1").size)
    }

    @Test fun keepLeavesAGoalActiveAndPutAwayReachesIt() = runTest {
        val g = goal("Photo book")
        runner.run(Action.EditGoal(g, state = GoalState.ACTIVE))
        assertEquals(GoalState.ACTIVE, store.get(Tables.goal, g)!!.state)
        val out = runner.run(Action.EditGoal(g, state = GoalState.REACHED))
        assertEquals(GoalState.REACHED, store.get(Tables.goal, g)!!.state)
        runner.run(Action.UndoEntry(out.logId!!))
        assertEquals(GoalState.ACTIVE, store.get(Tables.goal, g)!!.state)
    }

    @Test fun deletingAGoalKeepsWhatWasUnderIt() = runTest {
        project("p1", "Photo book")
        val g = goal("A")
        runner.run(Action.PutUnderGoal(g, Kind.PROJECT, "p1"))
        runner.run(Action.Delete(Kind.GOAL, g))
        assertNull(store.get(Tables.goal, g))
        val link = assertNotNull(store.get(Tables.link, linkId("p1", g, LinkRole.UNDER)))
        assertEquals(LinkState.ACTIVE, link.state)
    }

    @Test fun ticksOnAMilestoneAreOneChange() = runTest {
        val g = goal("A", listOf("One"))
        val m = rows(Tables.milestone).single { it.goalId == g }
        val first = runner.run(Action.TickMilestone(m.id, done = true))
        assertEquals("Done: One", first.line)
        val again = runner.run(Action.TickMilestone(m.id, done = true))
        assertNull(again.logId)
        val untick = runner.run(Action.TickMilestone(m.id, done = false))
        assertEquals("Not done yet: One", untick.line)
        assertNull(store.get(Tables.milestone, m.id)!!.doneAt)
        runner.run(Action.UndoEntry(untick.logId!!))
        assertNotNull(store.get(Tables.milestone, m.id)!!.doneAt)
    }

    @Test fun aTopicAndAFindingCanGoUnderAGoal() = runTest {
        val g = goal("A")
        store.write(By.ME, Action.PlanTopic("gold", TopicKind.INTEREST)) {
            did = "Started gold"; put(Tables.topic, Topic(id = "t1", kind = TopicKind.INTEREST, title = "Gold", sentence = "gold", stateSince = 0, createdAt = 0, updatedAt = 0))
        }
        store.quiet { put(Tables.finding, Finding(id = "f1", kind = FindingKind.OPPORTUNITY, title = "Fellowship", what = "A fellowship opens.", foundAt = 0)) }
        runner.run(Action.PutUnderGoal(g, Kind.TOPIC, "t1"))
        runner.run(Action.PutUnderGoal(g, Kind.FINDING, "f1"))
        assertEquals(listOf(g), activeUnder("t1").map { it.toId })
        assertEquals(listOf(g), activeUnder("f1").map { it.toId })
        assertFailsWith<CantDo> { runner.run(Action.PutUnderGoal(g, Kind.TASK, "x")) }
    }

    @Test fun aGoalNeedsAWord() = runTest {
        assertFailsWith<CantDo> { runner.run(Action.AddGoal("   ")) }
    }

    @Test fun otherAreasAreLeftToTheirHandlers() = runTest {
        assertNull(GrowthActions().run(Action.AddNote("x"), Ctx(store, By.ME, null)))
        assertNull(GrowthActions().run(Action.AddStudy("Gold"), Ctx(store, By.ME, null)))
    }

    // ---- Habits (H2.1)

    @Test fun tickUntickTickMakesOneRow() = runTest {
        val h = habit()
        runner.run(Action.TickHabit(h, "2026-12-22", done = true))
        runner.run(Action.TickHabit(h, "2026-12-22", done = false))
        runner.run(Action.TickHabit(h, "2026-12-22", done = true))
        val days = rows(Tables.habitDay).filter { it.habitId == h }
        assertEquals(1, days.size)
        assertEquals("$h:2026-12-22", days.single().id)
        assertNull(days.single().deletedAt)
    }

    @Test fun tickingTheSameDayTwiceChangesNothingTheSecondTime() = runTest {
        val h = habit()
        runner.run(Action.TickHabit(h, "2026-12-20", done = true))
        val again = runner.run(Action.TickHabit(h, "2026-12-20", done = true))
        assertNull(again.logId)
        assertEquals(1, rows(Tables.habitDay).count { it.habitId == h })
    }

    @Test fun aMissedDayLeavesNoRowAndBreaksNothing() = runTest {
        val h = habit()
        runner.run(Action.TickHabit(h, "2026-12-16", done = true))
        runner.run(Action.TickHabit(h, "2026-12-18", done = true))
        runner.run(Action.TickHabit(h, "2026-12-22", done = true))
        assertEquals(listOf("2026-12-16", "2026-12-18", "2026-12-22"), rows(Tables.habitDay).filter { it.habitId == h }.map { it.day }.sorted())
    }

    @Test fun todayAndTheSevenDaysBeforeOnly() = runTest {
        val h = habit()
        runner.run(Action.TickHabit(h, "2026-12-15", done = true))
        val eightBack = assertFailsWith<CantDo> { runner.run(Action.TickHabit(h, "2026-12-14", done = true)) }
        assertEquals("You can tick today and the 7 days before.", eightBack.message)
        assertFailsWith<CantDo> { runner.run(Action.TickHabit(h, "2026-12-23", done = true)) }
        assertEquals(1, rows(Tables.habitDay).count { it.habitId == h })
    }

    @Test fun theLastMinuteOfTheDayCountsAsThatDay() = runTest {
        clock.set("2026-12-22T23:59")
        val h = habit()
        runner.run(Action.TickHabit(h, "2026-12-22", done = true))
        assertFailsWith<CantDo> { runner.run(Action.TickHabit(h, "2026-12-23", done = true)) }
    }

    @Test fun windowAcrossNewYearCountsDaysOfTheRightYear() = runTest {
        clock.set("2027-01-03T09:00")
        val h = habit()
        runner.run(Action.TickHabit(h, "2026-12-27", done = true))
        runner.run(Action.TickHabit(h, "2027-01-02", done = true))
        assertFailsWith<CantDo> { runner.run(Action.TickHabit(h, "2026-12-26", done = true)) }
        assertEquals(setOf("$h:2026-12-27", "$h:2027-01-02"), rows(Tables.habitDay).filter { it.habitId == h }.map { it.id }.toSet())
    }

    @Test fun undoTakesATickBackAndATickAfterUndoIsStillOneRow() = runTest {
        val h = habit()
        val out = runner.run(Action.TickHabit(h, "2026-12-21", done = true))
        runner.run(Action.UndoEntry(out.logId!!))
        assertNull(store.get(Tables.habitDay, "$h:2026-12-21"))
        runner.run(Action.TickHabit(h, "2026-12-21", done = true))
        assertEquals(1, rows(Tables.habitDay).count { it.habitId == h && it.deletedAt == null })
    }

    @Test fun breakRunsFromDayToDayAndUndoTakesItBack() = runTest {
        val h = habit()
        val out = runner.run(Action.BreakHabit(h, "2026-12-22", "2026-12-25"))
        assertEquals("Break until 25 December", out.line)
        val br = rows(Tables.habitBreak).single { it.habitId == h }
        assertEquals("2026-12-22", br.fromDay)
        assertEquals("2026-12-25", br.untilDay)
        runner.run(Action.UndoEntry(out.logId!!))
        assertNull(store.get(Tables.habitBreak, br.id))
    }

    @Test fun aBreakCannotEndBeforeItStarts() = runTest {
        val h = habit()
        assertFailsWith<CantDo> { runner.run(Action.BreakHabit(h, "2026-12-25", "2026-12-22")) }
    }

    @Test fun habitLimitsAreOneToThirtyDaysAndOneUpToTheWindow() = runTest {
        assertFailsWith<CantDo> { habit(times = 5, windowDays = 4) }
        assertFailsWith<CantDo> { habit(windowDays = 31) }
        assertFailsWith<CantDo> { habit(times = 0) }
        habit(times = 1, windowDays = 1)
        habit(times = 30, windowDays = 30)
    }

    @Test fun editingChangesTheHabitAtOnceAndUndoBringsBackTheOldOne() = runTest {
        val h = habit(remindAt = "09:00")
        val out = runner.run(Action.EditHabit(h, times = 2, remindAt = ""))
        val changed = store.get(Tables.habit, h)!!
        assertEquals(2, changed.times)
        assertNull(changed.remindAt)
        runner.run(Action.UndoEntry(out.logId!!))
        val back = store.get(Tables.habit, h)!!
        assertEquals(4, back.times)
        assertEquals("09:00", back.remindAt)
    }

    @Test fun aHabitUnderAGoalAndAProjectKeepsBothButOneGoalOnly() = runTest {
        project("p1", "Photo book")
        val a = goal("A"); val b = goal("B")
        val h = habit(goal = a, project = "p1")
        assertEquals(listOf(a), activeUnder(h).filter { it.toKind == Kind.GOAL }.map { it.toId })
        assertEquals(listOf("p1"), activeUnder(h).filter { it.toKind == Kind.PROJECT }.map { it.toId })
        runner.run(Action.PutUnderGoal(b, Kind.HABIT, h))
        assertEquals(listOf(b), activeUnder(h).filter { it.toKind == Kind.GOAL }.map { it.toId })
        assertEquals(2, activeUnder(h).size)
    }

    @Test fun deletingAHabitKeepsItsDaysForUndo() = runTest {
        val h = habit()
        runner.run(Action.TickHabit(h, "2026-12-21", done = true))
        val out = runner.run(Action.Delete(Kind.HABIT, h))
        assertNull(store.get(Tables.habit, h))
        runner.run(Action.UndoEntry(out.logId!!))
        assertNotNull(store.get(Tables.habit, h))
        assertNotNull(store.get(Tables.habitDay, "$h:2026-12-21"))
    }

    @Test fun theSameThingAskedTwiceALittleLaterCountsOnce() = runTest {
        project("p1", "Photo book")
        val g = goal("A")
        val h = habit()
        runner.run(Action.PutUnderGoal(g, Kind.PROJECT, "p1"))
        runner.run(Action.BreakHabit(h, "2026-12-22", "2026-12-25"))
        clock.forward(minutes = 5)
        assertNull(runner.run(Action.PutUnderGoal(g, Kind.PROJECT, "p1")).logId)
        assertNull(runner.run(Action.BreakHabit(h, "2026-12-22", "2026-12-25")).logId)
        assertEquals(1, rows(Tables.habitBreak).size)
    }

    @Test fun aRenamedMilestoneKeepsItsTickAndUndoBringsTheWordsBack() = runTest {
        val g = goal("Photo book", listOf("Pik"))
        val id = rows(Tables.milestone).single().id
        runner.run(Action.TickMilestone(id, done = true))
        val out = runner.run(Action.EditMilestone(id, "Pick"))
        assertEquals("Changed a milestone", out.line)
        val renamed = rows(Tables.milestone).single()
        assertEquals("Pick", renamed.title); assertNotNull(renamed.doneAt)
        runner.run(Action.UndoEntry(out.logId!!))
        assertEquals("Pik", rows(Tables.milestone).single().title)
        assertNotNull(rows(Tables.milestone).single().doneAt)
    }

    @Test fun aMilestoneRenamedTwiceIsStillOneAndNeedsATitle() = runTest {
        goal("Photo book", listOf("One"))
        val id = rows(Tables.milestone).single().id
        runner.run(Action.EditMilestone(id, "Two")); runner.run(Action.EditMilestone(id, "Two"))
        assertEquals(listOf("Two"), rows(Tables.milestone).map { it.title })
        assertFailsWith<CantDo> { runner.run(Action.EditMilestone(id, " ")) }
        assertFailsWith<CantDo> { runner.run(Action.EditMilestone("none", "x")) }
        assertEquals("Two", rows(Tables.milestone).single().title)
    }

    @Test fun takingOutTwiceAndUndoingPutsItBackOnce() = runTest {
        val g = goal("Photo book")
        val h = habit()
        runner.run(Action.PutUnderGoal(g, Kind.HABIT, h))
        val out = runner.run(Action.PutUnderGoal(g, Kind.HABIT, h, on = false))
        runner.run(Action.PutUnderGoal(g, Kind.HABIT, h, on = false))
        assertEquals(0, activeUnder(h).size)
        runner.run(Action.UndoEntry(out.logId!!))
        assertEquals(1, activeUnder(h).size)
    }
}
