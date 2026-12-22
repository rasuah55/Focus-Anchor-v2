package dev.oneapp.core.tasks

import dev.oneapp.core.model.Energy
import dev.oneapp.core.model.ProjectState
import dev.oneapp.core.model.TaskState
import org.junit.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NextTest {
    // Monday 4 January 2027
    private val today: LocalDate = LocalDate.parse("2027-01-04")
    private val photo = NextProject("photo", "Photo book", ProjectState.ACTIVE, null, null, 0)
    private val balcony = NextProject("balcony", "Balcony garden", ProjectState.ACTIVE, "Measure the ledge", today, 1L)

    private fun task(
        id: String, text: String, projectId: String? = null, state: TaskState = TaskState.OPEN, doOn: String? = null, dueOn: String? = null,
        startedOn: String? = null, minutes: Int? = null, energy: Energy? = null, parentId: String? = null, position: Int = 0, at: Long = 0,
    ) = NextTask(
        id, text, projectId, parentId, position, state, doOn?.let(LocalDate::parse), dueOn?.let(LocalDate::parse), minutes, energy,
        startedOn?.let(LocalDate::parse), LocalDate.parse("2027-01-01"), at,
    )

    private fun reasonOf(t: NextTask): String = Next.list(listOf(t), emptyList(), today, 7).shown.single().reason

    @Test fun soonStartedAndOneNextPerProject() {
        val list = Next.list(
            listOf(
                task("send", "Send the form", dueOn = "2027-01-05"),
                task("order", "Order paper", projectId = "photo", state = TaskState.STARTED, startedOn = "2027-01-03"),
            ),
            listOf(photo), today, 7,
        )
        assertEquals(listOf("Due tomorrow", "Started yesterday"), list.shown.map { it.reason })
        assertEquals(listOf("Send the form", "Order paper"), list.shown.map { it.text })
    }

    @Test fun sleepingProjectShowsOnlyDatedTasksInTheWindow() {
        val shelf = NextProject("shelf", "Shelf", ProjectState.ASLEEP, null, null, 0)
        val list = Next.list(
            listOf(task("fix", "Fix the shelf", projectId = "shelf", dueOn = "2027-01-09"), task("sand", "Sand the shelf", projectId = "shelf")),
            listOf(shelf), today, 7,
        )
        assertEquals(listOf("fix"), list.shown.map { it.key })
        assertTrue(list.more.none { it.key == "sand" })
    }

    @Test fun writtenNextStepShowsAsItsOwnRow() {
        val list = Next.list(emptyList(), listOf(balcony), today, 7)
        assertEquals(listOf("Measure the ledge" to "Next in Balcony garden"), list.shown.map { it.text to it.reason })
        assertEquals("step:balcony", list.shown.single().key)
    }

    @Test fun manyLooseTasksShowOneRowAndTheRestAsMore() {
        val loose = (1..25).map { task("t$it", "Loose $it", at = it.toLong()) }
        val list = Next.list(loose, emptyList(), today, 7)
        assertEquals(1, list.shown.size)
        assertEquals(24, list.more.size)
    }

    @Test fun openSubStepShowsInsteadOfItsParent() {
        val list = Next.list(
            listOf(
                task("pack", "Pack the boxes"),
                task("tape", "Tape", parentId = "pack", position = 1),
                task("label", "Label", parentId = "pack", position = 0),
            ),
            emptyList(), today, 7,
        )
        assertEquals(listOf("label"), (list.shown + list.more).map { it.key })
    }

    @Test fun soonComesBeforeStartedAndAPutOffTaskStandsLastByDate() {
        val list = Next.list(
            listOf(
                task("started", "Started", state = TaskState.STARTED, startedOn = "2027-01-04"),
                task("soon", "Soon", dueOn = "2027-01-11"),
                task("later", "Later", doOn = "2027-01-20", dueOn = "2027-01-05"),
                task("sooner", "Sooner", doOn = "2027-01-08"),
                task("loose", "Loose"), task("loose2", "Loose two"),
            ),
            emptyList(), today, 7,
        )
        assertEquals(listOf("soon", "started"), list.shown.take(2).map { it.key })
        assertEquals(listOf("sooner", "later"), list.more.takeLast(2).map { it.key })
    }

    @Test fun aSubStepKeepsItsParentsDeadline() {
        val list = Next.list(
            listOf(task("form", "Send the form", dueOn = "2027-01-05"), task("fill", "Fill it in", parentId = "form")),
            emptyList(), today, 7,
        )
        assertEquals(listOf("fill" to "Due tomorrow"), list.shown.map { it.key to it.reason })
    }

    @Test fun aPutOffNextStepDoesNotComeBackAsASentence() {
        val list = Next.list(listOf(task("m", "Measure the ledge", projectId = "balcony", doOn = "2027-01-09")), listOf(balcony), today, 7)
        assertTrue(list.shown.isEmpty())
        assertEquals(listOf("m"), list.more.map { it.key })
    }

    @Test fun reasonWording() {
        assertEquals("Due today", reasonOf(task("a", "a", dueOn = "2027-01-04")))
        assertEquals("Due tomorrow", reasonOf(task("a", "a", dueOn = "2027-01-05")))
        assertEquals("Due on Friday", reasonOf(task("a", "a", dueOn = "2027-01-08")))
        assertEquals("Due on 18 January", reasonOf(task("a", "a", dueOn = "2027-01-18")))
        assertEquals("From yesterday", reasonOf(task("a", "a", dueOn = "2027-01-03")))
        assertEquals("From Tuesday", reasonOf(task("a", "a", dueOn = "2026-12-29")))
        assertEquals("From last week", reasonOf(task("a", "a", dueOn = "2026-12-28")))
        assertEquals("From 20 December", reasonOf(task("a", "a", dueOn = "2026-12-20")))
        assertEquals("Planned for today", reasonOf(task("a", "a", doOn = "2027-01-04")))
        assertEquals("Started today", reasonOf(task("a", "a", state = TaskState.STARTED, startedOn = "2027-01-04")))
        assertEquals("Started on Friday", reasonOf(task("a", "a", state = TaskState.STARTED, startedOn = "2027-01-01")))
        assertEquals("Started on 12 December", reasonOf(task("a", "a", state = TaskState.STARTED, startedOn = "2026-12-12")))
        assertEquals("Next on your list", reasonOf(task("a", "a")))
    }

    @Test fun pickGivesTheFirstThenTheStepWhenTimeIsShort() {
        val list = Next.list(
            listOf(
                task("form", "Send the form", dueOn = "2027-01-05", minutes = 60),
                task("paper", "Buy paper", projectId = "photo", minutes = 10),
            ),
            listOf(NextProject("photo", "Photo book", ProjectState.ACTIVE, "Buy paper", today, 0)), today, 7,
        )
        val all = list.shown + list.more
        assertEquals("form", Next.pick(all, null, null, emptySet())!!.key)
        val short = Next.pick(all, 15, null, emptySet())!!
        assertEquals("paper", short.key)
        assertEquals("Next in Photo book", short.reason)
    }

    @Test fun sixItemsGiveSixPicksThenNothing() {
        val six = (1..6).map { task("t$it", "Task $it", at = it.toLong()) }
        val list = Next.list(six, emptyList(), today, 7)
        val all = list.shown + list.more
        var skipped = emptySet<String>()
        val picks = mutableListOf<String>()
        repeat(6) {
            val p = Next.pick(all, null, null, skipped)!!
            picks += p.key
            skipped = skipped + p.key
        }
        assertEquals(6, picks.toSet().size)
        assertNull(Next.pick(all, null, null, skipped))
    }

    @Test fun energyChipsFilterAndBoost() {
        val a = Item("a", null, null, "A", "r", 5.0, null, null, Energy.MEDIUM, 0)
        val b = Item("b", null, null, "B", "r", 3.0, null, null, Energy.HIGH, 0)
        val c = Item("c", null, null, "C", "r", 9.0, null, null, Energy.LOW, 0)
        assertEquals("c", Next.pick(listOf(a, b, c), null, Energy.LOW, emptySet())!!.key)
        assertEquals("b", Next.pick(listOf(a, b), null, Energy.HIGH, emptySet())!!.key)
        assertEquals("a", Next.pick(listOf(a, b), null, null, emptySet())!!.key)
    }

    @Test fun timeInWords() {
        assertEquals("3 h 20 min this month, 14 h in all", TimeWords.spent(200, 840))
        assertEquals("25 min this month, 1 h in all", TimeWords.spent(25, 60))
    }
}
