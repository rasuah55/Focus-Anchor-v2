package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.Ids
import dev.oneapp.core.action.Action
import dev.oneapp.core.ai.AiRequest
import dev.oneapp.core.ai.Jobs
import dev.oneapp.core.mail.Block
import dev.oneapp.core.mail.Confirm
import dev.oneapp.core.mail.IssuePart
import dev.oneapp.core.mail.Letter
import dev.oneapp.core.mail.MailBox
import dev.oneapp.core.mail.SplitIssue
import dev.oneapp.core.mail.Unsubscribe
import dev.oneapp.core.mail.Way
import dev.oneapp.core.mail.isWrongPassword
import dev.oneapp.core.model.*
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import dev.oneapp.core.text.Facts
import dev.oneapp.core.text.Urls
import dev.oneapp.core.today
import dev.oneapp.data.AiDesk
import dev.oneapp.data.StatusBook
import dev.oneapp.data.Store
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.Closeable
import java.io.IOException

/**
 * The step "mail" (I8.1 to I8.3): reads the newsletters' own mailbox, makes a source of each new sender and items and a page of each issue.
 * It only reads. What a letter says is kept and shown, never obeyed. A run that is cut off reads the same letters again and adds nothing twice:
 * an issue's page, its items and the place reached are saved together.
 */
class MailStep(
    private val store: Store, private val status: StatusBook, private val keys: Keys, private val ai: AiDesk,
    /** When the address and the password were last typed. All that is kept of a refused password: it says nothing about it. */
    private val typedAt: () -> String,
    private val open: (address: String, password: String) -> MailBox,
) {
    private val db get() = store.db
    private val clock get() = store.clock

    /** The two-hourly read and the read when the app opens never work on the same letters at once. */
    private val lock = Mutex()

    /** "Check it": signs in with what was just typed and reads nothing. False = the password was refused. Any other fault comes out. */
    suspend fun signIn(): Boolean {
        val address = keys.get(KeyName.MAIL_ADDRESS) ?: return false
        val password = keys.get(KeyName.MAIL_PASSWORD) ?: return false
        var box: MailBox? = null
        try {
            box = open(address, password)
            box.folders()
            status.ok(MAIL)
            return true
        } catch (e: Exception) {
            if (!e.isWrongPassword()) throw e
            refused()
            return false
        } finally {
            runCatching { (box as? Closeable)?.close() }
        }
    }

    private suspend fun refused() {
        status.bad(MAIL, "The mailbox didn't let me in. Check the app password.")
        status.bad(REFUSED, typedAt())
    }

    suspend fun run(ctx: StepContext) = lock.withLock { readAll(ctx) }

    private suspend fun readAll(ctx: StepContext) {
        dropOldConfirms()
        if (!ctx.online) return
        val address = keys.get(KeyName.MAIL_ADDRESS)?.trim()?.ifEmpty { null } ?: return
        val password = keys.get(KeyName.MAIL_PASSWORD)?.trim()?.ifEmpty { null } ?: return
        // A refused password isn't tried again: the account could be locked for it.
        if (status.get(REFUSED)?.detail == typedAt() && status.get(MAIL)?.ok != true) return
        var box: MailBox? = null
        try {
            box = open(address, password)
            read(box, ctx)
            status.ok(MAIL)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The run's record keeps a fault's message, and the mail library's could hold what I signed in with: only the kind goes on.
            if (!e.isWrongPassword()) throw IOException(e.javaClass.simpleName)
            refused()
        } finally {
            runCatching { (box as? Closeable)?.close() }
        }
    }

    private suspend fun read(box: MailBox, ctx: StepContext) {
        var used = 0L
        for (folder in box.folders()) {
            if (ctx.over() || used >= RUN_BYTES) break
            val validity = box.validity(folder)
            if (db.counter().value("mail.validity.$folder") != validity) {
                store.quiet {
                    db.counter().set("mail.validity.$folder", validity)
                    db.counter().set("mail.uid.$folder", 0)
                }
            }
            val from = db.counter().value("mail.uid.$folder") ?: 0
            // The whole limit, not what is left of it: a mail over the number given is passed over for good.
            for (mail in box.newAfter(folder, from, clock.today().minusDays(FIRST_READ_DAYS), RUN_BYTES)) {
                if (ctx.over()) return
                used += mail.raw.size
                take(Letter.read(mail.raw), inbox = folder.equals("INBOX", ignoreCase = true), place = "mail.uid.$folder", uid = mail.uid)
            }
        }
    }

    private suspend fun take(letter: Letter?, inbox: Boolean, place: String, uid: Long) {
        if (letter == null) {
            status.bad("mail:letter", "A letter couldn't be read. It is still unread in the mailbox.")
            return reached(place, uid)
        }
        val address = "mail:" + (letter.listId ?: letter.fromAddress).lowercase()
        val id = Ids.from("source|$address")
        val old = store.any(Tables.source, id)
        if (old != null && (old.deletedAt != null || old.state == SourceState.STOPPED)) return reached(place, uid)
        val confirm = Confirm.link(letter.subject, letter.body)
        // Spam is only looked at for senders I have, and for the mail that asks me to confirm a sign-up.
        if (old == null && !inbox && confirm == null) return reached(place, uid)
        if (old == null) addSender(id, address, letter.fromName ?: letter.fromAddress)
        if (confirm != null) keepConfirm(id, confirm, letter.sentAt) else keepIssue(id, letter, place, uid)
        reached(place, uid)
    }

    private suspend fun reached(place: String, uid: Long) = db.counter().set(place, uid)

    private suspend fun addSender(id: String, address: String, name: String) {
        store.write(By.APP, Action.FollowSource(address)) {
            if (any(Tables.source, id) != null) return@write
            did = "New newsletter: $name"
            about = Kind.SOURCE to id
            put(Tables.source, Source(id = id, kind = SourceKind.NEWSLETTER, title = name, address = address, picked = true, createdAt = now))
        }
    }

    /** The link waits for my tap on Open; nothing here ever fetches it. lastCheckedAt says since when it waits. */
    private suspend fun keepConfirm(id: String, link: String, sentAt: Long?) = store.quiet {
        val source = get(Tables.source, id) ?: return@quiet
        // Read again after an issue has arrived, the sign-up is long confirmed.
        if (sentAt != null && source.lastNewAt != null && sentAt < source.lastNewAt!!) return@quiet
        put(Tables.source, source.copy(confirmUrl = link, lastCheckedAt = now))
    }

    private suspend fun dropOldConfirms() {
        val waiting = db.daoOf(Tables.source).many(RoomRawQuery("SELECT * FROM source WHERE confirmUrl IS NOT NULL AND deletedAt IS NULL"))
        val old = waiting.filter { clock.now() - (it.lastCheckedAt ?: it.createdAt) >= CONFIRM_DAYS * DAY_MS }
        if (old.isNotEmpty()) store.quiet { old.forEach { put(Tables.source, it.copy(confirmUrl = null)) } }
    }

    private suspend fun keepIssue(sourceId: String, letter: Letter, place: String, uid: Long) {
        val issue = Ids.from("mail|" + (letter.messageId ?: "${letter.fromAddress}|${letter.subject}|${letter.sentAt}"))
        val pageId = Ids.from("page|mail|$issue")
        if (store.any(Tables.page, pageId) != null) return
        val blocks = SplitIssue.clean(letter.body)
        var parts = SplitIssue.split(blocks)
        val plain = blocks.joinToString("\n") { visible(it.text) }.trim()
        if (parts.size < 2 && plain.split(SPACES).size > LONG_WORDS) parts = splitByAi(letter.subject, plain, blocks, issue) ?: parts
        store.quiet {
            val source = get(Tables.source, sourceId) ?: return@quiet
            if (source.state == SourceState.STOPPED) return@quiet
            put(Tables.page, Page(id = pageId, url = "mail:$issue", canonicalUrl = "mail:$issue", title = letter.subject, site = source.title,
                author = letter.fromName ?: letter.fromAddress, publishedAt = letter.sentAt, text = markdown(blocks), state = PageState.OK, fetchedAt = now))
            parts.forEachIndexed { n, part -> if (!part.sponsored) db.item().add(item(issue, n + 1, part, sourceId, letter.sentAt)) }
            val way = Unsubscribe.way(letter.unsubscribe, letter.unsubscribePost, letter.authResults)
            put(Tables.source, source.copy(
                home = when (way) { is Way.OneClick -> way.url; is Way.Browser -> way.url; Way.None -> source.home },
                etag = when (way) { is Way.OneClick -> "one-click"; is Way.Browser -> null; Way.None -> source.etag },
                confirmUrl = null, lastNewAt = now, lastOkAt = now,
            ))
            db.counter().set(place, uid)
        }
    }

    private fun item(issue: String, n: Int, part: IssuePart, sourceId: String, sentAt: Long?): Item {
        val link = part.link?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
        val url = link ?: "mail:$issue#$n"
        val text = visible(part.text)
        val language = when {
            text.any { it in '\u0900'..'\u097F' } -> "hi"
            text.any { it in '\u3040'..'\u30FF' } -> "ja"
            else -> "en"
        }
        return Item(id = Ids.from("item|mail|$issue|$n"), sourceId = sourceId, url = url, canonicalUrl = link?.let(Urls::canonical) ?: url,
            title = part.title, summary = text, publishedAt = sentAt, seenAt = clock.now(), transcriptUrl = "mail:$issue", language = language)
    }

    /** Null when AI may not or can't, or when its answer has a number the letter doesn't. Its links are only ever the letter's own. */
    private suspend fun splitByAi(subject: String, plain: String, blocks: List<Block>, issue: String): List<IssuePart>? {
        val text = plain.split(' ').take(AI_WORDS).joinToString(" ")
        val links = blocks.flatMap { it.links }.filter { it.startsWith("http") }.distinct()
        val list = links.mapIndexed { i, link -> "${i + 1} $link" }.joinToString("\n")
        val input = AiRequest.outside(1, subject, text) + "\n\nLINKS\n" + list
        val answer = ai.ask(Jobs.splitIssue, withoutMyAddress(input), issue) ?: return null
        val items = answer.items.filter { it.title.isNotBlank() && it.text.isNotBlank() }
        if (items.any { item -> Facts.numbers("${item.title} ${item.text}").any { it !in plain && it !in subject } }) return null
        return items.map { IssuePart(it.title.take(TITLE_CHARS), it.text, it.link?.let { n -> links.getOrNull(n - 1) }, it.sponsored) }.ifEmpty { null }
    }

    /** A newsletter often names the mailbox it was sent to, in its footer and in its links. That is no business of the AI's. */
    private fun withoutMyAddress(text: String): String {
        val address = keys.get(KeyName.MAIL_ADDRESS)?.trim()?.ifEmpty { null } ?: return text
        return listOf(address, address.replace("@", "%40")).fold(text) { t, it -> t.replace(it, "(my address)", ignoreCase = true) }
    }

    private fun markdown(blocks: List<Block>): String = blocks.joinToString("\n\n") {
        when (it.kind) {
            Block.Kind.HEADING -> "## ${it.text}"
            Block.Kind.LIST -> "- ${it.text}"
            Block.Kind.RULE -> "---"
            Block.Kind.PARAGRAPH -> it.text
        }
    }

    /** The words of a block's Markdown, without link and picture addresses. */
    private fun visible(md: String): String = md.replace(IMAGE, "").replace(LINK, "$1").replace("\\[", "[").replace("\\]", "]").trim()

    private companion object {
        const val MAIL = "mail"
        const val REFUSED = "mail:refused"
        const val RUN_BYTES = 20_000_000L
        const val FIRST_READ_DAYS = 7L
        const val CONFIRM_DAYS = 14
        const val LONG_WORDS = 300
        const val AI_WORDS = 24_000
        const val TITLE_CHARS = 90
        val SPACES = Regex("""\s+""")
        val IMAGE = Regex("""!\[([^\]]*)\]\([^)]*\)""")
        val LINK = Regex("""\[((?:\\.|[^\]])*)\]\([^)]*\)""")
    }
}
