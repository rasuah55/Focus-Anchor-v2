package dev.oneapp.desktop

import dev.oneapp.core.AppClock
import dev.oneapp.core.FakeNet
import dev.oneapp.core.model.RowJson
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.Pacer
import dev.oneapp.core.net.RestBook
import dev.oneapp.core.sync.GitHubBox
import dev.oneapp.core.sync.KeyFile
import dev.oneapp.core.sync.keyOf
import dev.oneapp.core.sync.makeKey
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SettingsTest {
    @get:Rule val tmp = TemporaryFolder()
    private val net = FakeNet()
    private val clock = StillClock()
    private val http = Http(net.client(), Pacer(NoRests, clock) { ms -> clock.at += ms })
    private val desk = FakeDesk()
    private val dir: File by lazy { tmp.root.resolve("One folder") }
    private val settingsFile: File by lazy { tmp.root.resolve("One/desktop.json") }
    private val settings by lazy { SettingsFile(settingsFile, desk) }
    private val saver by lazy { Saver(settings, desk) { repo, token -> GitHubBox(http, repo, token, API) } }

    // N2.3 · 1: the settings file holds neither the token nor the passphrase

    @Test fun savedFileHoldsRepoAndFolderInClearButNeitherSecret() {
        repoWith(files = "[]")
        assertNull(save(answers()))
        val text = settingsFile.readText()
        assertTrue(text.contains("me/box"))
        assertTrue(text.contains(dir.absolutePath.replace("\\", "\\\\")))  // backslashes are escaped in JSON
        assertFalse(text.contains(TOKEN))
        assertFalse(text.contains(PASS))
    }

    @Test fun loadGivesBackWhatWasTypedWithSecretsRevealed() {
        repoWith(files = "[]")
        save(answers())
        val loaded = settings.load()!!
        assertEquals("me/box", loaded.repo)
        assertEquals(dir.absolutePath, loaded.folder)
        assertTrue(loaded.startAtSignIn)
        assertEquals(TOKEN, loaded.token)
        assertEquals(PASS, loaded.passphrase)
    }

    @Test fun noSettingsFileMeansNotSetUp() {
        assertNull(settings.load())
    }

    @Test fun damagedSettingsFileIsAnIOException() {
        settingsFile.parentFile.mkdirs()
        settingsFile.writeText("half a fi")
        assertFailsWith<IOException> { settings.load() }
    }

    // The real protection of Windows, on the computer the program is built for. Nothing is written anywhere.

    @Test fun windowsProtectsASecretAndGivesItBack() {
        assumeTrue(System.getProperty("os.name").startsWith("Windows"))
        val windows = WindowsDesk()
        val secret = PASS + " " + "github_pat_".padEnd(200, 'x') + " \"quoted\" \$HOME"
        val blob = windows.protect(secret)
        assertFalse(blob.contains("github_pat_"))
        assertEquals(secret, windows.reveal(blob))
    }

    // N2.3 · the four answers: the passphrase

    @Test fun noKeyInTheReleaseMakesKeyJsonWithThisPassphrase() {
        repoWith(files = "[]")
        assertNull(save(answers()))
        val upload = net.asked.single { it.method == "POST" && it.url.host == "uploads.github.com" }
        assertTrue(upload.url.toString().endsWith("name=key.json"))
        val file = RowJson.decodeFromString(KeyFile.serializer(), net.bodyOf(upload))
        assertNotNull(keyOf(file, PASS))
        assertNull(keyOf(file, "another passphrase"))
    }

    @Test fun keyInTheReleaseThatOpensWithThisPassphraseUploadsNothing() {
        repoWith(files = KEY_LISTED, key = keyJson(PASS))
        assertNull(save(answers()))
        assertTrue(net.asked.none { it.method == "POST" })
        assertTrue(settingsFile.exists())
    }

    @Test fun wrongPassphraseShowsN21SentenceAndChangesNothing() {
        repoWith(files = KEY_LISTED, key = keyJson(PASS))
        assertEquals(WRONG, save(answers(passphrase = "wrong")))
        assertFalse(settingsFile.exists())
        assertTrue(desk.signIn.isEmpty())
    }

    @Test fun blankPassphraseIsRefusedBeforeAnythingIsAsked() {
        assertEquals("Type the passphrase.", save(answers(passphrase = "")))
        assertTrue(net.asked.isEmpty())
        assertFalse(settingsFile.exists())
    }

    @Test fun unreadableKeyFileShowsTheUnreadableSentence() {
        repoWith(files = KEY_LISTED, key = "not json".toByteArray())
        assertEquals("GitHub sent an answer I can't read.", save(answers()))
    }

    // N2.3 · the four answers: the repository and the key from GitHub

    @Test fun publicRepositoryIsRefused() {
        repoWith(private = false, files = "[]")
        assertEquals("That repository is public. Make it private.", save(answers()))
        assertFalse(settingsFile.exists())
    }

    @Test fun keyRefusedByGitHubShowsItsSentence() {
        repoWith(files = "[]")
        net.on("$API/repos/me/box", "{}", 401)
        assertEquals("GitHub won't accept the key any more. Make a new one.", save(answers()))
    }

    @Test fun unknownRepositoryShowsItsSentence() {
        repoWith(files = "[]")
        net.on("$API/repos/me/box", "{}", 404)
        assertEquals("I can't find that repository with this key.", save(answers()))
    }

    @Test fun emptyRepositoryShowsItsSentence() {
        repoWith(files = "[]")
        net.on("$API/repos/me/box/releases", "{}", 422)
        net.on("$API/repos/me/box/releases/tags/mailbox", "{}", 404)
        assertEquals("That repository is empty. Add a README to it on GitHub, then try again.", save(answers()))
    }

    @Test fun noInternetSaysGitHubCannotBeReached() {
        repoWith(files = "[]")
        net.offline = true
        assertEquals("I can't reach GitHub right now. I'll try again later.", save(answers()))
        assertFalse(settingsFile.exists())
    }

    // N2.3 · the four answers: the folder

    @Test fun folderThatIsAFileIsNotWritable() {
        repoWith(files = "[]")
        val notFolder = tmp.root.resolve("a file").apply { writeText("x") }
        assertEquals("I can't write to that folder.", save(answers(folder = notFolder.absolutePath)))
        assertTrue(net.asked.none { it.method == "POST" })  // no key.json from a save that failed
        assertFalse(settingsFile.exists())
        assertTrue(desk.signIn.isEmpty())
    }

    @Test fun blankFolderIsNotWritable() {
        repoWith(files = "[]")
        assertEquals("I can't write to that folder.", save(answers(folder = " ")))
    }

    @Test fun missingFolderIsMadeWhenSaved() {
        repoWith(files = "[]")
        val nested = tmp.root.resolve("new/One folder")
        assertNull(save(answers(folder = nested.absolutePath)))
        assertTrue(nested.isDirectory)
    }

    // N2.3 · sign-in, and a failed save keeps the one before

    @Test fun signInSwitchGoesToTheDesk() {
        repoWith(files = "[]")
        assertNull(save(answers(sign = false)))
        assertEquals(listOf(false), desk.signIn)
    }

    @Test fun failedSaveKeepsTheSettingsBefore() {
        repoWith(files = KEY_LISTED, key = keyJson(PASS))
        assertNull(save(answers()))
        assertEquals(1, desk.signIn.size)
        assertEquals(WRONG, save(answers(passphrase = "wrong", folder = tmp.root.resolve("other").absolutePath)))
        assertEquals(dir.absolutePath, settings.load()!!.folder)
        assertEquals(1, desk.signIn.size)
    }

    @Test fun savingTwiceReplacesTheFile() {
        repoWith(files = KEY_LISTED, key = keyJson(PASS))
        assertNull(save(answers()))
        val other = tmp.root.resolve("other").absolutePath
        assertNull(save(answers(folder = other, sign = false)))
        val loaded = settings.load()!!
        assertEquals(other, loaded.folder)
        assertFalse(loaded.startAtSignIn)
        assertEquals(listOf(true, false), desk.signIn)
    }

    // Set-up of the fakes

    private fun answers(passphrase: String = PASS, folder: String = dir.absolutePath, sign: Boolean = true) =
        Answers(repo = "me/box", token = TOKEN, passphrase = passphrase, folder = folder, startAtSignIn = sign)

    private fun save(a: Answers): String? = runBlocking { saver.save(a) }

    private fun keyJson(pass: String): ByteArray = RowJson.encodeToString(KeyFile.serializer(), makeKey(pass)).toByteArray()

    /** The usual repository: private, its mailbox release with id 7, and the files and key given. */
    private fun repoWith(private: Boolean = true, files: String, key: ByteArray? = null) {
        net.on("$API/repos/me/box", """{"private": $private}""")
        net.on("$API/repos/me/box/releases/tags/mailbox", RELEASE)
        net.on("$API/repos/me/box/releases/7/assets?per_page=100&page=1", files)
        net.on("uploads.github.com/repos/me/box/releases/7/assets", "{}", 201)
        if (key != null) net.on("$API/repos/me/box/releases/assets/5", key)
    }

    private class FakeDesk : Desk {
        val signIn = mutableListOf<Boolean>()
        override fun protect(s: String): String = "enc:" + s.reversed()
        override fun reveal(blob: String): String = blob.removePrefix("enc:").reversed()
        override fun startAtSignIn(on: Boolean) {
            signIn += on
        }
        override fun open(dir: File) {}
    }

    private class StillClock : AppClock {
        var at = 1_800_000_000_000L
        override fun now(): Long = at
        override fun zone(): ZoneId = ZoneId.of("Asia/Kolkata")
    }

    private object NoRests : RestBook {
        override suspend fun until(host: String): Long? = null
        override suspend fun rest(host: String, until: Long) {}
    }

    private companion object {
        const val API = "https://api.github.com"
        const val TOKEN = "ghp_example_token_123"
        const val PASS = "correct horse, the Hindi one: नमस्ते"
        const val WRONG = "The passphrase doesn't match the one your desktop uses."
        const val RELEASE = """{"id": 7, "upload_url": "https://uploads.github.com/repos/me/box/releases/7/assets{?name,label}"}"""
        const val KEY_LISTED = """[{"id": 5, "name": "key.json", "size": 100, "created_at": "2027-01-04T00:00:00Z", "state": "uploaded"}]"""
    }
}
