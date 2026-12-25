package dev.oneapp.data.query

import androidx.room.withTransaction
import androidx.sqlite.db.SimpleSQLiteQuery
import dev.oneapp.core.AppClock
import dev.oneapp.core.dayOf
import dev.oneapp.core.at
import dev.oneapp.core.today
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.SearchEntry
import dev.oneapp.core.search.SearchAsk
import dev.oneapp.core.search.isCjkWord
import dev.oneapp.core.search.oneApart
import dev.oneapp.core.search.parse
import dev.oneapp.core.search.rank
import dev.oneapp.core.text.Words
import dev.oneapp.data.AppDatabase
import java.time.LocalTime

/** The first [hits] of what a line finds, and how many there are in all. */
class Finds(val hits: List<SearchEntry>, val total: Int)

/** What the box finds from one typed line, in the order of 03-data.md. Everything runs on one connection, so the near-word table can be made. */
class SearchBook(private val db: AppDatabase, private val clock: AppClock) {
    /** The 50 best at most, for answers and the assistant. */
    suspend fun find(line: String): List<SearchEntry> = look(line, 50, every = false).hits

    /** The best [limit] for a list I can lengthen: everything that matches is counted. */
    suspend fun page(line: String, limit: Int): Finds = look(line, limit, every = true)

    private suspend fun look(line: String, limit: Int, every: Boolean): Finds {
        val ask = parse(line, clock.today())
        if (ask.words.isEmpty() && ask.kinds.isEmpty() && ask.from == null) return Finds(emptyList(), 0)
        val hits = db.withTransaction { gather(ask, every) }
        return Finds(rank(ask, hits).take(limit), hits.size)
    }

    private suspend fun gather(ask: SearchAsk, every: Boolean): List<SearchEntry> {
        val latin = ask.words.filterNot(::isCjkWord)
        if (latin.isEmpty()) return scan(ask, every)
        var hits = matches(ask, latin, fuzzy = false, every).filter { keep(ask, it) }
        if (hits.size < 5 && latin.any { it.length >= 5 }) hits = matches(ask, latin, fuzzy = true, every).filter { keep(ask, it) }
        if (hits.isEmpty() && latin.size > 1) hits = latin.flatMap { matches(ask, listOf(it), fuzzy = false, every) }.filter { keep(ask, it) }
        return hits.distinctBy { it.rowid }
    }

    /** Word beginnings, accents ignored. Fuzzy adds the words of the index one letter off, for words of 5 letters or more. */
    private suspend fun matches(ask: SearchAsk, words: List<String>, fuzzy: Boolean, every: Boolean): List<SearchEntry> {
        val match = words.joinToString(" ") { w ->
            val alternatives = listOf("$w*") + if (fuzzy && w.length >= 5) nearTerms(w).map { "\"$it\"" } else emptyList()
            if (alternatives.size == 1) alternatives.single() else alternatives.joinToString(" OR ", "(", ")")
        }
        // With a kind or a day to filter by, a cut at 500 would lose what is older; -1 is SQLite's "all".
        val filtered = every || ask.kinds.isNotEmpty() || ask.from != null || ask.words.any(::isCjkWord)
        return db.search().find(match, if (filtered) -1 else 500)
    }

    /** Terms of the index one letter off [word], from fts4aux, on this connection. */
    private fun nearTerms(word: String): List<String> {
        db.openHelper.writableDatabase.execSQL("CREATE VIRTUAL TABLE IF NOT EXISTS temp.search_terms USING fts4aux(main, search_fts)")
        val terms = rows("SELECT DISTINCT term FROM temp.search_terms WHERE length(term) BETWEEN ? AND ?", listOf(word.length - 1, word.length + 1)) { it.getString(0) }
        return terms.filter { oneApart(it, word) }
    }

    /** No word to match: kinds and days only, and Chinese or Japanese words as parts of the text. */
    private fun scan(ask: SearchAsk, every: Boolean): List<SearchEntry> {
        val where = mutableListOf<String>()
        val args = mutableListOf<Any?>()
        if (ask.kinds.isNotEmpty()) {
            where += "kind IN (${ask.kinds.joinToString { "?" }})"
            args.addAll(ask.kinds.map { it.name })
        }
        ask.from?.let { where += "at >= ?"; args += clock.at(it, LocalTime.MIDNIGHT) }
        ask.until?.let { where += "at < ?"; args += clock.at(it.plusDays(1), LocalTime.MIDNIGHT) }
        for (w in ask.words) { where += "(title LIKE ? OR body LIKE ?)"; args += "%$w%"; args += "%$w%" }
        val sql = "SELECT rowid, kind, refId, title, body, at FROM search_entry" +
            (if (where.isEmpty()) "" else " WHERE " + where.joinToString(" AND ")) + " ORDER BY at DESC LIMIT ${if (every) -1 else 500}"
        return rows(sql, args) { c ->
            SearchEntry(rowid = c.getLong(0), kind = Kind.valueOf(c.getString(1)), refId = c.getString(2), title = c.getString(3), body = c.getString(4), at = c.getLong(5))
        }.filter { keep(ask, it) }
    }

    /** The kind, the days and the Chinese or Japanese words, which a word match can't check. */
    private fun keep(ask: SearchAsk, e: SearchEntry): Boolean {
        if (ask.kinds.isNotEmpty() && e.kind !in ask.kinds) return false
        val day = clock.dayOf(e.at)
        if (ask.from != null && day < ask.from) return false
        if (ask.until != null && day > ask.until) return false
        val parts = ask.words.filter(::isCjkWord)
        if (parts.isEmpty()) return true
        val text = Words.plain(e.title + "\n" + e.body)
        return parts.all { text.contains(it) }
    }

    private fun <T> rows(sql: String, args: List<Any?>, map: (android.database.Cursor) -> T): List<T> =
        db.query(SimpleSQLiteQuery(sql, args.toTypedArray())).use { c -> buildList { while (c.moveToNext()) add(map(c)) } }
}
