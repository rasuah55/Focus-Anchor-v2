package dev.oneapp.data

import androidx.room.withTransaction
import dev.oneapp.core.AppClock
import dev.oneapp.core.Ids
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Setting
import dev.oneapp.core.today
import dev.oneapp.data.action.CantDo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration.Companion.minutes

/** The settings as they are now. A missing or broken row means the default. */
class SettingsBook(private val store: Store) {
    suspend fun <T> get(s: Setting<T>): T = s.parse(store.get(Tables.setting, s.key)?.value)
    fun <T> flow(s: Setting<T>): Flow<T> = store.db.appQueries().setting(s.key).map(s::parse).distinctUntilChanged()
}

/** Whether each part of the app works, such as "backup", "ai" or "search:exa". Log and status and the line on Today are read from here. */
class StatusBook(private val db: AppDatabase, private val clock: AppClock) {
    suspend fun ok(id: String, detail: String? = null) = save(id) { Status(id, ok = true, at = clock.now(), lastOkAt = clock.now(), detail = detail) }
    suspend fun bad(id: String, detail: String) = save(id) { old -> Status(id, ok = false, at = clock.now(), lastOkAt = old?.lastOkAt, detail = detail, fails = (old?.fails ?: 0) + 1) }
    suspend fun get(id: String): Status? = db.appQueries().status(id)
    fun all(): Flow<List<Status>> = db.appQueries().statuses()

    private suspend fun save(id: String, make: (Status?) -> Status) {
        db.withTransaction { val old = get(id); if (old == null) db.status().add(make(null)) else db.status().change(make(old)) }
    }
}

/**
 * Writes down what ran and how it went. A run that was cut off (killed, phone switched off) is taken up by the next one of its kind and day,
 * after its last finished step. A step that was cut off twice is left out, so one bad step can't stop every night.
 */
class RunBook(private val db: AppDatabase, private val clock: AppClock, private val status: StatusBook) {
    suspend fun done(kind: RunKind, day: String): Boolean = db.appQueries().runs(kind, day).any { it.state == RunState.OK || it.state == RunState.PARTIAL }

    suspend fun run(kind: RunKind, topicId: String? = null, day: String = clock.today().toString(), block: suspend OneRun.() -> Unit): Run {
        val cutOff = db.appQueries().runs(kind, day).firstOrNull { it.state == RunState.RUNNING && it.topicId == topicId }
        val row = cutOff ?: Run(id = Ids.new(), kind = kind, topicId = topicId, day = day, startedAt = clock.now()).also { db.run().add(it) }
        val one = OneRun(row, row.step)
        val fault = try { one.block(); null } catch (e: CancellationException) { throw e } catch (e: Exception) { e.inShort() }
        val end = one.row.copy(finishedAt = clock.now(), found = one.found, kept = one.kept, inr = one.inr, error = (one.faults + listOfNotNull(fault)).joinToString("\n").ifEmpty { null },
            state = if (fault != null) RunState.FAILED else if (one.faults.isEmpty()) RunState.OK else RunState.PARTIAL)
        db.run().change(end)
        return end
    }

    inner class OneRun internal constructor(internal var row: Run, before: String?) {
        var found = 0; var kept = 0; var inr = 0.0
        internal val faults = mutableListOf<String>()
        // Run.step holds what is finished and what was only begun: "feeds,looks,judge*1" = two finished, "judge" begun once and cut off.
        private val finished = LinkedHashSet<String>()
        private val begun = LinkedHashMap<String, Int>()
        init { before.orEmpty().split(',').filter { it.isNotEmpty() }.forEach { if ('*' in it) begun[it.substringBefore('*')] = it.substringAfter('*').toInt() else finished += it } }

        /** Runs one step, for so many minutes at most. What goes wrong is written down and never stops the next step. A step this run already finished before it was cut off is left out. */
        suspend fun step(name: String, minutes: Int, block: suspend () -> Unit) {
            if (name in finished) return
            val times = begun[name] ?: 0
            if (times < 2) {
                begun[name] = times + 1; mark()
                try { withTimeout(minutes.minutes) { block() }; status.ok("step:$name") } catch (e: TimeoutCancellationException) { fault(name, "ran out of time") }
                catch (e: CancellationException) { throw e } catch (e: Exception) { fault(name, e.inShort()) }
            } else fault(name, "was cut off twice")
            begun -= name; finished += name; mark()
        }

        private suspend fun fault(name: String, what: String) { faults += "$name: $what"; status.bad("step:$name", what) }
        private suspend fun mark() { row = row.copy(step = (finished + begun.map { "${it.key}*${it.value}" }).joinToString(",")); db.run().change(row) }
    }

    /** Run and status go into the backup, and a library's message could name an address: only our own words are kept. */
    private fun Exception.inShort() = if (this is CantDo) message.orEmpty() else this::class.simpleName.orEmpty()
}
