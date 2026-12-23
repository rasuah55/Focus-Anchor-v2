package dev.oneapp.data.work

import dev.oneapp.core.AppClock
import dev.oneapp.core.action.Action
import dev.oneapp.core.at
import dev.oneapp.core.model.*
import dev.oneapp.core.research.Planner
import dev.oneapp.core.settings.Settings
import dev.oneapp.data.RunBook
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.StatusBook
import dev.oneapp.data.Store
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.LocalTime

/** What the phone says before background work. online = connected. */
class Conditions(val online: Boolean, val batteryPct: Int, val charging: Boolean) {
    /** Offline, or a low battery that isn't charging, means no searching. */
    val searches: Boolean get() = online && (charging || batteryPct >= 15)
}

/** The night's work (R1.1): tonight's steps in the order of its table. A killed night goes on after its last finished step. */
class Night(
    private val store: Store,
    private val runs: RunBook,
    internal val status: StatusBook,
    private val settings: SettingsBook,
    private val clock: AppClock,
    private val steps: List<NightStep>,
) {
    /** Night, feeds and looks never work at the same time. */
    val lock = Mutex()

    /** Tonight's digest day while its night still has to be done, else null. A clock set back reruns nothing. */
    suspend fun due(): String? {
        if (status.get("first:end") == null) return null
        val readyAt = readyAt()
        val day = Planner.night(clock.now(), readyAt, settings.get(Settings.nightLeadMinutes), clock.zone()).toString()
        val done = status.get("night")?.detail
        return day.takeIf { done == null || it > done }
    }

    /** Runs the night that is due. Without searching it only builds the digest from what is there, once, and the night stays due. */
    suspend fun run(c: Conditions) = lock.withLock {
        noteNet(c)
        val day = due() ?: return@withLock
        val searches = c.searches
        if (!searches && status.get(SHORT)?.detail == day) return@withLock
        val lastResort = countStart(day) > MAX_STARTS
        val ready = clock.at(LocalDate.parse(day), readyAt())
        // Where the night drops what is left and goes to "tidy", so the digest is there in time.
        val mark = if (clock.now() < ready - EARLY_MS) ready - EARLY_MS else clock.now() + LATE_MS
        val named = steps.groupBy { it.name }
        runs.run(RunKind.NIGHT, topicId = if (searches) null else SHORT, day = day) {
            for ((i, entry) in ORDER.withIndex()) {
                val (name, minutes) = entry
                val parts = named[name] ?: continue
                if (lastResort && name !in LAST_RESORT) continue
                if (!searches && name in SEARCHING) continue
                val early = i < TIDY
                if (early && clock.now() >= mark) continue
                val ends = (clock.now() + minutes * MINUTE_MS).let { if (early) minOf(it, mark) else it }
                step(name, minutesTo(ends, clock)) { runAll(parts.map { it.run }, StepContext(day, ends, searches, clock)) }
            }
            if (searches) found = writeLine(day, row.startedAt)
        }
        status.ok(if (searches) "night" else SHORT, day)
    }

    internal suspend fun noteNet(c: Conditions) = if (c.online) status.ok("net") else status.bad("net", "No connection")

    private suspend fun readyAt(): LocalTime =
        runCatching { LocalTime.parse(settings.get(Settings.digestReadyAt)) }.getOrElse { LocalTime.parse(Settings.digestReadyAt.default) }

    private suspend fun countStart(day: String): Int {
        val before = status.get(STARTS)?.detail?.split(' ')?.takeIf { it.first() == day }?.last()?.toInt() ?: 0
        status.ok(STARTS, "$day ${before + 1}")
        return before + 1
    }

    /** "Checked 14 topics, found 23 things", once a night. Returns how many things were found. */
    private suspend fun writeLine(day: String, since: Long): Int {
        var found = 0
        val action = Action.BuildDigest(day)
        store.write(By.APP, action) {
            val topics = many(Tables.topic, "SELECT * FROM topic WHERE deletedAt IS NULL AND lastCheckedAt >= $since").size
            found = many(Tables.finding, "SELECT * FROM finding WHERE deletedAt IS NULL AND foundAt >= $since").size
            val said = many(Tables.log, "SELECT * FROM log WHERE did LIKE 'Checked %' AND at >= $since")
            if ((topics > 0 || found > 0) && said.isEmpty()) {
                did = "Checked $topics ${if (topics == 1) "topic" else "topics"}, found $found ${if (found == 1) "thing" else "things"}"
                undo = Undo.NEVER
            }
        }
        return found
    }

    private companion object {
        const val SHORT = "night:short"
        const val STARTS = "night:starts"
        const val MAX_STARTS = 5
        const val EARLY_MS = 20 * MINUTE_MS
        const val LATE_MS = 10 * MINUTE_MS

        /** The table of R1.1: step and minutes. This is the only order. */
        val ORDER = listOf(
            "alarm" to 1, "moneyback" to 2, "feeds" to 15, "mail" to 3, "looks" to 25, "opps" to 8, "judge" to 5, "read" to 10, "cards" to 10,
            "watched" to 4, "dig" to 10, "outside" to 5, "projects" to 3, "links" to 3, "topics" to 3, "sources" to 1, "likes" to 1, "study" to 4,
            "posts" to 3, "waiting" to 1, "tidy" to 3, "digest" to 2, "backup" to 10, "desktop" to 10, "notify" to 1,
        )
        val TIDY = ORDER.indexOfFirst { it.first == "tidy" }
        val SEARCHING = setOf("feeds", "mail", "looks", "opps", "read", "watched", "dig", "outside", "desktop")
        val LAST_RESORT = setOf("digest", "backup", "notify")
    }
}

internal const val MINUTE_MS = 60_000L

/** Whole minutes left until then, one at least. */
internal fun minutesTo(ends: Long, clock: AppClock): Int = maxOf(1L, (ends - clock.now() + MINUTE_MS - 1) / MINUTE_MS).toInt()

/** Runs every part of one step, so one that fails doesn't keep the others from running; its fault is passed on afterwards. */
internal suspend fun runAll(parts: List<suspend (StepContext) -> Unit>, context: StepContext) {
    var fault: Exception? = null
    for (part in parts) try {
        part(context)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        fault = fault ?: e
    }
    fault?.let { throw it }
}
