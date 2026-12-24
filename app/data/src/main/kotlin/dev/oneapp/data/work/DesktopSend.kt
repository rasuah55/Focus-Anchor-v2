package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import androidx.room.withTransaction
import dev.oneapp.core.AppClock
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.sync.BatchHead
import dev.oneapp.core.sync.BoxFile
import dev.oneapp.core.sync.Envelope
import dev.oneapp.core.sync.GitHubBox
import dev.oneapp.core.sync.Readable
import dev.oneapp.core.sync.parts
import dev.oneapp.data.AppDatabase
import dev.oneapp.data.SettingsBook
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.SecureRandom
import kotlin.math.abs

/** How far the copy is, kept in the table counter. */
internal const val SENT = "desktop.sent"
internal const val CONFIRMED = "desktop.confirmed"
internal const val ACKED = "deskAcked"
internal const val WAITING = "deskWaiting"
internal const val PHONE = "deskPhone"
private const val SEQ = "deskSeq"
private const val COMPLETE = "deskBatch"

private const val MAX_WAITING = 10
private const val PART_BYTES = 20_000_000
/** Under the 100 MB of the sheet: the photos of one run are held in memory with their zips, and a phone has little of it. */
private const val PHOTO_BYTES = 40_000_000L
private const val DAY = 86_400_000L

private const val SENT_NOW = "Sent. Your desktop takes it from here."
private const val NOTHING = "Nothing new to send."
private const val NO_WIFI = "Waiting for Wi-Fi."
private const val NOT_TAKEN = "Your desktop hasn't taken the last copy yet."

private val BATCH = Regex("p-(\\d+)-\\d+\\.bin")

/** The send number of a batch file's name, or null when it isn't one. */
internal fun seqOf(name: String): Long? = BATCH.matchEntire(name)?.let { it.groupValues[1].toLongOrNull() }

/** Steps 2 to 4 of N2.1: clearing what nobody took, and sending what changed. */
internal class DesktopSend(
    private val db: AppDatabase,
    private val settings: SettingsBook,
    private val clock: AppClock,
    private val files: File,
    private val wifi: () -> Boolean,
) {
    private val outbox get() = File(files, "outbox")
    private val sentPhotos get() = File(outbox, "sent-photos.txt")

    suspend fun run(mailbox: GitHubBox, key: ByteArray): String {
        var there = mailbox.list().filter { seqOf(it.name) != null }
        there = clear(mailbox, there)
        if (counter(WAITING) == 1L) return NOT_TAKEN
        there = dropHalves(mailbox, there)
        if (there.isEmpty() && counter(SENT) > counter(CONFIRMED)) {
            db.counter().set(SENT, counter(CONFIRMED))
            forget(counter(ACKED))
        }
        if (there.size >= MAX_WAITING) return NOT_TAKEN
        return send(mailbox, key)
    }

    /** N2.5: once a file has waited too long, all of them go and nothing is sent until the desktop shows up. */
    private suspend fun clear(mailbox: GitHubBox, there: List<BoxFile>): List<BoxFile> {
        val limit = clock.now() - settings.get(Settings.desktopClearDays) * DAY
        if (there.none { (it.createdAt ?: Long.MAX_VALUE) < limit }) return there
        // Counters first: a stop in between leaves files that the next run clears again.
        db.withTransaction {
            listOf(SENT, CONFIRMED, ACKED).forEach { db.counter().set(it, 0) }
            db.counter().set(WAITING, 1)
        }
        sentPhotos.delete()
        there.forEach { mailbox.remove(it) }
        return emptyList()
    }

    /** Parts of a send of this phone that broke off would only fill the ten places: that send goes up again. Another phone's files stay. */
    private suspend fun dropHalves(mailbox: GitHubBox, there: List<BoxFile>): List<BoxFile> {
        val broken = counter(COMPLETE) + 1..counter(SEQ)
        val (halves, whole) = there.partition { seqOf(it.name) in broken }
        halves.forEach { mailbox.remove(it) }
        return whole
    }

    private class Changes(val from: Long, val upTo: Long, val rows: Map<String, List<String>>, val notes: Int)

    private suspend fun send(mailbox: GitHubBox, key: ByteArray): String {
        val changes = changes()
        val photos = unsentPhotos()
        if (changes.rows.isEmpty() && photos.isEmpty()) return NOTHING
        if (settings.get(Settings.wifiOnly) && !wifi()) return NO_WIFI
        val seq = counter(SEQ) + 1
        db.counter().set(SEQ, seq)
        val head = BatchHead(phone(), seq, from = changes.from, upTo = changes.upTo, at = clock.now(), notes = changes.notes,
            schema = db.openHelper.readableDatabase.version)
        upload(mailbox, key, seq, parts(head, changes.rows, photos.map { it.name to it.readBytes() }, PART_BYTES))
        // The photo list first: if a stop comes before the counters, the batch is dropped as a half and sent again, photos too.
        outbox.mkdirs()
        sentPhotos.appendText(photos.joinToString("") { "${it.name} $seq\n" })
        db.withTransaction {
            db.counter().set(SENT, changes.upTo)
            db.counter().set(COMPLETE, seq)
        }
        return SENT_NOW
    }

    /** Each part is sealed into a file of the outbox and goes up from there; the outbox never holds anything readable of a batch. */
    private suspend fun upload(mailbox: GitHubBox, key: ByteArray, seq: Long, zips: List<ByteArray>) {
        outbox.mkdirs()
        outbox.listFiles { f -> seqOf(f.name) != null }.orEmpty().forEach { it.delete() }
        val sealed = zips.mapIndexed { i, zip -> File(outbox, "p-%08d-%d.bin".format(seq, i + 1)).also { it.writeBytes(Envelope.seal(key, zip)) } }
        sealed.forEach { mailbox.put(it.name, it.readBytes()) }
        sealed.forEach { it.delete() }
    }

    /** Every row changed since the last send, binned ones too, as one look at the database. */
    private suspend fun changes(): Changes = db.withTransaction {
        val from = counter(SENT)
        val upTo = counter("rev")
        val rows = Tables.all.associate { it.name to lines(it, from, upTo) }.filterValues { it.isNotEmpty() }
        val notes = db.daoOf(Tables.note).many(RoomRawQuery("SELECT * FROM note WHERE deletedAt IS NULL")).size
        Changes(from, upTo, rows, notes)
    }

    private suspend fun <T : KeptRow> lines(table: Table<T>, from: Long, upTo: Long): List<String> =
        db.daoOf(table).many(RoomRawQuery("SELECT * FROM ${table.name} WHERE rev > ? AND rev <= ?") { it.bindLong(1, from); it.bindLong(2, upTo) })
            .map { RowJson.encodeToString(table.serializer, it) }

    /** Photo files the desktop hasn't been sent, as many as fit into one run. One whose file is gone is left out. */
    private suspend fun unsentPhotos(): List<File> {
        val sent = sent().map { it.substringBefore(' ') }.toSet()
        val wanted = db.daoOf(Tables.photo).many(RoomRawQuery("SELECT * FROM photo"))
            .map { Readable.photoName(it) }.distinct().filter { it !in sent }
            .map { File(files, "photos/$it") }.filter { it.isFile }
        var total = 0L
        return wanted.takeWhile { total += it.length(); total <= PHOTO_BYTES || total == it.length() }
    }

    private fun sent(): List<String> = if (sentPhotos.isFile) sentPhotos.readLines().filter { it.isNotBlank() } else emptyList()

    /** Forgets the photos of sends the desktop never confirmed. */
    private fun forget(acked: Long) {
        if (!sentPhotos.isFile) return
        val kept = sent().filter { (it.substringAfter(' ').toLongOrNull() ?: Long.MAX_VALUE) <= acked }
        val part = File(outbox, "sent-photos.part")
        part.writeText(kept.joinToString("") { "$it\n" })
        Files.move(part.toPath(), sentPhotos.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    /** A random number made once, so the desktop can tell a new phone from this one. */
    private suspend fun phone(): Long = db.counter().value(PHONE) ?: (abs(SecureRandom().nextLong() / 2) + 1).also { db.counter().set(PHONE, it) }

    private suspend fun counter(id: String): Long = db.counter().value(id) ?: 0
}
