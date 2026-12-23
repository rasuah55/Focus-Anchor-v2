package dev.oneapp.core.mail

import java.time.LocalDate

/**
 * A mailbox that is only ever read (I8.1). Nothing is sent, marked, moved or deleted.
 * Folders are opened read-only and fetched with BODY.PEEK.
 */
interface MailBox {
    /** The folders to read: INBOX, and the one folder marked \Junk or named Spam when there is one. */
    fun folders(): List<String>

    /** UIDVALIDITY of a folder. When it changes, its UIDs are new and the last 7 days are read again. */
    fun validity(folder: String): Long

    /**
     * The mails of a folder with a UID above `uid`, oldest first. With uid 0 (a first read) the mails received since `since`.
     * At most maxBytes in all, oldest first; the rest comes with the next call. A mail over maxBytes by itself is left out, never cut,
     * so pass the run's limit, not what is left of it.
     */
    fun newAfter(folder: String, uid: Long, since: LocalDate, maxBytes: Long): List<Mail>
}

/** One mail as the server holds it: its UID and its raw bytes. */
class Mail(val uid: Long, val raw: ByteArray)
