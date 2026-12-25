package dev.oneapp.data.action

import androidx.room.Room
import androidx.room.RoomRawQuery
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.money.Rates
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import dev.oneapp.core.net.Pacer
import dev.oneapp.core.research.First
import dev.oneapp.data.AiDesk
import dev.oneapp.data.AppDatabase
import dev.oneapp.data.MoneyBook
import dev.oneapp.data.RestStore
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.StatusBook
import dev.oneapp.data.Store
import dev.oneapp.data.memoryStore
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TopicActionsTest {
    private val clock = TestClock("2026-12-22T09:00")
    private val store = memoryStore(clock)
    private val status = StatusBook(store.db, clock)
    private val http = Http(FakeNet().client(), Pacer(RestStore(status), clock) {})
    private val settings = SettingsBook(store)
    // No key: AI never answers, so every test here runs on the rules alone.
    private val keys = object : Keys { override fun get(name: KeyName): String? = null }
    private val ai = AiDesk(http, keys, MoneyBook(store, settings, Rates(http)), settings, store, java.io.File("build/tmp/ai"), { true })
    private val runner = ActionRunner(store, listOf(TopicActions(ai)))

    @After fun close() = store.db.close()

    private suspend fun <T : KeptRow> rows(table: Table<T>, where: String = "") =
        store.db.daoOf(table).many(RoomRawQuery("SELECT * FROM ${table.name} ${if (where.isEmpty()) "" else "WHERE $where"}"))

    private suspend fun planned(sentence: String, kind: TopicKind = TopicKind.INTEREST): Outcome = runner.run(Action.PlanTopic(sentence, kind))

    /** A topic that is being followed, made by the rules and started, as a test needs it. */
    private suspend fun following(sentence: String): Topic {
        val id = planned(sentence).ids.single()
        runner.run(Action.StartTopic(id))
        return store.get(Tables.topic, id)!!
    }

    @Test fun thePlanCallIsStoppedAfterEightSecondsAndBooked() = runBlocking {
        var cancelled = false
        val list = """{"data":[{"model_id":"deepseek/deepseek-v4.1-flash-1214","provider_name":"p1","tag":"p1/fp8","status":0,"context_length":64000,
            "supported_parameters":["structured_outputs"],"pricing":{"prompt":"0.00000005","completion":"0.0000002"}}]}"""
        val client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            if ("chat/completions" in chain.request().url.toString()) {
                repeat(2_000) { if (!chain.call().isCanceled()) Thread.sleep(10) }
                cancelled = chain.call().isCanceled()
                throw java.io.IOException("No answer")
            }
            chain.proceed(chain.request())
        }).addInterceptor(FakeNet().on("endpoints/zdr", list)).build()
        val http = Http(client, Pacer(RestStore(status), clock) {})
        val key = object : Keys { override fun get(name: KeyName) = "sk-test".takeIf { name == KeyName.OPENROUTER } }
        val desk = AiDesk(http, key, MoneyBook(store, settings, Rates(http)), settings, store, java.io.File("build/tmp/ai-slow"), { true })
        ActionRunner(store, listOf(TopicActions(desk))).run(Action.PlanTopic("gold prices", TopicKind.INTEREST))
        assertTrue(cancelled)
        val spend = rows(Tables.spend).single()
        assertFalse(spend.refId!!.startsWith("hold:"))
        assertTrue(spend.inr > 0.0)
    }

    @Test fun aSentenceBecomesOnePlannedTopicWithItsTitleAndEnd() = runTest {
        val out = planned("I want to follow what moves gold until March")
        val t = assertNotNull(store.get(Tables.topic, out.ids.single()))
        assertEquals("What moves gold", t.title)
        assertEquals(TopicState.PLANNED, t.state)
        assertEquals("2027-03-01", t.plan.untilDate)
        assertTrue(t.plan.queries.any { it.place == Place.NEWS })
        assertEquals("Planned What moves gold", out.line)
        assertEquals(1, rows(Tables.log).size)
    }

    @Test fun startingTwiceMakesOneTopicAndOneLogLine() = runTest {
        val id = planned("gold prices").ids.single()
        runner.run(Action.StartTopic(id))
        assertFailsWith<CantDo> { runner.run(Action.StartTopic(id)) }
        assertEquals(1, rows(Tables.topic).count { it.kind != TopicKind.AREA })
        assertEquals(TopicState.ACTIVE, store.get(Tables.topic, id)!!.state)
        assertEquals(2, rows(Tables.log).size)
    }

    @Test fun aSecondPlanWithTheSameTitleIsRefusedWhileItIsFollowed() = runTest {
        following("what moves gold")
        val error = assertFailsWith<CantDo> { planned("what moves gold") }
        assertEquals("You already follow What moves gold", error.message)
        assertEquals(1, rows(Tables.topic).count { it.kind != TopicKind.AREA })
    }

    @Test fun lessAboutMiningCompaniesGoesIntoNotWithItsLine() = runTest {
        val t = following("gold")
        val out = runner.run(Action.CorrectTopic(t.id, "less about mining companies"))
        assertEquals("I'll skip “mining companies” from now on.", out.line)
        assertContains(store.get(Tables.topic, t.id)!!.plan.not, "mining companies")
    }

    @Test fun everyThreeDaysSetsThePlanAndTheTopic() = runTest {
        val t = following("gold")
        runner.run(Action.CorrectTopic(t.id, "every 3 days"))
        val now = store.get(Tables.topic, t.id)!!
        assertEquals(3.0, now.plan.everyDays)
        assertEquals(3.0, now.everyDays)
    }

    @Test fun makeItBetterWithoutAiChangesNothing() = runTest {
        val t = following("gold")
        val before = store.get(Tables.topic, t.id)!!
        val error = assertFailsWith<CantDo> { runner.run(Action.CorrectTopic(t.id, "make it better")) }
        assertEquals("I couldn't work out what to change. Try “less about mining” or “weekly”.", error.message)
        assertEquals(before.plan, store.get(Tables.topic, t.id)!!.plan)
        assertEquals(2, rows(Tables.log).size)
    }

    @Test fun anAreaCannotGoInsideAnotherArea() = runTest {
        val a = runner.run(Action.PlanTopic("Money matters", TopicKind.AREA)).ids.single()
        val b = runner.run(Action.PlanTopic("Space science", TopicKind.AREA)).ids.single()
        runner.run(Action.StartTopic(a))
        runner.run(Action.StartTopic(b))
        val error = assertFailsWith<CantDo> { runner.run(Action.EditTopic(b, parentId = a)) }
        assertEquals("An area can't go inside another.", error.message)
        assertNull(store.get(Tables.topic, b)!!.parentId)
    }

    @Test fun startingAFinancePlanMakesTheFinanceAreaAndSetsItsParent() = runTest {
        val finance = First.topics.first { it.area == "Finance" }
        // The words of the ready plan itself: the rules take it whole.
        val id = planned(finance.title + ". " + finance.lookFor.joinToString(". ")).ids.single()
        assertEquals(finance.key, store.get(Tables.topic, id)!!.preset)
        runner.run(Action.StartTopic(id))
        val area = assertNotNull(rows(Tables.topic).singleOrNull { it.kind == TopicKind.AREA && it.title == "Finance" })
        assertEquals(area.id, store.get(Tables.topic, id)!!.parentId)
        assertTrue(rows(Tables.link, "role = 'LOOKS_IN' AND fromId = '$id'").isNotEmpty())
    }

    @Test fun anAppPauseKeepsTheAppAsWhoAndItsReason() = runTest {
        val t = following("gold")
        val reason = "Paused: nothing new for six weeks"
        val out = runner.run(Action.PauseTopic(t.id, reason = reason), by = By.APP)
        val paused = store.get(Tables.topic, t.id)!!
        assertEquals(TopicState.PAUSED, paused.state)
        assertEquals(By.APP, paused.stateBy)
        assertEquals(reason, paused.stateWhy)
        assertEquals(reason, out.line)
    }

    @Test fun pausingAndResumingEachWriteOneLogLineAboutTheTopic() = runTest {
        val t = following("gold")
        val pause = runner.run(Action.PauseTopic(t.id, until = "2027-03-01"))
        val resume = runner.run(Action.ResumeTopic(t.id))
        val pauseEntry = rows(Tables.log).single { it.id == pause.logId }
        val resumeEntry = rows(Tables.log).single { it.id == resume.logId }
        assertEquals(Kind.TOPIC, pauseEntry.aboutKind)
        assertEquals(t.id, pauseEntry.aboutId)
        assertEquals(Kind.TOPIC, resumeEntry.aboutKind)
        assertEquals(t.id, resumeEntry.aboutId)
        assertContains(resumeEntry.action, "\"resume_topic\"")
        assertEquals(1, rows(Tables.log, "action LIKE '%\"resume_topic\"%'").size)
        assertEquals(TopicState.ACTIVE, store.get(Tables.topic, t.id)!!.state)
    }

    @Test fun resumingAnEndedTopicClearsItsEnd() = runTest {
        val t = following("gold")
        store.write(By.ME, Action.ResumeTopic("setup")) {
            put(Tables.topic, store.get(Tables.topic, t.id)!!.copy(state = TopicState.ENDED, plan = t.plan.copy(untilDate = "2027-03-01", untilEvent = "the budget")))
            did = "Ended"; about = Kind.TOPIC to t.id
        }
        runner.run(Action.ResumeTopic(t.id))
        val back = store.get(Tables.topic, t.id)!!
        assertEquals(TopicState.ACTIVE, back.state)
        assertNull(back.plan.untilDate)
        assertNull(back.plan.untilEvent)
    }

    @Test fun stoppingFadesTheQuestionsWaitingAboutIt() = runTest {
        val t = following("gold")
        store.write(By.ME, Action.ResumeTopic("setup")) {
            put(Tables.ask, Ask(id = "keep-gold", kind = AskKind.KEEP_TOPIC, title = "Keep following?", why = "It's over", action = "{}",
                aboutKind = Kind.TOPIC, aboutId = t.id, createdAt = now, fadesAt = now + 1))
            did = "Asked"
        }
        runner.run(Action.StopTopic(t.id))
        assertEquals(TopicState.STOPPED, store.get(Tables.topic, t.id)!!.state)
        assertEquals(AskState.FADED, store.get(Tables.ask, "keep-gold")!!.state)
    }

    @Test fun editingTheRhythmSetsBothPlanAndTopic() = runTest {
        val t = following("gold")
        runner.run(Action.EditTopic(t.id, everyDays = 5.0))
        val now = store.get(Tables.topic, t.id)!!
        assertEquals(5.0, now.plan.everyDays)
        assertEquals(5.0, now.everyDays)
    }

    /** A runner whose AI answers this, after what `before` does while the request is on its way. */
    private fun withAi(answer: String, before: () -> Unit = {}): ActionRunner {
        val net = FakeNet().on("endpoints/zdr", """{"data":[{"model_id":"deepseek/deepseek-v4.1-flash-1214","provider_name":"p","tag":"p/fp8","status":0,"context_length":64000,
            "supported_parameters":["structured_outputs"],"pricing":{"prompt":"0.00000005","completion":"0.0000002"}}]}""")
            .on("chat/completions", """{"choices":[{"message":{"content":${JsonPrimitive(answer)}}}],"usage":{"cost":0.001}}""")
        val client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            if ("chat/completions" in chain.request().url.toString()) before()
            chain.proceed(chain.request())
        }).addInterceptor(net).build()
        val web = Http(client, Pacer(RestStore(status), clock) {})
        val key = object : Keys { override fun get(name: KeyName) = "sk-test".takeIf { name == KeyName.OPENROUTER } }
        val desk = AiDesk(web, key, MoneyBook(store, settings, Rates(web)), settings, store, java.io.File("build/tmp/ai2"), { true })
        return ActionRunner(store, listOf(TopicActions(desk)))
    }

    private val better = """{"title":"Gold","kind":"INTEREST","lookFor":["What moves it"],"queries":[{"text":"gold price drivers","place":"NEWS","language":"en"}],
        "must":["gold"],"may":[],"not":[],"languages":["en"],"everyDays":null,"depth":"AUTO","untilDate":null,"untilEvent":null,"opp":null,"question":null,"answers":[]}"""

    @Test fun aiPlanReplacesTheRulesAndKeepsMyEndAndTheReadyPlan(): Unit = runBlocking {
        val id = withAi(better).run(Action.PlanTopic("I want to follow what moves gold until March")).ids.single()
        val t = store.get(Tables.topic, id)!!
        assertEquals(listOf("What moves it"), t.plan.lookFor)
        assertEquals("2027-03-01", t.plan.untilDate)
        assertEquals("gold-drivers", t.preset)
    }

    @Test fun aiPlanThatComesAfterTheTopicWasStartedChangesNothing(): Unit = runBlocking {
        lateinit var id: String
        val slow = withAi(better) {
            runBlocking {
                id = rows(Tables.topic).single().id
                runner.run(Action.StartTopic(id))
            }
        }
        slow.run(Action.PlanTopic("gold prices"))
        assertTrue(store.get(Tables.topic, id)!!.plan.lookFor != listOf("What moves it"))
    }

    private suspend fun secretProject(field: String? = null): String {
        store.write(By.ME, Action.PlanTopic("x")) {
            did = "made"
            put(Tables.project, Project(id = "secret", title = "Diabetes diary", sensitive = true, field = field, stateSince = now, lastWorkAt = now, createdAt = now, updatedAt = now))
        }
        return "secret"
    }

    private fun lookFor(project: String) = Action.PlanTopic("Diabetes diary", TopicKind.OPPORTUNITY, forKind = Kind.PROJECT, forId = project)

    @Test fun aSensitiveProjectSearchesForItsFieldAndNeverItsTitle() = runTest {
        val project = secretProject("health writing")
        val topic = store.get(Tables.topic, runner.run(lookFor(project)).ids.single())!!
        val sent = (topic.plan.queries.map { it.text } + topic.plan.must + topic.plan.may + topic.title).joinToString(" ").lowercase()
        assertFalse("diabetes" in sent, sent)
        assertFalse("diary" in sent, sent)
        assertTrue("health writing" in sent, sent)
    }

    @Test fun aSensitiveProjectWithNoFieldAsksWhatToLookFor() = runTest {
        val project = secretProject()
        val refused = assertFailsWith<CantDo> { runner.run(lookFor(project)) }
        assertEquals("In a few words, what should I look for?", refused.message)
        assertTrue(rows(Tables.topic).isEmpty())
    }

    @Test fun aGoalMadeFromASensitiveProjectIsNotSearchedByItsWords(): Unit = runBlocking {
        val project = secretProject()
        val goal = ActionRunner(store, listOf(GrowthActions()))
            .run(Action.AddGoal("Manage diabetes", madeFromKind = Kind.PROJECT, madeFromId = project)).ids.single()
        val refused = assertFailsWith<CantDo> {
            runner.run(Action.PlanTopic("Manage diabetes", TopicKind.OPPORTUNITY, forKind = Kind.GOAL, forId = goal))
        }
        assertEquals("In a few words, what should I look for?", refused.message)
        assertTrue(rows(Tables.topic).isEmpty())
    }
}
