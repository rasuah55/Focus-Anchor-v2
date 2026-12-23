package dev.oneapp.core.opps

import dev.oneapp.core.AppClock
import dev.oneapp.core.feeds.ListReader
import dev.oneapp.core.feeds.PageText
import dev.oneapp.core.model.OppKind
import dev.oneapp.core.feeds.NotAFeed
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.net.URI
import java.time.LocalDate

/** Reads pages: their JSON-LD events, a whole page as one item, and the links of a list page. Nothing here fetches. */
object OppPages {
    /** Each event on the page, from JSON-LD `Event` (also inside `@graph`). Online events have where = "Online". */
    fun events(html: String, url: String, clock: AppClock): List<OppItem> {
        val nodes = PageText.of(html, url, clock).jsonLd.flatMap { n ->
            listOf(n) + ((n["@graph"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>())
        }
        return nodes.filter { n -> types(n).any { it == "Event" || it.endsWith("Event") } }.mapNotNull { eventItem(it, url) }
    }

    /** The links of a list page that lead deeper into the same site than the list does. */
    fun listLinks(bytes: ByteArray, url: String, title: String, today: LocalDate, kind: OppKind): List<OppItem> {
        val feed = try {
            ListReader.read(bytes, url, title, today)
        } catch (e: NotAFeed) {
            return emptyList()
        }
        val base = URI(url)
        val listPath = base.path.orEmpty().trimEnd('/')
        return feed.items.filter { f ->
            val link = runCatching { URI(f.url) }.getOrNull() ?: return@filter false
            sameSite(link, base) && link.path.orEmpty().trimEnd('/').let { it.startsWith(listPath) && it.length > listPath.length }
        }.map { f -> OppItem(f.url, f.title, f.summary.orEmpty(), kind, organiser = f.author, publishedAt = f.publishedAt) }
    }

    /** The whole page as one item: its title, main text, pay and deadline words as the page gives them. */
    fun onePage(html: String, url: String, kind: OppKind, clock: AppClock): OppItem {
        val page = PageText.of(html, url, clock)
        return OppItem(
            url, page.title ?: url, page.text, kind, organiser = page.author, pay = OppReaders.payOf(page.text),
            deadlineText = Deadlines.read(page.text, null, clock.zone(), clock.now())?.words, publishedAt = page.publishedAt,
        )
    }

    /** Events are kept when they are online or in my city; any other kind is always kept. With no city, only online events are. */
    fun eventFits(item: OppItem, city: String?): Boolean = item.kind != OppKind.EVENT || item.remote == true ||
        item.where.equals("Online", ignoreCase = true) || (city != null && item.where?.contains(city, ignoreCase = true) == true)

    private fun eventItem(e: JsonObject, pageUrl: String): OppItem? {
        val title = text(e["name"]) ?: return null
        val url = text(e["url"])?.let { runCatching { URI(pageUrl).resolve(it).toString() }.getOrNull() } ?: pageUrl
        val online = text(e["eventAttendanceMode"])?.contains("Online", ignoreCase = true) == true
        val place = when (val loc = e["location"]) {
            is JsonObject -> text(loc["name"]) ?: (loc["address"] as? JsonObject)?.let { text(it["addressLocality"]) }
            else -> text(loc)
        }
        val offer = e["offers"]?.let { (it as? JsonObject) ?: (it as? JsonArray)?.firstOrNull() as? JsonObject }
        val price = text(offer?.get("price"))?.toDoubleOrNull()?.takeIf { it > 0 }
        val pay = price?.let { Rupees.show(Amount(it, null, text(offer?.get("priceCurrency")) ?: return@let null, null)) { null } }
        return OppItem(
            url, title, text(e["description"]).orEmpty(), OppKind.EVENT, organiser = name(e["organizer"]),
            where = if (online) "Online" else place, remote = online, pay = pay,
            startsOn = text(e["startDate"])?.take(10), endsOn = text(e["endDate"])?.take(10),
        )
    }

    private fun types(n: JsonObject): List<String> = when (val t = n["@type"]) {
        is JsonArray -> t.mapNotNull { text(it) }
        else -> listOfNotNull(text(t))
    }

    private fun name(el: JsonElement?): String? = if (el is JsonObject) text(el["name"]) else text(el)

    private fun text(el: JsonElement?): String? = (el as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

    private fun sameSite(a: URI, b: URI): Boolean = a.host?.removePrefix("www.") == b.host?.removePrefix("www.")
}
