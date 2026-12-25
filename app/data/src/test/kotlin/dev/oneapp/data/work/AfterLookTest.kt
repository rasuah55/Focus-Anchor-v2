package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.money.Rates
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import dev.oneapp.core.net.Pacer
import dev.oneapp.data.AiDesk
import dev.oneapp.data.MoneyBook
import dev.oneapp.data.RestStore
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.StatusBook
import dev.oneapp.data.action.link
import dev.oneapp.data.memoryStore
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AfterLookTest {
    @get:Rule val folder = TemporaryFolder()

    private val clock = TestClock("2027-01-04T07:30")
    private val store = memoryStore(clock)
    private val status = StatusBook(store.db, clock)
    private val net = FakeNet()
    private val http = Http(net.client(), Pacer(RestStore(status), clock) {})
    private val settings = SettingsBook(store)
    private var key: String? = null
    private val keys = object : Keys { override fun get(name: KeyName) = key.takeIf { name == KeyName.OPENROUTER } }
    private val ai = AiDesk(http, keys, MoneyBook(store, settings, Rates(http)), settings, store, java.io.File("build/tmp/ai"), { true })
    private val asked = mutableListOf<Action>()
    private val after = AfterLook(store, status, http, ai) { action, by, _ ->
        asked += action
        // What topics' ResumeTopic does to the row, so the account after it can be seen.
        if (action is Action.ResumeTopic) store.write(by, action) {
            val t = get(Tables.topic, action.topicId)!!
            put(Tables.topic, t.copy(state = TopicState.ACTIVE, stateWhy = null, stateSince = now))
            did = "Following ${t.title} again"
            about = Kind.TOPIC to t.id
        }
    }

    @After fun close() = store.db.close()

    private suspend fun topic(plan: TopicPlan = TopicPlan(), state: TopicState = TopicState.ACTIVE, why: String? = null, by: By = By.ME, everyDays: Double = 2.0): Topic {
        val t = Topic(id = "t1", kind = TopicKind.INTEREST, title = "What moves gold", sentence = "gold", plan = plan, state = state, stateWhy = why, stateBy = by,
            stateSince = clock.now(), everyDays = everyDays, createdAt = clock.now(), updatedAt = clock.now())
        store.write(By.ME, Action.ResumeTopic("setup")) { put(Tables.topic, t); did = "Set up" }
        return t
    }

    private suspend fun finding(id: String, what: String, kind: FindingKind = FindingKind.NEWS, url: String = "https://example.com/$id", publishedAt: Long? = clock.now()) = store.quiet {
        put(Tables.finding, Finding(id = id, kind = kind, title = id, what = what, topicId = "t1", url = url, publishedAt = publishedAt, foundAt = now, importance = 0.5))
        put(Tables.findingSource, FindingSource(id = "s-$id", findingId = id, position = 0, url = url, canonicalUrl = url, title = id, site = "example.com"))
    }

    private suspend fun made(kind: FindingKind) = store.db.daoOf(Tables.finding)
        .many(RoomRawQuery("SELECT * FROM finding WHERE kind = '${kind.name}' AND deletedAt IS NULL ORDER BY title"))

    private suspend fun sourcesOf(id: String) =
        store.db.daoOf(Tables.findingSource).many(RoomRawQuery("SELECT * FROM finding_source WHERE findingId = '$id' ORDER BY position"))

    private suspend fun log(action: Action, did: String) { store.write(By.ME, action) { this.did = did; about = Kind.TOPIC to "t1"; put(Tables.ask, Ask(id = did, kind = AskKind.TASTE, title = did, why = did, action = "{}", createdAt = now, fadesAt = now)) } }

    @Test fun aNewTopicGetsOneAccountOnce(): Unit = runBlocking {
        topic()
        for (i in 1..3) finding("f$i", "Thing $i happened.")
        after.run("t1")
        clock.forward(days = 1)
        after.run("t1")
        val account = made(FindingKind.ACCOUNT).single()
        assertEquals("What moves gold: where things stand", account.title)
        assertContains(account.what, "Thing 2 happened.")
        assertEquals(3, sourcesOf(account.id).size)
    }

    @Test fun aiWordsTheAccountAndKeepsOnlyQuotedFacts(): Unit = runBlocking {
        key = "sk-test"
        net.on("endpoints/zdr", """{"data":[{"model_id":"deepseek/deepseek-v4.1-flash-1214","provider_name":"p","tag":"p/fp8","status":0,"context_length":64000,
            "supported_parameters":["structured_outputs"],"pricing":{"prompt":"0.00000005","completion":"0.0000002"}}]}""")
        val answer = """{"short":"Gold rose. It is time to buy.","body":"Banks bought gold.","facts":[
            {"text":"Banks bought","source":1,"quote":"Central banks bought gold","guess":false},
            {"text":"Made up","source":1,"quote":"Gold will double next year","guess":false}],"disputed":null,"unclear":null}"""
        net.on("chat/completions", """{"choices":[{"message":{"content":${JsonPrimitive(answer)}}}],"usage":{"cost":0.001}}""")
        topic()
        finding("f1", "Central banks bought gold in March.")
        after.run("t1")
        val account = made(FindingKind.ACCOUNT).single()
        assertEquals(WroteBy.AI, account.by)
        assertEquals("Gold rose.", account.what)
        assertEquals(listOf("Banks bought"), account.facts.map { it.text })
        assertEquals("What moves gold: where things stand", account.title)
    }

    @Test fun noAccountWithoutStartAccountOrFindings(): Unit = runBlocking {
        topic(TopicPlan(startAccount = false))
        finding("f1", "Thing happened.")
        after.run("t1")
        assertEquals(0, made(FindingKind.ACCOUNT).size)
    }

    @Test fun anEmptyResumeGivesNoAccount(): Unit = runBlocking {
        topic()
        log(Action.PauseTopic("t1"), "Paused gold")
        clock.forward(days = 30)
        log(Action.ResumeTopic("t1"), "Following gold again")
        after.run("t1")
        assertEquals(0, made(FindingKind.ACCOUNT).size)
    }

    @Test fun aResumeGivesTheLinesOfThePause(): Unit = runBlocking {
        clock.set("2027-03-12T09:00")
        topic()
        finding("old", "Before the pause.")
        clock.forward(minutes = 1)
        log(Action.PauseTopic("t1"), "Paused gold")
        clock.set("2027-04-03T09:00")
        finding("mid", "Central banks bought gold.")
        clock.set("2027-05-04T09:00")
        log(Action.ResumeTopic("t1"), "Following gold again")
        after.run("t1")
        after.run("t1")
        val account = made(FindingKind.ACCOUNT).single()
        assertEquals("While it was paused (12 March to 4 May)", account.title)
        assertContains(account.body, "3 April: Central banks bought gold.")
    }

    @Test fun aNoNewsPauseEndsWhenALookFindsSomething(): Unit = runBlocking {
        topic(state = TopicState.PAUSED, why = "Paused: nothing new for six weeks", by = By.APP)
        log(Action.PauseTopic("t1"), "Paused gold")
        after.run("t1")
        assertEquals(emptyList(), asked)
        clock.forward(days = 30)
        finding("f1", "Something new.")
        after.run("t1")
        assertEquals(listOf<Action>(Action.ResumeTopic("t1")), asked)
        assertContains(made(FindingKind.ACCOUNT).single().body, "Something new.")
    }

    @Test fun aResumeITookBackIsNotDoneAgain(): Unit = runBlocking {
        topic(state = TopicState.PAUSED, why = "Paused: nothing new for six weeks", by = By.APP)
        clock.forward(days = 30)
        finding("f1", "Something new.")
        store.write(By.APP, Action.ResumeTopic("t1")) {
            did = "Following gold again"; about = Kind.TOPIC to "t1"
            put(Tables.topic, get(Tables.topic, "t1")!!.copy(state = TopicState.ACTIVE, stateWhy = null))
        }.let { store.undo(it!!) }
        after.run("t1")
        assertEquals(emptyList(), asked)
    }

    @Test fun myOwnPauseStays(): Unit = runBlocking {
        topic(state = TopicState.PAUSED, by = By.ME)
        clock.forward(days = 3)
        finding("f1", "Something new.")
        after.run("t1")
        assertEquals(emptyList(), asked)
        assertEquals(0, made(FindingKind.ACCOUNT).size)
    }

    @Test fun aChangedNumberIsSaidForATopicLookedAtWeekly(): Unit = runBlocking {
        topic(TopicPlan(startAccount = false), everyDays = 7.0)
        clock.set("2026-11-20T09:00")
        finding("nov", "US card late payments were 3.2% in November.")
        clock.set("2026-12-20T09:00")
        finding("dec", "US card late payments reached 3.5% in December.")
        after.run("t1")
        after.run("t1")
        val shift = made(FindingKind.SHIFT).single()
        assertEquals("What moves gold: 3.2% in November, 3.5% in December", shift.title)
        assertEquals(listOf("https://example.com/nov", "https://example.com/dec"), sourcesOf(shift.id).map { it.url })
    }

    @Test fun noChangedNumberForATopicLookedAtOften(): Unit = runBlocking {
        topic(TopicPlan(startAccount = false), everyDays = 6.0)
        clock.set("2026-11-20T09:00")
        finding("nov", "US card late payments were 3.2% in November.")
        clock.set("2026-12-20T09:00")
        finding("dec", "US card late payments reached 3.5% in December.")
        after.run("t1")
        assertEquals(0, made(FindingKind.SHIFT).size)
    }

    @Test fun aDiscussionCardGetsViewsFromHackerNewsOnce(): Unit = runBlocking {
        net.on("/items/41", """{"id":41,"children":[{"id":1,"text":"Works well for us","children":[{"id":2,"text":"It&#x27;s worse on long texts","children":[]}]}]}""")
        topic(TopicPlan(startAccount = false))
        finding("d", "A thread.", FindingKind.DISCUSSION, url = "https://news.ycombinator.com/item?id=41")
        after.run("t1")
        after.run("t1")
        val body = made(FindingKind.DISCUSSION).single().body
        assertEquals(
            "For: [“Works well for us”](https://news.ycombinator.com/item?id=1)\n" +
                "Against: [“It's worse on long texts”](https://news.ycombinator.com/item?id=2)\n\n1 thread, 2 comments", body)
        assertEquals(1, net.asked.size)
    }

    @Test fun talkThatTurnedDoubtfulIsSaidOnceAMonth(): Unit = runBlocking {
        fun thread(id: Int, forCount: Int, against: Int) = """{"id":$id,"children":[""" +
            (List(forCount) { "Works well" } + List(against) { "Broken" } + List(40 - forCount - against) { "Hm" })
                .mapIndexed { i, text -> """{"id":${id * 100 + i},"text":"$text","children":[]}""" }.joinToString(",") + "]}"
        val now = clock.now() / 1000
        net.on("search_by_date", """{"nbHits":1,"hits":[{"objectID":"8","num_comments":40}]}""")
        net.on("created_at_i%3C%3D$now", """{"nbHits":1,"hits":[{"objectID":"9","num_comments":40}]}""")
        net.on("/items/8", thread(8, 14, 2)).on("/items/9", thread(9, 4, 2))
        topic(TopicPlan(startAccount = false, queries = listOf(PlanQuery("small models", Place.FORUMS))))
        after.run("t1")
        after.run("t1")
        assertEquals("On Hacker News, talk on What moves gold turned more doubtful: 4 weeks against the 4 before.", made(FindingKind.SHIFT).single().title)
        assertTrue(net.asked.size == 4)
    }

    @Test fun offlineNothingIsSaidAndItIsTriedAgain(): Unit = runBlocking {
        net.offline = true
        topic(TopicPlan(startAccount = false, queries = listOf(PlanQuery("small models", Place.FORUMS))))
        after.run("t1")
        assertEquals(null, status.get("talk:t1"))
    }

    private suspend fun relied(repo: String, leansOn: Boolean) = store.write(By.ME, Action.ResumeTopic("setup")) {
        put(Tables.project, Project(id = "p", title = "Photo book", createdAt = now, updatedAt = now, stateSince = now, lastWorkAt = now))
        put(Tables.decision, Decision(id = "d", projectId = "p", choice = "Use it", leansOn = if (leansOn) listOf(repo) else emptyList(), decidedAt = now))
        did = "Set up"
    }

    @Test fun aRepositoryILeanOnThatIsArchivedIsSaidOnceAWeek(): Unit = runBlocking {
        net.on("api.github.com/repos/me/photo-sorter", """{"full_name":"me/photo-sorter","stargazers_count":3,"archived":true}""")
        net.on("releases.atom", """<?xml version="1.0"?><feed xmlns="http://www.w3.org/2005/Atom"><title>r</title></feed>""")
        relied("https://github.com/me/photo-sorter", true)
        val step = RepoStep(store, status, http, keys)
        fun context() = StepContext("2027-01-04", clock.now() + 60_000, true, clock)
        step.run(context())
        clock.forward(days = 2)
        step.run(context())
        assertEquals(2, net.asked.size)
        clock.forward(days = 6)
        step.run(context())
        val news = made(FindingKind.RELEASE).single()
        assertEquals("photo-sorter looks abandoned", news.title)
        assertEquals("Its owner archived it.", news.what)
        assertEquals("Photo book relies on it.", news.whyMe)
    }

    @Test fun aFindingThatHelpsASensitiveProjectIsNotSentWithTheOthers(): Unit = runBlocking {
        key = "sk-test"
        topic()
        finding("f1", "Central banks bought gold in March.")
        finding("f2", "A new rule taxes gold.")
        store.write(By.ME, Action.BuildDigest("x")) {
            did = "Added a project"
            put(Tables.project, Project(id = "p1", title = "Tax papers", sensitive = true, stateSince = now, lastWorkAt = now, createdAt = now, updatedAt = now))
            link(Kind.FINDING to "f2", Kind.PROJECT to "p1", LinkRole.HELPS, By.APP)
        }
        after.run("t1")
        assertTrue(net.asked.none { "chat/completions" in it.url.toString() || "endpoints/zdr" in it.url.toString() }, net.asked.toString())
        assertEquals(1, made(FindingKind.ACCOUNT).size)
    }

    // RO-R3: what people say on the forums I follow

    private suspend fun forum(address: String, url: String) {
        store.quiet {
            put(Tables.source, Source(id = "forum", kind = SourceKind.FORUM, title = "A forum", address = address, createdAt = now))
            put(Tables.finding, Finding(id = "d", kind = FindingKind.DISCUSSION, title = "d", what = "A thread.", topicId = "t1", url = url, foundAt = now))
            put(Tables.findingSource, FindingSource(id = "s-d", findingId = "d", position = 0, sourceId = "forum", url = url, canonicalUrl = url, title = "d", site = "x"))
        }
    }

    @Test fun aDiscourseTopicWithSixRepliesGivesTwoQuotesACountAndLinksAndNoNames(): Unit = runBlocking {
        fun post(n: Int, html: String) = """{"post_number":$n,"post_type":1,"username":"priya$n","name":"Priya $n","cooked":"$html"}"""
        val posts = listOf(
            post(1, "<p>It works well, says the opening post.</p>"),
            post(2, "<aside class='quote'><blockquote><p>It is broken.</p></blockquote></aside><p>Works well for us</p>"),
            post(3, "<p>Hm</p>"), post(4, "<p>It is worse on long texts</p>"), post(5, "<p>Hm</p>"), post(6, "<p>Hm</p>"), post(7, "<p>Hm</p>"),
        )
        net.on("/t/12.json", """{"posts_count":7,"post_stream":{"posts":[${posts.joinToString(",")}]}}""")
        topic(TopicPlan(startAccount = false))
        forum("https://talk.example.org/latest.rss", "https://talk.example.org/t/small-models/12")
        after.run("t1")
        after.run("t1")
        val body = made(FindingKind.DISCUSSION).single().body
        assertEquals(
            "For: [“Works well for us”](https://talk.example.org/t/small-models/12/2)\n" +
                "Against: [“It is worse on long texts”](https://talk.example.org/t/small-models/12/4)\n\nDiscussed in 6 replies", body)
        assertTrue("priya" !in body.lowercase())
        assertEquals(1, net.asked.size)
    }

    @Test fun aLobstersLinkPostIsFoundInTheForumsListAndItsCommentsAreRead(): Unit = runBlocking {
        net.on("/t/ai.json", """[{"short_id":"abc123","url":"https://blog.example.com/post","comment_count":1}]""")
        net.on("/s/abc123.json", """{"comment_count":1,"comments":[{"short_id_url":"https://lobste.rs/c/xyz","comment":"<p>Impressed by it</p>","commenting_user":"asha"}]}""")
        topic(TopicPlan(startAccount = false))
        forum("https://lobste.rs/t/ai.rss", "https://blog.example.com/post")
        after.run("t1")
        assertEquals("For: [“Impressed by it”](https://lobste.rs/c/xyz)\n\nDiscussed in 1 reply", made(FindingKind.DISCUSSION).single().body)
    }

    @Test fun aForumThatCannotBeReadLeavesTheCardForTheNextLook(): Unit = runBlocking {
        net.offline = true
        topic(TopicPlan(startAccount = false))
        forum("https://talk.example.org/latest.rss", "https://talk.example.org/t/small-models/12")
        after.run("t1")
        assertEquals("", made(FindingKind.DISCUSSION).single().body)
    }
}
