package dev.oneapp.desktop

import dev.oneapp.core.AppClock
import dev.oneapp.core.SystemClock
import dev.oneapp.core.model.RowJson
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.Pacer
import dev.oneapp.core.net.RestBook
import dev.oneapp.core.sync.GitHubBox
import dev.oneapp.core.sync.Manifest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import java.awt.SystemTray
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.channels.FileLock
import java.nio.channels.OverlappingFileLockException
import java.util.concurrent.ConcurrentHashMap
import kotlin.system.exitProcess

private const val TICK = 5_000L
/** A file is taken once it stood still this long, so "Check now" looks a second time after it. */
private const val STILL = 10_000L
private const val READ_AGAIN = 5 * 60_000L
private const val INBOX = "Put new notes here"

/** What a set-up program works with: the folder, and the looks into the mailbox. */
class Work(val dir: File, val folder: Folder, val inbox: Inbox, val poll: Poll)

/** The time of the copy the folder holds; null while none has arrived. Without state.json a manifest.json there is not ours. */
fun copyTime(dir: File): Long? {
    if (!File(dir, ".one/state.json").isFile) return null
    return runCatching { RowJson.decodeFromString(Manifest.serializer(), File(dir, "manifest.json").readText(Charsets.UTF_8)).madeAt }.getOrNull()
}

/**
 * The looks, one at a time, and what the tray shows after each. No window and no tray in here.
 * stamp changes when the settings are saved; connect reads them: null before the first Save, IOException when they can't be read.
 */
class Program(
    private val clock: AppClock,
    private val stamp: () -> Long,
    private val connect: () -> Work?,
    private val pause: suspend (Long) -> Unit,
    private val needSettings: () -> Unit,
    private val show: (TrayState) -> Unit,
) {
    private val one = Mutex()
    @Volatile private var work: Work? = null
    private var readStamp: Long? = null
    private var unreadAt: Long? = null
    private var lookedAt: Long? = null

    @Volatile var state = TrayState()
        private set

    val folder: File? get() = work?.dir

    /** A look when one is due: after the poll's wait, or at once when the clock was set back. */
    suspend fun tick() = one.withLock {
        read()
        val now = clock.now()
        val last = lookedAt
        work?.let { if (last == null || now < last || now - last >= it.poll.next()) look(it) }
    }

    suspend fun checkNow() = one.withLock {
        read()
        work?.let {
            look(it)
            pause(STILL)
            look(it)
        }
    }

    suspend fun useNewPhone() = one.withLock { work?.let { look(it, useNewPhone = true) } }

    /** The file for a new phone. Null when written; otherwise the sentence to show. */
    suspend fun zip(to: File): String? = one.withLock {
        val dir = work ?: return@withLock NO_COPY
        if (copyTime(dir.dir) == null) return@withLock NO_COPY
        try {
            dir.folder.zip(freeZip(to))
            null
        } catch (e: IOException) {
            CANT_WRITE
        }
    }

    suspend fun run() {
        while (true) {
            tick()
            pause(TICK)
        }
    }

    private fun read() {
        val now = stamp()
        val again = unreadAt?.let { clock.now() - it >= READ_AGAIN || clock.now() < it } == true
        if (now == readStamp && !again) return
        val first = readStamp == null
        readStamp = now
        unreadAt = null
        lookedAt = null
        work = try {
            connect()
        } catch (e: IOException) {
            unreadAt = clock.now()
            null
        }
        state = TrayState(lastCopy = work?.let { copyTime(it.dir) })
        show(state)
        if (first && work == null) needSettings()
    }

    private suspend fun look(w: Work, useNewPhone: Boolean = false) {
        lookedAt = clock.now()
        state = try {
            val looked = w.poll.once(useNewPhone)
            // A look that didn't get through says nothing about the question, so it stays.
            state.copy(fault = looked.fault, ask = if (looked.fault == null) looked.ask else state.ask, unusable = w.inbox.unusable(), lastCopy = copyTime(w.dir))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The program goes on: the next look tries again, and nothing is lost by waiting.
            state.copy(lastCopy = copyTime(w.dir))
        }
        show(state)
    }
}

/** The lock that says a copy is running; null when another one holds it. Kept for as long as the program runs. */
fun onlyCopy(file: File): FileLock? {
    file.parentFile?.mkdirs()
    return try {
        val channel = RandomAccessFile(file, "rw").channel
        channel.tryLock() ?: null.also { channel.close() }
    } catch (e: OverlappingFileLockException) {
        null
    } catch (e: IOException) {
        null
    }
}

/** How long a host rests is only kept while the program runs. */
private class Rests : RestBook {
    private val until = ConcurrentHashMap<String, Long>()
    override suspend fun until(host: String): Long? = until[host]
    override suspend fun rest(host: String, until: Long) {
        this.until[host] = until
    }
}

fun main() {
    val home = File(System.getenv("APPDATA") ?: System.getProperty("user.home"), "One")
    // A second start ends quietly.
    val lock = onlyCopy(File(home, "lock")) ?: return
    if (!SystemTray.isSupported()) return
    val clock = SystemClock
    val desk = WindowsDesk()
    val file = File(home, "desktop.json")
    val settings = SettingsFile(file, desk)
    val http = Http(OkHttpClient(), Pacer(Rests(), clock) { delay(it) })
    val box = { repo: String, token: String -> GitHubBox(http, repo, token, clock = clock) }
    val saver = Saver(settings, desk, box)
    // Supervised: a folder that can't be opened must not end the menu's other entries.
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    fun openSettings() {
        scope.launch {
            val current = try {
                settings.load()
            } catch (e: IOException) {
                null
            }
            SettingsWindow(saver, current).show()
        }
    }
    fun connect(): Work? = settings.load()?.let { s ->
        val dir = File(s.folder)
        val input = File(dir, INBOX).also { it.mkdirs() }
        val folder = Folder(dir, clock)
        val inbox = Inbox(input, clock)
        Work(dir, folder, inbox, Poll(box(s.repo, s.token), s.passphrase, folder, inbox, clock))
    }
    val tray = Tray(clock)
    val program = Program(clock, { file.lastModified() }, ::connect, { delay(it) }, ::openSettings, tray::show)
    tray.start { choice ->
        when (choice) {
            Choice.OPEN -> program.folder?.let { scope.launch { it.mkdirs(); desk.open(it) } } ?: openSettings()
            Choice.CHECK -> scope.launch { program.checkNow() }
            Choice.SETTINGS -> openSettings()
            Choice.NEW_PHONE_FILE -> tray.newPhoneFile(program.state.lastCopy) { to -> scope.launch { program.zip(to)?.let(tray::tell) } }
            Choice.UNUSABLE -> tray.list(program.state.unusable)
            Choice.USE_NEW_PHONE -> scope.launch { program.useNewPhone() }
            Choice.QUIT -> exitProcess(0)
        }
    }
    runBlocking(Dispatchers.IO) { program.run() }
    lock.release()
}
