package dev.oneapp.data

import androidx.room.RoomRawQuery
import dev.oneapp.core.AppClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.dayOf
import dev.oneapp.core.model.*
import dev.oneapp.core.money.Doing
import dev.oneapp.core.money.Level
import dev.oneapp.core.money.For
import dev.oneapp.core.money.allows
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import dev.oneapp.core.research.SearchMemory
import dev.oneapp.core.research.SearchMeter
import dev.oneapp.core.research.search.Hit
import dev.oneapp.core.settings.Settings
import kotlinx.coroutines.withContext
import kotlinx.coroutines.NonCancellable
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.time.YearMonth
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** Free calls a month that each paid search service gives before it costs anything. DeepSeek and Brave have none. */
private val FREE_MONTH = mapOf("exa" to 2_500, "tavily" to 1_000)

/** The key each paid search service is read with. */
private val KEY_OF = mapOf("exa" to KeyName.EXA, "tavily" to KeyName.TAVILY, "deepseek" to KeyName.DEEPSEEK, "brave" to KeyName.BRAVE)

private const val JOB = "search"
private const val FREE_ROWS = "SELECT * FROM spend WHERE deletedAt IS NULL AND service = ? AND month = ? AND usd = 0.0"
private const val KEPT_HITS = 10

/**
 * The paid search services' calls and money, in `spend`, and which of them are down, in `status` as `search:<name>`.
 * A free call is a row of 0; a paid one goes through MoneyBook. The switch of a service writes one line to the log.
 */
class SearchMeterStore(
    private val store: Store,
    private val settings: SettingsBook,
    private val money: MoneyBook,
    private val status: StatusBook,
    private val keys: Keys,
) : SearchMeter {
    private val clock: AppClock get() = store.clock

    /** The free calls left this month, spread over the days left: at most 1.5 times an even share a day. */
    override suspend fun freeLeftToday(name: String): Int {
        val allowance = FREE_MONTH[name] ?: return 0
        val today = clock.dayOf(clock.now())
        val month = YearMonth.from(today).toString()
        val free = freeRows(name, month)
        val monthLeft = allowance - free.size
        val daysLeft = YearMonth.from(today).lengthOfMonth() - today.dayOfMonth + 1
        val dayCap = floor(monthLeft * 1.5 / daysLeft).toInt()
        val usedToday = free.count { clock.dayOf(it.at) == today }
        return max(0, min(monthLeft, dayCap) - usedToday)
    }

    /** This month's free searches of a service are gone. One without any (DeepSeek, Brave) says no: it never had them. */
    suspend fun freeUsedUp(name: String): Boolean {
        val allowance = FREE_MONTH[name] ?: return false
        return freeRows(name, YearMonth.from(clock.dayOf(clock.now())).toString()).size >= allowance
    }

    private suspend fun freeRows(name: String, month: String) =
        store.db.daoOf(Tables.spend).many(RoomRawQuery(FREE_ROWS) { it.bindText(1, name); it.bindText(2, month) })

    override suspend fun order(): List<String> = settings.get(Settings.searchServices)

    /** At CAREFUL paid searches get half their usual part of the day (money-privacy: "half the pace"). */
    override suspend fun mayPay(usd: Double): Boolean {
        val budget = money.now()
        if (!allows(budget.level, Doing.PAID_SEARCH)) return false
        val inr = money.inrOfUsd(usd)
        if (budget.level == Level.CAREFUL && budget.otherToday + budget.held + inr > budget.dayShare * (1 - budget.digestReserve) / 2) return false
        return budget.may(inr, For.OTHER)
    }

    /** Counts one call before it is sent. Returns its cost in rupees. */
    override suspend fun used(name: String, usd: Double): Double? {
        // Something else may have taken the money since mayPay: then nothing is sent.
        // Held and booked in one go: a step that runs out of time in between would leave the hold behind.
        val held = withContext(NonCancellable) { money.hold(usd, name, JOB, For.OTHER)?.also { money.book(it, usd, 1) } } ?: return null
        return store.get(Tables.spend, held.id)?.inr ?: 0.0
    }

    /** why = null: the service works again. Otherwise it is down and the next service that has a key takes over, which is logged. */
    override suspend fun down(name: String, why: String?) {
        if (why == null) {
            status.ok(serviceId(name))
            return
        }
        val wasDown = status.get(serviceId(name))?.ok == false
        status.bad(serviceId(name), why)
        if (wasDown) return // said when it happened: a key that stays wrong is not a new switch every two hours
        val next = order().firstOrNull { it != name && KEY_OF[it]?.let(keys::get) != null && status.get(serviceId(it))?.ok != false } ?: return
        store.write(By.APP, Action.CheckNow()) {
            did = "Searching with ${label(next)}: ${label(name)} $why."
            undo = Undo.NEVER
        }
    }

    private fun serviceId(name: String) = "search:$name"
    private fun label(name: String) = name.replaceFirstChar { it.uppercase() }
}

/** The hits of recent looks, in `status` as `q:<hash>`, so the same query is not sent again soon. The query itself is never kept. */
class SearchMemoryStore(private val status: StatusBook) : SearchMemory {
    override suspend fun get(key: String): Pair<Long, List<Hit>>? {
        val row = status.get(memoryId(key)) ?: return null
        val kept = row.detail?.let { runCatching { json.decodeFromString<List<KeptHit>>(it) }.getOrNull() } ?: return null
        return row.at to kept.map { it.hit() }
    }

    override suspend fun put(key: String, hits: List<Hit>) {
        status.ok(memoryId(key), json.encodeToString(hits.take(KEPT_HITS).map { it.kept() }))
    }

    private fun memoryId(key: String): String =
        "q:" + MessageDigest.getInstance("SHA-256").digest(key.toByteArray()).take(8).joinToString("") { "%02x".format(it.toInt() and 0xff) }
}

private val json = Json { ignoreUnknownKeys = true }

@Serializable
private class KeptHit(
    val url: String, val title: String, val summary: String?, val site: String, val publishedAt: Long?, val language: String,
    val points: Int? = null, val comments: Int? = null,
)

private fun Hit.kept() = KeptHit(url, title, summary, site, publishedAt, language, points, comments)
private fun KeptHit.hit() = Hit(url, title, summary, site, publishedAt, language, points, comments)
