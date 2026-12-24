package dev.oneapp.desktop

import dev.oneapp.core.model.RowJson
import dev.oneapp.core.sync.BoxFault
import dev.oneapp.core.sync.GitHubBox
import dev.oneapp.core.sync.KeyFile
import dev.oneapp.core.sync.keyOf
import dev.oneapp.core.sync.makeKey
import kotlinx.serialization.Serializable
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

private const val KEY_FILE = "key.json"
private const val BLANK = "Type the passphrase."
private const val NOT_WRITABLE = "I can't write to that folder."
private const val WRONG = "The passphrase doesn't match the one your desktop uses."
// The same sentence GitHubBox gives when a file can't be read.
private const val UNREADABLE = "GitHub sent an answer I can't read."

/** What is on disk: the repository and folder in clear; the token and passphrase only as Desk.protect gave them. */
@Serializable
data class DeskSettings(val repo: String, val folder: String, val startAtSignIn: Boolean, val token: String, val passphrase: String)

/** The settings as the program uses them, with the secrets revealed. */
class Loaded(val repo: String, val folder: String, val startAtSignIn: Boolean, val token: String, val passphrase: String)

/** The four answers of the window, as typed. */
class Answers(val repo: String, val token: String, val passphrase: String, val folder: String, val startAtSignIn: Boolean)

/** The settings file, usually %APPDATA%\One\desktop.json. A write replaces the whole file or leaves the old one. */
class SettingsFile(private val file: File, private val desk: Desk) {
    /**
     * Null when the program was never set up. IOException when the file is damaged or its secrets can't be revealed
     * (it came from another computer or user): then the settings have to be typed again.
     */
    fun load(): Loaded? {
        if (!file.exists()) return null
        return try {
            val s = RowJson.decodeFromString(DeskSettings.serializer(), file.readText(Charsets.UTF_8))
            Loaded(s.repo, s.folder, s.startAtSignIn, desk.reveal(s.token), desk.reveal(s.passphrase))
        } catch (e: IllegalArgumentException) {  // SerializationException is one of these
            throw IOException("The settings file is damaged.")
        }
    }

    fun write(s: DeskSettings) {
        file.parentFile?.mkdirs()
        val temp = File(file.parentFile, file.name + ".tmp")
        temp.writeText(RowJson.encodeToString(DeskSettings.serializer(), s), Charsets.UTF_8)
        Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }
}

/** Save: checks the four answers, and keeps them only when all four hold. */
class Saver(
    private val settings: SettingsFile,
    private val desk: Desk,
    private val box: (repo: String, token: String) -> GitHubBox,
) {
    /** Null when saved; otherwise the sentence to show, and nothing is changed. */
    suspend fun save(a: Answers): String? {
        if (a.passphrase.isBlank()) return BLANK
        val folder = File(a.folder)
        try {
            val mailbox = box(a.repo, a.token)
            mailbox.open()
            // Before key.json: a save that fails on the folder uploads nothing.
            if (!writable(folder)) return NOT_WRITABLE
            checkKey(mailbox, a.passphrase)
        } catch (e: BoxFault) {
            return e.sentence
        }
        settings.write(DeskSettings(a.repo, folder.absolutePath, a.startAtSignIn, desk.protect(a.token), desk.protect(a.passphrase)))
        desk.startAtSignIn(a.startAtSignIn)
        return null
    }

    /** The release's key.json must open with this passphrase; when the release has none, this one makes it. */
    private suspend fun checkKey(mailbox: GitHubBox, passphrase: String) {
        val found = mailbox.list().firstOrNull { it.name == KEY_FILE }
        if (found == null) {
            val text = RowJson.encodeToString(KeyFile.serializer(), makeKey(passphrase))
            mailbox.put(KEY_FILE, text.toByteArray(Charsets.UTF_8))
            return
        }
        val file = try {
            RowJson.decodeFromString(KeyFile.serializer(), mailbox.get(found).toString(Charsets.UTF_8))
        } catch (e: IllegalArgumentException) {  // SerializationException is one of these
            throw BoxFault(UNREADABLE)
        }
        if (keyOf(file, passphrase) == null) throw BoxFault(WRONG)
    }

    private fun writable(folder: File): Boolean {
        if (folder.path.isBlank()) return false
        return try {
            folder.mkdirs()
            File.createTempFile("write-check", ".tmp", folder).delete()
            true
        } catch (e: IOException) {
            false
        }
    }
}
