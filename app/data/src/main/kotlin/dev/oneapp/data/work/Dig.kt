package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.Ids
import dev.oneapp.core.action.Action
import dev.oneapp.core.ai.AiRequest
import dev.oneapp.core.ai.Jobs
import dev.oneapp.core.feeds.PageText
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.Outgoing
import java.io.IOException
import dev.oneapp.core.digest.away
import dev.oneapp.core.model.*
import dev.oneapp.core.projects.Known
import dev.oneapp.core.projects.KnownHit
import dev.oneapp.core.research.search.Hit
import dev.oneapp.core.research.SearchDesk
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.text.Facts
import dev.oneapp.core.text.Urls
import dev.oneapp.core.today
import dev.oneapp.data.AiDesk
import dev.oneapp.data.RunBook
import dev.oneapp.data.StatusBook
import dev.oneapp.data.query.Sensitivity
import dev.oneapp.data.SettingsBook
import dev.oneapp.data.Store
import dev.oneapp.data.awaySince
import java.time.LocalDate

/** A dig's answer: what the app already knew (shown under "Already found" first), and the id of what it wrote, or null when nothing new came. */
data class DigResult(val known: List<KnownHit>, val wrote: String?)

/** How far back a dig looks, and how long it may run (R1.2, 05-rules 8). */
private const val LOOK_DAYS = 30L
private const val DIG_MINUTES = 10
private const val SETTLED_DAYS = 7L
private const val PAGES_A_DIG = 5

/**
 * A proper dig (R1.2, R1.3): rounds of searches for a topic or a finding, the items kept, judged into findings by the night's judge step,
 * and an account of them: a new ACCOUNT finding for a topic, a longer body for a finding. Once a day for a topic.
 * Searches and money are the same as a quick look's; the rounds, their stop and the account come from core's Dig.
 */
class Dig(
    private val store: Store,
    private val desk: SearchDesk,
    private val runs: RunBook,
    private val settings: SettingsBook,
    private val judge: JudgeStep,
    private val http: Http,
    private val ai: AiDesk,
    /** Whether there is money for a dig nobody asked for: only at the normal level. */
    private val mayAlone: suspend () -> Boolean,
) {
    private val clock get() = store.clock
    private val status = StatusBook(store.db, clock)
    private val sensitivity = Sensitivity(store.db)

    /** The thing a dig is about: its words, the words to lean on, and the topic its items belong to. */
    private class Target(
        val kind: Kind, val id: String, val subject: String, val heavy: List<String>, val topicId: String?,
        val question: Boolean = false, val unclear: String? = null, val private: Boolean = false,
        /** Of a sensitive topic only the plan's words may be searched for, never its title (C3.2). Null = the subject may be. */
        val words: List<String>? = null,
    )

    /** A source of what the dig kept, and the words of it that facts are checked against. */
    private class Read(val found: Finding, val source: FindingSource, val text: String)

    /**
     * Digs into a topic or a finding now. [mine] = I asked; otherwise the night did it, which only happens while I'm not away and at most
     * `search.digsPerDay` times a day. Gone: nothing, and nothing is written. One dig of a thing a day: asked again, nothing happens.
     */
    suspend fun run(kind: Kind, id: String, mine: Boolean): DigResult? {
        val target = target(kind, id) ?: return null
        val day = clock.today().toString()
        val accountId = Ids.from("dig|$id|$day")
        if (status.get("dug:$id")?.detail == day) return null
        if (!mine && (digsToday(day) >= settings.get(Settings.digsPerDay) || away() || !mayAlone())) return null
        val known = known(target.subject)
        var wrote: String? = null
        runs.run(RunKind.DIG, target.topicId) {
            step("dig", DIG_MINUTES) {
                wrote = digging(target, accountId, day, this@run)
                status.ok("dug:$id", day)
            }
        }
        return DigResult(known, wrote)
    }

    /** A one-off question's answer from what its look or dig kept, and the question is done with; nothing found ends it too (R1.2). */
    suspend fun answer(topicId: String) {
        val target = target(Kind.TOPIC, topicId)?.takeIf { it.question } ?: return
        if (store.get(Tables.topic, topicId)?.state != TopicState.ACTIVE) return
        val kept = store.db.daoOf(Tables.finding).many(RoomRawQuery(
            "SELECT * FROM finding WHERE topicId = ? AND deletedAt IS NULL AND kind NOT IN ('ANSWER', 'ACCOUNT') ORDER BY importance DESC LIMIT 10",
        ) { it.bindText(1, topicId) })
        val now = clock.now()
        if (kept.isEmpty()) answered(topicId, now, found = false)
        else write(target, Ids.from("dig|$topicId|${clock.today()}"), kept, now)
    }

    /** The night's step "dig": the finding with the highest importance that is unclear, else a topic whose turn it is. At most one a night. */
    suspend fun byItself(c: StepContext) {
        if (!c.online || c.over()) return
        val now = clock.now()
        val topics = many(Tables.topic, "SELECT * FROM topic WHERE deletedAt IS NULL")
        // A topic I only want a quick look at is never dug by itself.
        val quick = topics.filter { it.plan.depth == Depth.QUICK }.map { it.id }.toSet()
        val findings = many(Tables.finding, "SELECT * FROM finding WHERE deletedAt IS NULL").filter { it.topicId !in quick }
        val pick = dev.oneapp.core.research.Dig.byItself(findings, topics, now)
        val turn = topics.firstOrNull { t ->
            t.plan.depth == Depth.DIG && t.state == TopicState.ACTIVE && (t.lastDigAt?.let { now - it >= SETTLED_DAYS * DAY_MS } ?: true)
        }
        val (kind, id) = when {
            pick != null -> Kind.FINDING to pick.id
            turn != null -> Kind.TOPIC to turn.id
            else -> return
        }
        run(kind, id, mine = false)
    }

    private suspend fun target(kind: Kind, id: String): Target? = when (kind) {
        Kind.TOPIC -> store.get(Tables.topic, id)?.let { t ->
            val question = t.kind == TopicKind.QUESTION
            val private = sensitivity.of(Kind.TOPIC, t.id)
            Target(kind, id, if (question) t.sentence else t.title, t.plan.must + t.plan.may, t.id, question, private = private,
                words = if (private) planWords(t.plan) else null)
        }
        Kind.FINDING -> store.get(Tables.finding, id)?.let { f ->
            // An account is headed by its topic's own title.
            val topic = f.topicId?.takeIf { f.kind == FindingKind.ACCOUNT || f.kind == FindingKind.ANSWER }?.let { store.get(Tables.topic, it) }
            Target(kind, id, f.title, emptyList(), f.topicId, unclear = f.unclear, private = sensitivity.of(Kind.FINDING, f.id),
                words = topic?.takeIf { sensitivity.of(Kind.TOPIC, it.id) }?.let { planWords(it.plan) })
        }
        Kind.CHAT_TURN -> store.get(Tables.chatTurn, id)?.let {
            Target(kind, id, it.question, emptyList(), null, question = true, private = sensitivity.of(Kind.CHAT_TURN, it.id))
        }
        else -> null
    }

    private fun planWords(plan: TopicPlan): List<String> =
        plan.queries.map { it.text }.ifEmpty { listOf((plan.must + plan.may).joinToString(" ")) }.filter { it.isNotBlank() }.distinct().take(3)

    private suspend fun known(subject: String): List<KnownHit> {
        val findings = many(Tables.finding, "SELECT * FROM finding WHERE deletedAt IS NULL")
        val pages = many(Tables.page, "SELECT * FROM page WHERE deletedAt IS NULL")
        return Known.known(subject, findings, pages, clock.now())
    }

    /** The rounds, the items, the judge, and the account. Returns the id of what was written. */
    private suspend fun digging(t: Target, accountId: String, day: String, one: RunBook.OneRun): String? {
        val now = clock.now()
        val owner = t.topicId ?: "finding:${t.id}"
        val since = now - LOOK_DAYS * DAY_MS
        val hits = LinkedHashMap<String, Hit>()
        val seen = HashSet<String>()
        val asked = mutableListOf<String>()
        val byRules = t.words ?: dev.oneapp.core.research.Dig.roundOne(t.subject, t.heavy, t.question)
        var queries = if (t.unclear == null) byRules else aiQueries(t, emptyList(), emptyList()) ?: byRules
        var round = 0
        var pages = 0
        desk.newRun()
        while (round < settings.get(Settings.digRounds) && queries.isNotEmpty()) {
            round++
            val roundHits = mutableListOf<Hit>()
            for (q in queries) {
                val looked = desk.look(dev.oneapp.core.model.PlanQuery(q), since)
                one.found += looked.items.size
                one.inr += looked.inr
                roundHits += looked.items
            }
            asked += queries
            roundHits.forEach { hits.putIfAbsent(Urls.canonical(it.url), it) }
            val texts = roundHits.distinctBy { Urls.canonical(it.url) }.map { hit ->
                var read = pageText(hit.url)
                if (read == null && pages < PAGES_A_DIG) read = readPage(hit.url)?.also { pages++ }
                listOfNotNull(hit.title, read ?: hit.summary).joinToString(". ")
            }
            val facts = texts.flatMap { Facts.numbers(it) + Facts.names(it) }.toSet()
            val more = dev.oneapp.core.research.Dig.worthAnotherRound(seen, facts)
            seen += facts
            if (!more) break
            queries = aiQueries(t, texts, asked) ?: dev.oneapp.core.research.Dig.nextQueries(texts, asked)
        }
        val ids = keep(owner, t.topicId, hits.values.toList(), now)
        judge.run(StepContext(day, endsAt = now + DIG_MINUTES * 60_000L, online = true, clock = clock))
        val kept = ids.mapNotNull { id -> keptFinding(id) }.distinctBy { it.id }
        one.kept = kept.size
        if (kept.isEmpty()) {
            store.quiet { t.topicId?.let { tid -> get(Tables.topic, tid)?.let { put(Tables.topic, it.copy(lastDigAt = now)) } } }
            return null
        }
        write(t, accountId, kept, now)
        return if (t.kind == Kind.FINDING) t.id else accountId
    }

    /** The account, by AI when its facts check out, else by the rules: every line with its source. */
    private suspend fun write(t: Target, accountId: String, kept: List<Finding>, now: Long) {
        val read = kept.mapNotNull { f ->
            sourcesOf(f.id).firstOrNull()?.let { s -> Read(f, s, listOfNotNull(s.excerpt, pageText(s.url)).joinToString("\n")) }
        }
        val old = if (t.kind == Kind.FINDING) sourcesOf(t.id) else emptyList()
        val input = buildString {
            appendLine("SUBJECT\n${t.subject}")
            t.unclear?.let { appendLine("UNCLEAR\n$it") }
            read.forEachIndexed { i, r -> appendLine(AiRequest.outside(i + 1, r.source.title, cut(r.text, 600))) }
        }
        val answer = ai.ask(Jobs.writeAccount, input, group = t.topicId ?: "digs", sensitive = t.private)
        val checked = answer?.facts.orEmpty().filter { it.source in 1..read.size && AiRequest.quoted(it.quote, read[it.source - 1].text) }
        val account = answer?.takeIf { checked.isNotEmpty() }
        // A fact names its source by its place in the finding's list, from 0 (the input numbers from 1); a finding that was there keeps its own first.
        val facts = if (account != null) checked.map { Fact(it.text, old.size + it.source - 1, it.quote, it.guess) }
        else read.mapIndexedNotNull { i, r ->
            if (r.source.excerpt.isBlank() || r.found.what.isBlank()) null else Fact(text = r.found.what, source = old.size + i, quote = r.source.excerpt)
        }
        val body = if (account != null) listOfNotNull(account.body, account.disputed, account.unclear).joinToString("\n\n")
        else dev.oneapp.core.research.Dig.account(t.subject, read.map { "${it.found.what} (${it.source.site})" })
        val short = account?.short ?: "${kept.size} ${if (kept.size == 1) "thing" else "things"} found about ${t.subject}."
        val into = if (t.kind == Kind.FINDING) t.id else accountId
        store.quiet {
            t.topicId?.let { get(Tables.topic, it) }?.let { put(Tables.topic, it.copy(lastDigAt = now)) }
            if (t.kind == Kind.FINDING) {
                val f = get(Tables.finding, t.id) ?: return@quiet
                put(Tables.finding, f.copy(body = body, facts = f.facts + facts, state = FindingState.NEW, shown = 0))
            } else {
                put(Tables.finding, Finding(
                    id = accountId, kind = if (t.question) FindingKind.ANSWER else FindingKind.ACCOUNT, title = t.subject, what = short,
                    body = body, facts = facts, topicId = t.topicId, foundAt = now, importance = 0.0,
                    by = if (account != null) WroteBy.AI else WroteBy.RULES,
                ))
            }
            read.forEachIndexed { i, r ->
                put(Tables.findingSource, r.source.copy(id = Ids.from("source|$into|dig|${r.source.url}"), findingId = into, position = old.size + i))
            }
        }
        if (t.question) t.topicId?.let { answered(it, now) }
    }

    /** A question asked once is done with when it is answered; that is a change of state, so it has its line. */
    private suspend fun answered(topicId: String, now: Long, found: Boolean = true) {
        store.write(By.APP, Action.BuildDigest(clock.today().toString())) {
            val topic = get(Tables.topic, topicId)?.takeIf { it.kind == TopicKind.QUESTION && it.state == TopicState.ACTIVE } ?: return@write
            did = if (found) "Answered ${topic.title}" else "Looked up ${topic.title}, and found nothing more"; about = Kind.TOPIC to topic.id; undo = Undo.NEVER
            put(Tables.topic, topic.copy(state = TopicState.ENDED, stateSince = now))
        }
    }

    /** The next round's queries by AI: three at most, and none that must not leave the phone. Null = the rules choose. */
    private suspend fun aiQueries(t: Target, pages: List<String>, asked: List<String>): List<String>? {
        // AI is told the subject, and could write it into a query.
        if (t.words != null) return null
        val input = buildString {
            appendLine("SUBJECT\n${t.subject}")
            if (pages.isNotEmpty()) appendLine("KNOWN\n" + pages.take(PAGES_A_DIG).joinToString("\n") { AiRequest.outside(1, t.subject, cut(it, 80)) })
            t.unclear?.let { appendLine("UNCLEAR\n$it") }
            if (asked.isNotEmpty()) appendLine("ASKED\n" + asked.joinToString("\n"))
        }
        val got = ai.ask(Jobs.nextQueries, input, group = t.topicId ?: "digs", sensitive = t.private) ?: return null
        return got.queries.mapNotNull { Outgoing.check(it.text) }.filter { it !in asked }.take(3).ifEmpty { null }
    }

    private suspend fun pageText(url: String): String? = store.get(Tables.page, Ids.from("page|" + Urls.canonical(url)))?.text

    /** Reads and keeps a page. Null = not read; the item's own summary then has to do. */
    private suspend fun readPage(url: String): String? {
        val read = try {
            val got = http.get(url)
            val type = got.headers["content-type"].orEmpty().lowercase()
            if (!got.ok || !(type.isEmpty() || "html" in type || type.startsWith("text/"))) return null
            PageText.of(got.text, got.url, clock)
        } catch (e: IOException) {
            return null
        } catch (e: IllegalArgumentException) {
            return null
        }
        val text = read.text?.takeIf { !read.paywall && it.isNotBlank() } ?: return null
        val canonical = Urls.canonical(url)
        store.quiet {
            put(Tables.page, Page(id = Ids.from("page|$canonical"), url = url, canonicalUrl = canonical, title = read.title ?: "",
                author = read.author, publishedAt = read.publishedAt, text = text, state = PageState.OK, fetchedAt = clock.now()))
        }
        return text
    }

    private fun cut(text: String, words: Int): String = text.split(Regex("\\s+")).take(words).joinToString(" ")

    /** Writes the hits as items of this owner, not yet known; the ids of all of them, new or old. */
    private suspend fun keep(owner: String, topicId: String?, hits: List<Hit>, now: Long): List<String> {
        val items = store.db.item()
        return hits.map { hit ->
            val canonical = Urls.canonical(hit.url)
            val id = Ids.from("item|$owner|$canonical")
            val old = items.many(RoomRawQuery("SELECT * FROM item WHERE id = ?") { it.bindText(1, id) }).firstOrNull()
            if (old == null) items.add(Item(
                id = id, topicId = topicId, url = hit.url, canonicalUrl = canonical, title = hit.title, summary = hit.summary,
                publishedAt = hit.publishedAt, seenAt = now, language = hit.language, points = hit.points, comments = hit.comments,
            )) else items.change(old.copy(seenAt = now))
            id
        }
    }

    private suspend fun keptFinding(itemId: String): Finding? {
        val item = store.db.item().many(RoomRawQuery("SELECT * FROM item WHERE id = ?") { it.bindText(1, itemId) }).firstOrNull()
        return item?.findingId?.let { store.get(Tables.finding, it) }
    }

    private suspend fun sourcesOf(findingId: String): List<FindingSource> = store.db.daoOf(Tables.findingSource).many(RoomRawQuery(
        "SELECT * FROM finding_source WHERE findingId = ? AND deletedAt IS NULL ORDER BY position") { it.bindText(1, findingId) })

    private suspend fun digsToday(day: String): Int = store.db.appQueries().runs(RunKind.DIG, day).size

    /** Away from the app long enough that the night must not dig by itself. */
    private suspend fun away(): Boolean {
        var since: LocalDate? = null
        store.quiet { since = awaySince(clock.zone())?.first }
        val after = settings.get(Settings.catchUpAfterDays)
        return since?.let { away(it, clock.today(), after) } == true
    }

    private suspend fun <T : KeptRow> many(table: Table<T>, sql: String): List<T> = store.db.daoOf(table).many(RoomRawQuery(sql))
}
