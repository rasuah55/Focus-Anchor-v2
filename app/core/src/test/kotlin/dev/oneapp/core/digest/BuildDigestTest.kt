package dev.oneapp.core.digest

import dev.oneapp.core.model.Digest
import dev.oneapp.core.model.DigestEntry
import dev.oneapp.core.model.Finding
import dev.oneapp.core.model.FindingKind
import dev.oneapp.core.model.FindingState
import dev.oneapp.core.model.Form
import dev.oneapp.core.model.Kind
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** D3.1, D3.3, D5.1 (3) and L2.3: the digest is arranged from what the night gathered. Today is Monday 4 January 2027. */
class BuildDigestTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val monday = LocalDate.parse("2027-01-04")
    private fun at(local: String) = LocalDateTime.parse(local).atZone(zone).toInstant().toEpochMilli()

    private fun cand(
        id: String, topic: String?, blend: Double, source: String? = "src-$id", picked: Boolean = false, form: Form = Form.FULL,
        confirms: Int = 1, importance: Double = 0.0, first: Boolean = false, deadline: String? = null, kind: FindingKind = FindingKind.NEWS,
        foundAt: Long = at("2027-01-04T09:00"), title: String = "Title $id",
    ) = DigestCandidate(
        Finding(id = id, kind = kind, title = title, what = "What $id.", foundAt = foundAt, topicId = topic, importance = importance,
            confirms = confirms, form = form, deadline = deadline),
        blend, source, picked, first,
    )

    private fun topic(
        id: String, title: String = id.replaceFirstChar { it.uppercase() }, area: String? = null, must: String? = null, everyDays: Double? = null,
        startedOn: LocalDate? = null, known: List<LocalDate> = emptyList(), weight: Double = 0.0,
    ) = DigestTopic(id, title, area, must, everyDays, startedOn, known, weight)

    private fun input(
        cands: List<DigestCandidate>, topics: List<DigestTopic> = emptyList(), day: LocalDate = monday, urgent: Set<String> = emptySet(),
        dayItems: List<DayItem> = emptyList(), settings: DigestSettings = DigestSettings(), links: Int = 0,
    ) = DigestInput(
        day = day, now = 0, zone = zone, candidates = cands, topics = topics.associateBy { it.id }, urgentOpportunities = urgent,
        dayItems = dayItems, links = links, settings = settings,
    )

    /** Every finding the digest names: entries and their groups, in order. */
    private fun named(d: Digest): List<String> = d.parts.filter { it.key != "end" && it.key != "today" }
        .flatMap { it.entries }.flatMap { listOf(it.id) + it.groupIds }

    private fun part(d: Digest, key: String) = d.parts.single { it.key == key }
    private fun keys(d: Digest) = d.parts.map { it.key }

    /**
     * The busy day of D3.1: 140 findings. Markets 70 below the top (72 with two on top), small language models 41 (43), picked 15 (16),
     * opportunities 6, everything else 3; the top is five: two markets, two small language models, one picked.
     */
    private fun busy(): DigestInput {
        val cands = mutableListOf<DigestCandidate>()
        for (i in 0 until 72) {
            val deadline = listOf(0 to "2027-01-05", 50 to "2027-01-08", 51 to "2027-01-09", 52 to "2027-01-10").firstOrNull { it.first == i }?.second
            cands += cand("m$i", if (i % 2 == 0) "gold" else "rates", blend = if (i < 2) 0.95 else 0.9, source = "src-m$i", deadline = deadline)
        }
        for (i in 0 until 43) cands += cand("l$i", "slm", blend = if (i < 2) 0.85 else 0.8)
        for (i in 0 until 16) cands += cand("p$i", null, blend = if (i < 1) 0.75 else 0.7, picked = true)
        for (i in 0 until 6) cands += cand("o$i", null, blend = 0.6)
        for (i in 0 until 3) cands += cand("x$i", null, blend = 0.5)
        return input(
            cands, topics = listOf(topic("markets", "Markets"), topic("gold", "Gold", area = "markets", must = "gold"), topic("rates", "Rates", area = "markets"),
                topic("slm", "Small language models")),
            urgent = (0 until 6).map { "o$it" }.toSet(), links = 2,
        )
    }

    // D3.1, passes when 1: 140 findings, and entries plus groupIds are those 140, each once.
    @Test fun everyFindingIsInTheDigestOnce() {
        val i = busy()
        val digest = build(i)
        val expected = i.candidates.map { it.finding.id }.toSet()
        assertEquals(expected, named(digest).toSet())
        assertEquals(140, named(digest).size)
    }

    // D3.1, passes when 2: the busy case gives 5 on top, then markets 70, small language models 41, picked 15, opportunities 6, everything else 3.
    @Test fun theBusyDayHasFiveOnTopAndTheSectionCounts() {
        val digest = build(busy())
        assertEquals(5, part(digest, "top").entries.size)
        val sections = digest.parts.filter { it.key !in setOf("top", "end", "today") }
        assertEquals(listOf("Markets · 70", "Small language models · 41", "Picked by you · 15", "Opportunities · 6", "Everything else · 3"), sections.map { it.title })
        assertEquals("One thing is urgent. Three deadlines this week. Two links are waiting for a yes.", digest.standing)
        assertEquals("That's everything for today.", part(digest, "end").title)
    }

    // D3.1, passes when 3: no findings: a quiet line and no section.
    @Test fun noFindingsIsAQuietDay() {
        val digest = build(input(emptyList()))
        assertEquals("Nothing urgent.", digest.standing)
        assertEquals(listOf("end"), keys(digest))
        assertEquals("A quiet day. Nothing new worth your time.", part(digest, "end").title)
    }

    // D3.1, passes when 4: three top candidates from one source: the third goes to its section.
    @Test fun noThirdFromOneSourceOnTop() {
        val cands = listOf(
            cand("a", "slm", 0.9, source = "same"), cand("b", "slm", 0.85, source = "same"), cand("c", "slm", 0.8, source = "same"),
        )
        val digest = build(input(cands, topics = listOf(topic("slm", "Small language models"))))
        assertEquals(listOf("a", "b"), part(digest, "top").entries.map { it.id })
        assertEquals(listOf("c"), part(digest, "slm").entries.map { it.id })
    }

    @Test fun deadlinesWithinThreeDaysGoOnTopFirstAndAreNeverSkipped() {
        val cands = listOf(cand("soon", null, 0.1, deadline = "2027-01-06"), cand("a", "slm", 0.9), cand("b", "slm", 0.8))
        val digest = build(input(cands, topics = listOf(topic("slm", "Small language models")), settings = DigestSettings(top = 1)))
        assertEquals(listOf("soon"), part(digest, "top").entries.map { it.id })
        val three = (1..3).map { cand("d$it", null, 0.5, source = "same", deadline = "2027-01-06") }
        assertEquals(listOf("d1", "d2", "d3"), part(build(input(three, settings = DigestSettings(top = 1))), "top").entries.map { it.id })
    }

    @Test fun aDeadlineIsNeverInsideAGroupLine() {
        val cands = listOf("g1" to null, "g2" to null, "g3" to "2027-02-01").map { (id, d) -> cand(id, "gold", 0.4, form = Form.ONE_LINE, deadline = d) }
        val entries = part(build(input(cands, listOf(topic("gold", "Gold")))), "gold").entries
        assertEquals(listOf(listOf("g2"), emptyList()), entries.map { it.groupIds })
        assertEquals("g3", entries.last().id)
    }

    // O2.3: an urgent opportunity moves up, read or not, rested or not.
    @Test fun anUrgentOpportunityIsShownReadOrRested() {
        val read = cand("read", null, 0.5, deadline = "2027-01-09").let { it.copy(finding = it.finding.copy(state = FindingState.READ)) }
        val rested = cand("rest", null, 0.4, form = Form.RESTED, deadline = "2027-01-09")
        val digest = build(input(listOf(read, rested), urgent = setOf("read", "rest"), settings = DigestSettings(top = 0)))
        assertEquals(listOf("read", "rest"), part(digest, "opportunities").entries.map { it.id })
    }

    @Test fun aRestedFindingIsNotInAnyDigest() {
        val rested = cand("r", "slm", 0.9, form = Form.RESTED)
        val digest = build(input(listOf(rested), topics = listOf(topic("slm", "Small language models"))))
        assertEquals(emptyList(), named(digest))
    }

    // D3.3, passes when 1: app order A, B, C, D with sectionOrder C, A gives C, B, A, D.
    @Test fun myOrderMovesOnlyTheSectionsIListAndTheRestStay() {
        val cands = listOf("a" to 0.9, "b" to 0.8, "c" to 0.7, "d" to 0.6).flatMap { (t, b) -> (1..3).map { cand("$t$it", t, b) } }
        val topics = listOf(topic("a"), topic("b"), topic("c"), topic("d"))
        val app = build(input(cands, topics, settings = DigestSettings(top = 1)))
        assertEquals(listOf("top", "a", "b", "c", "d", "end"), keys(app))
        val mine = build(input(cands, topics, settings = DigestSettings(top = 1, sectionOrder = listOf("c", "a"))))
        assertEquals(listOf("top", "c", "b", "a", "d", "end"), keys(mine))
    }

    // D3.3, passes when 2: sectionsOpen B opens only B; the most important and your day stay open.
    @Test fun onlyTheSectionsIOpenStartOpen() {
        val cands = listOf("a", "b", "c", "d").flatMap { t -> (1..2).map { cand("$t$it", t, 0.5) } }
        val topics = listOf(topic("a"), topic("b"), topic("c"), topic("d"))
        val day = listOf(DayItem(Kind.TASK, "t1", DayLabel.DUE_TODAY, "Order paper"))
        val digest = build(input(cands, topics, dayItems = day, settings = DigestSettings(top = 1, sectionsOpen = listOf("b"))))
        assertEquals(mapOf("top" to false, "today" to false, "a" to true, "b" to false, "c" to true, "d" to true, "end" to false),
            digest.parts.associate { it.key to it.folded })
    }

    // D5.1, passes when 3: an unimportant SHIFT of a Monday topic found Tuesday waits to Monday.
    @Test fun aWeeklyThingFoundTuesdayWaitsForMonday() {
        val shift = cand("s", "mon", 0.5, kind = FindingKind.SHIFT, foundAt = at("2027-01-05T10:00"))
        val mondayTopic = topic("mon", "Monday topic", startedOn = monday, everyDays = 7.0)
        fun shown(day: LocalDate) = "s" in named(build(input(listOf(shift), listOf(mondayTopic), day = day)))
        assertFalse(shown(LocalDate.parse("2027-01-05")))
        assertFalse(shown(LocalDate.parse("2027-01-10")))
        assertTrue(shown(LocalDate.parse("2027-01-11")))
    }

    // L2.3, passes when 1: share 0.1: 20 entries mark 2, 10 mark 1, 9 none; 2: a marked one appears once.
    @Test fun aTenthOfTheEntriesComeFromOutsideMyReading() {
        fun marked(n: Int): Pair<Int, Digest> {
            val cands = (0 until n).map { cand("u$it", null, 0.5 - it * 0.01, confirms = 3) }
            val digest = build(input(cands))
            return digest.parts.flatMap { it.entries }.count { it.why == OUTSIDE_WHY } to digest
        }
        assertEquals(2, marked(20).first)
        assertEquals(1, marked(10).first)
        assertEquals(0, marked(9).first)
        val digest = marked(20).second
        val names = named(digest)
        assertEquals(20, names.size)
        assertEquals(20, names.toSet().size)
    }

    @Test fun aGroupOfTheSameTopicIsOneLine() {
        val cands = listOf(
            cand("g1", "gold", 0.4, form = Form.ONE_LINE, title = "Rupee falls"),
            cand("g2", "gold", 0.3, form = Form.ONE_LINE, title = "Oil climbs"),
        )
        val digest = build(input(cands, listOf(topic("gold", "Gold", must = "gold"))))
        val entry: DigestEntry = part(digest, "gold").entries.single()
        assertEquals("Two more on gold", entry.line)
        assertEquals(listOf("g2"), entry.groupIds)
        assertEquals("Gold · 2", part(digest, "gold").title)
    }

    @Test fun yourDayIsTheDayItselfAndLeftOutWhenEmpty() {
        val day = listOf(
            DayItem(Kind.TASK, "t1", DayLabel.DUE_TODAY, "Order paper"),
            DayItem(Kind.TIMER, "r1", DayLabel.REMINDER, "Call the printer", at = "17:00"),
        )
        val digest = build(input(emptyList(), dayItems = day))
        assertEquals(listOf("Due today: Order paper", "Reminder 17:00: Call the printer"), part(digest, "today").entries.map { it.line })
        assertEquals(listOf("end"), keys(build(input(emptyList()))))
    }
}
