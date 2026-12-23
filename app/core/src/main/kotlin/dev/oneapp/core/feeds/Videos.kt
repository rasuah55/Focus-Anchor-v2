package dev.oneapp.core.feeds

import dev.oneapp.core.net.Blocked
import dev.oneapp.core.net.Http
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.jsoup.parser.Parser

/** Transcripts of videos and podcasts, and the length of a YouTube video. A consent page, a check for people or a sign-in demand throws Blocked; it is never worked round. */
object Videos {
    private const val YOUTUBE_HOST = "www.youtube.com"
    private val VIDEO_ID = Regex("""[A-Za-z0-9_-]{11}""")
    private val INNERTUBE_KEY = Regex(""""INNERTUBE_API_KEY":\s*"([a-zA-Z0-9_-]+)"""")
    private val TEXT_ELEMENT = Regex("""<text\b[^>]*>(.*?)</text>""", RegexOption.DOT_MATCHES_ALL)
    private val TAG = Regex("""<[^>]+>""")
    private val SPACES = Regex("""\s+""")
    private val BLANK_LINE = Regex("""\n\s*\n""")

    /** The words of a transcript. SRT and WebVTT are read by their cues (cue numbers, times, headers and notes dropped); anything else is plain text. */
    fun transcript(bytes: ByteArray, type: String): String {
        val text = String(bytes, Charsets.UTF_8).removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n')
        val kind = type.lowercase()
        if (!(kind.contains("vtt") || kind.contains("srt") || kind.contains("subrip"))) return clean(text)
        val cues = text.split(BLANK_LINE).mapNotNull { block ->
            val lines = block.lines()
            val timing = lines.indexOfFirst { "-->" in it }
            if (timing < 0) null else lines.drop(timing + 1).joinToString(" ")
        }
        return clean(TAG.replace(cues.joinToString(" "), ""))
    }

    /** The length of a video in seconds, from the player answer in its watch page. Null when the page does not give it. */
    fun seconds(watchHtml: String): Int? {
        val at = watchHtml.indexOf("ytInitialPlayerResponse")
        if (at < 0) return null
        val open = watchHtml.indexOf('{', at)
        if (open < 0) return null
        val end = objectEnd(watchHtml, open) ?: return null
        val root = runCatching { Json.parseToJsonElement(watchHtml.substring(open, end)) as? JsonObject }.getOrNull() ?: return null
        val details = root["videoDetails"] as? JsonObject ?: return null
        return str(details, "lengthSeconds")?.toIntOrNull()
    }

    /**
     * The English captions of a YouTube video as plain text: a manual English track first, then an automatic English one, then any. Null when there are none.
     * Throws Blocked on a consent page, a check for people or a sign-in demand.
     */
    suspend fun captions(http: Http, videoId: String): String? {
        if (!VIDEO_ID.matches(videoId)) return null
        val watch = http.get("https://$YOUTUBE_HOST/watch?v=$videoId", mapOf("Accept-Language" to "en-US"))
        if (!watch.ok) return null
        val page = watch.text
        if ("action=\"https://consent.youtube.com/s\"" in page) throw Blocked(YOUTUBE_HOST, "a consent page")
        val key = INNERTUBE_KEY.find(page)?.groupValues?.get(1)
        if (key == null) {
            if ("g-recaptcha" in page) throw Blocked(YOUTUBE_HOST, "a check for people")
            return null
        }
        val body = buildJsonObject {
            putJsonObject("context") { putJsonObject("client") { put("clientName", "ANDROID"); put("clientVersion", "20.10.38") } }
            put("videoId", videoId)
        }
        val answer = http.post("https://$YOUTUBE_HOST/youtubei/v1/player?key=$key", body.toString())
        if (!answer.ok) return null
        val player = runCatching { Json.parseToJsonElement(answer.text) as? JsonObject }.getOrNull() ?: return null
        if (str(player["playabilityStatus"] as? JsonObject ?: JsonObject(emptyMap()), "status") == "LOGIN_REQUIRED") {
            throw Blocked(YOUTUBE_HOST, "a sign-in demand")
        }
        val renderer = (player["captions"] as? JsonObject)?.get("playerCaptionsTracklistRenderer") as? JsonObject ?: return null
        val tracks = (renderer["captionTracks"] as? JsonArray)?.mapNotNull { it as? JsonObject } ?: return null
        val track = pick(tracks) ?: return null
        val url = str(track, "baseUrl")?.takeIf { it.startsWith("https://$YOUTUBE_HOST/") } ?: return null
        // The srv3 form has other elements than the plain one that is read here (research 2a).
        val timed = http.get(url.replace("&fmt=srv3", ""))
        if (!timed.ok) return null
        return TEXT_ELEMENT.findAll(timed.text)
            // Twice: the XML escapes text that already holds HTML entities.
            .map { clean(TAG.replace(clean(it.groupValues[1]), "")) }
            .filter { it.isNotEmpty() }
            .joinToString(" ")
            .ifEmpty { null }
    }

    /** Manual English, then automatic English ("asr"), then the first track there is. */
    private fun pick(tracks: List<JsonObject>): JsonObject? {
        fun english(track: JsonObject) = str(track, "languageCode")?.startsWith("en") == true
        return tracks.firstOrNull { english(it) && str(it, "kind") != "asr" }
            ?: tracks.firstOrNull(::english)
            ?: tracks.firstOrNull()
    }

    /** Index just after the `}` that closes the object starting at [open]; strings and escaped quotes inside it are skipped. */
    private fun objectEnd(text: String, open: Int): Int? {
        var depth = 0
        var inString = false
        var i = open
        while (i < text.length) {
            val c = text[i]
            if (inString) {
                if (c == '\\') i++ else if (c == '"') inString = false
            } else when (c) {
                '"' -> inString = true
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return i + 1
                }
            }
            i++
        }
        return null
    }

    private fun str(o: JsonObject, key: String): String? = (o[key] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content

    /** Entities decoded, runs of spaces and line breaks made into one space. */
    private fun clean(text: String): String = SPACES.replace(Parser.unescapeEntities(text, false), " ").trim()
}
