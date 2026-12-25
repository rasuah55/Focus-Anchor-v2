package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.Ids
import dev.oneapp.core.action.Action
import dev.oneapp.core.ai.AiRequest
import dev.oneapp.core.ai.CardDraft
import dev.oneapp.core.ai.Jobs
import dev.oneapp.core.dayOf
import dev.oneapp.core.feeds.SourceFinder
import dev.oneapp.core.feeds.SourceSuggest
import dev.oneapp.core.model.*
import dev.oneapp.core.money.Level
import dev.oneapp.core.money.cardsByAi
import dev.oneapp.core.projects.FindingForGuess
import dev.oneapp.core.projects.LinkCandidate
import dev.oneapp.core.projects.LinkGuess
import dev.oneapp.core.research.CardRules
import dev.oneapp.core.research.Fits
import dev.oneapp.core.research.Trust
import dev.oneapp.core.text.Urls
import dev.oneapp.core.text.Words
import dev.oneapp.data.AiDesk
import dev.oneapp.data.MoneyBook
import dev.oneapp.data.StatusBook
import dev.oneapp.data.Store
import dev.oneapp.data.action.ask
import dev.oneapp.data.query.Sensitivity

private const val LETTERS_ENOUGH = 500
private const val AI_WORDS = 1_500
private const val PER_REQUEST = 5
private const val ALSO = "Also fits "

/** A finding with what its card is made from. texts = one per source, in the sources' order; the first is the page, when enough of it was read. */
private class Material(val finding: Finding, val topic: Topic?, val titles: List<String>, val texts: List<String>, val helps: Project?, val repo: String?)

/**
 * The night's step "cards": the rules' card from the page's text and with the project it could help, then AI's words for the best ones
 * (05-rules.md, 6; 06-ai.md). A card the rules wrote comes out the same every time; a card is sent to AI until an answer came, not again.
 */
class CardStep(private val store: Store, private val ai: AiDesk, private val money: MoneyBook) {
    private val clock get() = store.clock
    private val sensitivity = Sensitivity(store.db)
    private val status = StatusBook(store.db, clock)

    suspend fun run(c: StepContext) {
        val found = fresh(store).filter { it.first.by == WroteBy.RULES && it.first.reportedAt == null }
        if (found.isEmpty()) return
        val guesses = guesses()
        for ((f, item) in found) {
            if (c.over()) return
            rulesCard(f, item, guesses)
        }
        write(found.map { it.first.id }.filter { status.get("card:$it") == null }, c, guesses)
    }

    /** The findings the AI should write once there is money again (C2.2). Returns how many it wrote. */
    suspend fun rewrite(ids: List<String>): Int = write(ids, null, guesses())

    private suspend fun rulesCard(f: Finding, item: Item, guesses: Guesses) {
        val topic = f.topicId?.let { store.get(Tables.topic, it) }
        val page = pageOf(item)
        val summary = item.summary.orEmpty()
        val repo = page?.takeIf { f.kind == FindingKind.REPO && Urls.site(item.url) == "github.com" }?.text
        val text = page?.text?.takeIf { repo == null && it.count(Char::isLetter) >= LETTERS_ENOUGH } ?: summary
        val helps = guesses.helps(f, item.title, text)
        val hits = topic?.let { Fits.of(item, it.title, it.plan, clock.now(), ownSearch = item.topicId == it.id, maxAgeDays = 36_500).hits }.orEmpty()
        val day = clock.dayOf(f.foundAt)
        val source = sources(f.id).firstOrNull()?.sourceId?.let { store.get(Tables.source, it) }
        val followed = source?.takeIf { it.picked && hits.isEmpty() }?.title
        val base = f.copy(title = item.title)
        // A first sentence that the feed alone wouldn't give was chosen because it is news, so it stays first.
        val plain = CardRules.card(base, listOf(summary), topic, hits, day, followed)
        val lead = if (f.what.isBlank() || plain.what == f.what) null else Words.sentences(f.what).firstOrNull()
        val card = CardRules.card(base, listOf(text), topic, hits, day, followed, lead, helps?.title)
        val whyMe = if (ALSO in f.whyMe.orEmpty()) listOfNotNull(card.whyMe, ALSO + f.whyMe!!.substringAfter(ALSO)).joinToString(" ") else card.whyMe
        val longRead = status.get("long:${f.id}")?.detail == "read"
        store.quiet {
            val now = get(Tables.finding, f.id) ?: return@quiet
            if (now.by != WroteBy.RULES) return@quiet
            put(Tables.finding, now.copy(
                title = card.title, what = listOfNotNull(card.what, repo).joinToString(" "), whyMe = whyMe, unclear = card.unclear,
                body = if (longRead) now.body else card.body, facts = if (longRead) now.facts else card.facts, keep = card.keep,
            ))
        }
    }

    private suspend fun write(ids: List<String>, c: StepContext?, guesses: Guesses): Int {
        if (ids.isEmpty()) return 0
        val level = money.now().level
        val open = ids.mapNotNull { store.get(Tables.finding, it) }.filter { it.by == WroteBy.RULES && it.reportedAt == null }
            .sortedByDescending { it.importance }
        // When money is tight: the best five, and everything with a deadline.
        val chosen = if (level == Level.TIGHT) open.filter { it.deadline != null } + open.filter { it.deadline == null }.take(cardsByAi(level))
        else open.take(cardsByAi(level))
        var written = 0
        for ((topicId, group) in chosen.groupBy { it.topicId }) {
            val (alone, together) = group.map { material(it, guesses) }.partition { sensitive(it) }
            for (batch in alone.map { listOf(it) } + together.chunked(PER_REQUEST)) {
                if (c?.over() == true) return written
                val private = batch.any { it in alone }
                val answer = ai.ask(Jobs.writeCard, input(batch, private), group = topicId ?: "cards", sensitive = private) ?: continue
                for (draft in answer.cards) if (batch.getOrNull(draft.n - 1)?.let { save(draft, it) } == true) written++
                batch.forEach { status.ok("card:${it.finding.id}") }
            }
        }
        return written
    }

    private suspend fun sensitive(m: Material): Boolean = sensitivity.of(Kind.FINDING, m.finding.id) || m.helps?.sensitive == true

    private suspend fun material(f: Finding, guesses: Guesses): Material {
        val sources = sources(f.id)
        val main = sources.firstOrNull()
        val page = main?.let { store.get(Tables.page, Ids.from("page|" + it.canonicalUrl)) } ?: linkedPage(f.id)
        val repo = page?.takeIf { f.kind == FindingKind.REPO && main?.site == "github.com" }?.text
        val read = page?.text?.takeIf { repo == null && it.count(Char::isLetter) >= LETTERS_ENOUGH && !page.url.startsWith("mail:") }
        val texts = sources.mapIndexed { i, s -> cut(if (i == 0) read ?: s.excerpt else s.excerpt) }
        val topic = f.topicId?.let { store.get(Tables.topic, it) }
        return Material(f, topic, sources.map { it.title }, texts, guesses.helps(f, main?.title ?: f.title, read ?: main?.excerpt.orEmpty()), repo)
    }

    private suspend fun input(batch: List<Material>, private: Boolean): String = buildString {
        val topic = batch.first().topic
        appendLine("TOPIC")
        appendLine(topic?.title ?: "Sources I follow")
        val told = if (private || topic == null) emptyList() else told(topic.id, batch.map { it.finding.id })
        if (told.isNotEmpty()) appendLine("Already told:\n" + told.joinToString("\n") { "- $it" })
        val projects = batch.mapNotNull { it.helps?.title }.distinct().take(PER_REQUEST)
        if (!private && projects.isNotEmpty()) appendLine("PROJECTS\n" + projects.joinToString(", "))
        batch.forEachIndexed { i, m ->
            appendLine("FINDING ${i + 1}")
            m.texts.forEachIndexed { n, text -> appendLine(AiRequest.outside(n + 1, m.titles[n], text.ifBlank { m.titles[n] })) }
        }
    }

    /** Up to 10 facts of what was already shown on this topic in 30 days. */
    private suspend fun told(topicId: String, besides: List<String>): List<String> = store.db.daoOf(Tables.finding)
        .many(RoomRawQuery("SELECT * FROM finding WHERE topicId = ? AND deletedAt IS NULL AND shown > 0 AND foundAt >= ${clock.now() - 30 * DAY_MS} " +
            "ORDER BY foundAt DESC") { it.bindText(1, topicId) })
        .filter { it.id !in besides && !sensitivity.of(Kind.FINDING, it.id) }.flatMap { f -> f.facts.map { it.text } }.take(10)

    /** AI's card, when it passes the checks. A transcript's points and quotes stay. */
    private suspend fun save(draft: CardDraft, m: Material): Boolean {
        val checked = CardRules.checked(draft, m.finding, m.texts, clock.dayOf(m.finding.foundAt), m.topic, m.helps?.title)
        if (checked.by != WroteBy.AI) return false
        val longRead = status.get("long:${m.finding.id}")?.detail == "read"
        val also = m.finding.whyMe?.takeIf { ALSO in it }?.let { ALSO + it.substringAfter(ALSO) }
        var saved = false
        store.quiet {
            val now = get(Tables.finding, m.finding.id) ?: return@quiet
            if (now.by != WroteBy.RULES || now.reportedAt != null) return@quiet
            put(Tables.finding, now.copy(
                title = checked.title, what = listOfNotNull(checked.what, m.repo?.takeIf { it !in checked.what }).joinToString(" "),
                whyMe = listOfNotNull(checked.whyMe?.substringBefore(ALSO)?.trim(), also).joinToString(" "), unclear = checked.unclear,
                body = if (longRead) now.body else checked.body, facts = if (longRead) now.facts else checked.facts, keep = checked.keep,
                aiWeight = checked.aiWeight, importance = checked.importance, by = WroteBy.AI,
            ))
            saved = true
        }
        return saved
    }

    private suspend fun pageOf(item: Item): Page? = if (fromMail(item)) null else store.get(Tables.page, Ids.from("page|" + Urls.canonical(item.url)))

    private suspend fun linkedPage(findingId: String): Page? = store.db.daoOf(Tables.page).many(RoomRawQuery(
        "SELECT * FROM page WHERE deletedAt IS NULL AND id IN (SELECT toId FROM link WHERE fromId = ? AND role = 'HAS_PAGE' AND deletedAt IS NULL)",
    ) { it.bindText(1, findingId) }).firstOrNull()

    private suspend fun sources(findingId: String): List<FindingSource> = store.db.daoOf(Tables.findingSource).many(RoomRawQuery(
        "SELECT * FROM finding_source WHERE findingId = ? AND deletedAt IS NULL ORDER BY position") { it.bindText(1, findingId) })

    private fun cut(text: String): String = text.split(SPACES).take(AI_WORDS).joinToString(" ")

    /** Which project each finding could help: one it is linked to, else LinkGuess's best that I haven't said no to. */
    private inner class Guesses(val projects: Map<String, Project>, val candidates: List<LinkCandidate>, val links: Map<String, List<Link>>) {
        fun helps(f: Finding, title: String, text: String): Project? {
            val own = links[f.id].orEmpty()
            own.firstOrNull { it.state == LinkState.ACTIVE && it.deletedAt == null }?.let { return projects[it.toId] }
            val guess = FindingForGuess(f.id, "$title\n$text", listOfNotNull(f.url?.let(Urls::canonical)), f.topicId)
            return LinkGuess.suggest(guess, candidates, own.map { it.toId }.toSet(), clock.now()).firstOrNull()?.let { projects[it.projectId] }
        }
    }

    private suspend fun guesses(): Guesses {
        suspend fun <T : KeptRow> all(table: Table<T>, sql: String): List<T> = store.db.daoOf(table).many(RoomRawQuery(sql))
        val projects = all(Tables.project, "SELECT * FROM project WHERE deletedAt IS NULL AND state = 'ACTIVE'").associateBy { it.id }
        val decisions = all(Tables.decision, "SELECT * FROM decision WHERE deletedAt IS NULL AND state = 'STANDS'").groupBy { it.projectId }
        val watches = all(Tables.topic, "SELECT * FROM topic WHERE deletedAt IS NULL AND parentId IS NOT NULL")
        val started = all(Tables.link, "SELECT * FROM link WHERE role = 'FOR' AND state = 'ACTIVE' AND deletedAt IS NULL")
        val places = Places(store, sensitivity)
        val goals = places.goalSearches()
        val candidates = places.all().filter { it.place.kind == Kind.PROJECT && it.place.id in projects }.map { row ->
            val id = row.place.id
            val topics = watches.filter { it.parentId == id }.map { it.id } + started.filter { it.toId == id }.map { it.fromId } + goals[id].orEmpty()
            LinkCandidate(row.place, decisions[id].orEmpty().flatMap { it.leansOn }, topics.toSet())
        }
        val links = all(Tables.link, "SELECT * FROM link WHERE role = 'HELPS'").groupBy { it.fromId }
        return Guesses(projects, candidates, links)
    }

    private companion object {
        val SPACES = Regex("""\s+""")
    }
}

private const val OPENS_DAYS = 30L
private const val MOST_LOOKS = 10                 // videos of a search whose channel is looked up in one night
private const val ASK_EVERY_DAYS = 14L

/** The night's step "sources": a source's level moves with what became of its cards (R4.1), and a site I keep reading is offered (I7.3). */
class SourcesStep(private val store: Store, private val finder: SourceFinder) {
    private val clock get() = store.clock
    private val status = StatusBook(store.db, clock)

    suspend fun run(c: StepContext) {
        learn()
        if (c.online) suggest()
    }

    private suspend fun learn() {
        val sources = many(Tables.source, "SELECT * FROM source WHERE deletedAt IS NULL AND kind != 'FORUM'")
        if (sources.isEmpty()) return
        val rows = many(Tables.findingSource, "SELECT * FROM finding_source WHERE deletedAt IS NULL AND role != 'DISCUSSION'")
        val byFinding = rows.groupBy { it.findingId }
        val reported = many(Tables.finding, "SELECT * FROM finding WHERE reportedAt IS NOT NULL").map { it.id }.toSet()
        for (source in sources) {
            val own = rows.filter { it.sourceId == source.id || source.kind == SourceKind.SITE && it.site == source.address }
            val findings = own.map { it.findingId }.toSet()
            val sites = own.map { it.site }.toSet()
            val confirmed = findings.count { id -> byFinding[id].orEmpty().any { it.site !in sites && it.trust >= 4 } }
            val after = Trust.learned(source, findings.size, confirmed, findings.count { it in reported })
            if (after == source || takenBack(source.id)) continue
            store.write(By.APP, Action.JudgeSource(source.id, SourceRule.NONE)) {
                val now = get(Tables.source, source.id) ?: return@write
                if (now.trust != source.trust || now.myRule != SourceRule.NONE) return@write
                put(Tables.source, now.copy(trust = after.trust, trustWhy = after.trustWhy, trustBy = after.trustBy))
                did = "Trusting ${now.title} a level " + if (after.trust > source.trust) "more: usually confirmed" else "less: two cards reported"
                about = Kind.SOURCE to now.id
            }
        }
    }

    /** I undid what was learned about this source: it isn't learned again. */
    private suspend fun takenBack(sourceId: String): Boolean = store.db.daoOf(Tables.log).many(RoomRawQuery(
        "SELECT * FROM log WHERE aboutId = ? AND by = 'APP' AND undo = 'DONE' AND action LIKE '{\"type\":\"judge_source\"%'",
    ) { it.bindText(1, sourceId) }).isNotEmpty()

    /** At most one question in 14 days; never a site I follow, stopped or blocked, or was asked about. */
    private suspend fun suggest() {
        val now = clock.now()
        val asked = many(Tables.ask, "SELECT * FROM ask WHERE kind = 'FOLLOW_SOURCE'")
        if (asked.any { it.createdAt > now - ASK_EVERY_DAYS * DAY_MS }) return
        val opened = many(Tables.signal, "SELECT * FROM signal WHERE kind = 'OPENED' AND itemKind = 'FINDING' AND deletedAt IS NULL AND at >= ${now - OPENS_DAYS * DAY_MS}")
        val sources = many(Tables.source, "SELECT * FROM source")
        var looks = MOST_LOOKS
        val pages = HashMap<String, String>()         // by key, one story of it that I opened
        val opens = opened.mapNotNull { signal ->
            val main = store.db.daoOf(Tables.findingSource).many(RoomRawQuery(
                "SELECT * FROM finding_source WHERE findingId = ? AND deletedAt IS NULL ORDER BY position LIMIT 1") { it.bindText(1, signal.itemId) })
                .firstOrNull() ?: return@mapNotNull null
            // From a source I follow already: its story says nothing about another.
            if (SourceSuggest.manyAuthors(main.site) && sources.any { it.id == main.sourceId && it.picked }) return@mapNotNull null
            var author: String? = null
            if (main.site == "youtube.com" || main.site == "youtu.be") {
                author = store.db.item().many(RoomRawQuery(
                    "SELECT * FROM item WHERE findingId = ? AND author IS NOT NULL LIMIT 1") { it.bindText(1, signal.itemId) }).firstOrNull()?.author
                    ?: status.get("channel:${main.canonicalUrl}")?.detail
                // A search's video doesn't say whose it is: its page does, and it is asked only once.
                if (author == null && looks > 0) {
                    looks--
                    author = finder.find(main.url).choices.firstOrNull()?.title?.also { status.ok("channel:${main.canonicalUrl}", it) }
                }
            }
            val key = SourceSuggest.key(main.site, main.url, author) ?: return@mapNotNull null
            pages.getOrPut(key) { main.url }
            key to (signal.topicId ?: store.any(Tables.finding, signal.itemId)?.topicId)
        }
        // A site whose page I only looked at, without ruling on it, can still be offered.
        val followed = sources.filter { it.kind != SourceKind.SITE || it.myRule != SourceRule.NONE }
            .flatMap { listOfNotNull(it.home, it.address) }.map { Trust.bare(it) }.toSet()
        val askedAbout = asked.mapNotNull { it.aboutId }.toSet()
        val known = followed + opens.map { it.first }.filter { key ->
            Ids.from("site|$key") in askedAbout || status.get("nofeed:$key")?.let { it.at > now - OPENS_DAYS * DAY_MS } == true
        }
        val key = SourceSuggest.pick(opens, known) ?: return
        val house = key.substringBefore('/').substringBefore('|').let(SourceSuggest::manyAuthors)
        val feed = finder.find(SourceSuggest.address(key, pages.getValue(key))).choices.firstOrNull()
        // Nothing to follow there, or it is followed already under another spelling.
        if (feed == null || house && sources.any { it.deletedAt == null && Urls.feed(it.address) == Urls.feed(feed.address) }) {
            status.ok("nofeed:$key")
            return
        }
        val name = if (house) feed.title else key
        val stories = opens.count { it.first == key }
        store.quiet {
            ask(AskKind.FOLLOW_SOURCE, "You read $name often. Follow it?", "You opened $stories of its stories in $OPENS_DAYS days.",
                Action.FollowSource(feed.address), about = Kind.SOURCE to Ids.from("site|$key"))
        }
    }

    private suspend fun <T : KeptRow> many(table: Table<T>, sql: String): List<T> = store.db.daoOf(table).many(RoomRawQuery(sql))
}
