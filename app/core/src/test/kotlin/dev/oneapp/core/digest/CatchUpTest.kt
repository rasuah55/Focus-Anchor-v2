package dev.oneapp.core.digest

import dev.oneapp.core.action.Action
import dev.oneapp.core.model.By
import dev.oneapp.core.model.ProjectState
import dev.oneapp.core.model.RowJson
import dev.oneapp.core.model.DigestKind
import dev.oneapp.core.model.Finding
import dev.oneapp.core.model.FindingKind
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.LogEntry
import dev.oneapp.core.settings.Settings
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** S1.2: one short catch-up after weeks away. Last opened on Monday 4 January 2027. */
class CatchUpTest {
    private val lastOpened = LocalDate.parse("2027-01-04")
    private val lastOpenedAt = lastOpened.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    private val after = Settings.catchUpAfterDays.default
    private val items = Settings.catchUpItems.default

    private fun finding(i: Int, topic: String? = "t${i % 17}", importance: Double = (i % 97) / 100.0) = Finding(
        id = "f$i", kind = FindingKind.NEWS, title = "Story $i about the topic", what = "Something happened.", foundAt = lastOpenedAt + 1000L * (i + 1),
        topicId = topic, importance = importance,
    )

    private fun input(
        today: LocalDate, findings: List<Finding> = emptyList(), due: List<CatchUpDue> = emptyList(), log: List<LogEntry> = emptyList(),
        storyOf: Map<String, String> = emptyMap(), itemCount: Int = items,
    ) = CatchUpInput(
        today = today, now = 0, lastOpenedAt = lastOpenedAt, items = itemCount, due = due, findings = findings,
        topics = (0..16).associate { "t$it" to "Topic $it" }, storyOf = storyOf, log = log,
    )

    // S1.2, passes when 1: last opened 4 January, catchUp.afterDays 3: none on the 6th, back-2027-01-07 on the 7th.
    @Test fun awayFromThreeDaysOn() {
        assertEquals(after, 3)
        assertFalse(away(lastOpened, LocalDate.parse("2027-01-06"), after))
        assertTrue(away(lastOpened, LocalDate.parse("2027-01-07"), after))
        assertEquals("back-2027-01-07", catchUp(input(LocalDate.parse("2027-01-07"))).id)
    }

    @Test fun theCatchUpIsACatchUpWithItsWelcomeAndItsEnd() {
        val digest = catchUp(input(LocalDate.parse("2027-01-07")))
        assertEquals(DigestKind.CATCH_UP, digest.kind)
        assertEquals("2027-01-07", digest.day)
        assertEquals("Welcome back. Here's what mattered.", digest.standing)
        assertEquals(null, digest.notice)
        assertEquals(listOf("end"), digest.parts.map { it.key })
        assertEquals("That's all. Today's digest will be here tomorrow morning.", digest.parts.single().title)
    }

    // S1.2, passes when 2: 400 findings and 17 topics: closing plus what mattered is at most catchUp.items, and the rest is one line per topic, six then "And 11 quieter topics".
    @Test fun fourHundredFindingsSeventeenTopicsFitTheCatchUp() {
        val today = LocalDate.parse("2027-01-07")
        val due = (0 until 6).map { CatchUpDue(Kind.TASK, "task$it", "Task $it", today.plusDays(it.toLong()).toString()) }
        val digest = catchUp(input(today, findings = (0 until 400).map { finding(it) }, due = due))
        val closing = digest.parts.single { it.key == "closing" }.entries
        val mattered = digest.parts.single { it.key == "mattered" }.entries
        val topics = digest.parts.single { it.key == "topics" }.entries
        assertEquals(4, closing.size)
        assertEquals(4, mattered.size)
        assertTrue(closing.size + mattered.size <= items)
        assertEquals(7, topics.size)
        assertEquals("And 11 quieter topics", topics.last().line)
        assertEquals(11, topics.last().groupIds.size)
    }

    @Test fun closingLinesSayWhenAndOnlyWithinSevenDays() {
        val today = LocalDate.parse("2027-01-07")
        val due = listOf(
            CatchUpDue(Kind.TASK, "today", "Order paper", "2027-01-07"),
            CatchUpDue(Kind.FINDING, "tue", "Photo book", "2027-01-12"),
            CatchUpDue(Kind.TASK, "far", "Far away", "2027-02-20"),
        )
        val closing = catchUp(input(today, due = due)).parts.single { it.key == "closing" }.entries
        assertEquals(listOf("Order paper", "Photo book"), closing.map { it.line })
        assertEquals(listOf("closes today", "closes on Tuesday"), closing.map { it.why })
    }

    @Test fun whatMattersIsOnePerStoryAndTheMostImportantOne() {
        val today = LocalDate.parse("2027-01-07")
        val a = finding(1, importance = 0.2)
        val b = finding(2, importance = 0.9)
        val digest = catchUp(input(today, findings = listOf(a, b), storyOf = mapOf("f1" to "gold", "f2" to "gold")))
        assertEquals(listOf("f2"), digest.parts.single { it.key == "mattered" }.entries.map { it.id })
    }

    @Test fun topicLinesNameTheFindingsOfEachTopicAndTheSources() {
        val today = LocalDate.parse("2027-01-07")
        val gold = listOf(
            Finding(id = "g1", kind = FindingKind.NEWS, title = "Central banks buy gold", what = "x", foundAt = lastOpenedAt + 1, topicId = "t0", importance = 0.1),
            Finding(id = "g2", kind = FindingKind.NEWS, title = "Central banks buy more gold", what = "x", foundAt = lastOpenedAt + 2, topicId = "t0", importance = 0.1),
            Finding(id = "g3", kind = FindingKind.NEWS, title = "Rupee falls", what = "x", foundAt = lastOpenedAt + 3, topicId = "t0", importance = 0.1),
            Finding(id = "s1", kind = FindingKind.NEWS, title = "Shop opens", what = "x", foundAt = lastOpenedAt + 4, topicId = null, importance = 0.1),
        )
        val headlines = (1..3).map { Finding(id = "h$it", kind = FindingKind.NEWS, title = "Headline $it", what = "x", foundAt = lastOpenedAt + it, topicId = "t9", importance = 0.9) }
        val topics = catchUp(input(today, findings = headlines + gold, storyOf = (gold + headlines).associate { it.id to it.id }, itemCount = 3))
            .parts.single { it.key == "topics" }.entries
        assertEquals(listOf("Topic 0 · 3 new, mostly about central banks", "Your sources · 1 new"), topics.map { it.line })
    }

    @Test fun whatTheAppDidIsAtMostThreeNewestLinesOfItsOwn() {
        val today = LocalDate.parse("2027-01-07")
        val sleep: Action = Action.SetProjectState("p", ProjectState.ASLEEP)
        fun line(id: String, at: Long, by: By = By.APP, action: Action = sleep, did: String = "Put $id to sleep", undone: Long? = null) =
            LogEntry(id = id, at = lastOpenedAt + at, by = by, did = did, action = RowJson.encodeToString(Action.serializer(), action), undoneAt = undone)
        val log = listOf(
            line("a", 1), line("b", 2, action = Action.ResumeTopic("t"), did = "Gold came back"), line("c", 3, did = "Balcony garden to sleep"),
            line("d", 4, by = By.ME), line("e", 5, action = Action.AddNote("hello")), line("f", 6, undone = 7), line("before", -1),
        )
        val away = catchUp(input(today, log = log)).parts.single { it.key == "away" }.entries
        assertEquals(listOf("Balcony garden to sleep", "Gold came back", "Put a to sleep"), away.map { it.line })
        assertEquals(listOf("c", "b", "a"), away.map { it.id })
    }
}
