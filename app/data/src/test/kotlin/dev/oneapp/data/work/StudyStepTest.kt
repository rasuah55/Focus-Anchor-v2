package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.money.Level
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
import dev.oneapp.data.Store
import dev.oneapp.data.action.link
import dev.oneapp.data.memoryStore
import dev.oneapp.data.query.Sensitivity
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import okhttp3.OkHttpClient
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

private const val CHAT = "openrouter.ai/api/v1/chat/completions"
private const val GOLD = "Central banks bought 1,045 tonnes of gold in 2024."

/** Three short lines with a figure of the same kind: too short to make a question themselves. */
private val ELSEWHERE = listOf("We hold 800 tonnes.", "Sold 12 tonnes.", "Mined 3,200 tonnes.")

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StudyStepTest {
    @get:Rule val folder = TemporaryFolder()

    private val clock = TestClock()
    private val store: Store = memoryStore(clock)
    private val db = store.db
    private val status = StatusBook(db, clock)
    private val net = FakeNet().on("endpoints/zdr", zdrList()).on(CHAT, "none")

    /** What happens while AI is being asked. */
    private var meanwhile: () -> Unit = {}
    private val client = OkHttpClient.Builder().addInterceptor { chain ->
        if ("chat/completions" in chain.request().url.toString()) meanwhile()
        chain.proceed(chain.request())
    }.addInterceptor(net).build()
    private val http = Http(client, Pacer(RestStore(status), clock) {})
    private val settings = SettingsBook(store)
    private val money = MoneyBook(store, settings, Rates(http))
    /** Null = AI is off, the rules alone. A test that wants AI sets the key. */
    private var key: String? = null
    private val keys = object : Keys { override fun get(name: KeyName) = key.takeIf { name == KeyName.OPENROUTER } }
    private val ai by lazy { AiDesk(http, keys, money, settings, store, folder.root, { true }) }

    @After fun close() = db.close()

    private fun zdrList(): String = buildJsonObject {
        putJsonArray("data") {
            addJsonObject {
                put("model_id", "deepseek/deepseek-v4.1-flash-1214"); put("provider_name", "p0"); put("tag", "p0/fp8"); put("status", 0)
                put("context_length", 64_000); putJsonArray("supported_parameters") { add("structured_outputs") }
                putJsonObject("pricing") { put("prompt", "0.00000005"); put("completion", "0.0000002") }
            }
        }
    }.toString()

    private fun card(question: String, quote: String, answer: String = "1,045 tonnes", wrong: List<String> = listOf("800 tonnes", "12 tonnes", "90 tonnes"),
        explain: String = "Banks bought a lot.") = buildJsonObject {
        put("question", question); put("answer", answer); putJsonArray("wrong") { wrong.forEach { add(it) } }; put("explain", explain); put("quote", quote)
    }

    private fun aiSays(vararg cards: JsonObject) {
        key = "not-a-key"
        val content = buildJsonObject { putJsonArray("cards") { cards.forEach { add(it) } } }.toString()
        net.on(CHAT, buildJsonObject {
            putJsonArray("choices") { addJsonObject { putJsonObject("message") { put("content", content) } } }
            putJsonObject("usage") { put("cost", 0.0001) }
        }.toString())
    }

    private fun requests() = net.asked.filter { "chat/completions" in it.url.toString() }.map { net.bodyOf(it) }

    private suspend fun run(minutes: Long = 4, online: Boolean = true) =
        StudyStep(store, ai, money, Sensitivity(db)).run(StepContext("2027-01-04", clock.now() + minutes * 60_000, online, clock))

    private suspend fun set(block: suspend Store.Tx.() -> Unit) {
        store.write(By.ME, Action.BackUp) { did = "Set up a test"; block() }
    }

    private suspend fun subject(id: String = "s", kind: Kind = Kind.PROJECT, forId: String = "p", on: Boolean = true) = set {
        put(Tables.studySubject, StudySubject(id = id, title = "Gold", forKind = kind, forId = forId, on = on, createdAt = now))
    }

    private suspend fun project(id: String = "p", sensitive: Boolean = false) = set {
        put(Tables.project, Project(id = id, title = "Money", sensitive = sensitive, stateSince = now, lastWorkAt = now, createdAt = now, updatedAt = now))
    }

    /** [age] in hours: the higher, the older. */
    private suspend fun note(id: String, text: String, place: String = "p", age: Int = 0, sensitive: Boolean = false, kind: Kind = Kind.PROJECT) = set {
        val at = now - age * 3_600_000L
        put(Tables.note, Note(id = id, text = text, sensitive = sensitive, createdAt = at, updatedAt = at))
        link(Kind.NOTE to id, kind to place, LinkRole.IN, By.ME)
    }

    /** The project, its subject, the note about gold (newest) and the three figures. */
    private suspend fun gold() {
        project(); subject(); note("g", GOLD)
        ELSEWHERE.forEachIndexed { i, text -> note("e$i", text, age = i + 1) }
    }

    private suspend fun topic(id: String = "t", sensitive: Boolean = false) = set {
        put(Tables.topic, Topic(id = id, kind = TopicKind.INTEREST, title = "Gold", sentence = "Gold", sensitive = sensitive, state = TopicState.ACTIVE,
            stateSince = now, createdAt = now, updatedAt = now))
    }

    private suspend fun finding(id: String, what: String, topicId: String? = "t", opened: Boolean = true) = set {
        put(Tables.finding, Finding(id = id, kind = FindingKind.NEWS, title = "Gold news", what = what, topicId = topicId, foundAt = now,
            openedAt = now.takeIf { opened }))
    }

    private suspend fun cards(): List<StudyCard> = db.daoOf(Tables.studyCard).many(RoomRawQuery("SELECT * FROM study_card WHERE deletedAt IS NULL"))

    @Test fun aiOffOneNoteWithANumberAndThreeElsewhereGiveOneCardAndStillOneTheSecondTime() = runBlocking<Unit> {
        gold()
        run()
        val card = cards().single()
        assertEquals("Fill the gap: Central banks bought ____ of gold in 2024.", card.question)
        assertEquals("1,045 tonnes", card.answer)
        assertEquals(listOf("1,045 tonnes", "12 tonnes", "3,200 tonnes", "800 tonnes"), card.choices.sorted())
        assertEquals(GOLD, card.quote)
        assertEquals(Kind.NOTE to "g", card.fromKind to card.fromId)
        assertEquals(Triple(CardState.NEW, clock.now(), WroteBy.RULES), Triple(card.state, card.dueAt, card.by))
        clock.forward(days = 1)
        run()
        assertEquals(listOf(card), cards())
        assertTrue(net.asked.isEmpty())
    }

    @Test fun aMadeUpQuoteIsDroppedAndTheSourceIsAskedOnce() = runBlocking<Unit> {
        gold()
        aiSays(card("How much gold did central banks buy?", "bought 1,045 tonnes of gold"), card("Who bought the most?", "China bought the most gold"))
        run()
        val card = cards().single()
        assertEquals("How much gold did central banks buy?", card.question)
        assertEquals(Triple(WroteBy.AI, "Banks bought a lot.", "bought 1,045 tonnes of gold"), Triple(card.by, card.explain, card.quote))
        assertEquals(1, requests().size)
        assertTrue(GOLD in requests().single() && "800 tonnes" !in requests().single().substringAfter("NOTE"), "one source a request")
    }

    @Test fun cardsThatBreakARuleAreDroppedAndTheRulesMakeTheirs() = runBlocking<Unit> {
        gold()
        val quote = "bought 1,045 tonnes of gold"
        aiSays(
            card("Two the same?", quote, wrong = listOf("800 tonnes", "800 Tonnes", "12 tonnes")),
            card("Same as the answer?", quote, wrong = listOf("1,045 tonnes", "800 tonnes", "12 tonnes")),
            card("Only two wrong?", quote, wrong = listOf("800 tonnes", "12 tonnes")),
            card("Too long " + "word ".repeat(30), quote),
            card("Long answer?", quote, answer = "word ".repeat(21)),
            card("A link?", quote, explain = "See https://example.org/x"),
        )
        run()
        assertEquals(WroteBy.RULES, cards().single().by)
    }

    @Test fun aLongExplanationIsCutAtASentence() = runBlocking<Unit> {
        gold()
        aiSays(card("How much?", "bought 1,045 tonnes", explain = "Short one. Then " + "word ".repeat(30) + "end."))
        run()
        assertEquals("Short one.", cards().single().explain)
    }

    @Test fun anEmptyAnswerIsNotPaidForTwiceAndAnEditedTextIsAskedAgain() = runBlocking<Unit> {
        project(); subject(); note("g", GOLD)
        aiSays()
        run()
        run()
        assertEquals(1, requests().size)
        assertTrue(cards().isEmpty())
        store.write(By.ME, Action.BackUp) { did = "Edited"; put(Tables.note, get(Tables.note, "g")!!.copy(text = "$GOLD India bought some too.")) }
        run()
        assertEquals(2, requests().size)
    }

    @Test fun theNextSourceIsAskedTheNextNight() = runBlocking<Unit> {
        project(); subject(); note("a", GOLD); note("b", "Silver demand rose by a fifth across the whole world.", age = 1)
        aiSays()
        run()
        assertEquals(1, requests().size)
        run()
        assertEquals(2, requests().size)
        assertTrue("Silver demand" in requests().last())
    }

    @Test fun aBinnedCardNeverComesBackAlsoAfterItIsErased() = runBlocking<Unit> {
        gold()
        run()
        set { bin(Tables.studyCard, cards().single()) }
        run()
        assertTrue(cards().isEmpty())
        db.daoOf(Tables.studyCard).many(RoomRawQuery("SELECT * FROM study_card")).forEach { db.daoOf(Tables.studyCard).erase(it) }
        run()
        assertTrue(cards().isEmpty())
    }

    @Test fun anEditedSourceThatHasACardGetsNoOtherOne() = runBlocking<Unit> {
        gold()
        run()
        set { put(Tables.note, get(Tables.note, "g")!!.copy(text = "In the end central banks bought 1,100 tonnes of gold.")) }
        run()
        assertEquals("1,045 tonnes", cards().single().answer)
    }

    @Test fun fiveNewQuestionsAreEnoughAndFourAreNot() = runBlocking<Unit> {
        gold()
        set { repeat(4) { put(Tables.studyCard, StudyCard(id = "old$it", subjectId = "s", question = "q$it", answer = "a", dueAt = now)) } }
        set { put(Tables.studyCard, StudyCard(id = "old4", subjectId = "s", question = "q4", answer = "a", dueAt = now)) }
        run()
        assertEquals(5, cards().size)
        set { bin(Tables.studyCard, get(Tables.studyCard, "old4")!!) }
        run()
        assertEquals(5, cards().size)
        assertTrue(cards().any { it.fromId == "g" })
    }

    @Test fun atExactlyTheLimitAndWhenMoneyIsTightNothingIsAsked() = runBlocking<Unit> {
        gold()
        aiSays(card("How much?", "bought 1,045 tonnes"))
        store.quiet { put(Tables.spend, Spend(id = "x", at = now, month = "2027-01", service = "exa", job = "search", units = 1, usd = 20.0, inr = 2000.0)) }
        assertEquals(Level.NONE, money.now().level)
        run()
        assertTrue(requests().isEmpty())
        assertEquals(WroteBy.RULES, cards().single().by)
    }

    @Test fun whenMoneyIsTightNothingIsAsked() = runBlocking<Unit> {
        gold()
        aiSays(card("How much?", "bought 1,045 tonnes"))
        store.quiet { put(Tables.spend, Spend(id = "x", at = now, month = "2027-01", service = "exa", job = "search", units = 1, usd = 18.0, inr = 1600.0)) }
        assertEquals(Level.TIGHT, money.now().level)
        run()
        assertTrue(requests().isEmpty())
        assertEquals(WroteBy.RULES, cards().single().by)
    }

    @Test fun withoutInternetNothingIsSpentAndTheSourceCanBeAskedLater() = runBlocking<Unit> {
        project(); subject(); note("g", GOLD)
        aiSays(card("How much?", "bought 1,045 tonnes"))
        run(online = false)
        net.offline = true
        run()
        assertTrue(cards().isEmpty())
        net.offline = false
        clock.forward(days = 1)
        run()
        assertEquals("How much?", cards().single().question)
    }

    @Test fun aSensitiveSourceIsAskedByRulesAndNeverSent() = runBlocking<Unit> {
        aiSays(card("How much?", "bought 1,045 tonnes"))
        project("secret", sensitive = true); subject("s1", forId = "secret")
        topic("t", sensitive = true); subject("s2", Kind.TOPIC, "t")
        note("a", GOLD, place = "secret"); finding("f", GOLD)
        ELSEWHERE.forEachIndexed { i, text -> note("e$i", text, place = "secret", age = i + 1) }
        run()
        assertEquals("a" to WroteBy.RULES, cards().single().let { it.fromId to it.by })
        assertTrue(requests().isEmpty())
    }

    @Test fun sensitiveWordsAreNoChoicesOfAnotherQuestion() = runBlocking<Unit> {
        project(); subject()
        note("a", GOLD)
        ELSEWHERE.forEachIndexed { i, text -> note("e$i", text, age = i + 1, sensitive = true) }
        run()
        assertTrue(cards().none { it.fromId == "a" })
    }

    @Test fun aTopicGivesOnlyFindingsIOpenedOrSaved() = runBlocking<Unit> {
        aiSays(card("How much?", "bought 1,045 tonnes"))
        topic(); subject(kind = Kind.TOPIC, forId = "t")
        finding("f", GOLD, opened = false)
        run()
        assertTrue(requests().isEmpty())
        set { put(Tables.finding, get(Tables.finding, "f")!!.copy(state = FindingState.USED)) }
        run()
        assertEquals(Kind.FINDING to "f", cards().single().let { it.fromKind to it.fromId })
    }

    @Test fun aProjectGivesTheFindingsThatHelpItOnceISaidYes() = runBlocking<Unit> {
        aiSays(card("How much?", "bought 1,045 tonnes"))
        project(); subject()
        finding("f", GOLD, topicId = null, opened = false)
        set { link(Kind.FINDING to "f", Kind.PROJECT to "p", LinkRole.HELPS, By.APP, state = LinkState.SUGGESTED) }
        run()
        assertTrue(requests().isEmpty())
        set { link(Kind.FINDING to "f", Kind.PROJECT to "p", LinkRole.HELPS, By.ME) }
        run()
        assertEquals("f", cards().single().fromId)
    }

    @Test fun aGoalGivesWhatIsInTheProjectsUnderItAndABinnedNoteGivesNothing() = runBlocking<Unit> {
        aiSays(card("How much?", "bought 1,045 tonnes"))
        project(); subject(kind = Kind.GOAL, forId = "goal"); note("g", GOLD)
        set {
            put(Tables.goal, Goal(id = "goal", title = "Learn money", createdAt = now, updatedAt = now))
            bin(Tables.note, get(Tables.note, "g")!!)
        }
        set { link(Kind.PROJECT to "p", Kind.GOAL to "goal", LinkRole.UNDER, By.ME) }
        run()
        assertTrue(requests().isEmpty())
        note("h", GOLD)
        run()
        assertEquals("h", cards().single().fromId)
    }

    @Test fun aSubjectThatIsOffIsLeftAlone() = runBlocking<Unit> {
        project(); subject(on = false); note("g", GOLD)
        ELSEWHERE.forEachIndexed { i, text -> note("e$i", text, age = i + 1) }
        run()
        assertTrue(cards().isEmpty())
    }

    @Test fun itStopsWhenItsTimeIsUp() = runBlocking<Unit> {
        gold()
        run(minutes = 0)
        assertTrue(cards().isEmpty())
        project("p2"); subject("s2", forId = "p2"); note("z", "Silver demand rose by a fifth across the whole world.", place = "p2")
        aiSays(card("How much?", "bought 1,045 tonnes"))
        meanwhile = { clock.forward(minutes = 5) }
        run()
        assertEquals(1, requests().size, "the second subject waits for another night")
        assertEquals(1, cards().size)
    }

    @Test fun aSubjectDeletedWhileAiWasAskedGetsNothing() = runBlocking<Unit> {
        gold()
        aiSays(card("How much?", "bought 1,045 tonnes"))
        meanwhile = { runBlocking { set { bin(Tables.studySubject, get(Tables.studySubject, "s")!!) } } }
        run()
        assertTrue(cards().isEmpty())
    }

    @Test fun ofALongTextOnlyTheStartIsSentAndNoAddress() = runBlocking<Unit> {
        project(); subject()
        note("long", "Read [the report](https://example.org/a?n=5000) at https://example.org/b now. " + "gold ".repeat(39_000) + "theveryend")
        aiSays()
        run()
        val sent = requests().single()
        assertTrue(sent.length < 14_000, "${sent.length}")
        assertTrue("the report" in sent && "example.org" !in sent && "theveryend" !in sent)
    }

    @Test fun rulesMakeFiveAtMostFromOneText() = runBlocking<Unit> {
        project(); subject()
        note("g", (1..8).joinToString(" ") { "The bank in town number $it bought ${it * 100} tonnes of gold." })
        run()
        assertEquals(5, cards().size)
        assertNull(cards().first().explain)
    }
}
