package dev.oneapp.core.mail

import org.junit.After
import org.junit.Test
import java.io.InputStream
import java.net.ServerSocket
import java.net.Socket
import java.time.LocalDate
import java.util.Collections
import java.util.Properties
import javax.mail.Session
import kotlin.concurrent.thread
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A read against a small pretend server on this computer, which notes every command it is sent. */
class ImapReadTest {
    private val mails = (1..3).map { "From: a$it@example.org\r\nList-Id: <list$it.example.org>\r\nSubject: Issue $it\r\n\r\nBody of issue $it.\r\n" }
    private val commands: MutableList<String> = Collections.synchronizedList(mutableListOf())
    private val server = ServerSocket(0)
    private val box = ImapBox {
        val properties = Properties().apply { setProperty("mail.imap.peek", "true") }
        Session.getInstance(properties).getStore("imap").apply { connect("127.0.0.1", server.localPort, "me", "secret") }
    }

    init {
        thread(isDaemon = true) {
            runCatching { while (true) server.accept().let { socket -> thread(isDaemon = true) { runCatching { serve(socket) } } } }
        }
    }

    @After fun stop() {
        box.close()
        server.close()
    }

    @Test fun aReadGivesTheWholeMailsAndChangesNothing() {
        val folders = box.folders()
        assertEquals(listOf("INBOX", "Junk"), folders, "$commands")
        assertEquals(77L, box.validity("INBOX"))
        val read = box.newAfter("INBOX", 0, LocalDate.parse("2027-01-01"), 1_000_000)
        assertEquals(listOf(11L, 12L, 13L), read.map { it.uid })
        assertEquals(mails, read.map { String(it.raw) })
        assertEquals(listOf(13L), box.newAfter("INBOX", 12, LocalDate.parse("2027-01-01"), 1_000_000).map { it.uid })
        assertEquals(emptyList(), box.newAfter("INBOX", 13, LocalDate.parse("2027-01-01"), 1_000_000).map { it.uid })

        val sent = commands.map { it.uppercase() }
        assertTrue(sent.any { it.startsWith("EXAMINE") }, "$sent")
        for (word in listOf("SELECT", "STORE", "EXPUNGE", "COPY", "MOVE", "APPEND", "DELETE", "CREATE", "RENAME")) {
            assertTrue(sent.none { it.startsWith(word) || it.startsWith("UID $word") }, "$word in $sent")
        }
        assertTrue(sent.filter { "BODY" in it }.all { "BODY.PEEK[" in it }, "$sent")
    }

    @Test fun whatDoesNotFitWaitsForTheNextRunAndNothingIsPassedOver() {
        val two = (mails[0].length + mails[1].length + 1).toLong()
        assertEquals(listOf(11L, 12L), box.newAfter("INBOX", 0, LocalDate.parse("2027-01-01"), two).map { it.uid })
        assertEquals(listOf(13L), box.newAfter("INBOX", 12, LocalDate.parse("2027-01-01"), two).map { it.uid })
    }

    private fun serve(socket: Socket) = socket.use {
        val input = it.getInputStream()
        val out = it.getOutputStream()
        fun send(line: String) = out.write("$line\r\n".toByteArray()).also { out.flush() }
        send("* OK ready")
        while (true) {
            val line = readLine(input) ?: return@use
            val tag = line.substringBefore(' ')
            val command = line.substringAfter(' ')
            commands += command
            answer(command.uppercase(), ::send)
            send("$tag OK done")
            if (command.uppercase() == "LOGOUT") return@use
        }
    }

    private fun answer(command: String, send: (String) -> Unit) {
        val uidCommand = command.startsWith("UID ")
        val words = command.removePrefix("UID ").split(' ')
        when (words[0]) {
            "CAPABILITY" -> send("* CAPABILITY IMAP4rev1")
            "LIST" -> listOf("\"INBOX\"" to "", "\"Junk\"" to "\\Junk", "\"Sent\"" to "\\Sent")
                .filter { (name, _) -> '*' in command || name.trim('"').uppercase() in command }
                .forEach { (name, mark) -> send("* LIST ($mark) \"/\" $name") }
            "EXAMINE" -> {
                send("* ${mails.size} EXISTS")
                send("* 0 RECENT")
                send("* OK [UIDVALIDITY 77] ok")
                send("* OK [UIDNEXT 14] ok")
            }
            "SEARCH" -> send("* SEARCH 1 2 3")
            "FETCH" -> fetch(uidCommand, words[1], command, send)
        }
    }

    private fun fetch(byUid: Boolean, set: String, command: String, send: (String) -> Unit) {
        val wanted = set.split(',').flatMap { range ->
            val ends = range.split(':').map { if (it == "*") (if (byUid) 13 else mails.size) else it.toInt() }
            (minOf(ends.first(), ends.last())..maxOf(ends.first(), ends.last())).toList()
        }
        mails.forEachIndexed { i, mail ->
            val number = i + 1
            val uid = 10 + number
            if ((if (byUid) uid else number) !in wanted && !(byUid && number == mails.size && set.endsWith("*"))) return@forEachIndexed
            val part = Regex("""BODY\.PEEK\[]<(\d+)\.(\d+)>""").find(command)
            if (part == null) {
                send("* $number FETCH (UID $uid RFC822.SIZE ${mail.length})")
            } else {
                val from = part.groupValues[1].toInt()
                val piece = mail.drop(from).take(part.groupValues[2].toInt())
                send("* $number FETCH (BODY[]<$from> {${piece.length}}\r\n$piece)")
            }
        }
    }

    private fun readLine(input: InputStream): String? {
        val line = StringBuilder()
        while (true) {
            val c = input.read()
            if (c < 0) return null
            if (c == '\n'.code) return line.toString().trimEnd('\r')
            line.append(c.toChar())
        }
    }
}
