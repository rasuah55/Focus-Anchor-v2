package dev.oneapp.core.research

import dev.oneapp.core.AppClock
import dev.oneapp.core.model.PlanQuery
import dev.oneapp.core.model.Place
import dev.oneapp.core.net.Blocked
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import dev.oneapp.core.net.Outgoing
import dev.oneapp.core.net.Unsendable
import dev.oneapp.core.net.neverSent
import dev.oneapp.core.research.search.BRAVE
import dev.oneapp.core.research.search.DEEPSEEK
import dev.oneapp.core.research.search.Hit
import dev.oneapp.core.research.search.appStore
import dev.oneapp.core.research.search.EXA_LITE
import dev.oneapp.core.research.search.Paid
import dev.oneapp.core.research.search.ServiceDown
import dev.oneapp.core.research.search.TAVILY_BASIC
import dev.oneapp.core.research.search.answer
import dev.oneapp.core.research.search.arxiv
import dev.oneapp.core.research.search.bingNews
import dev.oneapp.core.research.search.bluesky
import dev.oneapp.core.research.search.crossref
import dev.oneapp.core.research.search.githubActive
import dev.oneapp.core.research.search.githubNew
import dev.oneapp.core.research.search.googleNews
import dev.oneapp.core.research.search.hackerNews
import dev.oneapp.core.research.search.itunes
import dev.oneapp.core.research.search.izzy
import dev.oneapp.core.research.search.openAlex
import dev.oneapp.core.research.search.showHn
import dev.oneapp.core.text.Words
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

private const val HOUR_MS = 60L * 60 * 1000

/** What a look found: the items, not judged yet; whether a paid service answered; what it cost in rupees; the sources that failed. */
data class Looked(val items: List<Hit>, val usedPaid: Boolean, val inr: Double, val failed: List<String>)

/** Counts the calls and money of the paid services, and which of them are down. */
interface SearchMeter {
    suspend fun freeLeftToday(name: String): Int
    /** The paid services in the order the app tries them. */
    suspend fun order(): List<String>
    suspend fun mayPay(usd: Double): Boolean
    /** Counts one call before it is sent. usd = 0.0 when the free allowance covers it. Returns its cost in rupees, or null when the money is gone: don't send. */
    suspend fun used(name: String, usd: Double): Double?
    suspend fun down(name: String, why: String?)
}

/** Keeps the hits of a look and when they were found, so the same query is not sent again soon. */
interface SearchMemory {
    suspend fun get(key: String): Pair<Long, List<Hit>>?
    suspend fun put(key: String, hits: List<Hit>)
}

/**
 * Looks things up on the free sources of a place, then on the paid services when the free ones brought fewer than
 * three hits that fit the query. Nothing is retried in a loop, and a service that refused or failed is skipped for the run.
 */
class SearchDesk(
    private val http: Http,
    private val keys: Keys,
    private val meter: SearchMeter,
    private val memory: SearchMemory,
    private val clock: AppClock,
) {
    private val down: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** IzzyOnDroid's index, 15 MB: fetched once a week at most while the app lives. */
    private var apps: Pair<Long, String>? = null

    /** A new run: every service gets another try. */
    fun newRun() {
        down.clear()
    }

    /** One look at a query. freeOnly = true asks no paid service. */
    suspend fun look(query: PlanQuery, since: Long, freeOnly: Boolean = false): Looked {
        // null from Outgoing.check = the query must not leave the phone: nothing is sent.
        if (Outgoing.check(query.text) == null) return Looked(emptyList(), usedPaid = false, inr = 0.0, failed = emptyList())
        val key = "${query.place}|${query.language}|${Words.plain(query.text)}"
        memory.get(key)?.let { (at, hits) ->
            if (clock.now() - at < REUSE_HOURS * HOUR_MS) return Looked(hits, usedPaid = false, inr = 0.0, failed = emptyList())
        }

        val found = mutableListOf<Hit>()
        val failed = mutableListOf<String>()
        // With no key for a paid search, a search of web pages goes to the free news search.
        val asked = if (query.place == Place.WEB && PAID.values.none { keys.get(it.key) != null }) query.copy(place = Place.NEWS) else query
        for (source in freeSources(asked, since)) {
            if (asked.place in ONE_IS_ENOUGH && fitting(found, query) >= ENOUGH) break
            try {
                found += source.call()
            } catch (e: IOException) {
                failed += source.name
            }
        }

        var usedPaid = false
        var inr = 0.0
        if (!freeOnly && query.place !in NO_PAID && fitting(found, query) < ENOUGH) {
            for (name in meter.order()) {
                val service = PAID[name] ?: continue
                if (name in down) continue
                val apiKey = keys.get(service.key) ?: continue
                val free = meter.freeLeftToday(name) > 0
                if (!free && !meter.mayPay(service.usd)) continue
                inr += meter.used(name, if (free) 0.0 else service.usd) ?: continue
                try {
                    found += service.search(http, apiKey, query, since)
                    meter.down(name, null)
                    usedPaid = true
                    break
                } catch (e: ServiceDown) {
                    skip(name, if (e.code == 401 || e.code == 403) "didn't accept the key" else "didn't answer")
                    failed += name
                } catch (e: Blocked) {
                    skip(name, "didn't answer")
                    failed += name
                } catch (e: IOException) {
                    // A fault or a time-out may have been paid for: not asked again this run. Without a line out it is not the service's fault.
                    if (e is Unsendable) skip(name, "didn't accept the key") else if (!e.neverSent) skip(name, "didn't answer")
                    failed += name
                }
            }
        }

        val items = found.distinctBy { it.url }
        if (failed.isEmpty() && !freeOnly) memory.put(key, items)
        return Looked(items, usedPaid, inr, failed)
    }

    private suspend fun skip(name: String, why: String) {
        down += name
        meter.down(name, why)
    }

    /** IzzyOnDroid's apps for a query. What was found is remembered for a week, so the index is seldom fetched. */
    private suspend fun izzyApps(q: PlanQuery, since: Long): List<Hit> {
        val key = "izzy|${Words.plain(q.text)}"
        val now = clock.now()
        memory.get(key)?.let { (at, hits) -> if (now - at < WEEK_MS) return hits }
        val index = apps?.takeIf { now - it.first < WEEK_MS }?.second
            ?: answer(http.get("https://apt.izzysoft.de/fdroid/repo/index-v2.json", maxBytes = 20_000_000))
                .also { apps = now to it }
        return izzy(index, q.text, since).also { memory.put(key, it) }
    }

    /** The free sources of a place, in the order they are tried. */
    private fun freeSources(q: PlanQuery, since: Long): List<Source> {
        val now = clock.now()
        val github = keys.get(KeyName.GITHUB_READ)
        return when (q.place) {
            Place.NEWS -> listOf(Source("google-news") { googleNews(http, q, since) }, Source("bing-news") { bingNews(http, q, since) })
            Place.PAPERS -> listOf(
                Source("arxiv") { arxiv(http, q, since) },
                Source("crossref") { crossref(http, q, since) },
                Source("openalex") { openAlex(http, q, since) },
            )
            Place.REPOS -> listOf(
                Source("github-new") { githubNew(http, q, since, now, github) },
                Source("github-active") { githubActive(http, q, since, now, github) },
            )
            Place.APPS -> listOf(
                Source("izzy") { izzyApps(q, since) }, Source("show-hn") { showHn(http, q, since) }, Source("app-store") { appStore(http, q, since) },
            )
            Place.FORUMS -> listOf(Source("hacker-news") { hackerNews(http, q, since) }, Source("bluesky") { bluesky(http, q, since, now) })
            Place.VIDEOS, Place.PODCASTS -> listOf(Source("itunes") { itunes(http, q, since) })
            else -> emptyList()
        }
    }

    private class Source(val name: String, val call: suspend () -> List<Hit>)

    private companion object {
        /** Paid services are asked only when fewer than this many hits fit. */
        const val ENOUGH = 3
        const val REUSE_HOURS = 20L
        const val WEEK_MS = 7 * 24 * HOUR_MS
        /** Where the free sources stand in for each other. Elsewhere each finds different things, so all are asked. */
        val ONE_IS_ENOUGH = setOf(Place.NEWS, Place.PAPERS)
        val NO_PAID = setOf(Place.PAPERS, Place.REPOS, Place.PODCASTS)
        val PAID: Map<String, Paid> = listOf(EXA_LITE, TAVILY_BASIC, DEEPSEEK, BRAVE).associateBy { it.name }
    }
}

/** A hit fits when it is not in English, or its title shares a word with the query. */
internal fun fits(hit: Hit, query: PlanQuery): Boolean {
    if (hit.language != "en") return true
    val words = Words.of(query.text).toSet()
    return Words.of(hit.title).any { it in words }
}

private fun fitting(hits: List<Hit>, query: PlanQuery): Int = hits.count { fits(it, query) }
