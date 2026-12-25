package dev.oneapp.core.opps

import dev.oneapp.core.AppClock
import dev.oneapp.core.Ids
import dev.oneapp.core.SystemClock
import dev.oneapp.core.today
import dev.oneapp.core.feeds.FeedReader
import dev.oneapp.core.model.OppKind
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import org.jsoup.Jsoup
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.Instant

/** One thing found on a list or page. Fields not on the source are null. roundUp and junk are marks: the caller leaves those out. */
data class OppItem(
    val url: String, val title: String, val text: String, val kind: OppKind,
    val organiser: String? = null, val where: String? = null, val remote: Boolean? = null, val pay: String? = null,
    val deadlineText: String? = null, val startsOn: String? = null, val endsOn: String? = null, val publishedAt: Long? = null,
    val roundUp: Boolean = false, val junk: Boolean = false, val startsAt: String? = null,
)

/** Reads a list in its own shape into items. A body in another shape gives no items, never a fault. */
object OppReaders {
    private val JUNK = Regex("""(?i)\b(?:registration fee|security deposit|training fee|pay to apply|earn from home|daily payout)""")
    /** "no" or "never" shortly before, in the same sentence: "no payment, security deposit or training fee". */
    private val DENIED = Regex("""(?i)\b(?:no|never)\b[^.!?\n]{0,30}$""")

    fun read(source: OppSource, bytes: ByteArray, clock: AppClock = SystemClock): List<OppItem> {
        val items = runCatching {
            when (source.shape) {
                Shape.JOBICY -> jobicy(json(bytes))
                Shape.HIMALAYAS -> himalayas(json(bytes))
                Shape.UNSTOP -> unstop(json(bytes), source.kind)
                Shape.DEVPOST -> devpost(json(bytes), source.kind)
                Shape.DEVFOLIO -> devfolio(json(bytes), clock.zone())
                Shape.CONFS -> confs(json(bytes))
                Shape.FEED -> feed(bytes, source, clock)
                Shape.JSON_LD_EVENTS -> OppPages.events(text(bytes), source.url, clock)
                Shape.PAGE_LIST -> OppPages.listLinks(bytes, source.url, source.name, clock.today(), source.kind)
                Shape.ONE_PAGE -> listOfNotNull(OppPages.onePage(text(bytes), source.url, source.kind, clock).takeIf { it.text.isNotBlank() })
                Shape.HN, Shape.STACK, Shape.GITHUB -> emptyList()   // complaints, not opportunities
            }
        }.getOrDefault(emptyList())
        return items.map { item -> runCatching { mark(item, clock) }.getOrDefault(item) }
    }

    /** The complaints of a gap list. The person is kept only as a made-up id, so that different people can be counted. */
    fun complaints(source: OppSource, bytes: ByteArray): List<Complaint> = runCatching {
        val root = json(bytes)
        when (source.shape) {
            Shape.HN -> root.at("hits").list().mapNotNull { h ->
                val id = h.at("objectID").text() ?: return@mapNotNull null
                val words = h.at("comment_text").text()?.let { Jsoup.parse(it).text() }
                complaint("hn", h.at("author"), words, "https://news.ycombinator.com/item?id=$id", h.at("created_at_i").long())
            }
            Shape.STACK -> root.at("items").list().mapNotNull { q ->
                val words = q.at("title").text()?.let { Jsoup.parse(it).text() }
                complaint(source.name, q.at("owner", "user_id"), words, q.at("link").text(), q.at("creation_date").long())
            }
            Shape.GITHUB -> root.at("items").list().mapNotNull { i ->
                val words = listOfNotNull(i.at("title").text(), i.at("body").text()).joinToString("\n")
                complaint("github", i.at("user", "login"), words, i.at("html_url").text(), iso(i.at("created_at").text())?.div(1000))
            }
            else -> emptyList()
        }
    }.getOrDefault(emptyList())

    private fun complaint(site: String, person: JsonElement?, words: String?, url: String?, seconds: Long?): Complaint? {
        if (words.isNullOrBlank() || url == null || seconds == null) return null
        return Complaint(person.text()?.let { Ids.from("person|$site|$it") }, words, url, seconds * 1000)
    }

    private fun json(bytes: ByteArray) = Json.parseToJsonElement(text(bytes))
    private fun text(bytes: ByteArray) = String(bytes, Charsets.UTF_8).removePrefix("\uFEFF")

    private fun jobicy(root: JsonElement): List<OppItem> = root.at("jobs").list().mapNotNull { j ->
        val url = j.at("url").text() ?: return@mapNotNull null
        val title = j.at("jobTitle").text() ?: return@mapNotNull null
        OppItem(
            url, title, plainText(j.at("jobDescription").text() ?: j.at("jobExcerpt").text()), OppKind.WORK,
            organiser = j.at("companyName").text(), where = j.at("jobGeo").text(), remote = true,
            publishedAt = iso(j.at("pubDate").text()),
        )
    }

    private fun himalayas(root: JsonElement): List<OppItem> = root.at("jobs").list().mapNotNull { j ->
        val url = j.at("applicationLink").text() ?: return@mapNotNull null
        val title = j.at("title").text() ?: return@mapNotNull null
        OppItem(
            url, title, plainText(j.at("description").text() ?: j.at("excerpt").text()), OppKind.WORK, organiser = j.at("companyName").text(),
            where = j.at("locationRestrictions").list().firstOrNull().text(), remote = true,
            pay = pay(j.at("minSalary").number(), j.at("maxSalary").number(), j.at("currency").text(), j.at("salaryPeriod").text()),
            publishedAt = j.at("pubDate").long()?.times(1000), endsOn = j.at("expiryDate").long()?.let { day(it * 1000) },
        )
    }

    private fun unstop(root: JsonElement, kind: OppKind): List<OppItem> = root.at("data", "data").list().mapNotNull { u ->
        val title = u.at("title").text() ?: return@mapNotNull null
        val url = u.at("seo_url").text()?.let { if (it.startsWith("/")) "https://unstop.com$it" else it } ?: return@mapNotNull null
        OppItem(
            url, title, "", kind, organiser = u.at("organisation", "name").text(),
            where = u.at("locations").list().firstOrNull()?.at("city").text() ?: u.at("region").text(),
            pay = if (u.at("isPaid").bool() == true) pay(u.at("jobDetail", "min_salary").number(), u.at("jobDetail", "max_salary").number(),
                u.at("jobDetail", "currency").text(), null) else null,
            deadlineText = u.at("regnRequirements", "end_regn_dt").text(),
        )
    }

    private fun devpost(root: JsonElement, kind: OppKind): List<OppItem> = root.at("hackathons").list().mapNotNull { h ->
        val title = h.at("title").text() ?: return@mapNotNull null
        val url = h.at("url").text() ?: return@mapNotNull null
        val prize = h.at("prize_amount").text()?.let { Jsoup.parse(it).text() }
        OppItem(
            url, title, prize.orEmpty(), kind, organiser = h.at("organization_name").text(),
            where = h.at("displayed_location", "location").text(), pay = prize?.let(::payOf),
            deadlineText = h.at("submission_period_dates").text(),
        )
    }

    private fun devfolio(root: JsonElement, zone: ZoneId): List<OppItem> = root.at("result").list().mapNotNull { e ->
        val title = e.at("name").text() ?: return@mapNotNull null
        val url = e.at("url").text() ?: return@mapNotNull null
        val online = e.at("is_online").bool()
        OppItem(
            url, title, "", OppKind.EVENT,
            where = if (online == true) "Online" else listOfNotNull(e.at("city").text(), e.at("country").text()).joinToString(", ").ifEmpty { null },
            remote = online, startsOn = OppPages.start(e.at("starts_at").text(), zone).first, endsOn = OppPages.start(e.at("ends_at").text(), zone).first,
            startsAt = OppPages.start(e.at("starts_at").text(), zone).second,
        )
    }

    private fun confs(root: JsonElement): List<OppItem> = root.list().mapNotNull { c ->
        val title = c.at("name").text() ?: return@mapNotNull null
        val url = c.at("url").text() ?: return@mapNotNull null
        OppItem(
            url, title, "", OppKind.EVENT, remote = c.at("online").bool(),
            where = listOfNotNull(c.at("city").text(), c.at("country").text()).joinToString(", ").ifEmpty { null }, startsOn = c.at("startDate").text(), endsOn = c.at("endDate").text(),
            deadlineText = c.at("cfpEndDate").text(),
        )
    }

    private fun feed(bytes: ByteArray, source: OppSource, clock: AppClock): List<OppItem> =
        FeedReader.read(bytes, source.url, clock).items.map { f ->
            val text = f.summary.orEmpty()
            val all = f.title + ". " + text
            // The writer of a post is not the organiser.
            OppItem(
                f.url, f.title, text, source.kind, pay = payOf(all), publishedAt = f.publishedAt,
                deadlineText = runCatching { Deadlines.read(all, null, clock.zone(), clock.now())?.written }.getOrNull(),
            )
        }

    /** The marks: a page with three or more different deadlines is a round-up; a work offer with a fee-trap phrase is junk. */
    private fun mark(item: OppItem, clock: AppClock): OppItem {
        val days = Deadlines.all(item.text, null, clock.zone(), clock.now()).map { it.day }.distinct().size
        val words = item.title + ". " + item.text
        val trap = JUNK.findAll(words).any { !DENIED.containsMatchIn(words.substring(maxOf(0, it.range.first - 40), it.range.first)) }
        return item.copy(roundUp = days >= ROUND_UP_DEADLINES, junk = item.kind == OppKind.WORK && trap)
    }

    private fun plainText(html: String?): String = html?.let { Jsoup.parse(it).text() }.orEmpty()

    private const val ROUND_UP_DEADLINES = 3

    /** The first sum the words say is paid, shown without a rate. */
    fun payOf(text: String): String? = Rupees.pay(text)?.let { Rupees.show(it) { null } }

    /** A zero is "unknown" in these lists, so it is no figure. */
    private fun pay(min: Double?, max: Double?, currency: String?, period: String?): String? {
        val lo = min?.takeIf { it > 0 }
        val hi = max?.takeIf { it > 0 }
        val low = lo ?: hi ?: return null
        val high = if (lo != null && hi != null && hi != lo) hi else null
        val code = currency ?: return null
        val per = period?.lowercase()?.let { if (it == "yearly" || it == "annum") "year" else if (it == "monthly") "month" else it }
        return Rupees.show(Amount(low, high, code, per)) { null }
    }

    private fun day(millis: Long): String = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString()

    private fun iso(s: String?): Long? = s?.let { runCatching { OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() }

    private fun JsonElement?.at(vararg keys: String): JsonElement? = keys.fold(this) { node, k -> (node as? JsonObject)?.get(k) }
    private fun JsonElement?.list(): List<JsonElement> = (this as? JsonArray)?.toList().orEmpty()
    private fun JsonElement?.text(): String? = (this as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
    private fun JsonElement?.number(): Double? = (this as? JsonPrimitive)?.takeIf { !it.isString }?.let { it.content.toDoubleOrNull() }
    private fun JsonElement?.long(): Long? = (this as? JsonPrimitive)?.longOrNull
    private fun JsonElement?.bool(): Boolean? = (this as? JsonPrimitive)?.booleanOrNull
}
