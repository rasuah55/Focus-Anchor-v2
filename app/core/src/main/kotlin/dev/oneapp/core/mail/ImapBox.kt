package dev.oneapp.core.mail

import com.sun.mail.imap.IMAPFolder
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.InputStream
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Properties
import javax.mail.FetchProfile
import javax.mail.Folder
import javax.mail.Store
import javax.mail.UIDFolder
import javax.mail.internet.MimeMessage
import javax.mail.search.ComparisonTerm
import javax.mail.search.ReceivedDateTerm
import javax.mail.Session

/**
 * The inbox and the spam folder of a free mailbox, over IMAP with an app password (I8.1).
 * BODY.PEEK is on, so a fetch never sets \Seen; every folder is opened read-only and closed so that nothing is removed.
 * A wrong password comes out as the mail library's AuthenticationFailedException.
 */
class ImapBox(private val address: String, private val password: String) : MailBox, Closeable {
    private val host = hostFor(address) ?: throw IllegalArgumentException("No IMAP server is known for this address")
    private var connection: Store? = null

    override fun folders(): List<String> =
        store().defaultFolder.list("*").filterIsInstance<IMAPFolder>().map { Listed(it.fullName, it.attributes.toSet()) }.let(::chooseFolders)

    override fun validity(folder: String): Long = reading(folder) { it.uidValidity }

    override fun newAfter(folder: String, uid: Long, since: LocalDate, maxBytes: Long): List<Mail> = reading(folder) { f ->
        val found = if (uid == 0L) {
            f.search(ReceivedDateTerm(ComparisonTerm.GE, Date.from(since.atStartOfDay(ZoneId.systemDefault()).toInstant())))
        } else {
            f.getMessagesByUID(uid + 1, UIDFolder.LASTUID)
        }
        val messages = found.filterNotNull().filter { f.getUID(it) > uid }.sortedBy { f.getUID(it) }
        if (messages.isEmpty()) return@reading emptyList()
        f.fetch(messages.toTypedArray(), FetchProfile().apply { add(FetchProfile.Item.SIZE) })
        messages.mapNotNull { m -> capped(m.size.toLong(), maxBytes) { (m as MimeMessage).rawInputStream }?.let { Mail(f.getUID(m), it) } }
    }

    override fun close() {
        connection?.close()
        connection = null
    }

    private fun store(): Store = connection ?: Session.getInstance(properties(host)).getStore("imaps").also {
        it.connect(host, PORT, address.trim(), password)
        connection = it
    }

    /** Opens a folder read-only, runs the block, and closes it again. */
    private fun <T> reading(name: String, block: (IMAPFolder) -> T): T {
        val folder = store().getFolder(name) as IMAPFolder
        folder.open(Folder.READ_ONLY)
        try {
            return block(folder)
        } finally {
            folder.close(false)
        }
    }

    companion object {
        const val PORT = 993
        private const val INBOX = "INBOX"
        private const val JUNK_ATTRIBUTE = "\\Junk"

        /** A folder as the server lists it: its full name and its special-use attributes such as \Junk. */
        data class Listed(val name: String, val attributes: Set<String>)

        /** The server for a free mailbox's domain, or null when the app doesn't know it. */
        fun hostFor(address: String): String? = when (address.substringAfterLast('@').trim().lowercase()) {
            "gmail.com", "googlemail.com" -> "imap.gmail.com"
            "yahoo.com", "yahoo.in", "yahoo.co.in" -> "imap.mail.yahoo.com"
            "zoho.com" -> "imap.zoho.com"
            "zoho.in" -> "imap.zoho.in"
            else -> null
        }

        /** Port 993 over TLS, and BODY.PEEK for every fetch. */
        fun properties(host: String): Properties = Properties().apply {
            setProperty("mail.store.protocol", "imaps")
            setProperty("mail.imaps.host", host)
            setProperty("mail.imaps.port", PORT.toString())
            setProperty("mail.imaps.ssl.enable", "true")
            setProperty("mail.imaps.peek", "true")
            setProperty("mail.imaps.connectiontimeout", "30000")
            setProperty("mail.imaps.timeout", "60000")
        }

        /** INBOX, then the one folder marked \Junk, or else the one named Spam. */
        fun chooseFolders(listed: List<Listed>): List<String> {
            val junk = listed.firstOrNull { JUNK_ATTRIBUTE in it.attributes && !it.name.equals(INBOX, ignoreCase = true) }
                ?: listed.firstOrNull { it.name.equals("Spam", ignoreCase = true) }
            return listOfNotNull(INBOX, junk?.name)
        }

        /**
         * The bytes of a mail, or null when it is over maxBytes. A mail is skipped, never cut: the size the server gave is checked
         * before anything is read, and the bytes read are counted too, in case the size was unknown (-1).
         */
        fun capped(size: Long, maxBytes: Long, open: () -> InputStream): ByteArray? {
            if (size > maxBytes) return null
            return open().use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    if (out.size() + n > maxBytes) return null
                    out.write(buffer, 0, n)
                }
                out.toByteArray()
            }
        }
    }
}
