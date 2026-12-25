package dev.oneapp.data

import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import dev.oneapp.core.model.FindingKind

/**
 * Counts the stored rows again, once. The mark is a setting row, not a new database version: it travels with the backup, so a copy
 * made before this is counted when the app is next opened, and one made after it is left alone.
 */
val FACTS_FROM_ZERO = object : RoomDatabase.Callback() {
    override fun onOpen(db: SupportSQLiteDatabase) {
        db.beginTransaction()
        try {
            val done = db.query("SELECT 1 FROM setting WHERE id = '$MARK'").use { it.moveToFirst() }
            if (!done) {
                countFromZero(db)
                db.execSQL("INSERT INTO setting (id, value, rev) VALUES ('$MARK', 'true', 0)")
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}

private const val MARK = "facts.fromZero"

/**
 * A fact's source is the position of its FindingSource, from 0. Version 1 counted some from 1: the facts of cards and of long reads,
 * and in a dig both the facts and the new sources' positions. Change lines, opportunities and the accounts of the night counted from 0.
 */
private fun countFromZero(db: SupportSQLiteDatabase) {
    val findings = mutableListOf<Triple<String, String, String>>()
    db.query("SELECT id, kind, facts FROM finding").use { while (it.moveToNext()) findings += Triple(it.getString(0), it.getString(1), it.getString(2)) }
    val words = Converters()
    for ((id, kind, facts) in findings) {
        val sources = mutableListOf<Pair<String, Int>>()
        db.query("SELECT id, position FROM finding_source WHERE findingId = ? AND deletedAt IS NULL ORDER BY position", arrayOf(id))
            .use { while (it.moveToNext()) sources += it.getString(0) to it.getInt(1) }
        if (sources.isEmpty()) continue
        // A dig leaves a gap before its own, and starts at 1 where it wrote the whole finding.
        val inPlace = sources.indices.takeWhile { sources[it].second == it }.size
        val right = kind == FindingKind.SHIFT.name || kind == FindingKind.OPPORTUNITY.name || (kind == FindingKind.ACCOUNT.name && inPlace > 0)
        val counted = words.toFacts(facts).map { if (right && it.source < inPlace) it else it.copy(source = (it.source - 1).coerceAtLeast(0)) }
        if (counted.isNotEmpty()) db.execSQL("UPDATE finding SET facts = ? WHERE id = ?", arrayOf(words.facts(counted), id))
        sources.forEachIndexed { i, (source, at) -> if (at != i) db.execSQL("UPDATE finding_source SET position = ? WHERE id = ?", arrayOf<Any>(i, source)) }
    }
}
