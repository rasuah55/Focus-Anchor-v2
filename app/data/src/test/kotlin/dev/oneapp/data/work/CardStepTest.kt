package dev.oneapp.data.work

import dev.oneapp.core.research.search.appStore
import androidx.room.RoomRawQuery
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.FakeNet
import dev.oneapp.core.Ids
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.feeds.SourceFinder
import dev.oneapp.core.model.*
import dev.oneapp.core.money.Rates
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import dev.oneapp.core.net.Pacer
import dev.oneapp.core.research.SearchDesk
import dev.oneapp.core.text.Urls
import dev.oneapp.data.AiDesk
import dev.oneapp.data.LongReader
import dev.oneapp.data.MoneyBook
import dev.oneapp.data.RestStore
import dev.oneapp.data.SearchMemoryStore
import dev.oneapp.data.SearchMeterStore
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.StatusBook
import dev.oneapp.data.action.link
import dev.oneapp.data.memoryStore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CardStepTest {
    @get:Rule val folder = TemporaryFolder()

    private val clock = TestClock("2027-01-04T07:30")
    private val store = memoryStore(clock)
    private val status = StatusBook(store.db, clock)
    private val net = FakeNet()
    private val http = Http(net.client(), Pacer(RestStore(status), clock) {})
    private val settings = SettingsBook(store)
    private val money = MoneyBook(store, settings, Rates(http))
    private var key: String? = null
    private val keys = object : Keys { override fun get(name: KeyName) = key.takeIf { name == KeyName.OPENROUTER } }
    private val ai by lazy { AiDesk(http, keys, money, settings, store, folder.root, { true }) }
    private val judge = JudgeStep(store)
    private val read by lazy { ReadStep(store, http, LongReader(store, http, ai, money, RestStore(status)), keys) }
    private val cards by lazy { CardStep(store, ai, money) }
    private val sources by lazy {
        val desk = SearchDesk(http, keys, SearchMeterStore(store, settings, money, status, keys), SearchMemoryStore(status), clock)
        SourcesStep(store, SourceFinder(http, desk, clock))
    }

    @After fun close() = store.db.close()

    private fun context(online: Boolean = true) = StepContext("2027-01-04", clock.now() + 600_000, online, clock)

    private suspend fun night() {
        judge.run(context())
        read.run(context())
        cards.run(context())
    }

    private suspend fun topic(id: String = "t1", title: String = "What moves gold", must: List<String> = listOf("gold")) = store.write(By.ME, Action.ResumeTopic("setup")) {
        put(Tables.topic, Topic(id = id, kind = TopicKind.INTEREST, title = title, sentence = title, plan = TopicPlan(must = must, may = listOf("price")),
            state = TopicState.ACTIVE, stateSince = now, createdAt = now, updatedAt = now))
        did = "Set up"
    }

    private suspend fun item(url: String, title: String, summary: String? = "Gold price rose 3.2% on Monday, the Reserve Bank said.", topicId: String? = "t1",
        transcriptUrl: String? = null, sourceId: String? = null) {
        val canonical = Urls.canonical(url)
        store.db.item().add(Item(id = Ids.from("item|$topicId|$canonical"), sourceId = sourceId, topicId = topicId, url = url, canonicalUrl = canonical,
            title = title, summary = summary, publishedAt = clock.now() - 3_600_000, seenAt = clock.now(), transcriptUrl = transcriptUrl))
    }

    private suspend fun findings() = store.db.daoOf(Tables.finding).many(RoomRawQuery("SELECT * FROM finding WHERE deletedAt IS NULL ORDER BY title"))
    private suspend fun items() = store.db.item().many(RoomRawQuery("SELECT * FROM item ORDER BY title"))
    private suspend fun sourcesOf(id: String) =
        store.db.daoOf(Tables.findingSource).many(RoomRawQuery("SELECT * FROM finding_source WHERE findingId = '$id' AND deletedAt IS NULL ORDER BY position"))
    private suspend fun links(role: LinkRole) = store.db.daoOf(Tables.link).many(RoomRawQuery("SELECT * FROM link WHERE role = '${role.name}' AND deletedAt IS NULL"))
    private suspend fun log() = store.db.daoOf(Tables.log).many(RoomRawQuery("SELECT * FROM log ORDER BY at, rev"))
    private suspend fun asks() = store.db.daoOf(Tables.ask).many(RoomRawQuery("SELECT * FROM ask ORDER BY createdAt"))

    private fun page(vararg sentences: String, extra: String = "") =
        "<html><head><title>A page</title></head><body><article>$extra" + sentences.joinToString("") { "<p>$it</p>" } + "</article></body></html>"

    /** More than 500 letters, so the page's text is used and not the feed's. */
    private val long = arrayOf(
        "Gold price climbed sharply on Monday as central banks added to their reserves, according to figures released by the council of gold producers.",
        "Traders said the gold rally followed weaker data from the labour market, and several of them expect the price to stay high for some weeks to come.",
        "The World Gold Council said central banks bought 45 tonnes in November, which is the largest monthly amount that it has recorded since early spring.",
        "Demand from jewellers was softer, the council added, because households waited for the price to settle before making their usual wedding season orders.",
        "Analysts at two large lenders wrote on Tuesday that they see reserve managers continuing to buy the metal through the whole of the coming year.",
    )

    // PK-R14: AI off, every fitting item has a card; a rerun changes nothing

    @Test fun withoutAiEveryFittingItemHasACardAndARerunChangesNothing(): Unit = runBlocking {
        topic()
        item("https://example.com/a", "Gold price rises again")
        item("https://news.example.org/b", "Central bank buys more gold bars", summary = null)
        item("https://example.com/c", "A recipe for soup", summary = "Carrots and onions.")
        night()
        val made = findings()
        assertEquals(listOf("Central bank buys more gold bars", "Gold price rises again"), made.map { it.title })
        assertTrue(made.all { it.what.isNotBlank() && it.by == WroteBy.RULES })
        assertContains(made[1].whyMe!!, "Fits What moves gold:")
        assertEquals("Only one source so far.", made[1].unclear)
        assertEquals(listOf(ItemState.DROPPED, ItemState.KEPT, ItemState.KEPT), items().map { it.state })
        assertEquals(DropReason.OFF_TOPIC, items().first().dropWhy)
        val logged = log().size
        val rows = findings()
        night()
        assertEquals(rows, findings())
        assertEquals(logged, log().size)
    }

    @Test fun aPageIsReadOnceItsTextMakesTheCardAndItIsLinked(): Unit = runBlocking {
        topic()
        net.on("example.com/a", page(*long), headers = mapOf("Content-Type" to "text/html"))
        item("https://example.com/a", "Gold price rises again", summary = "Gold.")
        night()
        val f = findings().single()
        assertContains(f.body, "> ")
        assertContains(f.body, "45 tonnes")
        assertTrue(f.facts.isNotEmpty())
        assertEquals(f.id, links(LinkRole.HAS_PAGE).single().fromId)
        val asked = net.asked.size
        night()
        assertEquals(asked, net.asked.size)
        assertEquals(f, findings().single())
    }

    @Test fun aNewsletterItemIsNeverFetchedAndGetsItsIssueAsPage(): Unit = runBlocking {
        topic()
        store.quiet {
            put(Tables.page, Page(id = Ids.from("page|mail|issue1"), url = "mail:issue1", canonicalUrl = "mail:issue1", text = "The issue.", state = PageState.OK))
        }
        item("https://example.com/story", "Gold price rises again", transcriptUrl = "mail:issue1")
        night()
        assertTrue(net.asked.isEmpty())
        val f = findings().single()
        val link = links(LinkRole.HAS_PAGE).single()
        assertEquals(f.id to Ids.from("page|mail|issue1"), link.fromId to link.toId)
    }

    @Test fun aPaywalledSiteIsNotFetchedAndAPaywallPageIsMarked(): Unit = runBlocking {
        topic()
        val full = dev.oneapp.core.research.First.sources.first { it.paywall == "full" }
        val domain = dev.oneapp.core.research.Trust.bare(full.home ?: full.address)
        item("https://$domain/story", "Gold price rises again")
        net.on("example.org/b", """<html><body><div class="paywall">Subscribe to continue reading</div><article><p>${long[0]}</p></article></body></html>""",
            headers = mapOf("Content-Type" to "text/html"))
        item("https://example.org/b", "Central bank buys more gold bars")
        night()
        assertEquals(listOf("https://example.org/b"), net.asked.map { it.url.toString() })
        val f = findings().first { it.url == "https://example.org/b" }
        assertTrue(sourcesOf(f.id).single().paywall)
    }

    // R3.1: the same story again, and since last time

    @Test fun aSecondSiteJoinsAndTheCardStopsSayingThereIsOne(): Unit = runBlocking {
        topic()
        item("https://example.com/a", "Gold price rises to record high")
        night()
        assertEquals("Only one source so far.", findings().single().unclear)
        item("https://other.org/b", "Gold price rises to record high")
        night()
        val f = findings().single()
        assertEquals(2, f.confirms)
        assertNull(f.unclear)
        assertEquals(listOf(SourceRole.MAIN, SourceRole.CONFIRMS), sourcesOf(f.id).map { it.role })
    }

    @Test fun toldOneNumberAnItemWithANewOneIsNewAndSaysIt(): Unit = runBlocking {
        topic()
        item("https://example.com/a", "India inflation gold demand report", summary = "Gold demand in India grew 3.2% this quarter.")
        night()
        clock.forward(days = 6)
        item("https://other.org/b", "India inflation gold demand report update", summary = "Gold demand in India grew 3.5% this quarter.")
        night()
        val new = findings().first { it.url == "https://other.org/b" }
        assertContains(new.what, "3.5%")
        night()
        assertContains(findings().first { it.id == new.id }.what, "3.5%")
    }

    @Test fun aBinnedFindingIsNotMadeAgain(): Unit = runBlocking {
        topic()
        item("https://example.com/a", "Gold price rises again")
        night()
        val f = findings().single()
        store.write(By.ME, Action.ResumeTopic("bin")) { bin(Tables.finding, get(Tables.finding, f.id)!!); did = "Binned" }
        topic(id = "t2", title = "Metals")
        item("https://example.com/a", "Gold price rises again", topicId = "t2")
        judge.run(context())
        assertTrue(findings().isEmpty())
    }

    @Test fun aRepositoryCardTellsItsStarsAndLicence(): Unit = runBlocking {
        topic()
        net.on("api.github.com/repos/o/goldlib", """{"full_name":"o/goldlib","stargazers_count":1240,"license":{"spdx_id":"MIT"},"pushed_at":"2027-01-01T00:00:00Z"}""")
        item("https://github.com/o/goldlib", "o/goldlib: gold price tools")
        night()
        val f = findings().single()
        assertEquals(FindingKind.REPO, f.kind)
        assertContains(f.what, "1,240 stars · MIT licence.")
        assertContains(f.what, "Last change 3 days ago.")
        night()
        assertEquals(f, findings().single())
    }

    @Test fun aCardSaysWhichProjectItCouldHelp(): Unit = runBlocking {
        topic()
        store.write(By.ME, Action.ResumeTopic("setup")) {
            put(Tables.project, Project(id = "p1", title = "Jewellery shop", stateSince = now, lastWorkAt = now, createdAt = now, updatedAt = now))
            put(Tables.decision, Decision(id = "d1", projectId = "p1", choice = "Use GoldFeed", leansOn = listOf("GoldFeed"), decidedAt = now))
            did = "Set up"
        }
        item("https://example.com/a", "GoldFeed releases version 2.0 for gold price data")
        night()
        assertContains(findings().single().what, "Could change something in Jewellery shop.")
    }

    @Test fun aTranscriptThatWasReadKeepsItsBody(): Unit = runBlocking {
        topic()
        item("https://youtu.be/dQw4w9WgXcQ", "Gold price talk")
        judge.run(context())
        val f = findings().single()
        store.quiet { put(Tables.finding, f.copy(body = "- A main point.", facts = listOf(Fact("A main point.", 1, "A main point.")), worthTime = "Worth it.")) }
        status.ok("long:${f.id}", "read")
        cards.run(context())
        val after = findings().single()
        assertEquals("- A main point.", after.body)
        assertEquals("Worth it.", after.worthTime)
        assertEquals(1, after.facts.size)
    }

    @Test fun findingFromMakesOneFindingWithoutATopic(): Unit = runBlocking {
        val found = Item(id = "x", url = "https://example.com/x", canonicalUrl = "https://example.com/x", title = "A library changed its licence",
            summary = "The library moved to a new licence in 2027.", seenAt = clock.now())
        val id = assertNotNull(judge.findingFrom(found))
        assertEquals(id, judge.findingFrom(found))
        assertNull(findings().single().topicId)
        assertEquals(1, sourcesOf(id).size)
        assertNull(judge.findingFrom(found.copy(canonicalUrl = "https://example.com/y", url = "https://example.com/y", title = " ")))
    }

    // AI's cards

    private fun aiReady(what: String = "Gold price rose 3.2% on Monday.") {
        key = "sk-test"
        net.on("endpoints/zdr", """{"data":[{"model_id":"deepseek/deepseek-v4.1-flash-1214","provider_name":"p","tag":"p/fp8","status":0,"context_length":64000,
            "supported_parameters":["structured_outputs"],"pricing":{"prompt":"0.00000005","completion":"0.0000002"}},
            {"model_id":"deepseek/deepseek-v4.1-flash-1214","provider_name":"q","tag":"q/fp8","status":0,"context_length":64000,
            "supported_parameters":["structured_outputs"],"pricing":{"prompt":"0.00000005","completion":"0.0000002"}}]}""")
        val drafts = (1..5).joinToString(",") {
            """{\"n\":$it,\"title\":\"Gold price rises\",\"what\":\"$what\",\"whyMe\":\"It is about gold.\",\"unclear\":null,\"body\":\"Gold rose.\",""" +
                """\"facts\":[{\"text\":\"Gold rose 3.2%.\",\"source\":1,\"quote\":\"Gold price rose 3.2% on Monday\",\"guess\":false}],\"weight\":0.1}"""
        }
        net.on("chat/completions", """{"choices":[{"message":{"content":"{\"cards\":[$drafts]}"}}],"usage":{"cost":0.001}}""")
    }

    private fun requests() = net.asked.filter { "chat/completions" in it.url.toString() }.map { net.bodyOf(it) }

    private suspend fun many(n: Int) {
        topic()
        // Titles with no word in common but gold, so that each is a story of its own.
        val titles = listOf("jewellers report slow weddings", "miners open Ghana shaft", "vault fees climb in London", "coins sell out online",
            "recycling plant starts in Pune", "smugglers caught at airport", "dentists switch to ceramic")
        for (i in 1..n) item("https://example$i.com/$i", "Gold ${titles[i - 1]}")
    }

    @Test fun aiWritesFiveFindingsARequestAndNeverAsksTwice(): Unit = runBlocking {
        aiReady()
        many(7)
        night()
        assertEquals(2, requests().size)
        assertTrue(findings().all { it.by == WroteBy.AI })
        assertTrue(findings().all { it.what.startsWith("Gold price rose 3.2% on Monday.") })
        assertTrue(findings().all { it.aiWeight == 0.1 })
        night()
        assertEquals(2, requests().size)
    }

    @Test fun aSensitiveTopicGoesOneFindingARequestWithoutProjects(): Unit = runBlocking {
        aiReady()
        many(2)
        val t = store.get(Tables.topic, "t1")!!
        store.write(By.ME, Action.ResumeTopic("tag")) { put(Tables.topic, t.copy(sensitive = true)); did = "Tagged" }
        night()
        assertEquals(2, requests().size)
        assertTrue(requests().none { "PROJECTS\\n" in it || "Already told" in it })
    }

    @Test fun whatCardsCannotBeWrittenKeepsTheRulesAndARewriteWritesThemLater(): Unit = runBlocking {
        many(2)
        night()
        val ids = findings().map { it.id }
        assertEquals(0, cards.rewrite(ids))
        aiReady()
        assertEquals(2, cards.rewrite(ids))
        assertTrue(findings().all { it.by == WroteBy.AI })
        assertEquals(0, cards.rewrite(ids))
    }

    @Test fun aNumberNoSourceHasKeepsTheRulesWords(): Unit = runBlocking {
        aiReady(what = "Gold price rose 9.9% on Monday.")
        many(1)
        night()
        assertFalse("9.9" in findings().single().what)
    }

    // R4.1, 3: a level for a source that is usually confirmed

    private suspend fun blog(findings: Int, confirmed: Int) = store.quiet {
        put(Tables.source, Source(id = "s1", kind = SourceKind.FEED, title = "Printly blog", address = "https://printly.example/feed", trust = 2,
            trustWhy = "A personal blog", createdAt = now))
        for (i in 1..findings) {
            put(Tables.finding, Finding(id = "f$i", kind = FindingKind.NEWS, title = "Story $i", what = "x", foundAt = now))
            put(Tables.findingSource, FindingSource(id = "a$i", findingId = "f$i", position = 0, sourceId = "s1", url = "https://printly.example/$i",
                canonicalUrl = "https://printly.example/$i", title = "Story $i", site = "printly.example", trust = 2))
            if (i <= confirmed) put(Tables.findingSource, FindingSource(id = "b$i", findingId = "f$i", position = 1, url = "https://rbi.org.in/$i",
                canonicalUrl = "https://rbi.org.in/$i", title = "Story $i", site = "rbi.org.in", role = SourceRole.CONFIRMS, trust = 5))
        }
    }

    @Test fun twentyFindingsWithTwelveConfirmedRaiseLevelTwoToThreeOnceAndUndoStays(): Unit = runBlocking {
        blog(findings = 20, confirmed = 12)
        sources.run(context(online = false))
        assertEquals(3, store.get(Tables.source, "s1")!!.trust)
        val line = log().single()
        assertEquals("Trusting Printly blog a level more: usually confirmed", line.did)
        assertEquals(Undo.CAN, line.undo)
        sources.run(context(online = false))
        assertEquals(1, log().size)
        store.undo(line.id)
        sources.run(context(online = false))
        assertEquals(2, store.get(Tables.source, "s1")!!.trust)
    }

    @Test fun elevenConfirmedChangeNothing(): Unit = runBlocking {
        blog(findings = 20, confirmed = 11)
        sources.run(context(online = false))
        assertEquals(2, store.get(Tables.source, "s1")!!.trust)
        assertTrue(log().isEmpty())
    }

    // I7.3: a site I keep reading

    private suspend fun opened(site: String, times: Int, topics: List<String>) = store.quiet {
        for (i in 1..times) {
            val id = "$site-$i"
            put(Tables.finding, Finding(id = id, kind = FindingKind.NEWS, title = id, what = "x", foundAt = now))
            put(Tables.findingSource, FindingSource(id = "src-$id", findingId = id, position = 0, url = "https://$site/$i", canonicalUrl = "https://$site/$i",
                title = id, site = site))
            put(Tables.signal, Signal(id = "sig-$id", at = now, kind = SignalKind.OPENED, itemKind = Kind.FINDING, itemId = id, topicId = topics[i % topics.size]))
        }
    }

    private fun feedAt(site: String) = net.on("https://$site", """<?xml version="1.0"?><rss version="2.0"><channel><title>$site</title>
        <item><title>A</title><link>https://$site/1</link></item></channel></rss>""", headers = mapOf("Content-Type" to "application/rss+xml"))

    @Test fun fiveOpensFromTwoTopicsGiveOneAskAndASecondSiteWaitsFourteenDays(): Unit = runBlocking {
        opened("thehindubusinessline.com", 6, listOf("t1", "t2"))
        opened("lonely.com", 9, listOf("t1"))
        feedAt("thehindubusinessline.com")
        sources.run(context())
        val ask = asks().single()
        assertEquals("You read thehindubusinessline.com often. Follow it?", ask.title)
        assertEquals("You opened 6 of its stories in 30 days.", ask.why)
        assertContains(ask.action, "follow_source")
        clock.forward(days = 3)
        opened("second.com", 5, listOf("t1", "t2"))
        feedAt("second.com")
        sources.run(context())
        assertEquals(1, asks().size)
        clock.forward(days = 11)
        sources.run(context())
        assertEquals(listOf("You read thehindubusinessline.com often. Follow it?", "You read second.com often. Follow it?"), asks().map { it.title })
    }

    @Test fun offlineNothingIsAskedAndNineOpensFromOneTopicGiveNone(): Unit = runBlocking {
        opened("thehindubusinessline.com", 6, listOf("t1", "t2"))
        sources.run(context(online = false))
        assertTrue(asks().isEmpty())
        assertTrue(net.asked.isEmpty())
    }

    // RO-R3: not only the best 40

    @Test fun everyVideoGetsItsLineAlsoBeyondTheBestForty(): Unit = runBlocking {
        topic()
        val ids = (1..41).map { "v$it" }
        store.quiet {
            for (id in ids) put(Tables.finding, Finding(id = id, kind = FindingKind.EPISODE, title = "Gold talk $id", what = "About gold.",
                url = "https://example.com/$id", topicId = "t1", foundAt = now))
        }
        for (id in ids) store.db.item().add(Item(id = "i-$id", topicId = "t1", url = "https://example.com/$id", canonicalUrl = "https://example.com/$id",
            title = "Gold talk $id", seenAt = clock.now(), findingId = id))
        read.run(context())
        assertEquals(List(41) { "Fits What moves gold: gold." }, findings().map { it.worthTime })
    }

    @Test fun anAppFromApplesStoreBecomesACardThatSaysItsPriceAndThatItIsForIphone(): Unit = runBlocking {
        topic(title = "Kiln apps", must = listOf("kiln"))
        net.on("itunes.apple.com/search", """{"results":[{"trackName":"Kiln Log","trackViewUrl":"https://apps.apple.com/in/app/kiln-log/id2",
            "formattedPrice":"₹499","description":"Kiln Log keeps a record of every firing and draws its curve."}]}""")
        val hit = appStore(http, PlanQuery("kiln", Place.APPS, "en"), 0).single()
        item(hit.url, hit.title, summary = hit.summary)
        night()
        val f = findings().single()
        assertEquals(FindingKind.APP, f.kind)
        assertTrue(f.what.endsWith("₹499 · iPhone only, listed for the idea"), f.what)
        assertTrue("Price on the App Store" !in f.what + f.body, f.what + f.body)
        assertTrue(net.asked.none { it.url.host == "apps.apple.com" }, "its web page isn't read")
    }
}
