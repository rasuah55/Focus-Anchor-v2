package dev.oneapp.data

import dev.oneapp.core.Ids
import dev.oneapp.core.digest.Carry
import dev.oneapp.core.digest.Seen
import dev.oneapp.core.model.*
import dev.oneapp.data.action.sourceOf
import java.time.LocalDate

/**
 * Opening a digest or a catch-up, and leaving one (D1.1, S1.2, L1.2). Both are quiet and idempotent: a digest that was opened
 * is not opened again, and a leave that was written is not written again, so a repeat or a crash-and-retry counts nothing twice.
 */
class DigestOpens(private val store: Store) {

    /**
     * Opening a daily digest only marks it. Opening a catch-up also moves its findings on, as an opened digest does (Carry.after),
     * sets their lastShownAt, and rests the older NEW findings that are not in it.
     */
    suspend fun opened(id: String) {
        store.quiet {
            val digest = get(Tables.digest, id) ?: return@quiet
            if (digest.openedAt != null) return@quiet
            put(Tables.digest, digest.copy(openedAt = now))
            if (digest.kind != DigestKind.CATCH_UP) return@quiet
            val inIt = digest.findingIds()
            for (findingId in inIt) {
                val f = get(Tables.finding, findingId) ?: continue
                put(Tables.finding, Carry.after(f, opened = true).copy(lastShownAt = now))
            }
            val startOfDay = LocalDate.parse(digest.day).atStartOfDay(store.clock.zone()).toInstant().toEpochMilli()
            val unread = many(Tables.finding, "SELECT * FROM finding WHERE state = ? AND deletedAt IS NULL", FindingState.NEW.name)
            for (f in unread) if (f.id !in inIt && f.foundAt < startOfDay && f.form != Form.RESTED) put(Tables.finding, f.copy(form = Form.RESTED))
        }
    }

    /**
     * Leaving a digest after a while. Each unopened finding that I saw (Seen.leftClosed) gets one LEFT_CLOSED signal, id "left|<digest>|<finding>".
     * A signal that already exists, also one in the bin, is not written again. Returns the ids whose signal this call wrote.
     */
    suspend fun left(digestId: String, seconds: Int, seen: Set<String>, unfolded: Set<String>): List<String> {
        var written = emptyList<String>()
        store.quiet {
            val digest = get(Tables.digest, digestId) ?: return@quiet
            val entries = digest.findingIds().mapNotNull { get(Tables.finding, it) }
            val fresh = mutableListOf<String>()
            for (id in Seen.leftClosed(entries, seen, unfolded, seconds, digest.builtAt)) {
                val signalId = Ids.from("left|$digestId|$id")
                if (any(Tables.signal, signalId) != null) continue
                val f = entries.single { it.id == id }
                put(Tables.signal, Signal(id = signalId, at = now, kind = SignalKind.LEFT_CLOSED, itemKind = Kind.FINDING, itemId = id,
                    topicId = f.topicId, sourceId = sourceOf(id), digestId = digestId))
                fresh += id
            }
            written = fresh
        }
        return written
    }

    private fun Digest.findingIds(): Set<String> =
        parts.flatMap { it.entries }.filter { it.kind == Kind.FINDING }.flatMap { listOf(it.id) + it.groupIds }.toSet()
}
