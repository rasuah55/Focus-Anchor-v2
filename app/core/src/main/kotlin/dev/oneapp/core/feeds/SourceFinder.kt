package dev.oneapp.core.feeds

import dev.oneapp.core.AppClock
import dev.oneapp.core.SystemClock
import dev.oneapp.core.model.Place
import dev.oneapp.core.model.PlanQuery
import dev.oneapp.core.model.SourceKind
import dev.oneapp.core.net.Got
import dev.oneapp.core.net.Http
import dev.oneapp.core.net.Outgoing
import dev.oneapp.core.net.neverSent
import dev.oneapp.core.research.SearchDesk
import dev.oneapp.core.text.Urls
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.jsoup.Jsoup
import java.io.IOException
import java.net.URI
import java.net.URISyntaxException
import java.net.URLEncoder
import java.time.Instant

/** What a link or a name gives: the feeds to add, or, when there are none, the message to show instead. */
class Found(val choices: List<Choice>, val message: String?, val name: String? = null)

/**
 * A feed that can be followed. address = the feed link; lastAt = its newest item, or null when not known. When the feed was read: landed =
 * where the address led, home = the site it names, items = its newest entries, by which the same feed at another address is known.
 */
class Choice(
    val address: String, val title: String, val kind: SourceKind, val lastAt: Long?,
    val landed: String = address, val home: String? = null, val items: Set<String> = emptySet(),
)

/**
 * Turns a link or a name I type into the feeds to follow. Only reads: nothing is followed here, that is SourceActions.
 * Every request goes through [http]; a block or a missing connection ends the look with a message, never a fault.
 */
class SourceFinder(private val http: Http, private val desk: SearchDesk, private val clock: AppClock = SystemClock) {

    suspend fun find(input: String): Found {
        val text = input.trim()
        if (text.isEmpty()) return Found(emptyList(), NOT_FOUND)
        return try {
            val link = asLink(text)
            if (link == null) byName(text) else byLink(link)
        } catch (e: IOException) {
            Found(emptyList(), if (e.neverSent) NO_CONNECTION else NOT_FOUND)
        } catch (e: URISyntaxException) {
            Found(emptyList(), NOT_FOUND)
        }
    }

    /** The feed at this address as it is now, or null when it can't be read. */
    suspend fun feedOf(address: String): Choice? = try {
        feedChoice(address)
    } catch (e: IOException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }

    private suspend fun byLink(link: String): Found {
        val uri = URI(link.replace(">", "%3E")) // Hacker News's own address has one
        val host = uri.host.orEmpty().lowercase().removePrefix("www.").removePrefix("m.")
        val path = uri.rawPath.orEmpty()
        val query = uri.rawQuery.orEmpty()
        val segs = path.split('/').filter { it.isNotEmpty() }
        return when {
            // What find() itself gave as an address: FollowSource looks it up once more, and has to get the same feed.
            host == "youtube.com" && path == "/feeds/videos.xml" -> feed(link, kind = SourceKind.YOUTUBE)
            host == "hn.algolia.com" -> forum(link, "Hacker News")
            host == "api.stackexchange.com" -> forum(link, query.split('&').firstOrNull { it.startsWith("tagged=") }?.substringAfter('=') ?: host)
            host == "lobste.rs" && path.endsWith(".json") -> forum(link, "Lobsters")
            path.endsWith("/latest.json") || (segs.firstOrNull() == "c" && path.endsWith(".json")) -> forum(link, host)
            host == "youtube.com" -> youtube(path, query)
            host == "youtu.be" -> segs.firstOrNull()?.let { videoChannel(it) }.found()
            host == "open.spotify.com" -> spotify(segs)
            host == "podcasts.apple.com" -> applePodcast(path)
            host == "reddit.com" || host.endsWith(".reddit.com") -> Found(emptyList(), REDDIT)
            host == "github.com" && segs.size >= 2 -> feed("https://github.com/${segs[0]}/${segs[1]}/releases.atom")
            host == "medium.com" && segs.isNotEmpty() -> feed(if (segs[0] == "feed") link else "https://medium.com/feed/" + segs[0])
            host == "bsky.app" && segs.size >= 2 && segs[0] == "profile" -> feed("https://bsky.app/profile/${segs[1]}/rss")
            host == "news.ycombinator.com" -> forum(HACKER_NEWS, "Hacker News")
            host == "lobste.rs" -> forum(if (segs.size >= 2 && segs[0] == "t") "https://lobste.rs/t/${segs[1]}.json" else "https://lobste.rs/hottest.json", "Lobsters")
            host == "stackoverflow.com" || host.endsWith(".stackexchange.com") -> stackExchange(host, segs)
            segs.firstOrNull() == "c" -> forum("https://$host$path.json", host)
            segs == listOf("latest") -> forum("https://$host/latest.json", host)
            else -> byPage(link)
        }
    }

    private suspend fun youtube(path: String, query: String): Found {
        val segs = path.split('/').filter { it.isNotEmpty() }
        val params = query.split('&').associate { it.substringBefore('=') to it.substringAfter('=', "") }
        val first = segs.firstOrNull()
        return when {
            first == "channel" && segs.size >= 2 -> youtubeChannel(segs[1]).found()
            first == "playlist" && !params["list"].isNullOrBlank() ->
                feed("https://www.youtube.com/feeds/videos.xml?playlist_id=${params["list"]}", kind = SourceKind.YOUTUBE)
            first == "watch" && !params["v"].isNullOrBlank() -> videoChannel(params["v"].orEmpty()).found()
            (first == "shorts" || first == "live") && segs.size >= 2 -> videoChannel(segs[1]).found()
            first != null && (first.startsWith("@") || first == "c" || first == "user") -> canonicalChannel("https://www.youtube.com$path").found()
            else -> Found(emptyList(), NOT_FOUND)
        }
    }

    private suspend fun spotify(path: List<String>): Found {
        // Shared links may name a language first: open.spotify.com/intl-de/show/…
        val segs = if (path.firstOrNull()?.startsWith("intl-") == true) path.drop(1) else path
        val kind = segs.firstOrNull()
        val id = segs.getOrNull(1)
        if (id == null || (kind != "show" && kind != "episode")) return Found(emptyList(), SPOTIFY_MUSIC)
        val link = "https://open.spotify.com/$kind/$id"
        val episodeTitle = oembedTitle(link) ?: return Found(emptyList(), SPOTIFY_NO_FEED)
        return if (kind == "show") {
            val name = showName(link) ?: return Found(emptyList(), SPOTIFY_NO_FEED)
            // The name goes along, so that a show with no open feed can still be followed by searching for it.
            matchingFeed(iTunes(name, "podcast"), episodeTitle, name).let { if (it.choices.isEmpty()) Found(it.choices, it.message, name) else it }
        } else {
            matchingFeed(iTunes(episodeTitle, "podcastEpisode"), episodeTitle, null)
        }
    }

    /** The first search result whose feed has an item with the same title as Spotify's. Only that feed is the show's own. */
    private suspend fun matchingFeed(shows: List<JsonObject>, spotifyTitle: String, name: String?): Found {
        val wanted = letters(spotifyTitle)
        for (show in shows.take(5)) {
            val url = show.text("feedUrl") ?: continue
            val feed = feedAt(url) ?: continue
            if (feed.items.take(50).any { letters(it.title) == wanted }) {
                val title = name ?: show.text("collectionName") ?: feed.title
                return Found(listOf(choice(url, title, SourceKind.PODCAST, feed, url)), null)
            }
        }
        return Found(emptyList(), SPOTIFY_NO_FEED)
    }

    private suspend fun applePodcast(path: String): Found {
        val id = APPLE_ID.find(path)?.groupValues?.get(1) ?: return Found(emptyList(), NOT_FOUND)
        val got = http.get("https://itunes.apple.com/lookup?id=$id&entity=podcast")
        if (!got.ok) return Found(emptyList(), NOT_FOUND)
        val show = results(got.text).firstOrNull() ?: return Found(emptyList(), NOT_FOUND)
        val url = show.text("feedUrl") ?: return Found(emptyList(), NOT_FOUND)
        return feed(url, title = show.text("collectionName"), kind = SourceKind.PODCAST)
    }

    private suspend fun stackExchange(host: String, segs: List<String>): Found {
        val site = if (host == "stackoverflow.com") "stackoverflow" else host.removeSuffix(".stackexchange.com")
        if (segs.size < 3 || segs[0] != "questions" || segs[1] != "tagged") return Found(emptyList(), NOT_FOUND)
        val tag = segs[2]
        return forum("https://api.stackexchange.com/2.3/questions?tagged=${enc(tag)}&site=$site&sort=creation", tag)
    }

    /** A page: its own feed if it is one, else the feed it points to, else the usual places. */
    private suspend fun byPage(url: String): Found {
        val got = http.get(url)
        if (!got.ok) return Found(emptyList(), NOT_FOUND)
        readFeed(got)?.let { return Found(listOf(choice(got.url, it.title.ifBlank { hostOf(got.url) }, kindOf(it, null), it, got.url)), null) }
        val origin = origin(got.url)
        val alternates = Jsoup.parse(got.text, got.url).select("link[rel~=alternate][type*=xml]").map { it.absUrl("href") }.filter { it.isNotEmpty() }
        val usual = listOf("/feed/", "/feed", "/rss.xml", "/index.xml", "/atom.xml", "/feed.xml", "/rss").map { origin + it }
        for (candidate in (alternates + usual).distinct()) {
            feedChoice(candidate)?.let { return Found(listOf(it), null) }
        }
        return Found(emptyList(), NOT_FOUND)
    }

    /** A name: podcasts and the YouTube handle; with neither, the first pages of a web search. */
    private suspend fun byName(name: String): Found {
        // A name goes into searches: an address, a number or a whole sentence doesn't.
        if (Outgoing.check(name) == null) return Found(emptyList(), NOT_FOUND)
        val podcasts = iTunes(name, "podcast").mapNotNull { show ->
            show.text("feedUrl")?.let { Choice(it, show.text("collectionName") ?: it, SourceKind.PODCAST, show.date("releaseDate")) }
        }
        val handle = soft { canonicalChannel("https://www.youtube.com/@" + enc(name.replace(" ", ""))) }
        val found = (podcasts + listOfNotNull(handle)).take(MAX_CHOICES)
        if (found.isNotEmpty()) return Found(found, null)
        val looked = soft { desk.look(PlanQuery(text = "$name blog", place = Place.WEB), since = 0L) } ?: return Found(emptyList(), NOT_FOUND)
        val pages = looked.items.take(3).mapNotNull { hit -> soft { byPage(hit.url).choices.firstOrNull() } }
        return if (pages.isEmpty()) Found(emptyList(), NOT_FOUND) else Found(pages, null)
    }

    private suspend fun canonicalChannel(url: String): Choice? {
        val got = http.get(url)
        if (!got.ok) return null
        val id = CANONICAL.find(got.text)?.groupValues?.get(1) ?: return null
        return youtubeChannel(id)
    }

    private suspend fun videoChannel(videoId: String): Choice? {
        if (!VIDEO_ID.matches(videoId)) return null
        val got = http.get("https://www.youtube.com/watch?v=$videoId")
        if (!got.ok) return null
        val id = VIDEO_CHANNEL.find(got.text)?.groupValues?.get(1) ?: return null
        return youtubeChannel(id)
    }

    private suspend fun youtubeChannel(id: String): Choice? =
        if (CHANNEL_ID.matches(id)) feedChoice("https://www.youtube.com/feeds/videos.xml?channel_id=$id", kind = SourceKind.YOUTUBE) else null

    private suspend fun forum(url: String, title: String): Found {
        val got = http.get(url, maxBytes = FEED_BYTES)
        if (!got.ok) return Found(emptyList(), NOT_FOUND)
        val posts = runCatching { ForumReader.read(got.bytes, got.url) }.getOrNull()?.takeIf { it.isNotEmpty() } ?: return Found(emptyList(), NOT_FOUND)
        return Found(listOf(Choice(url, title, SourceKind.FORUM, posts.mapNotNull { it.item.publishedAt }.maxOrNull())), null)
    }

    private suspend fun feed(url: String, title: String? = null, kind: SourceKind? = null): Found = feedChoice(url, title, kind).found()

    private suspend fun feedChoice(url: String, title: String? = null, kind: SourceKind? = null): Choice? {
        val got = http.get(url, maxBytes = FEED_BYTES)
        val feed = (if (got.ok) readFeed(got) else null) ?: return null
        return choice(url, title ?: feed.title.ifBlank { hostOf(url) }, kindOf(feed, kind), feed, got.url)
    }

    private suspend fun feedAt(url: String): Feed? {
        val got = http.get(url, maxBytes = FEED_BYTES)
        return if (got.ok) readFeed(got) else null
    }

    private fun readFeed(got: Got): Feed? = try {
        FeedReader.read(got.bytes, got.url, clock).takeIf { it.items.isNotEmpty() }
    } catch (e: NotAFeed) {
        null
    }

    private suspend fun oembedTitle(link: String): String? {
        val got = http.get("https://open.spotify.com/oembed?url=" + enc(link))
        return if (got.ok) objectOf(got.text)?.text("title") else null
    }

    private suspend fun showName(link: String): String? {
        val got = http.get(link)
        if (!got.ok) return null
        return Jsoup.parse(got.text, got.url).selectFirst("meta[property=og:title]")?.attr("content")?.trim()?.ifEmpty { null }
    }

    private suspend fun iTunes(term: String, entity: String): List<JsonObject> {
        val got = http.get("https://itunes.apple.com/search?term=${enc(term)}&entity=$entity&limit=5&country=IN")
        return if (got.ok) results(got.text) else emptyList()
    }

    /** Runs a look that may fail on the network; a block or a failed service gives null. A missing connection still ends the look. */
    private suspend fun <T> soft(block: suspend () -> T?): T? = try {
        block()
    } catch (e: IOException) {
        if (e.neverSent) throw e else null
    }

    private fun choice(address: String, title: String, kind: SourceKind, feed: Feed, landed: String): Choice = Choice(
        address, title, kind, feed.items.mapNotNull { it.publishedAt }.maxOrNull(), landed, feed.home,
        feed.items.take(SAME_ITEMS).map { Urls.canonical(it.url) + "|" + letters(it.title) }.toSet(),
    )

    private fun kindOf(feed: Feed, given: SourceKind?): SourceKind = given ?: if (feed.items.any { it.seconds != null }) SourceKind.PODCAST else SourceKind.FEED

    private fun Choice?.found(): Found = if (this == null) Found(emptyList(), NOT_FOUND) else Found(listOf(this), null)

    private companion object {
        const val FEED_BYTES = 20_000_000L
        const val MAX_CHOICES = 5
        const val SAME_ITEMS = 20
        const val HACKER_NEWS = "https://hn.algolia.com/api/v1/search_by_date?tags=story&numericFilters=points>50"
        const val NOT_FOUND = "I couldn't find a feed there."
        const val NO_CONNECTION = "Needs a connection"
        const val REDDIT = "Reddit closed its feeds. I can look at it through web searches instead."
        const val SPOTIFY_MUSIC = "I can follow podcasts there, not music."
        const val SPOTIFY_NO_FEED = "I couldn't find this show's open feed. It may be only on Spotify. Paste its RSS link if it has one."
        val LINK = Regex("""(?i)^(https?://)?([a-z0-9-]+\.)+[a-z]{2,}(/\S*)?$""")
        val CHANNEL_ID = Regex("""UC[\w-]{22}""")
        val VIDEO_ID = Regex("""[\w-]{11}""")
        val CANONICAL = Regex("""<link rel="canonical" href="https://www\.youtube\.com/channel/(UC[\w-]{22})">""")
        val VIDEO_CHANNEL = Regex(""""videoDetails"[\s\S]*?"channelId":"(UC[\w-]{22})"""")
        val APPLE_ID = Regex("""/id(\d+)""")

        fun asLink(text: String): String? = if (!LINK.matches(text)) null else if (text.contains("://")) text else "https://$text"

        fun enc(text: String): String = URLEncoder.encode(text, "UTF-8")

        fun hostOf(url: String): String = runCatching { URI(url).host }.getOrNull() ?: url

        fun origin(url: String): String = runCatching { URI(url).let { "${it.scheme}://${it.authority}" } }.getOrDefault(url)

        fun letters(text: String): String = text.lowercase().filter { it.isLetterOrDigit() }

        fun objectOf(text: String): JsonObject? = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull()

        fun results(text: String): List<JsonObject> = (objectOf(text)?.get("results") as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()

        fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.ifEmpty { null }

        fun JsonObject.date(key: String): Long? = text(key)?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
    }
}
