package dev.oneapp.data

import dev.oneapp.core.action.Action
import dev.oneapp.core.ai.AiRequest
import dev.oneapp.core.ai.Job
import dev.oneapp.core.ai.Jobs
import dev.oneapp.core.ai.ModelRow
import dev.oneapp.core.ai.Provider
import dev.oneapp.core.dayOf
import dev.oneapp.core.model.*
import dev.oneapp.core.money.Doing
import dev.oneapp.core.money.For
import dev.oneapp.core.money.Level
import dev.oneapp.core.money.allows
import dev.oneapp.core.net.Blocked
import dev.oneapp.core.net.Got
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import dev.oneapp.core.net.Sending
import dev.oneapp.core.net.neverSent
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.today
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

/**
 * The only place in the app that talks to AI. A request holds the job's prompt and the input given, nothing else.
 * It goes to one named provider that keeps nothing, after its cost was set aside. Input and output are never logged.
 */
class AiDesk(private val http: Http, private val keys: Keys, private val money: MoneyBook, private val settings: SettingsBook, private val store: Store,
    dir: File, private val connected: () -> Boolean, private val base: String = "https://openrouter.ai") {
    private val clock = store.clock
    private val status = StatusBook(store.db, clock)
    private val providers = AiProviders(http, settings, status, clock, dir, base)

    /** Every model the saved list offers, for the money page. */
    suspend fun models(): List<ModelRow> = providers.models()

    /** The providers that can be ticked off. */
    suspend fun providerNames(): List<String> = providers.providerNames()

    /** Choosing, holding the money and marking happen for one request at a time. */
    private val turn = Mutex()

    private class Try(val provider: Provider, val held: Held, val estimate: Double, val unmark: (suspend () -> Unit)?)

    /** Whether a request could go out at all, so that nothing is asked of me for one that couldn't. */
    suspend fun ready(): Boolean = usableKey() != null

    private suspend fun usableKey(): String? = keys.get(KeyName.OPENROUTER)
        ?.takeIf { it.isNotBlank() && settings.get(Settings.aiOn) && connected() && money.now().level != Level.NONE }

    /** Null = no answer from AI: the caller keeps the rules' answer. notProvider = the one that wrote a card I reported. */
    suspend fun <T> ask(job: Job<T>, input: String, group: String, sensitive: Boolean = false, notProvider: String? = null, what: For? = null): T? {
        val key = usableKey() ?: return null
        // Grouped lines are only ever made by the app itself, so they stop when money is tight (C2.1).
        if (job.id == Jobs.groupLines.id && !allows(money.now().level, Doing.AUTO_EXTRA)) return null
        if (hostRests() || keyAtLimit(key)) return null
        val tried = mutableSetOf<String>()
        while (tried.size < TRIES) {
            val next = turn.withLock { prepare(job, input, group, sensitive, tried, notProvider, what) } ?: break
            tried += next.provider.slug
            val got = send(job, input, key, next) ?: break
            val value = got.value
            if (value != null) {
                turn.withLock { providers.went(group, sensitive, next.provider.slug) }
                status.ok(AI)
                return value
            }
            if (got.stop) break
        }
        // Nothing sent for want of money is no fault of the AI.
        if (tried.isNotEmpty()) status.bad(AI, "no answer")
        return null
    }

    /** Which provider the group went to in the week of `at`. */
    fun providerFor(group: String, at: Long): String? = providers.providerFor(group, at)

    /** The third try goes to a spare model, when there is one. Null = nobody to ask, or no money for it. */
    private suspend fun prepare(job: Job<*>, input: String, group: String, sensitive: Boolean, tried: Set<String>, notProvider: String?, what: For?): Try? {
        val usual = settings.get(Settings.aiModel)
        var open = providers.usable().filter { it.slug !in tried && it.slug != notProvider }
        if (tried.size == TRIES - 1) open = open.filter { it.model != usual }.ifEmpty { open }
        val provider = providers.choose(open, group, sensitive)
        if (provider == null) {
            if (tried.isEmpty()) status.bad(AI, "nobody to ask")
            return null
        }
        val estimate = AiRequest.estimate(job, input, provider)
        val held = money.hold(estimate, "openrouter:${provider.slug}", job.id, what ?: job.what) ?: return null
        // The hold is written: nothing may stop this before the call has it, or it would stay behind.
        return withContext(NonCancellable) {
            if (provider.model != usual) sayOnce()
            Try(provider, held, estimate, if (sensitive) providers.markSensitive(provider.slug) else null)
        }
    }

    private class Outcome<T>(val value: T?, val stop: Boolean = false)

    /** Sends one request and books what it cost. Null = the host was never reached, so nothing was paid and nobody else can be asked. */
    private suspend fun <T> send(job: Job<T>, input: String, key: String, next: Try): Outcome<T>? {
        val sending = Sending()
        val got: Got? = try {
            withContext(sending) {
                http.post("$base/api/v1/chat/completions", AiRequest.body(job, input, next.provider), mapOf("Authorization" to "Bearer $key"), seconds = 45)
            }
        } catch (e: CancellationException) {
            // Stopped by the caller: what went out may be paid for, what never left is given back.
            if (sending.went) book(next, null) else giveBack(next)
            throw e
        } catch (e: Exception) {
            if (e is IOException && e.neverSent) {
                giveBack(next)
                return null
            }
            if (e is Blocked) {
                book(next, null)
                return Outcome(null, stop = true)
            }
            null
        }
        book(next, got?.text)
        val value = got?.takeIf { it.ok }?.let {
            try {
                AiRequest.read(job, it.text).value
            } catch (e: Exception) {
                null
            }
        }
        if (got?.code == 402) status.bad(AT_LIMIT, "402")
        // A wrong key or an empty one is not the provider's fault, and the next would say the same.
        if (got?.code == 401 || got?.code == 402) return Outcome(null, stop = true)
        if (value == null) providers.rest(next.provider.slug)
        return Outcome(value)
    }

    /** For a call that never went out. */
    private suspend fun giveBack(unsent: Try) = withContext(NonCancellable) {
        money.release(unsent.held)
        unsent.unmark?.invoke()
    }

    /** The real cost when the answer says it, otherwise the estimate. Booked even when the caller was just stopped. */
    private suspend fun book(sent: Try, response: String?) {
        val cost = response?.let {
            try {
                AiRequest.json.parseToJsonElement(it).jsonObject["usage"]?.jsonObject?.get("cost")?.jsonPrimitive?.doubleOrNull
            } catch (e: Exception) {
                null
            }
        }
        withContext(NonCancellable) { money.book(sent.held, cost ?: sent.estimate, 1) }
    }

    private suspend fun hostRests(): Boolean {
        val until = RestStore(status).until(base.substringAfter("://").substringBefore('/'))
        return until != null && until > clock.now()
    }

    /** After a 402 nothing is asked until the 1st, unless the key, looked at once a day from the next day on, says money is left. */
    private suspend fun keyAtLimit(key: String): Boolean {
        val refused = status.get(AT_LIMIT)?.takeIf { !it.ok } ?: return false
        val today = clock.today()
        if (YearMonth.from(clock.dayOf(refused.at)) != YearMonth.from(today)) return false
        val looked = maxOf(refused.at, status.get(KEY_LOOK)?.at ?: refused.at)
        if (clock.dayOf(looked) == today) return true
        status.ok(KEY_LOOK)
        val left = try {
            val got = http.get("$base/api/v1/key", mapOf("Authorization" to "Bearer $key"))
            AiRequest.json.parseToJsonElement(got.text).jsonObject["data"]?.jsonObject?.get("limit_remaining")?.jsonPrimitive?.doubleOrNull
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        if (left == null || left <= 0) return true
        status.ok(AT_LIMIT)
        return false
    }

    /** One line a day says that a spare model was asked. */
    private suspend fun sayOnce() {
        val last = status.get(SPARE)
        if (last != null && clock.dayOf(last.at) == clock.today()) return
        status.ok(SPARE)
        store.write(By.APP, Action.BuildDigest(clock.today().toString())) {
            did = "Asking another AI model: the usual one didn't answer."
            undo = Undo.NEVER
        }
    }

    /** "Asked AI 41 times, ₹1.90, 9 providers": the day's one line. Written once, and not at all for a day without a request. */
    suspend fun dayLine(day: String) {
        val month = YearMonth.from(LocalDate.parse(day)).toString()
        val action = Action.BuildDigest(day)
        store.write(By.APP, action) {
            val rows = many(Tables.spend, "SELECT * FROM spend WHERE deletedAt IS NULL AND month >= ? AND service LIKE 'openrouter:%'", month)
                .filter { clock.dayOf(it.at).toString() == day }
            val said = many(Tables.log, "SELECT * FROM log WHERE did LIKE 'Asked AI %' AND action = ?", RowJson.encodeToString(Action.serializer(), action))
            if (rows.isNotEmpty() && said.isEmpty()) {
                val rupees = String.format(Locale.ROOT, "%.2f", rows.sumOf { it.inr })
                val asked = rows.size
                val asTo = rows.map { it.service }.distinct().size
                did = "Asked AI $asked ${if (asked == 1) "time" else "times"}, ₹$rupees, $asTo ${if (asTo == 1) "provider" else "providers"}"
                undo = Undo.NEVER
            }
        }
    }

    private companion object {
        const val TRIES = 3
        const val AI = "ai"
        const val AT_LIMIT = "ai:402"
        const val KEY_LOOK = "ai:key"
        const val SPARE = "ai:spare"
    }
}
