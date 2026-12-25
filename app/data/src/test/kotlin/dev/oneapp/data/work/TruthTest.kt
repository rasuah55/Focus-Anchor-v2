package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.FakeNet
import dev.oneapp.core.HOUR_MS
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import dev.oneapp.core.net.Pacer
import dev.oneapp.core.research.SearchDesk
import dev.oneapp.core.research.SearchMeter
import dev.oneapp.core.settings.Setting
import dev.oneapp.core.settings.Settings
import dev.oneapp.data.AiProviders
import dev.oneapp.data.RestStore
import dev.oneapp.data.RunBook
import dev.oneapp.data.SearchMemoryStore
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.StatusBook
import dev.oneapp.data.action.AppActions
import dev.oneapp.data.action.ActionRunner
import dev.oneapp.data.action.CommonActions
import dev.oneapp.data.action.NoteActions
import dev.oneapp.data.action.ProjectActions
import dev.oneapp.data.action.TaskActions
import dev.oneapp.data.action.UpdateEffects
import dev.oneapp.data.memoryStore
import dev.oneapp.data.query.Sensitivity
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** RO-U1 and RO-U2 below the screens: how often things are looked at, what is written from notes, providers ticked off, and what is sensitive. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TruthTest {
    @get:Rule val folder = TemporaryFolder()

    private val clock = TestClock()
    private val store = memoryStore(clock)
    private val status = StatusBook(store.db, clock)
    private val settings = SettingsBook(store)
    private val net = FakeNet()
    private val http = Http(net.client(), Pacer(RestStore(status), clock) { })
    private val noKeys = object : Keys { override fun get(name: KeyName): String? = null }
    private val noPaid = object : SearchMeter {
        override suspend fun freeLeftToday(name: String) = 100
        override suspend fun order(): List<String> = emptyList()
        override suspend fun mayPay(usd: Double) = false
        override suspend fun used(name: String, usd: Double) = 0.0
        override suspend fun down(name: String, why: String?) {}
    }
    private val look = LookStep(store, status, RunBook(store.db, clock, status), SearchDesk(http, noKeys, noPaid, SearchMemoryStore(status), clock), settings)
    private val feeds = FeedStep(store, http, clock)
    private val runner: ActionRunner =
        ActionRunner(store, listOf(ProjectActions(), TaskActions(), NoteActions(), CommonActions(), AppActions { action, by, why -> runner.run(action, by, why) }))
    private val effects = UpdateEffects(store, runner, clock)

    @After fun close() = store.db.close()

    private suspend fun <T> set(setting: Setting<T>, value: T) {
        store.write(By.ME, Action.ChangeSetting(setting.key, setting.write(value))) {
            did = "Changed a setting"
            put(Tables.setting, SettingRow(setting.key, setting.write(value)))
        }
    }

    private fun ctx() = StepContext(day = "2027-01-04", endsAt = clock.now() + HOUR_MS, online = true, clock = clock)

    private fun rss(entries: String) = """<?xml version="1.0"?><rss version="2.0"><channel><title>T</title>$entries</channel></rss>"""

    // Topics

    private suspend fun topic(): Topic {
        val t = Topic(id = "t1", kind = TopicKind.INTEREST, title = "Gold", sentence = "gold", plan = TopicPlan(queries = listOf(PlanQuery("gold"))),
            state = TopicState.ACTIVE, stateSince = clock.now(), nextCheckAt = clock.now(), createdAt = clock.now(), updatedAt = clock.now())
        store.db.daoOf(Tables.topic).add(t)
        return t
    }

    private suspend fun gold() = store.get(Tables.topic, "t1")!!

    private suspend fun lines() = store.db.logEntry().many(RoomRawQuery("SELECT * FROM log WHERE aboutId = 't1'") { })

    private suspend fun lookAgain() {
        clock.forward(hours = 24 * 40)
        look.run(ctx(), until = clock.now())
    }

    @Test fun aRhythmThatChangesByAThirdWritesOneLineThatCanBeTakenBack() = runTest {
        net.on("news.google.com", rss("")).on("bing.com/news", rss(""))
        topic()
        lookAgain()
        assertEquals(3.0, gold().everyDays, 0.001)
        val line = lines().single()
        assertEquals("Looking at Gold every 3 days now: little news", line.did)
        store.undo(line.id)
        assertEquals(2.0, gold().everyDays, 0.001)
        // Taken back, it stays for a month.
        clock.forward(hours = 24 * 3)
        look.run(ctx(), until = clock.now())
        assertEquals(2.0, gold().everyDays, 0.001)
        assertEquals(1, lines().size)
    }

    @Test fun withOffEveryRhythmStaysAsItIs() = runTest {
        net.on("news.google.com", rss("")).on("bing.com/news", rss(""))
        set(Settings.aloneRhythm, "off")
        topic()
        lookAgain()
        assertEquals(2.0, gold().everyDays, 0.001)
        assertEquals(emptyList(), lines())
    }

    @Test fun theLongestGapBetweenLooksIsMine() = runTest {
        net.on("news.google.com", rss("")).on("bing.com/news", rss(""))
        set(Settings.topicDaysMax, 7.0)
        topic()
        repeat(8) { lookAgain() }
        assertEquals(7.0, gold().everyDays, 0.001)
    }

    // Feeds

    private val address = "https://blog.example/feed.xml"

    private fun dated(n: Int, daysAgo: Int): String {
        val day = java.time.Instant.ofEpochMilli(clock.now() - daysAgo * DAY_MS).atZone(java.time.ZoneOffset.UTC)
        val date = java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME.format(day)
        return "<item><title>Post $n</title><link>https://blog.example/p$n</link><guid>g$n</guid><pubDate>$date</pubDate></item>"
    }

    private suspend fun readFeed(picked: Boolean, entries: String): Source {
        net.on(address, rss(entries))
        store.quiet { put(Tables.source, Source(id = "s1", kind = SourceKind.FEED, title = "Blog", address = address, picked = picked, createdAt = clock.now() - 90 * DAY_MS)) }
        feeds.run(ctx())
        return store.get(Tables.source, "s1")!!
    }

    @Test fun aFeedWithoutNewsForAMonthIsAskedLessThanOneWithNews() = runTest {
        set(Settings.feedMinutesMax, 2000)
        val quiet = readFeed(picked = false, entries = dated(1, 45) + dated(2, 60))
        assertEquals(2000, quiet.everyMinutes)
        assertEquals(clock.now() + 2000 * 60_000L, quiet.nextCheckAt)
    }

    @Test fun aBusyFeedIsAskedMoreOften() = runTest {
        val busy = readFeed(picked = false, entries = (1..40).joinToString("") { dated(it, it % 10 + 1) })
        assertTrue(busy.everyMinutes < 1000, "${busy.everyMinutes}")
    }

    @Test fun aSourceIPickedIsAskedAtLeastAsOftenAsISaid() = runTest {
        set(Settings.feedMinutesPicked, 120)
        assertEquals(120, readFeed(picked = true, entries = dated(1, 45)).everyMinutes)
    }

    @Test fun withOffAFeedKeepsItsGap() = runTest {
        set(Settings.aloneRhythm, "off")
        assertEquals(360, readFeed(picked = false, entries = dated(1, 45)).everyMinutes)
    }

    // Decisions and next steps from notes

    private suspend fun noteIn(text: String, id: String): String {
        val project = runner.run(Action.AddProject("Photo book")).ids.single()
        runner.run(Action.AddNote(text, projectId = project, id = id))
        return project
    }

    private suspend fun asks() = store.db.ask().many(RoomRawQuery("SELECT * FROM ask WHERE kind = 'FROM_NOTE'") { })

    private suspend fun decisions() = store.db.decision().many(RoomRawQuery("SELECT * FROM decision WHERE deletedAt IS NULL") { })

    @Test fun askFirstWritesNothingUntilIAskForIt() = runTest {
        set(Settings.aloneFromNotes, "ask")
        noteIn("going with matte paper instead of gloss because it hides marks", "n1")
        effects.applyUpdate("n1")
        effects.applyUpdate("n1")
        assertEquals(emptyList(), decisions())
        assertEquals("Add this decision to Photo book: matte paper?", asks().single().title)
        runner.run(Action.AnswerAsk(listOf(asks().single().id), yes = true))
        assertEquals("matte paper", decisions().single().choice)
    }

    @Test fun offWritesAndAsksNothing() = runTest {
        set(Settings.aloneFromNotes, "off")
        val project = noteIn("next time: order more clay", "n2")
        effects.applyUpdate("n2")
        assertNull(store.get(Tables.project, project)?.nextStep)
        assertEquals(emptyList(), asks())
    }

    // Providers

    @Test fun aProviderTickedOffIsInNoRequest() = runTest {
        fun entry(provider: String) = """{"model_id":"${Settings.aiModel.default}","provider_name":"$provider","tag":"${provider.lowercase()}","status":0,""" +
            """"supported_parameters":["structured_outputs"],"pricing":{"prompt":"0.0000001","completion":"0.0000001"}}"""
        net.on("endpoints/zdr", """{"data":[${entry("Alpha")},${entry("Zeta")}]}""")
        val providers = AiProviders(http, settings, status, clock, folder.newFolder(), "https://openrouter.ai")
        assertEquals(setOf("Alpha", "Zeta"), providers.usable().map { it.name }.toSet())
        set(Settings.aiProvidersOff, listOf("Alpha"))
        assertEquals(listOf("Zeta"), providers.usable().map { it.name })
        assertEquals(listOf("Alpha", "Zeta"), providers.providerNames())
    }

    // Sensitive

    @Test fun aNoteInASensitiveProjectSaysWhichOne() = runTest {
        val project = noteIn("a plain line", "n3")
        val sensitivity = Sensitivity(store.db)
        assertNull(sensitivity.why(Kind.NOTE, "n3"))
        runner.run(Action.TagSensitive(Kind.PROJECT, project, on = true))
        assertEquals("Photo book", sensitivity.why(Kind.NOTE, "n3")?.from)
        assertNull(sensitivity.why(Kind.PROJECT, project)!!.from)
    }
}
