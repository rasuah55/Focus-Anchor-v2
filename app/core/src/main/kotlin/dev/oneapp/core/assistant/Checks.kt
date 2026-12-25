package dev.oneapp.core.assistant

import dev.oneapp.core.action.Action
import dev.oneapp.core.model.Kind
import dev.oneapp.core.settings.Setting
import dev.oneapp.core.settings.Settings
import dev.oneapp.core.text.Urls
import dev.oneapp.core.text.Words
import kotlinx.serialization.json.*
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.ceil

/** What stands between an AI answer and my data: every action is read and checked here, and the risky ones are asked about first. */

private val STRICT = Json { encodeDefaults = false }

/** Field name to the kind its id must be. "parentId", "fromId" and "toId" depend on the action. */
private val ID_FIELDS = mapOf(
    "noteId" to Kind.NOTE, "projectId" to Kind.PROJECT, "topicId" to Kind.TOPIC, "taskId" to Kind.TASK, "timerId" to Kind.TIMER, "timeEntryId" to Kind.TIME_ENTRY,
    "decisionId" to Kind.DECISION, "goalId" to Kind.GOAL, "milestoneId" to Kind.MILESTONE, "habitId" to Kind.HABIT, "subjectId" to Kind.STUDY_SUBJECT,
    "findingId" to Kind.FINDING, "ideaId" to Kind.POST_IDEA, "placeId" to Kind.POST_PLACE, "chatTurnId" to Kind.CHAT_TURN, "sourceId" to Kind.SOURCE,
    "noteIds" to Kind.NOTE, "taskIds" to Kind.TASK, "projectIds" to Kind.PROJECT, "topicIds" to Kind.TOPIC,
)

/** An id field that goes with a field saying its kind. */
private val PAIRS = mapOf("id" to "kind", "aboutId" to "aboutKind", "fromId" to "fromKind", "forId" to "forKind", "targetId" to "targetKind", "madeFromId" to "madeFromKind")

private val MAY_BE_EMPTY = setOf("edit_topic.parentId", "edit_task.projectId")

private fun idKind(action: String, field: String): Kind? = when {
    field == "parentId" -> if (action.endsWith("_task")) Kind.TASK else Kind.TOPIC
    action == "link_projects" && (field == "fromId" || field == "toId") -> Kind.PROJECT
    else -> ID_FIELDS[field]
}

private fun JsonElement?.string(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.content

/** Every thing an action names, with the kind it says it is; null = a field that should hold an id and can't be read. */
private fun references(o: JsonObject): List<Pair<Kind, String>>? {
    val action = o["type"].string() ?: return null
    val found = mutableListOf<Pair<Kind, String>>()
    for ((field, value) in o) {
        if (value is JsonNull) continue
        val kindField = PAIRS[field]?.takeUnless { action == "link_projects" }
        val isId = kindField != null || field.endsWith("Id") || field.endsWith("Ids")
        if (!isId) continue
        val kind = idKind(action, field) ?: kindField?.let { f -> Kind.entries.firstOrNull { it.name == o[f].string() } } ?: return null
        val ids = if (value is JsonArray) value.map { it.string() ?: return null } else listOf(value.string() ?: return null)
        for (id in ids) {
            if (id.isEmpty() && "$action.$field" in MAY_BE_EMPTY) continue
            found += kind to id
        }
    }
    // A kind without its id names nothing that could be checked.
    for ((idField, kindField) in PAIRS) if (o[kindField].let { it != null && it !is JsonNull } && o[idField].let { it == null || it is JsonNull }) {
        if (kindField != "kind" || action in setOf("delete", "bring_back", "tag_sensitive", "dig_deeper", "more_like_this", "less_like_this", "put_under_goal")) return null
    }
    return found
}

/** The things an action names, for the sensitive check. */
fun references(action: Action): List<Pair<Kind, String>> =
    references(STRICT.encodeToJsonElement(Action.serializer(), action).jsonObject).orEmpty()

/**
 * The actions of an AI answer that may be run, and how many were dropped. Dropped: not JSON of an action, not in [AI_ACTIONS], a field only the app
 * fills, an id that isn't one of [knownIds] or is of another kind, or a value that can't be right. Links I didn't type in [line] are taken out.
 */
fun read(json: List<String>, knownIds: Map<String, Kind>, zone: ZoneId, line: String = ""): Pair<List<Action>, Int> {
    val links = Urls.inText(line).toSet()
    val read = json.map { text -> runCatching { readOne(text, knownIds, zone, line, links) }.getOrNull() }
    return read.filterNotNull().distinct() to read.count { it == null }
}

private fun readOne(text: String, knownIds: Map<String, Kind>, zone: ZoneId, line: String, links: Set<String>): Action? {
    val o = STRICT.parseToJsonElement(text).jsonObject
    val name = o["type"].string()?.takeIf { it in AI_ACTIONS } ?: return null
    if (HIDDEN_FIELDS[name].orEmpty().any { o[it] != null && o[it] !is JsonNull }) return null
    if (references(o)?.all { (kind, id) -> knownIds[id] == kind } != true) return null
    val fields = o.toMutableMap()
    for ((field, value) in o) {
        if (field == "type" || value is JsonNull || field in PAIRS || field in ID_FIELDS) continue
        val said = value.string()
        when {
            field == "at" -> fields[field] = JsonPrimitive(LocalDateTime.parse(said!!).atZone(zone).toInstant().toEpochMilli())
            field in DAY_FIELDS -> if (said != "") LocalDate.parse(said!!)
            field in TIME_FIELDS -> if (said != "") LocalTime.parse(said!!)
            field == "url" -> if (said !in links) fields[field] = JsonNull
            else -> fields[field] = withoutLinks(value, links)
        }
    }
    if (name == "follow_source" && !typed(o["address"].string()!!, line, links)) return null
    if (name == "edit_topic" && o["everyDays"].let { it != null && it !is JsonNull && it.jsonPrimitive.double !in EVERY_DAYS }) return null
    if (name == "change_setting") fields["value"] = JsonPrimitive(settingValue(o["key"].string()!!, o["value"].string()!!) ?: return null)
    return STRICT.decodeFromJsonElement(Action.serializer(), JsonObject(fields))
}

private val EVERY_DAYS = 0.5..60.0

private fun withoutLinks(value: JsonElement, links: Set<String>): JsonElement = when {
    value is JsonArray -> JsonArray(value.map { withoutLinks(it, links) })
    value is JsonPrimitive && value.isString ->
        JsonPrimitive(Urls.inText(value.content).filter { it !in links }.sortedByDescending { it.length }.fold(value.content) { t, link -> t.replace(link, "").trim() })
    else -> value
}

/** A source to follow has to be in my line: the link itself, or each word of the name. */
private fun typed(address: String, line: String, links: Set<String>): Boolean {
    if ("://" in address || '.' in address) return address in links || (address.isNotBlank() && address in line.split(' ').map { it.trimEnd('.', ',', '?', '!') })
    val words = Words.all(address)
    return words.isNotEmpty() && Words.all(line).containsAll(words)
}

/** The value as the setting stores it, or null when AI may not change it or the value can't be right. */
private fun settingValue(key: String, value: String): String? {
    val setting = Settings.all.firstOrNull { it.key == key && key in AI_SETTINGS } ?: return null
    return normal(setting, value)
}

private val QUOTED_TIMES = setOf("digest.readyAt", "quiet.from", "quiet.until")

private fun <T> normal(setting: Setting<T>, value: String): String? {
    val stored = if (setting.default is String && !value.startsWith("\"")) JsonPrimitive(value).toString() else value
    val read = runCatching { setting.read(stored) }.getOrNull() ?: return null
    val range = setting.range
    if (read is Number && range != null && read.toDouble() !in range) return null
    if (setting.key in QUOTED_TIMES && runCatching { LocalTime.parse(read as String) }.isFailure) return null
    return setting.write(read)
}

private val PLURALS = mapOf(
    Kind.NOTE to ("note" to "notes"), Kind.PROJECT to ("project" to "projects"), Kind.TOPIC to ("topic" to "topics"), Kind.TASK to ("task" to "tasks"),
    Kind.GOAL to ("goal" to "goals"), Kind.HABIT to ("habit" to "habits"), Kind.DECISION to ("decision" to "decisions"), Kind.TIMER to ("timer" to "timers"),
    Kind.PHOTO to ("photo" to "photos"),
)

/** How many things one action changes. */
private fun changes(a: Action): Int = when (a) {
    is Action.SplitProject -> 1 + a.noteIds.size + a.taskIds.size
    is Action.SplitTask -> 1 + a.steps.size
    is Action.AddGoal -> 1 + a.milestones.size
    is Action.LinkFinding -> a.projectIds.size.coerceAtLeast(1)
    is Action.MarkNotes -> a.noteIds.distinct().size
    is Action.FileNotes -> a.noteIds.distinct().size
    is Action.DeleteNotes -> a.noteIds.distinct().size
    else -> 1
}

/** The kind of each thing that would be deleted. */
private fun deleted(a: Action): List<Kind> = when (a) {
    is Action.Delete -> listOf(a.kind)
    is Action.DeleteNotes -> List(changes(a)) { Kind.NOTE }
    else -> emptyList()
}

private fun deleteQuestion(deletes: List<Kind>): String? {
    if (deletes.isEmpty()) return null
    val words = deletes.distinct().singleOrNull()?.let { PLURALS[it] } ?: ("thing" to "things")
    return "Delete ${deletes.size} ${if (deletes.size == 1) words.first else words.second}?"
}

/**
 * What to ask before these run, in one line that names every reason, or null when nothing needs a yes: something is deleted, more than
 * [checkAbove] things change at once, the cost [inr] is above [askAbove], or something sensitive is used or untagged.
 */
fun needsYes(actions: List<Action>, sensitiveIds: Set<String>, inr: Double, askAbove: Int, checkAbove: Int): String? {
    val count = actions.sumOf(::changes)
    val deletes = actions.flatMap(::deleted)
    val sensitive = actions.any { a -> (a is Action.TagSensitive && !a.on) || (a is Action.MarkNotes && a.sensitive == false) || references(a).any { it.second in sensitiveIds } }
    return listOfNotNull(
        deleteQuestion(deletes),
        "Change $count things at once?".takeIf { count > checkAbove && count > deletes.size },
        "This costs about ₹${ceil(inr).toInt()}. Go ahead?".takeIf { actions.isNotEmpty() && inr > askAbove },
        "This uses something you marked as sensitive. Go ahead?".takeIf { sensitive },
    ).joinToString(" ").ifEmpty { null }
}
