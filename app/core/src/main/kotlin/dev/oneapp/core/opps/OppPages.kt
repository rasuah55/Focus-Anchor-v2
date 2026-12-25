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
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Reads pages: their JSON-LD events, a whole page as one item, and the links of a list page. Nothing here fetches. */
object OppPages {
    /** Each event on the page, from JSON-LD `Event` (also inside `@graph`). Online events have where = "Online". */
    fun events(html: String, url: String, clock: AppClock): List<OppItem> {
        // List pages such as Eventbrite's wrap their events in an ItemList.
        val nodes = PageText.of(html, url, clock).jsonLd.flatMap { n ->
            val listed = (n["itemListElement"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>().map { it["item"] as? JsonObject ?: it }
            listOf(n) + listed
        }
        return nodes.filter { n -> types(n).any { it == "Event" || it.endsWith("Event") } }.mapNotNull { eventItem(it, url, clock.zone()) }
    }

    /**
     * The day and the "HH:mm" of a start as a page writes it, in my own time. A time with no zone is taken as written;
     * a date alone, and midnight, give no time.
     */
    fun start(written: String?, zone: ZoneId): Pair<String?, String?> {
        val s = written?.trim()?.replace(' ', 'T') ?: return null to null
        runCatching { OffsetDateTime.parse(s) }.getOrNull()?.let {
            if (it.toLocalTime() == LocalTime.MIDNIGHT) return it.toLocalDate().toString() to null
            val mine = it.atZoneSameInstant(zone)
            return mine.toLocalDate().toString() to mine.toLocalTime().format(HOUR_MINUTE)
        }
        runCatching { LocalDateTime.parse(s) }.getOrNull()?.let {
            return it.toLocalDate().toString() to it.toLocalTime().takeIf { t -> t != LocalTime.MIDNIGHT }?.format(HOUR_MINUTE)
        }
        return s.take(10) to null
    }

    /** The start of the first event a page describes (its JSON-LD). */
    fun startOn(jsonLd: List<JsonObject>, zone: ZoneId): Pair<String?, String?> =
        jsonLd.firstOrNull { n -> types(n).any { it.endsWith("Event") } }?.let { start(text(it["startDate"]), zone) } ?: (null to null)

    /** "For: …" and "Leads to: …", from the first sentence that says each; nothing for what the page doesn't say. */
    fun about(sentences: List<String>): List<String> = listOfNotNull(
        sentences.firstOrNull { FOR_WHOM.containsMatchIn(it) }?.let { "For: ${it.trim()}" },
        sentences.firstOrNull { LEADS_TO.containsMatchIn(it) }?.let { "Leads to: ${it.trim()}" },
    )

    private val LEADS_TO = Regex("""(?i)\b(?:you will|fellows|selected candidates)\b""")
    private val FOR_WHOM = Regex("""(?i)\b(?:open to|who should attend)\b""")
    private val HOUR_MINUTE = DateTimeFormatter.ofPattern("HH:mm")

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
        }.map { f -> OppItem(f.url, f.title, f.summary.orEmpty(), kind, publishedAt = f.publishedAt) }
    }

    /** The whole page as one item: its title, main text, pay and deadline words as the page gives them. */
    fun onePage(html: String, url: String, kind: OppKind, clock: AppClock): OppItem {
        val page = PageText.of(html, url, clock)
        return OppItem(
            url, page.title ?: url, page.text, kind, pay = OppReaders.payOf(page.text),
            deadlineText = runCatching { Deadlines.read(page.text, null, clock.zone(), clock.now())?.written }.getOrNull(),
            publishedAt = page.publishedAt,
        )
    }

    /** Events are kept when they are online or in my city; any other kind is always kept. With no city, only online events are. */
    fun eventFits(item: OppItem, city: String?): Boolean = item.kind != OppKind.EVENT || item.remote == true ||
        item.where.equals("Online", ignoreCase = true) || (city != null && item.where?.contains(city, ignoreCase = true) == true)

    private fun eventItem(e: JsonObject, pageUrl: String, zone: ZoneId): OppItem? {
        val title = text(e["name"]) ?: return null
        val url = text(e["url"])?.let { runCatching { URI(pageUrl).resolve(it).toString() }.getOrNull() } ?: pageUrl
        val loc = e["location"].let { (it as? JsonArray)?.firstOrNull() ?: it }
        val online = text(e["eventAttendanceMode"])?.contains("Online", ignoreCase = true) == true ||
            (loc as? JsonObject)?.let { "VirtualLocation" in types(it) } == true
        val place = if (loc is JsonObject) place(loc) else text(loc)
        val offer = e["offers"]?.let { (it as? JsonObject) ?: (it as? JsonArray)?.firstOrNull() as? JsonObject }
        val price = text(offer?.get("price"))?.toDoubleOrNull()?.takeIf { it > 0 }
        val pay = price?.let { Rupees.show(Amount(it, null, text(offer?.get("priceCurrency")) ?: return@let null, null)) { null } }
        return OppItem(
            url, title, text(e["description"]).orEmpty(), OppKind.EVENT, organiser = name(e["organizer"]),
            where = if (online) "Online" else place, remote = online, pay = pay,
            startsOn = start(text(e["startDate"]), zone).first, endsOn = start(text(e["endDate"]), zone).first,
            startsAt = start(text(e["startDate"]), zone).second,
        )
    }

    /** The venue with its town, so that a venue's own name never hides that it is in my city. */
    private fun place(loc: JsonObject): String? {
        val venue = text(loc["name"])
        val town = (loc["address"] as? JsonObject)?.let { text(it["addressLocality"]) } ?: text(loc["address"])
        if (venue == null || town == null) return venue ?: town
        return if (venue.contains(town, ignoreCase = true)) venue else "$venue, $town"
    }

    private fun types(n: JsonObject): List<String> = when (val t = n["@type"]) {
        is JsonArray -> t.mapNotNull { text(it) }
        else -> listOfNotNull(text(t))
    }

    private fun name(el: JsonElement?): String? = if (el is JsonObject) text(el["name"]) else text(el)

    private fun text(el: JsonElement?): String? = (el as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

    private fun sameSite(a: URI, b: URI): Boolean = a.host?.removePrefix("www.") == b.host?.removePrefix("www.")
}
