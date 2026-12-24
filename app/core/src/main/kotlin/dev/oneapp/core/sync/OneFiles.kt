package dev.oneapp.core.sync

import dev.oneapp.core.model.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.LocalDate

/** A file of the one-app formats, read but not yet brought in. Every field of both formats is here; a field not in the file is null or empty. */
sealed interface OneFile

/** format "one-projects". `bad` names each project that couldn't be read and each field left out of one that could. */
data class OneProjects(val projects: List<OneProject>, val bad: List<String>) : OneFile

/** format "one-interests". `bad` names each entry that couldn't be read and each field left out of one that could. */
data class OneInterests(
    val topics: List<OneTopic>,
    val sources: List<OneSource>,
    val profile: List<OneProfile>,
    val opportunities: List<OneOpportunity>,
    val bad: List<String>,
) : OneFile

/** Not JSON, not a format this app knows, or no version. */
object Unknown : OneFile

/** Made for a newer version of the app than this one reads. */
data class Newer(val version: Int) : OneFile

data class OneProject(
    val key: String,
    val title: String,
    val purpose: String? = null,
    val names: List<String> = emptyList(),
    val field: String? = null,
    val repo: String? = null,
    val createdOn: LocalDate? = null,
    val lastWorkedOn: LocalDate? = null,
    val leftOff: String? = null,
    val nextStep: String? = null,
    val decisions: List<OneDecision> = emptyList(),
)

data class OneDecision(
    val choice: String,
    val rejected: List<String> = emptyList(),
    val reason: String? = null,
    val on: LocalDate? = null,
    val leansOn: List<String> = emptyList(),
)

data class OneTopic(
    val key: String,
    val sentence: String,
    val title: String? = null,
    val area: String? = null,
    val lookFor: List<String> = emptyList(),
    val queries: List<OneQuery> = emptyList(),
    val must: List<String> = emptyList(),
    val may: List<String> = emptyList(),
    val not: List<String> = emptyList(),
    val everyDays: Double? = null,
)

/** A search to plan. place and language are null when the file doesn't say; nothing is guessed. */
data class OneQuery(val text: String, val place: Place? = null, val language: String? = null)

/** topic is the key of a topic in the same file, as written. */
data class OneSource(
    val address: String,
    val kind: SourceKind? = null,
    val title: String? = null,
    val trust: Int? = null,
    val topic: String? = null,
)

data class OneProfile(val key: String, val label: String, val value: String, val words: List<String> = emptyList())

data class OneOpportunity(
    val key: String,
    val title: String,
    val kind: OppKind,
    val url: String? = null,
    val deadline: LocalDate? = null,
    val state: OppState? = null,
    val note: String? = null,
)

private const val PROJECTS = "one-projects"
private const val INTERESTS = "one-interests"
private const val NEWEST_VERSION = 1
private const val MAX_QUERY_WORDS = 12
private val DATE = Regex("\\d{4}-\\d{2}-\\d{2}")
private val TWO_LETTERS = Regex("[A-Za-z]{2}")
private val SPACES = Regex("\\s+")

/**
 * Reads a file of either format. Never throws. An entry that can't be read is left out and named in `bad`;
 * the other entries come in, and a field that can't be read stays null or empty and is named too.
 */
fun readOneFile(text: String): OneFile {
    val root = runCatching { Json.parseToJsonElement(text) }.getOrNull() as? JsonObject ?: return Unknown
    val format = (root["format"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return Unknown
    val version = (root["version"] as? JsonPrimitive)?.takeUnless { it.isString }?.content?.toIntOrNull() ?: return Unknown
    if (format != PROJECTS && format != INTERESTS) return Unknown
    if (version < 1) return Unknown
    if (version > NEWEST_VERSION) return Newer(version)
    return if (format == PROJECTS) readProjects(root) else readInterests(root)
}

private fun readProjects(root: JsonObject): OneProjects {
    val top = Fields("file", root, ArrayList())
    val projects = top.list<OneProject>("projects", "project", { it.key }) { projectOf(it) }
    return OneProjects(projects, top.lines)
}

private fun readInterests(root: JsonObject): OneInterests {
    val top = Fields("file", root, ArrayList())
    val topics = top.list<OneTopic>("topics", "topic", { it.key }) { topicOf(it) }
    val sources = top.list<OneSource>("sources", "source") { sourceOf(it) }
    val profile = top.list<OneProfile>("profile", "profile", { it.key }) { profileOf(it) }
    val opportunities = top.list<OneOpportunity>("opportunities", "opportunity", { it.key }) { opportunityOf(it) }
    return OneInterests(topics, sources, profile, opportunities, top.lines)
}

private fun projectOf(f: Fields) = OneProject(
    key = f.required("key"),
    title = f.required("title"),
    purpose = f.text("purpose"),
    names = f.texts("names"),
    field = f.text("field"),
    repo = f.text("repo"),
    createdOn = f.date("createdOn"),
    lastWorkedOn = f.date("lastWorkedOn"),
    leftOff = f.text("leftOff"),
    nextStep = f.text("nextStep"),
    decisions = f.list<OneDecision>("decisions", "${f.label}, decision") { decisionOf(it) },
)

private fun decisionOf(f: Fields) = OneDecision(
    choice = f.required("choice"),
    rejected = f.texts("rejected"),
    reason = f.text("reason"),
    on = f.date("on"),
    leansOn = f.texts("leansOn"),
)

private fun topicOf(f: Fields) = OneTopic(
    key = f.required("key"),
    sentence = f.required("sentence"),
    title = f.text("title"),
    area = f.text("area"),
    lookFor = f.texts("lookFor"),
    queries = f.list<OneQuery>("queries", "${f.label}, query") { queryOf(it) },
    must = f.texts("must"),
    may = f.texts("may"),
    not = f.texts("not"),
    everyDays = f.days("everyDays"),
)

private fun queryOf(f: Fields): OneQuery {
    val text = f.required("text")
    if (text.trim().split(SPACES).size > MAX_QUERY_WORDS) throw Unreadable("${f.label} has more than $MAX_QUERY_WORDS words")
    return OneQuery(text, place = f.choice("place", enumValues<Place>()), language = f.twoLetters("language"))
}

private fun sourceOf(f: Fields): OneSource {
    val address = f.required("address")
    if (!address.startsWith("https://", ignoreCase = true)) throw Unreadable("${f.label} has no https address")
    return OneSource(
        address = address,
        kind = f.choice("kind", enumValues<SourceKind>()),
        title = f.text("title"),
        trust = f.whole("trust", 1..5),
        topic = f.text("topic"),
    )
}

private fun profileOf(f: Fields) = OneProfile(
    key = f.required("key"),
    label = f.required("label"),
    value = f.required("value"),
    words = f.texts("words"),
)

private fun opportunityOf(f: Fields) = OneOpportunity(
    key = f.required("key"),
    title = f.required("title"),
    kind = f.requiredChoice("kind", enumValues<OppKind>()),
    url = f.text("url"),
    deadline = f.date("deadline"),
    state = f.choice("state", arrayOf(OppState.INTERESTED, OppState.IN_PROGRESS)),
    note = f.text("note"),
)

/** An entry that can't be read at all. `line` is what the person sees in `bad`. */
private class Unreadable(val line: String) : Exception(line)

/**
 * One JSON object and the lines it adds to `bad`. Messages say the place first: "project 3 has no title",
 * "project 3: createdOn isn't a date (YYYY-MM-DD); kept without it".
 */
private class Fields(val label: String, private val obj: JsonObject, val lines: MutableList<String>) {

    /** A text that must be there; missing, blank or not text makes the entry unreadable. */
    fun required(name: String): String {
        val value = (obj[name] as? JsonPrimitive)?.takeIf { it.isString }?.content
        if (value.isNullOrBlank()) throw Unreadable("$label has no $name")
        return value
    }

    /** A text that may be there. Missing and blank both give null. */
    fun text(name: String): String? {
        val primitive = present(name) ?: return null
        if (!primitive.isString) {
            lines.add("$label: $name isn't text; kept without it")
            return null
        }
        return primitive.content.takeIf { it.isNotBlank() }
    }

    fun date(name: String): LocalDate? {
        val value = text(name) ?: return null
        val day = if (DATE.matches(value)) runCatching { LocalDate.parse(value) }.getOrNull() else null
        if (day == null) lines.add("$label: $name isn't a date (YYYY-MM-DD); kept without it")
        return day
    }

    fun twoLetters(name: String): String? {
        val value = text(name) ?: return null
        if (!TWO_LETTERS.matches(value)) {
            lines.add("$label: $name isn't two letters; kept without it")
            return null
        }
        return value
    }

    fun whole(name: String, range: IntRange): Int? {
        val primitive = present(name) ?: return null
        val value = if (primitive.isString) null else primitive.content.toIntOrNull()
        if (value == null || value !in range) {
            lines.add("$label: $name isn't a whole number from ${range.first} to ${range.last}; kept without it")
            return null
        }
        return value
    }

    /** Days between looks: a number above 0. */
    fun days(name: String): Double? {
        val primitive = present(name) ?: return null
        val value = if (primitive.isString) null else primitive.content.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
        if (value == null) lines.add("$label: $name isn't a number of days above 0; kept without it")
        return value
    }

    /** A value from a fixed list; anything else is kept without. */
    fun <E : Enum<E>> choice(name: String, values: Array<E>): E? {
        val value = text(name) ?: return null
        val found = values.firstOrNull { it.name == value }
        if (found == null) lines.add("$label: $name isn't a value this format allows; kept without it")
        return found
    }

    /** A value from a fixed list that must be there; anything else makes the entry unreadable. */
    fun <E : Enum<E>> requiredChoice(name: String, values: Array<E>): E {
        val value = (obj[name] as? JsonPrimitive)?.takeIf { it.isString }?.content
        return values.firstOrNull { it.name == value } ?: throw Unreadable("$label has no $name")
    }

    fun texts(name: String): List<String> = items(name).mapIndexedNotNull { index, element ->
        val value = (element as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }
        if (value == null) lines.add("$label: $name item ${index + 1} is empty or isn't text; left out")
        value
    }

    /**
     * The entries of a list, each read on its own: one that can't be read is named in `lines` and left out,
     * the rest come in. `noun` is how the entry is named in messages ("project", "project 1, decision").
     * `keyOf` gives the key that must be unique in the list; null = no such rule.
     */
    fun <T : Any> list(name: String, noun: String, keyOf: (T) -> String? = { null }, read: (Fields) -> T): List<T> {
        val out = ArrayList<T>()
        val keys = HashSet<String>()
        items(name).forEachIndexed { index, element ->
            val entryLabel = "$noun ${index + 1}"
            val entryLines = ArrayList<String>()
            try {
                val obj = element as? JsonObject ?: throw Unreadable("$entryLabel isn't an object")
                val value = read(Fields(entryLabel, obj, entryLines))
                val key = keyOf(value)
                if (key != null && !keys.add(key)) throw Unreadable("$entryLabel repeats key $key")
                out.add(value)
                lines.addAll(entryLines)
            } catch (e: Unreadable) {
                lines.add(e.line)
            }
        }
        return out
    }

    private fun items(name: String): List<JsonElement> = when (val element = obj[name]) {
        null, is JsonNull -> emptyList()
        is JsonArray -> element
        else -> {
            lines.add("$label: $name isn't a list; kept without it")
            emptyList()
        }
    }

    /** The value of a field that holds one value; null when it is missing or null. */
    private fun present(name: String): JsonPrimitive? = when (val element = obj[name]) {
        null, is JsonNull -> null
        is JsonPrimitive -> element
        else -> {
            lines.add("$label: $name isn't a single value; kept without it")
            null
        }
    }
}
