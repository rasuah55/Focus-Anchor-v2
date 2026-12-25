package dev.oneapp.data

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
import dev.oneapp.data.action.ActionRunner
import dev.oneapp.data.action.CommonActions
import dev.oneapp.data.action.NoteActions
import dev.oneapp.data.action.ProjectActions
import dev.oneapp.data.action.TaskActions
import dev.oneapp.data.action.TopicActions
import dev.oneapp.data.query.SearchBook
import dev.oneapp.data.query.Sensitivity
import kotlinx.serialization.json.*
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import java.io.File

private const val CHAT = "openrouter.ai/api/v1/chat/completions"
private const val SET_UP = "Set up"
private const val MODEL = "deepseek/deepseek-v4.1-flash-1214"

/** The assistant with the real store, handlers and AI desk; only the clock, the network and the key are pretended. */
class AssistantRig(dir: File) {
    val clock = TestClock("2027-01-05T10:00")
    val store = memoryStore(clock)
    val settings = SettingsBook(store)

    /** What AI gets to read, one entry per request: the input only, not the prompt. */
    val inputs = mutableListOf<String>()

    /** The answer to the next requests, made from the input. */
    var answer: (String) -> String = { understood() }

    var key: String? = "sk-test"
    var online = true

    private val net = FakeNet().on("endpoints/zdr", providers())
    private val client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
        if ("chat/completions" in chain.request().url.toString()) {
            val sent = Json.parseToJsonElement(net.bodyOf(chain.request())).jsonObject
            val input = sent["messages"]!!.jsonArray.last().jsonObject["content"]!!.jsonPrimitive.content
            inputs += input
            net.on(CHAT, reply(answer(input)))
        }
        chain.proceed(chain.request())
    }).addInterceptor(net).build()
    private val http = Http(client, Pacer(RestStore(StatusBook(store.db, clock)), clock) {})
    private val money = MoneyBook(store, settings, Rates(http))
    private val keys = object : Keys { override fun get(name: KeyName) = key.takeIf { name == KeyName.OPENROUTER } }
    var freeSearches = 0
    val desk = AiDesk(http, keys, money, settings, store, dir, { online })
    val sensitivity = Sensitivity(store.db)
    val runner = ActionRunner(store, listOf(CommonActions(), NoteActions(), ProjectActions(), TaskActions(), TopicActions(desk)))
    val assistant = Assistant(store, settings, runner, desk, SearchBook(store.db, clock), sensitivity) { freeSearches }

    fun requests() = inputs.size

    suspend fun <T : KeptRow> all(table: Table<T>): List<T> = store.db.daoOf(table).many(RoomRawQuery("SELECT * FROM ${table.name} ORDER BY id"))

    suspend fun <T : KeptRow> live(table: Table<T>): List<T> = all(table).filter { it.deletedAt == null }

    /** Every row of every table but the ones named, as text. */
    suspend fun everything(but: Set<String>): Map<String, List<String>> =
        Tables.all.filter { it.name !in but }.associate { table -> table.name to all(table).map { it.toString() } }

    suspend fun put(put: suspend Store.Tx.() -> Unit) {
        store.write(By.ME, Action.BackUp) { did = SET_UP; put() }
    }

    /** The log, without the lines of [put]. */
    suspend fun log(): List<LogEntry> = all(Tables.log).filter { it.did != SET_UP }

    fun note(id: String, text: String, origin: NoteOrigin = NoteOrigin.TYPED) =
        Note(id = id, text = text, origin = origin, createdAt = clock.now(), updatedAt = clock.now())

    fun project(id: String, title: String, sensitive: Boolean = false) =
        Project(id = id, title = title, stateSince = clock.now(), lastWorkAt = clock.now(), sensitive = sensitive, createdAt = clock.now(), updatedAt = clock.now())

    fun topic(id: String, title: String) = Topic(id = id, kind = TopicKind.INTEREST, title = title, sentence = title, state = TopicState.ACTIVE,
        stateSince = clock.now(), createdAt = clock.now(), updatedAt = clock.now())

    private fun providers(): String = buildJsonObject {
        putJsonArray("data") {
            (1..3).forEach { i ->
                addJsonObject {
                    put("model_id", MODEL); put("provider_name", "p$i"); put("tag", "p$i/fp8"); put("status", 0); put("context_length", 64_000)
                    putJsonArray("supported_parameters") { add("structured_outputs") }
                    putJsonObject("pricing") { put("prompt", "0.00000005"); put("completion", "0.0000002") }
                }
            }
        }
    }.toString()

    private fun reply(content: String): String = buildJsonObject {
        putJsonArray("choices") { addJsonObject { putJsonObject("message") { put("content", content) } } }
        putJsonObject("usage") { put("cost", 0.001) }
    }.toString()
}

/** The understand job's answer, as AI would write it. */
fun understood(vararg actions: String, say: String? = null, question: Boolean = false): String = buildJsonObject {
    putJsonArray("actions") { actions.forEach { add(it) } }
    put("question", question)
    putJsonArray("find") {}
    put("say", say)
}.toString()
