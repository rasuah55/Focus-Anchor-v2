package dev.oneapp.core.research

import dev.oneapp.core.DAY_MS
import dev.oneapp.core.model.*
import org.junit.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class JudgeTest {
    private val now = 100 * DAY_MS
    private val today = LocalDate.parse("2027-01-04")
    private val gold = TopicPlan(may = listOf("central bank", "gold price", "ETF", "bullion"), must = listOf("gold", "bullion"), not = listOf("mining company", "jewellery sale"))
    private fun item(title: String, summary: String = "", daysOld: Int = 1) = Item(id = "i", url = "u", canonicalUrl = "u", title = title, summary = summary, publishedAt = now - daysOld * DAY_MS, seenAt = now)
    private fun fit(i: Item, own: Boolean = true) = Fits.of(i, "What moves gold", gold, now, ownSearch = own)

    @Test fun anItemInAnotherLanguageIsMeasuredByTheSearchInThatLanguage() {
        val japan = TopicPlan(must = listOf("Bank of Japan"), queries = listOf(PlanQuery("日銀 金融政策", language = "ja")))
        fun of(title: String, language: String) = Fits.of(item(title).copy(language = language), "Japanese policy", japan, now, ownSearch = false)
        assertEquals(null, of("日銀、追加利上げを決定", "ja").drop)
        assertEquals(DropReason.OFF_TOPIC, of("大谷が今季初本塁打", "ja").drop)
        assertEquals(DropReason.OFF_TOPIC, of("Ohtani hits first home run", "en").drop)
        assertEquals(null, of("Notenbank in Tokio hebt Zinsen an", "de").drop)   // no German search in the plan: what its sources bring counts
    }

    @Test fun keepsWhatFitsAndSaysWhyNot() {
        assertEquals(null, fit(item("Gold price climbs as central banks buy")).drop)
        assertEquals(listOf("gold", "central bank", "gold price"), fit(item("Gold price climbs as central banks buy")).hits)
        assertEquals(DropReason.OFF_TOPIC, fit(item("Mining companies cheer record gold")).drop)
        assertEquals(DropReason.OFF_TOPIC, fit(item("Silver demand grows")).drop)
        assertEquals(DropReason.OLD, fit(item("Gold price climbs", daysOld = 20)).drop)
        assertEquals(DropReason.EMPTY, fit(item(" ")).drop)
        assertEquals(DropReason.OFF_TOPIC, fit(item("Markets wrap", "Stocks rose while gold was flat."), own = false).drop, "only mentioned in passing")
    }

    @Test fun aPickedSourceIsAlwaysListed() {
        val f = Fits.of(item("My holiday photos"), "What moves gold", gold, now, ownSearch = false, picked = true)
        assertEquals(null, f.drop); assertEquals(0.30, f.relevance, 1e-9)
    }

    private fun finding(deadline: String? = null, confirms: Int = 1, trust: Int = 3) = Finding(id = "f", kind = FindingKind.NEWS, title = "t", what = "w", foundAt = 0, deadline = deadline, confirms = confirms, trust = trust)

    @Test fun whatIsImportant() {
        assertEquals(0.15, Weigh.importance(finding(), today), 1e-9)
        assertTrue(Weigh.importance(finding(deadline = "2027-01-08"), today) >= Weigh.IMPORTANT, "a deadline this week")
        assertTrue(Weigh.importance(finding(), today, changesDecision = true) >= Weigh.IMPORTANT, "it touches a decision")
        assertTrue(Weigh.importance(finding(confirms = 5, trust = 4), today, surge = 3.0) >= Weigh.IMPORTANT, "everyone reports it at once")
        assertTrue(Weigh.importance(finding(confirms = 3, trust = 4), today, helpsProject = true) < Weigh.IMPORTANT)
        assertEquals(0.15, Weigh.importance(finding(deadline = "2027-01-01"), today), 1e-9, "a deadline that has passed adds nothing")
    }

    @Test fun importanceOverrulesHabit() {
        val dullButBig = Weigh.blend(relevance = 0.5, importance = 0.6, engagement = 0.0, freshness = 0.0)
        val lovedButSmall = Weigh.blend(relevance = 1.0, importance = 0.59, engagement = 1.0, freshness = 1.0)
        assertTrue(dullButBig > lovedButSmall)
        assertEquals(0.5, Weigh.engagement(emptyList()))
    }

    @Test fun rhythm() {
        assertEquals(3.0, Rhythm.next(2.0, kept = 0, openedShare = null))
        assertEquals(1.12, Rhythm.next(2.0, kept = 6, openedShare = 0.6), 1e-9)
        assertEquals(1.0, Rhythm.next(1.0, kept = 9, openedShare = 1.0))
        assertEquals(30.0, Rhythm.next(25.0, kept = 0, openedShare = 0.0))
        assertEquals(60, Rhythm.feedMinutes(2000, picked = false))
        assertEquals(360, Rhythm.feedMinutes(4, picked = true))
        assertEquals(4320, Rhythm.feedMinutes(0, picked = false))
        assertEquals(1440, Rhythm.feedMinutes(4, picked = true, fails = 2))
        assertEquals(10080, Rhythm.feedMinutes(0, picked = false, fails = 9))
    }
}
