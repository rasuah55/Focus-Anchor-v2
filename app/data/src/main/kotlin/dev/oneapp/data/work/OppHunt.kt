package dev.oneapp.data.work

import androidx.room.RoomRawQuery
import dev.oneapp.core.DAY_MS
import dev.oneapp.core.Ids
import dev.oneapp.core.action.Action
import dev.oneapp.core.dayOf
import dev.oneapp.core.model.*
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.Outgoing
import dev.oneapp.core.opps.Complaint
import dev.oneapp.core.opps.Deadlines
import dev.oneapp.core.opps.FitInput
import dev.oneapp.core.opps.Gap
import dev.oneapp.core.opps.Gaps
import dev.oneapp.core.opps.OppFit
import dev.oneapp.core.opps.OppItem
import dev.oneapp.core.opps.OppPages
import dev.oneapp.core.opps.OppReaders
import dev.oneapp.core.opps.OppSource
import dev.oneapp.core.opps.OppSources
import dev.oneapp.core.opps.Rupees
import dev.oneapp.core.opps.Shape
import dev.oneapp.core.opps.StillOpen
import dev.oneapp.core.research.Fits
import dev.oneapp.core.research.SearchDesk
import dev.oneapp.core.research.search.Hit
import dev.oneapp.core.text.Urls
import dev.oneapp.core.text.Words
import dev.oneapp.core.today
import dev.oneapp.data.StatusBook
import dev.oneapp.data.Store
import dev.oneapp.data.query.Sensitivity
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.net.URI
import java.net.URLEncoder
import java.time.LocalDate

private const val MAX_AGE_DAYS = 45
private const val COMPLAINT_DAYS = 90L
private const val NEW_PER_TOPIC = 10
private const val SINGLE_PAGES = 15
private const val FEW = 3

/** An opportunity topic is due this long before its time, as the night's other looks are. */
private const val DUE_AHEAD_MS = 12 * 3_600_000L

private val LEADS_TO = Regex("""(?i)\b(?:you will|fellows|selected candidates)\b""")
private val FOR_WHOM = Regex("""(?i)\b(?:open to|who should attend)\b""")
private val BUT = Regex("""(?i)\bbut\b""")

/** Something found for a topic. ownSearch = from the topic's own search; fromList = a bare link of a list page, still to be read. */
private class Found(val item: OppItem, val ownSearch: Boolean = false, val fromList: Boolean = false)

private class TopicFinds(val items: List<Pair<OppItem, Double>>, val gaps: List<GapFind>)

private class GapFind(val gap: Gap, val exists: List<String>?, val fit: Double)

/** What one run has to hand: shared lists are fetched once, and single pages are counted over all topics. */
private class Visit(val cache: MutableMap<String, ByteArray?> = mutableMapOf(), var pages: Int = 0)

/**
 * The night's step "opps", first half (O1.2): the lists, gaps and searches of each due opportunity topic, kept as findings with their
 * opportunity rows. **Look now** runs [look] for one topic. Ids come from the address, so a look that runs twice adds nothing.
 * A sensitive topic sends nothing of its own: only lists that carry no word of it.
 */
class OppHunt(
    private val store: Store,
    private val http: Http,
    private val desk: SearchDesk,
    private val status: StatusBook,
) {
    private val db get() = store.db
    private val clock get() = store.clock
    private val sensitivity = Sensitivity(store.db)

    /** Every due opportunity topic, or just [topicId] however long ago it was looked at. Stops between topics when [over]. */
    suspend fun look(topicId: String? = null, over: () -> Boolean = { false }) {
        val until = clock.now() + DUE_AHEAD_MS
        val topics = all(Tables.topic, "SELECT * FROM topic WHERE deletedAt IS NULL AND kind = 'OPPORTUNITY'").filter { t ->
            if (topicId != null) t.id == topicId && t.state != TopicState.STOPPED && t.state != TopicState.ENDED
            else t.state == TopicState.ACTIVE && (t.nextCheckAt ?: 0) <= until
        }.sortedBy { it.nextCheckAt ?: 0 }   // what was left over last night is the latest, so it goes first
        val run = Visit()
        for (topic in topics) {
            if (over()) return
            look(topic, run)
        }
    }

    private suspend fun look(topic: Topic, run: Visit) {
        val profile = all(Tables.profileFact, "SELECT * FROM profile_fact WHERE deletedAt IS NULL AND state = 'ACTIVE'").associate { it.key to it.value }
        val secret = sensitivity.of(Kind.TOPIC, topic.id)
        val plan = topic.plan
        val kinds = plan.queries.mapNotNull { kindOf(it.place) }.toSet() + setOfNotNull(plan.opp)
        val word = plan.must.firstOrNull()?.takeIf { !secret && Outgoing.check(it) != null }
        val found = mutableListOf<Found>()
        val complaints = mutableListOf<Complaint>()
        var reached = false

        for (source in OppSources.ALL.filter { it.kind in kinds }) {
            for (url in addresses(source, word, profile["city"])) {
                val bytes = fetch(run, source.name, url) ?: continue
                reached = true
                if (source.kind == OppKind.GAP) complaints += OppReaders.complaints(source, bytes)
                // Read with the address that was asked: links on the page are relative to it.
                else found += OppReaders.read(source.copy(url = url), bytes, clock).map { Found(it, fromList = source.shape == Shape.PAGE_LIST) }
            }
        }
        // Complaints in forums turn up only in the web search; app reviews too.
        if (!secret && OppKind.GAP in kinds) {
            for (hit in search(plan.queries.filter { it.place == Place.FORUMS })) {
                reached = true
                complaints += Complaint(null, listOfNotNull(hit.title, hit.summary).joinToString(". "), hit.url, hit.publishedAt ?: clock.now())
            }
        }

        val known = known()
        var items = choose(topic, profile, known, found)
        var gaps = gaps(topic, profile, known, complaints, run)
        if (!secret && items.size + gaps.size < FEW) {
            val searched = searched(plan.queries.filter { it.place != Place.FORUMS }, run)
            if (searched.isNotEmpty()) reached = true
            found += searched
            items = choose(topic, profile, known, found)
        }
        val chosen = items.take(NEW_PER_TOPIC).mapNotNull { (f, fit) -> detailed(f, fit, run) }
        gaps = gaps.take(NEW_PER_TOPIC - chosen.size)
        save(topic, TopicFinds(chosen, gaps), reached)
    }

    // ---- fetching

    private fun kindOf(place: Place): OppKind? = when (place) {
        Place.JOBS -> OppKind.WORK
        Place.FUNDING -> OppKind.FUNDING
        Place.FORUMS -> OppKind.GAP
        Place.EVENTS -> OppKind.EVENT
        else -> null
    }

    /** The source's addresses for this topic: none when a value it needs is missing (no word, no city). */
    private fun addresses(source: OppSource, word: String?, city: String?): List<String> {
        val values = buildMap {
            put("country", "india")
            put("year", clock.today().year.toString())
            put("epoch", ((clock.now() - COMPLAINT_DAYS * DAY_MS) / 1000).toString())
            word?.let { put("word", it) }
            city?.takeIf { it.isNotBlank() }?.let { put("city", it.trim()) }
        }
        val phrases = if (source.url.contains("{phrase}")) OppSources.PHRASES else listOf("")
        return phrases.mapNotNull { OppSources.urlOf(source, values + ("phrase" to it)) }
    }

    /** The bytes of a list or page, or null when it couldn't be had; the failure is noted and the others go on. */
    private suspend fun fetch(run: Visit, name: String, url: String): ByteArray? {
        if (url in run.cache) return run.cache[url]
        val bytes = try {
            val got = http.get(url)
            if (got.ok) status.ok("opps:$name") else status.bad("opps:$name", "HTTP ${got.code}")
            got.bytes.takeIf { got.ok }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            status.bad("opps:$name", e::class.simpleName ?: "failed")
            null
        }
        run.cache[url] = bytes
        return bytes
    }

    private suspend fun search(queries: List<PlanQuery>): List<Hit> =
        queries.flatMap { desk.look(it, clock.now() - MAX_AGE_DAYS * DAY_MS).items }

    /** The results of the plan's own searches, each read from its page: only the page says where an event is, or what a job asks. */
    private suspend fun searched(queries: List<PlanQuery>, run: Visit): List<Found> {
        val found = mutableListOf<Found>()
        for (query in queries) {
            val kind = kindOf(query.place) ?: continue
            for (hit in search(listOf(query))) {
                if (run.pages >= SINGLE_PAGES) return found
                run.pages++
                val bytes = fetch(run, "page", hit.url) ?: continue
                val events = if (kind == OppKind.EVENT) OppPages.events(String(bytes, Charsets.UTF_8), hit.url, clock) else emptyList()
                val items = events.ifEmpty { OppReaders.read(OppSource("page", hit.url, Shape.ONE_PAGE, kind), bytes, clock) }
                found += items.map { Found(it.copy(publishedAt = it.publishedAt ?: hit.publishedAt), ownSearch = true) }
            }
        }
        return found
    }

    /** A list page gives only a link: its page is read for the pay and the date, while single pages are left. */
    private suspend fun detailed(found: Found, fit: Double, run: Visit): Pair<OppItem, Double>? {
        val item = found.item
        if (!found.fromList || run.pages >= SINGLE_PAGES) return item to fit
        run.pages++
        val bytes = fetch(run, "page", item.url) ?: return item to fit
        val page = OppReaders.read(OppSource("page", item.url, Shape.ONE_PAGE, item.kind), bytes, clock).firstOrNull() ?: return item to fit
        if (page.roundUp || closed(page)) return null
        return page.copy(title = item.title) to fit
    }

    // ---- choosing

    /** What fits the topic, is open and isn't known yet, best fit first, each with its fit. */
    private suspend fun choose(topic: Topic, profile: Map<String, String>, known: Known, found: List<Found>): List<Pair<Found, Double>> {
        val declined = declined()
        return found
            .filter { f -> idOf(f.item.url) !in known.ids && fits(topic, f, profile["city"]) }
            .distinctBy { Urls.canonical(it.item.url) }
            .map { f -> f to fit(topic, profile, declined, f.item.title, f.item.text, f.item.where, f.item.remote) }
            .sortedByDescending { it.second }
    }

    private fun fits(topic: Topic, found: Found, city: String?): Boolean {
        val item = found.item
        if (item.junk || item.roundUp || item.title.isBlank() || closed(item) || !OppPages.eventFits(item, city)) return false
        val asItem = Item(
            id = "", url = item.url, canonicalUrl = item.url, title = item.title, summary = item.text, publishedAt = item.publishedAt, seenAt = clock.now(),
        )
        return Fits.of(asItem, topic.title, topic.plan, clock.now(), ownSearch = found.ownSearch, maxAgeDays = MAX_AGE_DAYS).drop == null
    }

    private fun closed(item: OppItem): Boolean {
        val today = clock.today()
        val over = day(item.endsOn) ?: day(item.startsOn).takeIf { item.kind == OppKind.EVENT }
        if (over != null && over.isBefore(today)) return true
        val deadline = deadline(item) ?: return false
        return deadline.instant <= clock.now()
    }

    private fun day(s: String?): LocalDate? = s?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }

    private fun deadline(item: OppItem) =
        item.deadlineText?.let { Deadlines.read("Deadline: $it", null, clock.zone(), clock.now()) }
            ?: Deadlines.read(item.text, null, clock.zone(), clock.now())

    private fun fit(topic: Topic, profile: Map<String, String>, declined: List<String>, title: String, text: String, where: String?, remote: Boolean?): Double {
        val fee = Rupees.fee(text)?.takeIf { it.currency == "INR" }?.low
        val words = topic.plan.must + topic.plan.may
        return OppFit.score(FitInput(title, text, words, profile, where, remote == true, hours = null, fee = fee, declined = declined))
    }

    /** Titles I turned down as the wrong subject. */
    private suspend fun declined(): List<String> = all(Tables.log, "SELECT * FROM log WHERE why = 'Wrong subject' AND deletedAt IS NULL")
        .mapNotNull { it.aboutId }
        .mapNotNull { id -> store.get(Tables.finding, id)?.title?.takeIf { store.get(Tables.opportunity, id)?.state == OppState.NOT_FOR_ME } }

    private class Known(val ids: Set<String>, val complaints: Set<String>)

    /** Everything ever found, binned rows too: what I deleted doesn't come back. */
    private suspend fun known(): Known {
        val ids = all(Tables.finding, "SELECT * FROM finding WHERE kind = 'OPPORTUNITY'").map { it.id }.toSet()
        val quoted = all(Tables.findingSource, "SELECT * FROM finding_source").filter { it.findingId in ids }.map { it.canonicalUrl }.toSet()
        return Known(ids, quoted)
    }

    private fun idOf(url: String) = Ids.from("opp|" + Urls.canonical(url))

    // ---- gaps

    /** Gaps of three people or more that aren't known by any of their complaints, with what exists already. */
    private suspend fun gaps(topic: Topic, profile: Map<String, String>, known: Known, complaints: List<Complaint>, run: Visit): List<GapFind> {
        val terms = topic.plan.must + topic.plan.may
        val declined = declined()
        return Gaps.group(complaints, terms, clock.now())
            .filter { g -> g.complaints.none { Urls.canonical(it.url) in known.complaints } && idOf(g.complaints.first().url) !in known.ids }
            .map { g -> GapFind(g, existing(g, run), fit(topic, profile, declined, g.title, g.complaints.joinToString(" ") { it.text }, null, true)) }
            .sortedByDescending { it.fit }
    }

    /** Up to 3 apps in the store by the gap's 2 commonest words; null when the look-up failed. */
    private suspend fun existing(gap: Gap, run: Visit): List<String>? {
        val words = gap.complaints.flatMap { Words.of(it.text) }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(2).map { it.key }
        val term = words.joinToString(" ")
        if (Outgoing.check(term) == null) return null
        val url = "https://itunes.apple.com/search?term=${URLEncoder.encode(term, "UTF-8")}&country=in&entity=software&limit=3"
        val bytes = fetch(run, "itunes", url) ?: return null
        return runCatching {
            val results = (Json.parseToJsonElement(String(bytes, Charsets.UTF_8)) as JsonObject)["results"] as JsonArray
            results.mapNotNull { ((it as? JsonObject)?.get("trackName") as? JsonPrimitive)?.contentOrNull }.take(3)
        }.getOrNull()
    }

    // ---- saving

    private suspend fun save(topic: Topic, finds: TopicFinds, reached: Boolean) {
        val now = clock.now()
        var added = 0
        store.quiet {
            for ((item, fit) in finds.items) if (any(Tables.finding, idOf(item.url)) == null) {
                add(topic, item, fit)
                added++
            }
            for (gap in finds.gaps) if (any(Tables.finding, idOf(gap.gap.complaints.first().url)) == null) {
                add(topic, gap)
                added++
            }
            val current = get(Tables.topic, topic.id) ?: return@quiet
            if (!reached) {
                put(Tables.topic, current.copy(nextCheckAt = now + LOOK_RETRY_MS))
                return@quiet
            }
            val wait = ((current.plan.everyDays ?: current.everyDays) * DAY_MS).toLong()
            put(Tables.topic, current.copy(lastCheckedAt = now, lastFoundAt = if (added > 0) now else current.lastFoundAt, nextCheckAt = now + wait))
        }
        if (added == 0) return
        store.write(By.APP, Action.CheckNow(topic.id)) {
            undo = Undo.NEVER
            did = "Found $added ${if (added == 1) "opportunity" else "opportunities"} for ${topic.title}"
            about = Kind.TOPIC to topic.id
        }
    }

    private suspend fun Store.Tx.add(topic: Topic, item: OppItem, fit: Double) {
        val id = idOf(item.url)
        val deadline = deadline(item)
        val free = Rupees.free(item.text)
        val sentences = Words.sentences(item.text)
        val whyMe = when (item.kind) {
            OppKind.FUNDING -> sentences.firstOrNull { LEADS_TO.containsMatchIn(it) }?.let { "Leads to: ${it.trim()}" } ?: "Couldn't find out where it leads."
            OppKind.EVENT -> sentences.firstOrNull { FOR_WHOM.containsMatchIn(it) }?.let { "For: ${it.trim()}" } ?: "Couldn't find out who it's for."
            else -> null
        }
        finding(
            topic, id, item.title, short(sentences), whyMe, item.url, item.publishedAt, deadline?.day, fit,
            listOf(item.url to item.text.take(300)), emptyList(), body = item.text.take(4000),
        )
        val opportunity = Opportunity(
            id = id, oppKind = item.kind, organiser = item.organiser, where = item.where, remote = item.remote, pay = item.pay,
            cost = if (free) null else Rupees.fee(item.text)?.let { Rupees.show(it) { null } },
            deadline = deadline?.day, deadlineWords = deadline?.words, startsOn = item.startsOn, endsOn = item.endsOn, fit = fit,
        )
        // A free one has no cost to be unsure of.
        put(Tables.opportunity, opportunity.copy(unknown = StillOpen.unknown(opportunity).filter { !(free && it == "cost") }))
    }

    private suspend fun Store.Tx.add(topic: Topic, find: GapFind) {
        val gap = find.gap
        val quotes = gap.complaints.take(4)
        val id = idOf(gap.complaints.first().url)
        val exists = find.exists?.let { if (it.isEmpty()) "Found nothing like it." else "Exists already: ${it.joinToString()}" }
        val short = if (find.exists.isNullOrEmpty()) null else
            gap.complaints.firstOrNull { BUT.containsMatchIn(it.text) }?.let { "Falls short: ${it.text}" } ?: "Couldn't find out why."
        val what = "${gap.people.size} people in $COMPLAINT_DAYS days\n" + quotes.joinToString("\n") { "“${it.text}”" }
        finding(
            topic, id, "Gap: ${gap.title}", what, listOfNotNull(exists, short).joinToString("\n").ifEmpty { null }, gap.complaints.first().url,
            gap.complaints.first().at, null, find.fit, quotes.map { it.url to it.text },
            quotes.mapIndexed { i, c -> Fact(c.text, i, c.text) },
        )
        put(Tables.opportunity, Opportunity(id = id, oppKind = OppKind.GAP, fit = find.fit))
    }

    private suspend fun Store.Tx.finding(
        topic: Topic, id: String, title: String, what: String, whyMe: String?, url: String, publishedAt: Long?, deadline: String?, fit: Double,
        sources: List<Pair<String, String>>, facts: List<Fact>, body: String = "",
    ) {
        put(Tables.finding, Finding(
            id = id, kind = FindingKind.OPPORTUNITY, title = title, what = what, body = body, whyMe = whyMe, facts = facts, topicId = topic.id, url = url,
            publishedAt = publishedAt, foundAt = now, deadline = deadline, importance = fit, relevance = fit,
        ))
        sources.forEachIndexed { i, (address, excerpt) ->
            val site = runCatching { URI(address).host.orEmpty().removePrefix("www.") }.getOrDefault("")
            put(Tables.findingSource, FindingSource(
                id = Ids.from("source|$id|$i"), findingId = id, position = i, url = address, canonicalUrl = Urls.canonical(address),
                title = title, site = site, publishedAt = publishedAt, excerpt = excerpt,
            ))
        }
    }

    /** The first two sentences: what the thing is, for the card. */
    private fun short(sentences: List<String>): String = sentences.take(2).joinToString(" ") { it.trim() }.take(300)

    private suspend fun <T : KeptRow> all(table: Table<T>, sql: String): List<T> = db.daoOf(table).many(RoomRawQuery(sql))
}
