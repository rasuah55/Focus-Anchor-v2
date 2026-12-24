package dev.oneapp.data

import androidx.room.RoomRawQuery
import dev.oneapp.core.FakeNet
import dev.oneapp.core.Ids
import dev.oneapp.core.TestClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.at
import dev.oneapp.core.model.*
import dev.oneapp.core.money.Rates
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import dev.oneapp.core.net.Pacer
import dev.oneapp.data.action.AppActions
import dev.oneapp.data.action.Ctx
import dev.oneapp.data.query.SearchBook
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
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val CHAT = "openrouter.ai/api/v1/chat/completions"
private const val USUAL = "deepseek/deepseek-v4.1-flash-1214"
private const val SPARE = "z-ai/glm-5.3-flash"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AnswersTest {
    @get:Rule val folder = TemporaryFolder()

    private val clock = TestClock("2027-01-04T07:30")
    private val store = memoryStore(clock)
    private val status = StatusBook(store.db, clock)
    private val net = FakeNet().on("endpoints/zdr", zdr((1..8).map { "p$it" to USUAL } + ("spare1" to SPARE))).on(CHAT, reply("Nothing yet.", emptyList()))
    private val http = Http(OkHttpClient.Builder().addInterceptor(net).build(), Pacer(RestStore(status), clock) {})
    private val settings = SettingsBook(store)
    private val money = MoneyBook(store, settings, Rates(http))
    /** null = no key, so AI is never asked and the passages are the answer. */
    private var key: String? = null
    private val keys = object : Keys { override fun get(name: KeyName) = key.takeIf { name == KeyName.OPENROUTER } }
    private val desk by lazy { AiDesk(http, keys, money, settings, store, folder.root, { true }) }
    private val answers by lazy { Answers(store, SearchBook(store.db, clock), desk, Sensitivity(store.db)) }
    private val saver = AppActions { _, _, _ -> error("not used") }
    private val at3Dec = clock.at(LocalDate.of(2026, 12, 3), LocalTime.NOON)

    @After fun close() = store.db.close()

    private fun zdr(models: List<Pair<String, String>>): String = buildJsonObject {
        putJsonArray("data") {
            models.forEachIndexed { i, (slug, model) ->
                addJsonObject {
                    put("model_id", model); put("provider_name", slug); put("tag", "$slug/fp8"); put("status", 0); put("context_length", 64_000)
                    putJsonArray("supported_parameters") { add("structured_outputs") }
                    putJsonObject("pricing") { put("prompt", "0.00000005"); put("completion", (0.0000002 + i * 0.00000001).toString()) }
                }
            }
        }
    }.toString()

    /** What the AI answers: a reply in the agreed shape, with its cost. */
    private fun reply(say: String, used: List<Int>, findMore: String? = null): String {
        val content = buildJsonObject {
            put("say", say)
            putJsonArray("used") { used.forEach { add(it) } }
            put("findMore", findMore?.let { JsonPrimitive(it) } ?: JsonNull)
        }.toString()
        return buildJsonObject {
            putJsonArray("choices") { addJsonObject { putJsonObject("message") { put("content", content) } } }
            putJsonObject("usage") { put("cost", 0.001) }
        }.toString()
    }

    private fun sent() = net.asked.filter { "chat/completions" in it.url.toString() }
    /** What the AI was given to read, the user message. */
    private fun input(i: Int = 0): String = Json.parseToJsonElement(net.bodyOf(sent()[i])).jsonObject["messages"]!!.jsonArray[1].jsonObject["content"]!!.jsonPrimitive.content

    private suspend fun note(id: String, text: String, sensitive: Boolean = false) = store.write(By.ME, Action.AddNote(text)) {
        did = "Added a note"
        put(Tables.note, Note(id = id, text = text, sensitive = sensitive, createdAt = now, updatedAt = now))
    }

    private suspend fun decision(id: String, choice: String, reason: String) = store.write(By.ME, Action.AddDecision("p1", choice, reason = reason)) {
        did = "Decided $choice"
        put(Tables.decision, Decision(id = id, projectId = "p1", choice = choice, reason = reason, decidedAt = at3Dec))
    }

    private suspend fun turnOf(state: AnswerState): ChatTurn = store.get(Tables.chatTurn, (state as AnswerState.Shown).turnId)!!

    private suspend fun answer(line: String, allow: Boolean? = null) = answers.answer(line, null, allow)

    @Test fun aDecisionComesFirstWithoutAi() = runBlocking {
        note("n1", "Paper prices went up again this month.")
        decision("d1", "Printly", "Paper for the photo book, Printly is cheapest.")
        val turn = turnOf(answer("what did I decide about paper?"))
        assertTrue(turn.answer.startsWith("**You chose Printly, on 3 December.**\nFrom: Printly"), turn.answer)
        assertEquals(0, sent().size)
    }

    @Test fun anEarlierAnswerIsNeverAnswersSource() = runBlocking {
        val first = turnOf(answer("zebra"))
        assertEquals("Nothing of yours answers this.", first.answer)
        val second = answer("zebra") as AnswerState.Shown
        assertEquals("Nothing of yours answers this.", turnOf(second).answer)
        assertEquals("zebra", second.findMore)
    }

    @Test fun withoutAiNothingIsAskedAndSensitiveThingsAreShown() = runBlocking {
        note("s1", "Paper tax number 4455 is private.", sensitive = true)
        assertTrue(turnOf(answer("paper")).answer.contains("4455"))
        assertFalse(turnOf(answer("paper", allow = false)).answer.contains("4455"))
        assertEquals(0, sent().size)
    }

    @Test fun goAheadKeepsTheSensitiveSourceAndListsTheRest() = runBlocking {
        key = "sk-test"
        net.on(CHAT, reply("It is private.", emptyList()))
        note("s1", "Paper tax number 4455 is private.", sensitive = true)
        note("n2", "Paper is cheap at the shop.")
        val state = answer("paper", allow = true) as AnswerState.Shown
        assertEquals(listOf("s1"), turnOf(state).sources.map { it.id })
        assertEquals(listOf("n2"), state.alsoYours.map { it.id })
        saver.run(Action.SaveAnswer(state.turnId), Ctx(store, By.ME, null))
        assertTrue(store.get(Tables.note, Ids.from("answer|${state.turnId}"))!!.sensitive)
    }

    @Test fun whatIAmLookingAtIsSentAsThis() = runBlocking {
        key = "sk-test"
        note("n1", "Order 170 g matte sheets.")
        answers.answer("is this enough?", Kind.NOTE to "n1", null)
        assertTrue(input().contains("HERE\n1.") && input().contains("170 g matte"), input())
    }

    @Test fun aSavedAnswerInTheBinComesBackAsILeftIt() = runBlocking {
        note("n1", "Paper prices went up again this month.")
        val turnId = (answer("paper") as AnswerState.Shown).turnId
        saver.run(Action.SaveAnswer(turnId), Ctx(store, By.ME, null))
        val id = Ids.from("answer|$turnId")
        store.write(By.ME, Action.Delete(Kind.NOTE, id)) {
            did = "Deleted a note"
            bin(Tables.note, get(Tables.note, id)!!.copy(text = "My own words"))
        }
        saver.run(Action.SaveAnswer(turnId), Ctx(store, By.ME, null))
        assertEquals("My own words", store.get(Tables.note, id)!!.text)
    }

    @Test fun noDecisionsWrittenSaysSo() = runBlocking {
        note("n1", "Paper prices went up again this month.")
        assertTrue(turnOf(answer("what did I decide about paper?")).answer.startsWith("No decisions written yet."))
    }

    @Test fun twentyMatchingNotesGiveTwelveNumberedThingsNoneOverThreeHundredWords() = runBlocking {
        key = "sk-test"
        net.on(CHAT, reply("Paper notes.", listOf(1, 2)))
        repeat(20) { i -> note("n$i", "Paper note $i " + (1..400).joinToString(" ") { "filler$it" }) }
        assertTrue(answer("paper") is AnswerState.Shown)
        assertEquals(1, sent().size)
        val lines = input().lines()
        val numbers = lines.filter { Regex("^\\d+\\. ").containsMatchIn(it) }.map { it.substringBefore('.').toInt() }
        assertEquals((1..12).toList(), numbers)
        lines.forEachIndexed { i, line ->
            if (Regex("^\\d+\\. ").containsMatchIn(line)) {
                val words = lines[i + 1].trim().split(" ").size
                assertTrue(words in 1..300, "a thing has $words words")
            }
        }
    }

    @Test fun aSensitiveHitWaitsForGoAheadAndThenGoesAlone() = runBlocking {
        key = "sk-test"
        net.on(CHAT, reply("Your tax number is in a sensitive note.", listOf(1)))
        note("s1", "Paper tax number 4455 is private.", sensitive = true)
        note("n2", "Paper is cheap at the shop.")
        assertEquals(AnswerState.AskSensitive, answer("paper"))
        assertEquals(0, sent().size)
        assertTrue(answer("paper", allow = true) is AnswerState.Shown)
        assertEquals(1, sent().size)
        assertTrue(input().contains("Paper tax number 4455"))
        assertFalse(input().contains("Paper is cheap"))
    }

    @Test fun leaveItAnswersWithoutTheSensitiveThing() = runBlocking {
        key = "sk-test"
        net.on(CHAT, reply("Paper is cheap.", listOf(1)))
        note("s1", "Paper tax number 4455 is private.", sensitive = true)
        note("n2", "Paper is cheap at the shop.")
        assertTrue(answer("paper", allow = false) is AnswerState.Shown)
        assertEquals(1, sent().size)
        assertFalse(input().contains("tax number"))
        assertTrue(input().contains("Paper is cheap"))
    }

    @Test fun aKeptAnswerIsFoundBySearch() = runBlocking {
        note("n1", "Paper prices went up again this month.")
        val turnId = (answer("what did I decide about paper?") as AnswerState.Shown).turnId
        assertTrue(SearchBook(store.db, clock).find("paper").any { it.kind == Kind.CHAT_TURN && it.refId == turnId })
    }

    @Test fun savingAnAnswerTwiceMakesOneNote() = runBlocking {
        note("n1", "Paper prices went up again this month.")
        val turnId = (answer("paper") as AnswerState.Shown).turnId
        val first = saver.run(Action.SaveAnswer(turnId), Ctx(store, By.ME, null))!!
        val second = saver.run(Action.SaveAnswer(turnId), Ctx(store, By.ME, null))!!
        assertEquals("Saved an answer as a note", first.line)
        assertEquals("Already saved as a note", second.line)
        assertEquals(1, store.db.note().many(RoomRawQuery("SELECT * FROM note WHERE origin = 'ANSWER' AND deletedAt IS NULL")).size)
    }

    @Test fun aNoteMadeFromASensitiveSourceIsSensitive() = runBlocking {
        note("s1", "Paper tax number 4455 is private.", sensitive = true)
        val turnId = (answers.answer("paper", null, allowSensitive = true) as AnswerState.Shown).turnId
        saver.run(Action.SaveAnswer(turnId), Ctx(store, By.ME, null))
        assertTrue(store.get(Tables.note, Ids.from("answer|$turnId"))!!.sensitive)
    }
}
