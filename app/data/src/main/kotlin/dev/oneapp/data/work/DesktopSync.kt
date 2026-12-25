package dev.oneapp.data.work

import androidx.room.withTransaction
import dev.oneapp.core.AppClock
import dev.oneapp.core.Ids
import dev.oneapp.core.action.Action
import dev.oneapp.core.model.By
import dev.oneapp.core.model.NoteOrigin
import dev.oneapp.core.model.RowJson
import dev.oneapp.core.model.Status
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.sync.BoxFault
import dev.oneapp.core.sync.BoxFile
import dev.oneapp.core.sync.CopyIn
import dev.oneapp.core.sync.DeskMail
import dev.oneapp.core.sync.DeskNote
import dev.oneapp.core.sync.Envelope
import dev.oneapp.core.sync.GitHubBox
import dev.oneapp.core.sync.KeyFile
import dev.oneapp.core.sync.MailIn
import dev.oneapp.core.sync.deskMail
import dev.oneapp.core.sync.keyOf
import dev.oneapp.core.sync.makeKey
import dev.oneapp.data.AppDatabase
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.StatusBook
import dev.oneapp.data.Store
import dev.oneapp.data.action.ActionRunner
import dev.oneapp.data.action.CantDo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.GeneralSecurityException

private const val KEY_FILE = "key.json"
private const val WRONG_PASSPHRASE = "The passphrase doesn't match the one your desktop uses."
private val MAIL = Regex("d-.+\\.bin")

/** What saving a note from the desktop needs: the door for actions, and the home of photos. keep answers "sha.ext". */
class DeskInbox(val runner: ActionRunner, val keep: suspend (InputStream) -> String)

/**
 * The phone's side of the desktop copy (N2.1, N2.5, N2.7). One run reads what the desktop sent, clears files nobody took for too long,
 * and sends what changed. It answers with the sentence for Send now; "" when the copy isn't set up.
 */
class DesktopSync(
    private val db: AppDatabase,
    store: Store,
    private val settings: SettingsBook,
    private val keys: Keys,
    private val box: (String, String) -> GitHubBox,
    private val clock: AppClock,
    files: File,
    /** Without it a note stays in the mailbox. */
    private val inbox: DeskInbox? = null,
    wifi: () -> Boolean,
) {
    private val lock = Mutex()
    private val status = StatusBook(db, store.clock)
    private val sender = DesktopSend(db, settings, clock, files, wifi)

    suspend fun run(): String = lock.withLock {
        withContext(Dispatchers.IO) {
            if (!settings.get(Settings.desktopOn)) return@withContext ""
            val repo = settings.get(Settings.desktopRepo)
            val token = keys.get(KeyName.GITHUB)
            val pass = keys.get(KeyName.DESKTOP_PASSPHRASE)
            if (repo.isBlank() || token.isNullOrEmpty() || pass.isNullOrEmpty()) return@withContext ""
            try {
                round(box(repo, token), pass).also {
                    status.ok("deskSend")
                    // When the first copy went out: from then on a desktop that never answers is said too.
                    if ((db.counter().value(SENT) ?: 0L) > 0L && status.get("desktop:first") == null) status.ok("desktop:first")
                }
            } catch (e: BoxFault) {
                status.bad("deskSend", e.sentence)
                e.sentence
            }
        }
    }

    private suspend fun round(mailbox: GitHubBox, pass: String): String {
        mailbox.open()
        val there = mailbox.list()
        val key = keyFor(mailbox, there, pass)
        there.filter { MAIL.matches(it.name) }.forEach { receive(mailbox, it, key) }
        return sender.run(mailbox, key)
    }

    /** key.json is made by whichever side comes first. */
    private suspend fun keyFor(mailbox: GitHubBox, there: List<BoxFile>, pass: String): ByteArray {
        val found = there.firstOrNull { it.name == KEY_FILE }
        val file = if (found == null) {
            makeKey(pass).also { mailbox.put(KEY_FILE, RowJson.encodeToString(KeyFile.serializer(), it).toByteArray(Charsets.UTF_8)) }
        } else {
            try {
                RowJson.decodeFromString(KeyFile.serializer(), mailbox.get(found).toString(Charsets.UTF_8))
            } catch (e: IllegalArgumentException) {
                throw BoxFault(WRONG_PASSPHRASE)
            }
        }
        return keyOf(file, pass) ?: throw BoxFault(WRONG_PASSPHRASE)
    }

    /** Reads one file of the desktop and deletes it once all of it is dealt with. A file that can't be opened is left where it is. */
    private suspend fun receive(mailbox: GitHubBox, file: BoxFile, key: ByteArray) {
        val bytes = mailbox.get(file)
        val copy: CopyIn
        val mail: DeskMail
        try {
            copy = MailIn(Envelope.open(key, bytes))
            mail = deskMail(copy)
        } catch (e: GeneralSecurityException) {
            return
        } catch (e: IOException) {
            return
        } catch (e: IllegalArgumentException) {
            return
        }
        if (take(mailbox, mail, copy)) mailbox.remove(file)
    }

    /** True when the whole mail is dealt with. */
    private suspend fun take(mailbox: GitHubBox, mail: DeskMail, copy: CopyIn): Boolean {
        // The desktop is there again (N2.5).
        if (db.counter().value(WAITING) == 1L) db.counter().set(WAITING, 0)
        val ack = mail.ack
        if (ack != null && ack.phone == db.counter().value(PHONE)) {
            db.withTransaction {
                db.counter().set(CONFIRMED, maxOf(ack.upTo, db.counter().value(CONFIRMED) ?: 0))
                db.counter().set(ACKED, maxOf(ack.seq, db.counter().value(ACKED) ?: 0))
                copiedAt(ack.at)
            }
            mailbox.list().filter { f -> seqOf(f.name).let { it != null && it <= ack.seq } }.forEach { mailbox.remove(it) }
        }
        // A note stays in the mailbox until it is saved on the phone.
        return mail.note?.let { save(it, copy) } ?: true
    }

    /** N2.4. The id comes from the sha, so the same file twice is one note, and the desktop can see that it arrived. */
    private suspend fun save(note: DeskNote, copy: CopyIn): Boolean {
        val to = inbox ?: return false
        return try {
            val photos = note.photo?.let { listOf(to.keep(copy.open("photos/$it") ?: return false)) }.orEmpty()
            val add = Action.AddNote(note.text, photoShas = photos, origin = NoteOrigin.DESKTOP, id = Ids.from("desk|${note.sha}"), outsideKey = "desk:${note.sha}")
            to.runner.run(add, By.APP, "From your desktop")
            true
        } catch (e: CantDo) {
            // A picture that can't be read: the other files and the sending go on.
            false
        }
    }

    /** Status "desktop": lastOkAt is the time of the copy the desktop has, not of reading its answer (N2.7). */
    private suspend fun copiedAt(at: Long) {
        val old = db.appQueries().status("desktop")
        val row = Status("desktop", ok = true, at = clock.now(), lastOkAt = maxOf(at, old?.lastOkAt ?: at))
        if (old == null) db.status().add(row) else db.status().change(row)
    }
}
