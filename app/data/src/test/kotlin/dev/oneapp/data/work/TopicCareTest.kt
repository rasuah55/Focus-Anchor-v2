package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.money.Rates
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import dev.oneapp.core.net.Pacer
import dev.oneapp.core.research.TopicRules
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.today
import dev.oneapp.data.AiDesk
import dev.oneapp.data.MoneyBook
import dev.oneapp.data.RestStore
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.StatusBook
import dev.oneapp.data.Store
import dev.oneapp.data.action.ActionRunner
import dev.oneapp.data.action.CommonActions
import dev.oneapp.data.action.TopicActions
import dev.oneapp.data.memoryStore
import dev.oneapp.data.query.Sensitivity
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** I5.1, I6.1, I6.2 and I1.1: the night's care of topics, over the real handlers and the real database. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TopicCareTest {
    @get:Rule val folder = TemporaryFolder()

    private val clock = TestClock("2027-03-01T05:00")
    private val store = memoryStore(clock)
    private val status = StatusBook(store.db, clock)
    private val http = Http(OkHttpClient.Builder().addInterceptor(FakeNet()).build(), Pacer(RestStore(status), clock) {})
    private val settings = SettingsBook(store)
    private val keys = object : Keys { override fun get(name: KeyName): String? = null }
    private val desk by lazy { AiDesk(http, keys, MoneyBook(store, settings, Rates(http)), settings, store, folder.root, { false }) }
    private val runner by lazy { ActionRunner(store, listOf(CommonActions(), TopicActions(desk))) }
    private val care by lazy { TopicCare(store, settings, Sensitivity(store.db)) { action, by, why -> runner.run(action, by, why) } }

    @After fun close() = store.db.close()

    private suspend fun setup(rows: suspend Store.Tx.() -> Unit) = store.write(By.ME, Action.AddNote("setup")) { did = "Set up"; rows() }

    private fun ago(days: Long) = clock.now() - days * DAY_MS
    private suspend fun night() = care.run(clock.today().toString())

    private suspend fun <T : KeptRow> all(table: Table<T>): List<T> = store.db.daoOf(table).many(RoomRawQuery("SELECT * FROM ${table.name} WHERE deletedAt IS NULL"))
    private suspend fun topic(id: String) = store.any(Tables.topic, id)!!
    private suspend fun asks(kind: AskKind) = all(Tables.ask).filter { it.kind == kind }

    private suspend fun add(id: String, state: TopicState = TopicState.ACTIVE, since: Long = 46, plan: TopicPlan = TopicPlan(), kind: TopicKind = TopicKind.INTEREST,
        resumeOn: String? = null, preset: String? = null, next: Long? = null) = setup {
        put(Tables.topic, Topic(id = id, kind = kind, title = "Topic $id", sentence = id, plan = plan, state = state, stateSince = ago(since), resumeOn = resumeOn,
            preset = preset, lastCheckedAt = clock.now(), nextCheckAt = next, createdAt = ago(200), updatedAt = ago(since)))
    }

    /** Six looks that found nothing, over the last 40 days. */
    private suspend fun looks(topicId: String) {
        for (i in 0..5) store.db.run().add(Run(id = "$topicId-$i", kind = RunKind.ONCE, topicId = topicId, day = "2027-01-01",
            startedAt = ago(40L - i * 8), state = RunState.OK))
    }

    private suspend fun opened(daysAgo: Long) = setup {
        put(Tables.digest, Digest(id = "d$daysAgo", kind = DigestKind.DAILY, day = "d", builtAt = ago(daysAgo), openedAt = ago(daysAgo), standing = "x")
            .copy(day = clock.today().minusDays(daysAgo).toString()))
    }

    private suspend fun setPause(value: String) = store.write(By.ME, Action.ChangeSetting(Settings.alonePause.key, value)) {
        did = "Changed a setting"
        put(Tables.setting, SettingRow(Settings.alonePause.key, Settings.alonePause.write(value)))
    }

    // I6.1

    @Test fun aTopicEndsTheDayAfterItsDateAndAsksOnce(): Unit = runBlocking {
        add("gold", plan = TopicPlan(untilDate = "2027-03-01"))
        night()
        assertEquals(TopicState.ACTIVE, topic("gold").state)
        clock.forward(days = 1)
        night()
        night()
        assertEquals(TopicState.ENDED, topic("gold").state)
        val ask = asks(AskKind.KEEP_TOPIC).single()
        assertEquals("Topic gold: it's over. Keep following it?", ask.title)
        assertEquals(RowJson.encodeToString(Action.serializer(), Action.ResumeTopic("gold")), ask.action)
    }

    @Test fun anEndingIUndidIsNotDoneAgain(): Unit = runBlocking {
        add("gold", plan = TopicPlan(untilDate = "2027-02-01"))
        night()
        val line = all(Tables.log).single { it.aboutId == "gold" }
        runner.run(Action.UndoEntry(line.id))
        assertEquals(TopicState.ACTIVE, topic("gold").state)
        clock.forward(days = 1)
        night()
        assertEquals(TopicState.ACTIVE, topic("gold").state)
    }

    @Test fun aPauseThatRunsUntilTodayIsResumed(): Unit = runBlocking {
        add("gold", state = TopicState.PAUSED, resumeOn = "2027-03-01")
        add("oil", state = TopicState.PAUSED, resumeOn = "2027-03-02")
        night()
        assertEquals(TopicState.ACTIVE, topic("gold").state)
        assertEquals(TopicState.PAUSED, topic("oil").state)
    }

    // I6.2

    @Test fun sixEmptyLooksOver46DaysAtHomeArePaused(): Unit = runBlocking {
        add("phones")
        looks("phones")
        for (d in 0L..45) opened(d)
        night()
        val t = topic("phones")
        assertEquals(TopicState.PAUSED, t.state)
        assertEquals(TopicRules.NO_NEWS, t.stateWhy)
        assertEquals(clock.now() + 30 * DAY_MS, t.nextCheckAt)
        assertEquals(TopicRules.NO_NEWS, all(Tables.log).single { it.aboutId == "phones" }.did)
    }

    @Test fun with20OfThemAwayNothingIsPaused(): Unit = runBlocking {
        add("phones")
        looks("phones")
        for (d in 0L..45) if (d !in 10L..29) opened(d)
        night()
        assertEquals(TopicState.ACTIVE, topic("phones").state)
    }

    @Test fun nothingIsPausedWhileIAmAwayOrWhenItIsOff(): Unit = runBlocking {
        add("phones")
        looks("phones")
        opened(46)
        night()
        assertEquals(TopicState.ACTIVE, topic("phones").state)
        for (d in 0L..45) opened(d)
        setPause("off")
        night()
        assertEquals(TopicState.ACTIVE, topic("phones").state)
    }

    @Test fun twoDueTheSameNightPauseOneAndTheOtherAWeekLater(): Unit = runBlocking {
        add("a")
        add("b")
        looks("a")
        looks("b")
        night()
        night()
        assertEquals(1, all(Tables.topic).count { it.state == TopicState.PAUSED })
        clock.forward(days = 7)
        night()
        assertEquals(2, all(Tables.topic).count { it.state == TopicState.PAUSED })
    }

    @Test fun aPauseIUndidStartsTheCountAgain(): Unit = runBlocking {
        add("phones")
        looks("phones")
        night()
        runner.run(Action.UndoEntry(all(Tables.log).single { it.aboutId == "phones" }.id))
        assertEquals(TopicState.ACTIVE, topic("phones").state)
        clock.forward(days = 8)
        night()
        assertEquals(TopicState.ACTIVE, topic("phones").state)
    }

    @Test fun askFirstAsksAndPausesNothingAndAYesStillGetsItsMonthlyLook(): Unit = runBlocking {
        add("phones")
        looks("phones")
        setPause("ask")
        night()
        night()
        assertEquals(TopicState.ACTIVE, topic("phones").state)
        val ask = asks(AskKind.KEEP_TOPIC).single()
        assertEquals("Pause Topic phones?" to "Nothing new for six weeks.", ask.title to ask.why)
        runner.run(RowJson.decodeFromString(Action.serializer(), ask.action), By.ME)
        assertEquals(By.APP, topic("phones").stateBy)
        assertEquals(clock.now() + 30 * DAY_MS, topic("phones").nextCheckAt)
    }

    @Test fun aNoNewsPauseEndsWhenSomethingIsFound(): Unit = runBlocking {
        add("phones")
        looks("phones")
        night()
        clock.forward(days = 30)
        setup { put(Tables.finding, Finding(id = "f", topicId = "phones", kind = FindingKind.NEWS, title = "A phone", what = "A phone.", foundAt = clock.now())) }
        night()
        assertEquals(TopicState.ACTIVE, topic("phones").state)
    }

    // The plans that wait, and decision days

    @Test fun aPlanNotStartedInTwoWeeksGoesToTheBinUnlessItWasImported(): Unit = runBlocking {
        add("old", state = TopicState.PLANNED, since = 14)
        add("young", state = TopicState.PLANNED, since = 13)
        add("radar", state = TopicState.PLANNED, since = 90, preset = "import:Solar pumps")
        night()
        assertEquals(setOf("young", "radar"), all(Tables.topic).map { it.id }.toSet())
    }

    @Test fun aDecisionDayBringsTheNextLookForward(): Unit = runBlocking {
        add("rate", plan = TopicPlan(knownDates = listOf("2027-03-03")), next = clock.now() + 7 * DAY_MS)
        night()
        clock.set("2027-03-02T18:00")
        assertEquals(clock.now(), topic("rate").nextCheckAt)
    }

    // I5.1

    private suspend fun notes(n: Int) = setup {
        for (i in 1..n) put(Tables.note, Note(id = "n$i", text = "Solar pumps, $i", createdAt = ago(i.toLong()), updatedAt = ago(i.toLong())))
    }

    @Test fun aPhraseInFiveNotesIsAskedOnce(): Unit = runBlocking {
        notes(5)
        night()
        night()
        val ask = asks(AskKind.START_TOPIC).single()
        assertEquals("Follow solar pumps?" to "It comes up in 5 things you read or wrote.", ask.title to ask.why)
        val planned = all(Tables.topic).single()
        assertEquals(TopicState.PLANNED, planned.state)
        assertEquals(RowJson.encodeToString(Action.serializer(), Action.StartTopic(planned.id)), ask.action)
    }

    @Test fun aPhraseInFourNotesIsNotAsked(): Unit = runBlocking {
        notes(4)
        night()
        assertTrue(asks(AskKind.START_TOPIC).isEmpty())
        assertTrue(all(Tables.topic).isEmpty())
    }

    // I1.1

    private suspend fun project(sensitive: Boolean = false) = setup {
        put(Tables.project, Project(id = "p", title = "Photo book", purpose = "sort and print family photos", stateSince = 0, lastWorkAt = 0, sensitive = sensitive,
            createdAt = 0, updatedAt = 0))
    }

    @Test fun aProjectIsOfferedOneWatchAndASensitiveOneNone(): Unit = runBlocking {
        project(sensitive = true)
        assertNull(care.offerWatch("p"))
        project()
        val id = assertNotNull(care.offerWatch("p"))
        assertEquals(id, care.offerWatch("p"))
        val watch = topic(id)
        assertEquals(listOf("For Photo book", "p"), listOf(watch.title, watch.parentId))
        assertEquals(TopicState.PLANNED, watch.state)
        assertTrue(watch.plan.queries.isNotEmpty() && watch.plan.queries.none { "Photo book" in it.text })
        runner.run(Action.StartTopic(id))
        assertNull(care.offerWatch("p"))
    }

    @Test fun aRunningWatchFollowsItsProjectUntilIChangeIt(): Unit = runBlocking {
        project()
        val id = care.offerWatch("p")!!
        runner.run(Action.StartTopic(id))
        setup { put(Tables.task, Task(id = "t", text = "scan old negatives, scan slides, scan negatives", projectId = "p", createdAt = 0, updatedAt = 0)) }
        clock.forward(days = 7)
        night()
        assertTrue("negatives" in topic(id).plan.may)
        runner.run(Action.EditTopic(id, plan = topic(id).plan.copy(may = listOf("mine"))))
        clock.forward(days = 7)
        night()
        assertEquals(listOf("mine"), topic(id).plan.may)
    }
}
