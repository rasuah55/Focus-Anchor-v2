package dev.oneapp.data.action

import androidx.room.Room
import androidx.room.RoomRawQuery
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import dev.oneapp.core.net.Pacer
import dev.oneapp.data.AiDesk
import dev.oneapp.core.money.Rates
import dev.oneapp.data.MoneyBook
import dev.oneapp.data.RestStore
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.StatusBook
import java.io.File
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.data.AppDatabase
import dev.oneapp.data.Store
import dev.oneapp.data.work.Redo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Records what the handler asked the research work to do. Nothing runs. */
private class RecordingStarter : ResearchStarter {
    val calls = mutableListOf<String>()
    override fun dig(kind: Kind, id: String) { calls += "dig:$kind:$id" }
    override fun check(topicId: String?) { calls += "check:$topicId" }
    override fun once(topicId: String, dig: Boolean) { calls += "once:$topicId:$dig" }
    override fun redo(findingId: String) { calls += "redo:$findingId" }
    override fun running(): Flow<Set<String>> = flowOf(emptySet())
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ResearchActionsTest {
    private val clock = TestClock("2027-01-05T07:30")
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build()
    private val store = Store(db, clock)
    private val starter = RecordingStarter()
    private val runner = ActionRunner(store, listOf(ResearchActions(starter), CommonActions()))

    @After fun close() = db.close()

    private suspend fun report() = runner.run(Action.ReportFinding("f1"))

    /** No key, so no AI, and no page is there: the quotes alone. */
    private fun redo(): Redo {
        val status = StatusBook(db, clock)
        val settings = SettingsBook(store)
        val http = Http(FakeNet().client(), Pacer(RestStore(status), clock) { })
        val noKeys = object : Keys { override fun get(name: KeyName): String? = null }
        val dir = File(ApplicationProvider.getApplicationContext<android.content.Context>().noBackupFilesDir, "ai")
        return Redo(store, AiDesk(http, noKeys, MoneyBook(store, settings, Rates(http)), settings, store, dir, { true }), http)
    }

    private suspend fun topic(id: String = "t1", title: String = "Gold") = store.db.daoOf(Tables.topic).add(
        Topic(id = id, kind = TopicKind.INTEREST, title = title, sentence = "gold", plan = TopicPlan(must = listOf("gold")),
            state = TopicState.ACTIVE, stateSince = clock.now(), createdAt = clock.now(), updatedAt = clock.now()))

    private suspend fun finding(id: String = "f1", what: String = "Gold fell 2% on Monday.", body: String = "", facts: List<Fact> = emptyList()) =
        store.quiet {
            put(Tables.finding, Finding(id = id, kind = FindingKind.NEWS, title = "Gold price falls", what = what, body = body, facts = facts,
                topicId = "t1", url = "https://example.com/gold", foundAt = clock.now()))
            put(Tables.findingSource, FindingSource(id = "s1", findingId = id, position = 1, url = "https://example.com/gold",
                canonicalUrl = "https://example.com/gold", title = "Gold", site = "example.com", excerpt = "Gold fell 2% on Monday, traders said."))
        }

    private suspend fun topics(): List<Topic> = store.db.daoOf(Tables.topic).many(RoomRawQuery("SELECT * FROM topic") { })


    // R3.2, 1: a card that is reported is marked, signalled, and handed to the rewrite; the log says so, and nothing can be undone.
    @Test fun reportingACardMarksItAndHandsItOver() = runTest {
        finding()
        val out = runner.run(Action.ReportFinding("f1", whatIsWrong = "The price is wrong"))
        assertEquals("You reported a card", out.line)
        assertNotNull(store.get(Tables.finding, "f1")!!.reportedAt)
        assertEquals(listOf("redo:f1"), starter.calls)
        val log = store.any(Tables.log, out.logId!!)!!
        assertEquals(Undo.NEVER, log.undo)
        assertEquals("The price is wrong", log.why)
    }

    @Test fun reportingACardThatIsGoneSaysSo() = runTest {
        val e = assertFailsWith<CantDo> { runner.run(Action.ReportFinding("nobody")) }
        assertEquals("That's gone.", e.message)
    }

    // R3.2, 1 and 2: the rewrite keeps the old text, and says so; a second report only drops facts.
    @Test fun aRewriteKeepsTheOldTextAndDropsAFactWhoseQuoteIsNotThere() = runTest {
        finding(facts = listOf(
            Fact("Gold fell 2%", source = 1, quote = "Gold fell 2% on Monday"),
            Fact("Gold rose 9%", source = 1, quote = "Gold rose 9% on Friday"),
        ))
        report()
        redo().redo("f1")
        val card = store.get(Tables.finding, "f1")!!
        assertEquals(listOf("Gold fell 2%"), card.facts.map { it.text }, "a made-up quote's fact isn't kept")
        assertTrue(card.body.endsWith("Written again on 5 January. Before: Gold fell 2% on Monday."), card.body)
    }

    @Test fun aSecondReportWritesNoSecondRewriteOnlyQuotes() = runTest {
        finding(facts = listOf(Fact("Gold fell 2%", source = 1, quote = "Gold fell 2% on Monday")))
        report()
        redo().redo("f1")
        val once = store.get(Tables.finding, "f1")!!.body
        redo().redo("f1")
        val twice = store.get(Tables.finding, "f1")!!
        assertEquals(once, twice.body, "the text is not written a second time")
        assertEquals(1, Regex("Written again on").findAll(twice.body).count())
    }

    // R1.2: "Dig deeper" writes its line, starts the dig, and cannot be undone.
    @Test fun digDeeperWritesItsLineAndStartsTheDig() = runTest {
        topic()
        val out = runner.run(Action.DigDeeper(Kind.TOPIC, "t1"))
        assertEquals("Started digging into gold", out.line)
        assertEquals(listOf("dig:TOPIC:t1"), starter.calls)
        assertEquals(Undo.NEVER, store.any(Tables.log, out.logId!!)!!.undo)
    }

    @Test fun digDeeperOnSomethingGoneSaysSo() = runTest {
        val e = assertFailsWith<CantDo> { runner.run(Action.DigDeeper(Kind.FINDING, "nobody")) }
        assertEquals("That's gone.", e.message)
        assertTrue(starter.calls.isEmpty())
    }

    // R1.2: asking the same question twice makes one topic.
    @Test fun lookUpOnceTwiceMakesOneTopic() = runTest {
        runner.run(Action.LookUpOnce("Are clay pots frost safe?"))
        val again = runner.run(Action.LookUpOnce("Are clay pots frost safe?"))
        val all = topics()
        assertEquals(1, all.size)
        assertEquals(TopicKind.QUESTION, all.single().kind)
        assertEquals("Are clay pots frost safe?", all.single().sentence)
        assertEquals("Looking up: Are clay pots frost safe", again.line)
        assertEquals(listOf("once:${all.single().id}:false"), starter.calls, "the second asking starts nothing")
    }

    @Test fun aQuestionThatMustNotLeaveThePhoneIsRefused() = runTest {
        val e = assertFailsWith<CantDo> { runner.run(Action.LookUpOnce("Is mail to ana@example.com safe?")) }
        assertEquals("I can't send that to a search. Try fewer words, without names or numbers.", e.message)
        assertTrue(topics().isEmpty())
    }

    // R1.2: "Check now" for one topic, and its log line names it.
    @Test fun checkNowForATopicWritesItsLine() = runTest {
        topic()
        val out = runner.run(Action.CheckNow("t1"))
        assertEquals("Looking for news about Gold", out.line)
        assertEquals(listOf("check:t1"), starter.calls)
    }

    @Test fun checkNowForATopicThatIsGoneSaysSo() = runTest {
        val e = assertFailsWith<CantDo> { runner.run(Action.CheckNow("nobody")) }
        assertEquals("That's gone.", e.message)
    }

    // R4.2, 1: blocking a source makes its unread findings DISMISSED; undo brings the rule and the findings back.
    @Test fun blockingASourceSetsAsideItsUnreadFindingsAndUndoRestoresThem() = runTest {
        store.quiet {
            put(Tables.source, Source(id = "src1", kind = SourceKind.SITE, title = "Printly blog", address = "https://printly.example/feed",
                home = "https://printly.example", createdAt = 0))
        }
        store.quiet {
            put(Tables.finding, Finding(id = "f1", kind = FindingKind.NEWS, title = "Print", what = "Printers fell.", url = "https://printly.example/a", foundAt = clock.now()))
        }
        val out = runner.run(Action.JudgeSource("src1", SourceRule.BLOCK))
        assertEquals("Blocked Printly blog", out.line)
        assertEquals(SourceRule.BLOCK, store.get(Tables.source, "src1")!!.myRule)
        assertEquals(FindingState.DISMISSED, store.get(Tables.finding, "f1")!!.state)

        assertTrue(store.undo(out.logId!!).full)
        assertEquals(SourceRule.NONE, store.get(Tables.source, "src1")!!.myRule)
        assertEquals(FindingState.NEW, store.get(Tables.finding, "f1")!!.state)
    }

    @Test fun aSourceThatIsGoneSaysSo() = runTest {
        val e = assertFailsWith<CantDo> { runner.run(Action.JudgeSource("nobody", SourceRule.BLOCK)) }
        assertEquals("That source is gone.", e.message)
    }

    @Test fun anotherSiteIsNotSetAside() = runTest {
        store.quiet {
            put(Tables.source, Source(id = "src1", kind = SourceKind.SITE, title = "Printly blog", address = "https://printly.example/feed",
                home = "https://printly.example", createdAt = 0))
            put(Tables.finding, Finding(id = "f2", kind = FindingKind.NEWS, title = "Gold", what = "Gold rose.", url = "https://gold.example/a", foundAt = clock.now()))
        }
        runner.run(Action.JudgeSource("src1", SourceRule.BLOCK))
        assertFalse(store.get(Tables.finding, "f2")!!.state == FindingState.DISMISSED)
    }
}
