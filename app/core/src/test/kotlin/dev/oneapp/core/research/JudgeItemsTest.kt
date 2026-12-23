package dev.oneapp.core.research

import dev.oneapp.core.DAY_MS
import dev.oneapp.core.HOUR_MS
import dev.oneapp.core.model.*
import dev.oneapp.core.text.Facts
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class JudgeItemsTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val now = LocalDateTime.of(2026, 12, 23, 9, 0).atZone(zone).toInstant().toEpochMilli()
    private val today = LocalDate.of(2026, 12, 23)
    private val plan = TopicPlan(must = listOf("gold"), may = listOf("central bank", "gold price"))
    private val gold = Topic(id = "t-gold", kind = TopicKind.INTEREST, title = "What moves gold", sentence = "gold", plan = plan, stateSince = 0, createdAt = 0, updatedAt = 0)
    private val fresh: (String, SourceKind?) -> Trust = { _, _ -> Trust(4, "Established research institute") }
    private val forumTrust = { _: String, kind: SourceKind? -> if (kind == SourceKind.FORUM) Trust(3, "Discussion") else Trust(4, "Established research institute") }

    private fun item(id: String, title: String, summary: String?, at: Long, url: String = "https://news-$id.example.com/a", language: String = "en") =
        Item(id = id, topicId = "t-gold", url = url, canonicalUrl = url, title = title, summary = summary, publishedAt = at, seenAt = at, language = language)

    private fun cand(item: Item, source: Source? = null, topics: List<Topic> = listOf(gold)) = Candidate(item, source, topics, setOf("t-gold"))

    /** A finding told earlier, as the app keeps it: its keep is the facts of its card. */
    private fun told(id: String, title: String, what: String, foundAt: Long, confirms: Int = 1, site: String = "news-a.example.com"): Told {
        val url = "https://$site/$id"
        val finding = Finding(id = id, kind = FindingKind.NEWS, title = title, what = what, keep = Facts.of(what, today), topicId = "t-gold",
            url = url, foundAt = foundAt, confirms = confirms, trust = 4)
        val source = FindingSource(id = "s-$id", findingId = id, position = 0, url = url, canonicalUrl = url, title = title, site = site, role = SourceRole.MAIN, trust = 4)
        return Told(finding, listOf(source))
    }

    private fun judgeOne(c: Candidate, told: List<Told> = emptyList(), trust: (String, SourceKind?) -> Trust = fresh): Judged =
        Judge.judge(listOf(c), told, trust, now, zone).single()

    private val priorWhat = "Gold price rises 3.2% as central banks keep buying."
    private val priorTitle = "Gold price rises 3.2% as central banks keep buying"

    // R3.1 1: a changed number is new news
    @Test fun aChangedNumberIsNewNews() {
        val prior = told("f-old", priorTitle, priorWhat, foundAt = now - 2 * HOUR_MS)
        val summary = "Gold price rises 3.5% this year as central banks keep buying. Analysts expect more buying next year."
        val got = judgeOne(cand(item("n1", "Gold price rises 3.5% as central banks keep buying", summary, now - HOUR_MS)), listOf(prior))
        assertTrue(got is Judged.New, "expected a new finding, was $got")
        assertTrue(got.finding.what.contains("3.5%"), got.finding.what)
    }

    // R3.1 2: with only 3.2% known, six days later it joins
    @Test fun sameNumberSixDaysLaterJoins() {
        val prior = told("f-old", priorTitle, priorWhat, foundAt = now - 6 * DAY_MS)
        val got = judgeOne(cand(item("n2", priorTitle, "Gold price rises 3.2% this year.", now)), listOf(prior))
        assertTrue(got is Judged.Joins, "expected a join, was $got")
        assertEquals("f-old", got.findingId)
        assertEquals(SourceRole.CONFIRMS, got.source.role)
        assertEquals(2, got.confirms)
    }

    // R3.1: a topic nothing new since the last check
    @Test fun nothingNewSinceThursday() {
        val found = LocalDateTime.of(2026, 12, 17, 10, 0).atZone(zone).toInstant().toEpochMilli()
        val checked = LocalDateTime.of(2026, 12, 18, 9, 0).atZone(zone).toInstant().toEpochMilli()
        assertEquals("Nothing new since Thursday.", Judge.newsLine(found, checked, now, zone))
    }

    @Test fun nothingYetSaysWhenItChecked() {
        val checked = LocalDateTime.of(2026, 12, 23, 8, 0).atZone(zone).toInstant().toEpochMilli()
        assertEquals("Nothing yet. Checked this morning.", Judge.newsLine(null, checked, now, zone))
    }

    @Test fun newsLineIsNullWhenSomethingWasFoundAtTheLastCheck() {
        assertNull(Judge.newsLine(lastFoundAt = now, lastCheckedAt = now, now = now, zone = zone))
    }

    // R3.1 4: an AI number that is in no source keeps the rules' what
    @Test fun anAiNumberInNoSourceKeepsTheRulesWhat() {
        val texts = listOf("Gold price rises 3.5% this year as central banks keep buying. Analysts expect more buying next year.")
        val rules = CardRules.card(Finding(id = "f-n4", kind = FindingKind.NEWS, title = "Gold", what = "", foundAt = now, trust = 4), texts, gold, listOf("gold"), today)
        val draft = dev.oneapp.core.ai.CardDraft(
            n = 1, title = "Gold", what = "Gold rose to 9.9% this year.", whyMe = "Fits gold.", unclear = null, body = "",
            facts = listOf(dev.oneapp.core.ai.FactDraft("Gold rose 3.5%", 0, "Gold price rises 3.5% this year", false)), weight = 0.0)
        val got = CardRules.checked(draft, rules, texts, today)
        assertEquals(rules.what, got.what)
        assertEquals(1, got.facts.size)
    }

    // R4.2 1: a blocked site's item is Drop BLOCKED
    @Test fun aBlockedSitesItemIsDropped() {
        val source = Source(id = "src-b", kind = SourceKind.FEED, title = "Printly blog", address = "printly.example.com", myRule = SourceRule.BLOCK, createdAt = 0)
        val got = judgeOne(cand(item("b1", "Gold price rises as central banks buy", "Gold rises.", now), source))
        assertEquals(Judged.Drop("b1", DropReason.BLOCKED), got)
    }

    // R4.2 3: a forum thread joins as DISCUSSION without raising confirms
    @Test fun aForumThreadJoinsAsDiscussionAndConfirmsNothing() {
        val prior = told("f-old", priorTitle, priorWhat, foundAt = now - HOUR_MS, confirms = 2)
        val forum = Source(id = "src-f", kind = SourceKind.FORUM, title = "Gold forum", address = "forum.example.org", createdAt = 0)
        val got = judgeOne(cand(item("fo1", priorTitle, "Members debate the rise.", now, url = "https://forum.example.org/t/1"), forum), listOf(prior), forumTrust)
        assertTrue(got is Judged.Joins, "expected a join, was $got")
        assertEquals(SourceRole.DISCUSSION, got.source.role)
        assertEquals(2, got.confirms)
    }

    // R1.4 1 and 2: a Japanese title from a ja query is a finding, in Japanese
    @Test fun aJapaneseTitleFromAJapaneseQueryIsAFinding() {
        val ja = gold.copy(id = "t-ja", plan = TopicPlan(must = listOf("gold"), queries = listOf(PlanQuery("金価格", Place.NEWS, "ja"))))
        val title = "金価格 上昇 中央銀行"
        val got = judgeOne(Candidate(item("j1", title, null, now, language = "ja"), null, listOf(ja), setOf("t-ja")), trust = fresh)
        assertTrue(got is Judged.New, "expected a finding, was $got")
        assertEquals("ja", got.finding.language)
        assertEquals(title, got.finding.title)
        assertEquals(title, got.finding.what)
    }

    @Test fun anItemOffTopicIsDroppedAsOffTopic() {
        val got = judgeOne(cand(item("o1", "Weather turns cold in Delhi", "Cold air arrives.", now)))
        assertEquals(Judged.Drop("o1", DropReason.OFF_TOPIC), got)
    }

    @Test fun aNewItemMakesAFindingWithAKindAndACard() {
        val got = judgeOne(cand(item("c1", "Gold price rises as central banks keep buying", "Gold rose 4% on Monday. Buying continued.", now)))
        assertTrue(got is Judged.New, "expected a finding, was $got")
        assertEquals(FindingKind.NEWS, got.finding.kind)
        assertNull(got.finding.unclear)
        assertTrue(got.finding.importance in 0.0..1.0)
        assertNotNull(got.finding.whyMe)
    }
}
