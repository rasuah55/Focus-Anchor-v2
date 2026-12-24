package dev.oneapp.app

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.app.phone.KeyVault
import dev.oneapp.app.phone.SecretBox
import dev.oneapp.core.AppClock
import dev.oneapp.core.FakeNet
import dev.oneapp.core.MadeUp
import dev.oneapp.core.mail.Mail
import dev.oneapp.core.mail.MailBox
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.today
import dev.oneapp.data.AppDatabase
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import java.io.File
import java.time.LocalDate

/** The app of one [Play]: the real graph, with the clock, the network, the keys, the mailbox and what the phone says pretended. */
class PlayGraph(clock: AppClock, client: OkHttpClient, private val online: () -> Boolean, mail: FakeMail) : AppGraph(
    ApplicationProvider.getApplicationContext(), clock,
    Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build(), client,
) {
    override val keys = KeyVault(File(context.noBackupFilesDir, "play-keys").apply { deleteRecursively() }, OpenBox)
    override val mailBox: (String, String) -> MailBox = { _, _ -> mail }
    override val connected: () -> Boolean = { online() }
    override val pause: suspend (Long) -> Unit = {}
}

/** The keystore isn't there in a test, so keys are kept as they are typed. */
private object OpenBox : SecretBox {
    override fun seal(plain: ByteArray) = plain
    override fun open(sealed: ByteArray) = sealed
}

/** A mailbox a test fills: [deliver] also types in the address and password, without which no mail is read. */
class FakeMail : MailBox {
    private val mails = mutableListOf<Pair<String, Mail>>()
    var keys: KeyVault? = null

    fun deliver(raw: String, folder: String = "INBOX") {
        keys?.run {
            if (get(KeyName.MAIL_ADDRESS) == null) set(KeyName.MAIL_ADDRESS, "reader@mail.example")
            if (get(KeyName.MAIL_PASSWORD) == null) set(KeyName.MAIL_PASSWORD, "made-up")
        }
        mails += folder to Mail(mails.size + 1L, raw.toByteArray())
    }

    override fun folders(): List<String> = (listOf("INBOX") + mails.map { it.first }).distinct()
    override fun validity(folder: String): Long = 1
    override fun newAfter(folder: String, uid: Long, since: LocalDate, maxBytes: Long): List<Mail> =
        mails.filter { it.first == folder && it.second.uid > uid }.map { it.second }
}

/**
 * The model behind openrouter.ai. [answer] gets the job's name and its input and gives the JSON of the answer; a test puts its own in.
 * As it comes it says as little as the job's schema allows, so the rules' answer mostly stands. [cost] in dollars; null = the answer says none.
 */
class FakeModel {
    var cost: Double? = null
    var answer: ((job: String, input: String) -> String)? = null
    /** The jobs asked for, in order. */
    val asked = mutableListOf<String>()

    internal fun reply(request: String): String {
        val body = Json.parseToJsonElement(request).jsonObject
        val format = body.getValue("response_format").jsonObject.getValue("json_schema").jsonObject
        val job = format.getValue("name").jsonPrimitive.content
        val input = body.getValue("messages").jsonArray[1].jsonObject.getValue("content").jsonPrimitive.content
        asked += job
        val said = answer?.invoke(job, input) ?: blank(format.getValue("schema").jsonObject).toString()
        return buildJsonObject {
            putJsonArray("choices") { addJsonObject { putJsonObject("message") { put("content", said) } } }
            putJsonObject("usage") { cost?.let { put("cost", it) } }
        }.toString()
    }

    private fun blank(schema: JsonObject): JsonElement {
        val type = schema.getValue("type")
        if (type is JsonArray) return JsonNull
        (schema["enum"] as? JsonArray)?.let { return it.first() }
        return when (type.jsonPrimitive.content) {
            "object" -> JsonObject(schema.getValue("properties").jsonObject.mapValues { blank(it.value.jsonObject) })
            "array" -> JsonArray(emptyList())
            "boolean" -> JsonPrimitive(false)
            "integer", "number" -> JsonPrimitive(0)
            else -> JsonPrimitive("Made up by the test model.")
        }
    }

    /** The list of providers that keep nothing: three of them for one model, so that sensitive things can take turns. */
    internal fun providers(model: String): String = buildJsonObject {
        putJsonArray("data") {
            for (name in listOf("a", "b", "c")) addJsonObject {
                put("model_id", model); put("tag", "fake-$name"); put("provider_name", "Fake $name"); put("status", 0); put("context_length", 128_000)
                putJsonArray("supported_parameters") { add("structured_outputs") }
                putJsonObject("pricing") { put("prompt", "0.0000001"); put("completion", "0.0000004") }
            }
        }
    }.toString()
}

/**
 * Lays an answer ready just before [net] is asked, for what changes from day to day or with the request: the model, and after [perDay]
 * is set, yesterday's news for every search and every source. [net] stays the last stop, so nothing goes further than this computer.
 */
class PlayAnswers(private val net: FakeNet, private val clock: AppClock, private val model: FakeModel) : Interceptor {
    var perDay = 0
    var feeds = emptySet<String>()

    override fun intercept(chain: Interceptor.Chain): okhttp3.Response {
        val request = chain.request()
        val url = request.url
        val address = url.toString()
        if (url.host == "openrouter.ai" && url.encodedPath == "/api/v1/chat/completions") net.on(address, model.reply(net.bodyOf(request)))
        else if (perDay > 0) news(url)?.let { net.on(address, it) }
        return chain.proceed(request)
    }

    private fun news(url: HttpUrl): ByteArray? {
        val search = url.host == "news.google.com" || url.host == "www.bing.com" && url.encodedPath == "/news/search"
        val subject = when {
            search -> url.queryParameter("q").orEmpty().removeSuffix(" when:7d")
            url.toString() in feeds -> url.host + url.encodedPath
            url.host == "news.example" -> return "<html><head><title>Story</title></head><body><article><p>A made-up story.</p></article></body></html>".toByteArray()
            else -> return null
        }
        return MadeUp.news(subject, clock.today().minusDays(1).toString(), perDay)
    }
}
