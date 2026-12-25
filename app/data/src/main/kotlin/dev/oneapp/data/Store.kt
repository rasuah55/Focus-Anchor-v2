package dev.oneapp.data

import androidx.room.RoomRawQuery
import androidx.room.withTransaction
import dev.oneapp.core.AppClock
import dev.oneapp.core.Ids
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.*
import dev.oneapp.core.search.searchEntryOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.coroutineContext

/**
 * The only way kept rows are written. One call = one transaction, one new rev, and (for write) one log entry that can be taken back.
 * Two ways in:
 * - write: anything I or the app decided. Logged with who and why, and undone through undo().
 * - quiet: background work on the app's own tables and on fields listed as machine in Tables. No log line, no undo.
 */
class Store(val db: AppDatabase, val clock: AppClock) {
    private val _changed = MutableSharedFlow<Set<String>>(extraBufferCapacity = 64)
    /** The names of the tables just written, once they are safely stored. Alarms, widgets and the desktop copy follow this. */
    val changed: SharedFlow<Set<String>> = _changed

    // The gate (N3.2): while a copy is being brought back, whatever saves waits here and is then done on what the copy holds.
    private val door = Mutex()
    private val atWork = MutableStateFlow(0)
    private val closed = MutableStateFlow(false)
    /** True while a copy is being brought back: what is saved now waits. */
    val shut: StateFlow<Boolean> = closed
    /** How long a restore holds the door for work that is running before it lets the waiting in, in case that work waits for one of them. */
    internal var patienceMs = 20_000L

    private val inside = object : CoroutineContext.Key<Inside> {}
    private class Inside(override val key: CoroutineContext.Key<Inside>) : CoroutineContext.Element

    /**
     * Runs [block], which reads and then saves, wholly before or wholly after a restore. Every write goes through here; a caller that
     * reads first wraps the reading too. Take it before a lock or a transaction under which something is saved. Nesting is free.
     */
    suspend fun <T> saving(block: suspend () -> T): T {
        if (coroutineContext[inside] != null) return block()
        door.withLock { atWork.update { it + 1 } }        // in the order they came
        try {
            return withContext(Inside(inside)) { block() }
        } finally {
            atWork.update { it - 1 }
        }
    }

    /** Several writes as one transaction. The gate comes first: a transaction that waited at it would hold up the restore for good. */
    suspend fun <T> together(block: suspend () -> T): T = saving { db.withTransaction { block() } }

    /** Restoring: waits until what is being saved has ended, and lets nothing else save while [block] runs. */
    suspend fun <T> bringingBack(block: suspend () -> T): T {
        closed.value = true
        try {
            while (true) {
                door.lock()
                var alone = false
                try {
                    alone = withTimeoutOrNull(patienceMs) { atWork.first { it == 0 } } != null
                    if (alone) return withContext(Inside(inside)) { block() }
                } finally {
                    door.unlock()
                }
                delay(RETRY_MS)
            }
        } finally {
            closed.value = false
        }
    }

    /** The row, or null when there is none or it is in the bin. */
    suspend fun <T : KeptRow> get(table: Table<T>, id: String): T? = any(table, id)?.takeIf { it.deletedAt == null }
    /** The row, also when it is in the bin. */
    suspend fun <T : KeptRow> any(table: Table<T>, id: String): T? = db.daoOf(table).one(byId(table, id))

    /**
     * Runs block in one transaction and logs it. Returns the log entry's id, or null when nothing changed.
     * [into] is for work done in portions: the changes join that entry, under its one Undo, and its line becomes the new one.
     */
    suspend fun write(by: By, action: Action, why: String? = null, into: String? = null, block: suspend Tx.() -> Unit): String? = transact { rev, now ->
        val tx = Tx(rev, now, quiet = false).apply { block() }
        if (tx.changes.isEmpty() && tx.undo == Undo.CAN) return@transact tx to null
        check(tx.did.isNotBlank()) { "Say what was done: set did" }
        val begun = into?.let { db.logEntry().one(byId(Tables.log, it)) }
        val logId = begun?.id ?: Ids.new()
        var first = 0
        if (begun == null) {
            db.logEntry().add(LogEntry(id = logId, at = now, by = by, did = tx.did, why = why, action = RowJson.encodeToString(Action.serializer(), action),
                undo = tx.undo, aboutKind = tx.about?.first, aboutId = tx.about?.second, rev = rev))
        } else {
            db.logEntry().change(begun.copy(did = tx.did, rev = rev))
            val last = db.logChange().many(RoomRawQuery("SELECT * FROM log_change WHERE logId = ? ORDER BY position DESC LIMIT 1") { it.bindText(1, logId) })
            first = last.firstOrNull()?.let { it.position + 1 } ?: 0
        }
        tx.changes.forEachIndexed { i, c -> db.logChange().add(LogChange(Ids.new(), logId, first + i, c.table, c.rowId, c.before?.toString(), c.after.toString(), rev)) }
        tx to logId
    }

    suspend fun quiet(block: suspend Tx.() -> Unit) { transact { rev, now -> Tx(rev, now, quiet = true).apply { block() } to null } }

    /**
     * Takes one log entry back, field by field. A field I or the app changed again since then keeps its newer value.
     * New rows go to the bin; rows put in the bin come back.
     */
    suspend fun undo(logId: String): UndoResult {
        var kept = 0; var restored = 0
        transact { rev, now ->
            val tx = Tx(rev, now, quiet = false)
            val entry = db.logEntry().one(byId(Tables.log, logId))
            if (entry == null || entry.undo != Undo.CAN) return@transact tx to null
            // A few hundred at a time: one entry can hold thousands of changes.
            var from = 0
            do {
                val changes = db.logChange().many(RoomRawQuery("SELECT * FROM log_change WHERE logId = ? ORDER BY position DESC LIMIT $UNDO_PAGE OFFSET $from") { it.bindText(1, logId) })
                for (c in changes) tx.takeBack(Tables.named(c.table)!!, c).let { if (it != Back.NONE) restored++; if (it != Back.ALL) kept++ }
                tx.changes.clear()
                from += UNDO_PAGE
            } while (changes.size == UNDO_PAGE)
            db.logEntry().change(entry.copy(undo = Undo.DONE, undoneAt = now, rev = rev))
            tx to null
        }
        return UndoResult(restored, kept)
    }

    /**
     * Restoring (N3.2): every kept and local table is emptied and these lines are written as they are, rev included: no log, no undo.
     * The search index is built again and "rev" set to the highest. One transaction: all of it, or nothing.
     */
    suspend fun replaceAll(lines: (table: String) -> Sequence<String>) {
        db.withTransaction {
            val sql = db.openHelper.writableDatabase
            for (name in Tables.all.map { it.name } + LOCAL) sql.execSQL("DELETE FROM `$name`")
            var highest = 0L
            for (table in Tables.all) highest = maxOf(highest, insert(table, lines(table.name)))
            db.counter().set("rev", highest)
        }
        _changed.tryEmit(Tables.all.map { it.name }.toSet())
    }

    /** Returns the highest rev among the rows. */
    private suspend fun <T : KeptRow> insert(table: Table<T>, lines: Sequence<String>): Long {
        var highest = 0L
        for (line in lines) {
            val row = table.fromJson(RowJson.parseToJsonElement(line).jsonObject)
            db.daoOf(table).add(row)
            if (row.deletedAt == null) searchEntryOf(row)?.let { db.search().add(it) }
            highest = maxOf(highest, row.rev)
        }
        return highest
    }

    private suspend fun transact(block: suspend (Long, Long) -> Pair<Tx, String?>): String? {
        val (tx, result) = together {
            val rev = (db.counter().value("rev") ?: 0) + 1
            db.counter().set("rev", rev)
            block(rev, clock.now())
        }
        if (tx.tables.isNotEmpty()) _changed.tryEmit(tx.tables)
        return result
    }

    /** How much of one change undo could take back. */
    internal enum class Back { ALL, SOME, NONE }

    internal class Change(val table: String, val rowId: String, val before: JsonObject?, val after: JsonObject)

    inner class Tx internal constructor(private val rev: Long, val now: Long, private val quiet: Boolean) {
        /** What was done, in my words: "Filed under Photo book". Shown in the log and beside the Undo button. */
        var did: String = ""
        var undo: Undo = Undo.CAN
        /** The thing the log entry is about. */
        var about: Pair<Kind, String>? = null
        internal val changes = mutableListOf<Change>()
        internal val tables = mutableSetOf<String>()

        suspend fun <T : KeptRow> get(table: Table<T>, id: String): T? = this@Store.get(table, id)
        suspend fun <T : KeptRow> any(table: Table<T>, id: String): T? = this@Store.any(table, id)
        suspend fun <T : KeptRow> many(table: Table<T>, sql: String, vararg args: String): List<T> =
            db.daoOf(table).many(RoomRawQuery(sql) { s -> args.forEachIndexed { i, a -> s.bindText(i + 1, a) } })

        /** Adds or changes a row. Pass the whole row; rev is filled in here. */
        suspend fun <T : KeptRow> put(table: Table<T>, row: T) = save(table, row, row.deletedAt)
        /** To the bin. Undo or BringBack takes it out again. */
        suspend fun <T : KeptRow> bin(table: Table<T>, row: T) = save(table, row, now)
        suspend fun <T : KeptRow> unbin(table: Table<T>, row: T) = save(table, row, null)

        private suspend fun <T : KeptRow> save(table: Table<T>, row: T, deletedAt: Long?) {
            val dao = db.daoOf(table)
            val old = dao.one(byId(table, row.id))
            val fresh = table.stamp(row, rev, deletedAt)
            val before = old?.let(table::toJson); val after = table.toJson(fresh)
            val changed = after.keys.filter { it != "rev" && before?.get(it) != after[it] }
            if (before != null && changed.isEmpty()) return
            if (quiet) table.machine?.let { ok -> require(before != null && ok.containsAll(changed)) { "quiet may not change ${table.name}: $changed" } }
            if (old == null) dao.add(fresh) else dao.change(fresh)
            val entry = searchEntryOf(fresh)
            if (entry != null && fresh.deletedAt == null) db.search().put(entry) else db.search().forget(fresh)
            if (!quiet) changes += Change(table.name, row.id, before, after)
            tables += table.name
        }

        internal suspend fun <T : KeptRow> takeBack(table: Table<T>, c: LogChange): Back {
            val now = db.daoOf(table).one(byId(table, c.rowId)) ?: return Back.NONE
            val before = c.before?.let { RowJson.parseToJsonElement(it).jsonObject } ?: return if (now.deletedAt != null) Back.NONE else Back.ALL.also { bin(table, now) }
            val after = RowJson.parseToJsonElement(c.after!!).jsonObject
            val current = table.toJson(now)
            val touched = after.keys.filter { it != "rev" && before[it] != after[it] }
            val back = touched.filter { current[it] == after[it] }
            if (back.isEmpty()) return Back.NONE
            val row = table.fromJson(JsonObject(current + back.associateWith { before[it] ?: JsonNull }))
            save(table, row, (if ("deletedAt" in back) before["deletedAt"] else current["deletedAt"]).asLong())
            return if (back.size == touched.size) Back.ALL else Back.SOME
        }
    }

    private fun JsonElement?.asLong(): Long? = (this ?: JsonNull).takeIf { it !is JsonNull }?.jsonPrimitive?.longOrNull
    private fun byId(table: Table<*>, id: String) = RoomRawQuery("SELECT * FROM ${table.name} WHERE id = ?") { it.bindText(1, id) }

    private companion object { const val UNDO_PAGE = 500 }
}

private const val RETRY_MS = 200L

/** Also when the row has no words any more, such as a page whose text was put away: what it was found by goes. */
internal suspend fun SearchDao.forget(row: KeptRow) {
    val kind = searchEntryOf(row)?.kind ?: when (row) {
        is Page -> Kind.PAGE
        is Photo -> Kind.PHOTO
        else -> return
    }
    remove(kind, row.id)
}

/** The tables that never go into a copy. */
private val LOCAL = listOf("item", "run", "status", "counter", "search_entry")

/** kept = changes left as they are, because something newer has replaced them since. */
data class UndoResult(val restored: Int, val kept: Int) { val full: Boolean get() = kept == 0 && restored > 0 }
