package dev.oneapp.desktop

import dev.oneapp.core.AppClock
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.Ids
import dev.oneapp.core.model.RowJson
import dev.oneapp.core.sync.Ack
import dev.oneapp.core.sync.BoxFault
import dev.oneapp.core.sync.BoxFile
import dev.oneapp.core.sync.CopyIn
import dev.oneapp.core.sync.DeskMail
import dev.oneapp.core.sync.DeskNote
import dev.oneapp.core.sync.Envelope
import dev.oneapp.core.sync.GitHubBox
import dev.oneapp.core.sync.KeyFile
import dev.oneapp.core.sync.MailIn
import dev.oneapp.core.sync.batchHead
import dev.oneapp.core.sync.deskZip
import dev.oneapp.core.sync.keyOf
import dev.oneapp.core.sync.makeKey
import java.io.IOException
import java.security.GeneralSecurityException
import java.util.UUID

private const val KEY_FILE = "key.json"
/** The hello has one name, so "one is still there" is seen also after a restart. Names say only direction and order. */
private const val HELLO = "d-00000000-0000-0000-0000-000000000000.bin"
private const val SOON = 5 * 60_000L
private const val SELDOM = 30 * 60_000L
private const val WRONG = "The passphrase doesn't match the one your desktop uses."
private const val UNREACHABLE = "I can't reach GitHub right now. I'll try again later."
private const val NO_CONNECTION = "No connection."
private const val NOT_WRITABLE = "I can't write to that folder."
private val BATCH = Regex("p-(\\d+)-(\\d+)\\.bin")

/** What one look found. fault = the line for the tray; ask = a smaller new phone waits for "Use the new phone". */
data class Looked(val fault: String?, val ask: Applied.Ask?)

/**
 * The desktop's round (N2.3 to N2.5): the phone's batches into the folder, an answer for them, a hello once a day,
 * and the new notes of the inbox. It never deletes a file of the mailbox: the phone does, once it has read it.
 */
class Poll(
    private val box: GitHubBox,
    private val passphrase: String,
    private val folder: Folder,
    private val inbox: Inbox,
    private val clock: AppClock,
) {
    private var busyAt = clock.now()
    private var helloAt: Long? = null
    private var phone: Long? = null
    /** Files of sends that are in the folder, by their ids: they aren't downloaded again. */
    private val held = HashMap<Set<Long>, Ack>()
    /** The name of the answer to a send, so it isn't put up twice while the phone hasn't read it. */
    private val answered = HashMap<Ack, String>()
    /** Notes that went up, with the phone that was followed then. */
    private val offered = HashMap<String, Long?>()

    /** How long until the next look: 5 minutes, or 30 after a day with nothing. */
    fun next(): Long = if (clock.now() - busyAt >= DAY_MS) SELDOM else SOON

    /** One round. useNewPhone = the answer "Use the new phone". */
    suspend fun once(useNewPhone: Boolean = false): Looked = try {
        box.open()
        val there = box.list()
        val key = keyFor(there)
        val ask = takeBatches(there, key, useNewPhone)
        hello(there, key)
        notes(there, key)
        Looked(null, ask)
    } catch (e: BoxFault) {
        Looked(if (e.sentence == UNREACHABLE) NO_CONNECTION else e.sentence, null)
    } catch (e: IOException) {
        Looked(NOT_WRITABLE, null)
    }

    private suspend fun keyFor(there: List<BoxFile>): ByteArray {
        val found = there.firstOrNull { it.name == KEY_FILE }
        val file = if (found == null) {
            makeKey(passphrase).also { box.put(KEY_FILE, RowJson.encodeToString(KeyFile.serializer(), it).toByteArray(Charsets.UTF_8)) }
        } else {
            try {
                RowJson.decodeFromString(KeyFile.serializer(), box.get(found).toString(Charsets.UTF_8))
            } catch (e: IllegalArgumentException) {
                throw BoxFault(WRONG)
            }
        }
        return keyOf(file, passphrase) ?: throw BoxFault(WRONG)
    }

    /** Applies the sends in their order and answers the newest one the folder has. */
    private suspend fun takeBatches(there: List<BoxFile>, key: ByteArray, useNewPhone: Boolean): Applied.Ask? {
        val sends = there.mapNotNull { file -> BATCH.matchEntire(file.name)?.let { Triple(it.groupValues[1].toLong(), it.groupValues[2].toInt(), file) } }
            .groupBy { it.first }.toSortedMap().values
        var newest: Ack? = null
        var ask: Applied.Ask? = null
        for (send in sends) {
            val files = send.sortedBy { it.second }.map { it.third }
            val ids = files.map { it.id }.toSet()
            val before = held[ids]
            if (before != null) {
                newest = before
                continue
            }
            val copies = files.mapNotNull { open(it, key) }
            if (copies.size < files.size) continue
            when (val applied = folder.apply(copies.map(::batchHead), copies, useNewPhone)) {
                is Applied.Done -> {
                    held[ids] = applied.ack
                    newest = applied.ack
                    phone = applied.ack.phone
                    busyAt = clock.now()
                }
                is Applied.Ask -> ask = applied
                Applied.Wait -> Unit
            }
        }
        if (newest != null) answer(newest, there, key)
        return ask
    }

    /** Null when the file can't be opened: damaged, or sealed with another passphrase. */
    private suspend fun open(file: BoxFile, key: ByteArray): CopyIn? {
        val bytes = box.get(file)
        return try {
            MailIn(Envelope.open(key, bytes)).also { batchHead(it) }
        } catch (e: GeneralSecurityException) {
            null
        } catch (e: IOException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    private suspend fun answer(ack: Ack, there: List<BoxFile>, key: ByteArray) {
        val name = answered.getOrPut(ack) { "d-${Ids.new()}.bin" }
        if (there.none { it.name == name }) put(name, DeskMail(ack = ack), emptyList(), key)
    }

    /** "I am here": at start and once a day, unless one is still there. */
    private suspend fun hello(there: List<BoxFile>, key: ByteArray) {
        val last = helloAt
        if (last != null && clock.now() - last < DAY_MS) return
        if (there.none { it.name == HELLO }) put(HELLO, DeskMail(hello = true), emptyList(), key)
        helloAt = clock.now()
    }

    /** A file moves to "Sent" once the folder holds its note; until then it goes up once, and again only for a new phone. */
    private suspend fun notes(there: List<BoxFile>, key: ByteArray) {
        for (new in inbox.ready()) {
            if (folder.has(Ids.from("desk|${new.sha}"))) {
                inbox.sent(new.sha)
                offered.remove(new.sha)
                busyAt = clock.now()
                continue
            }
            val name = "d-${UUID.nameUUIDFromBytes(new.sha.toByteArray())}.bin"
            val sentBefore = new.sha in offered && offered[new.sha] == phone
            if (sentBefore || there.any { it.name == name }) continue
            val mail = DeskMail(note = DeskNote(new.sha, new.text, new.photo?.first))
            put(name, mail, listOfNotNull(new.photo), key)
            offered[new.sha] = phone
            busyAt = clock.now()
        }
    }

    private suspend fun put(name: String, mail: DeskMail, photos: List<Pair<String, ByteArray>>, key: ByteArray) =
        box.put(name, Envelope.seal(key, deskZip(mail, photos)))
}
