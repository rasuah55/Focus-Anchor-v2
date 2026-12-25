package dev.oneapp.data.action

import dev.oneapp.core.digest.Likes
import dev.oneapp.core.model.*
import dev.oneapp.core.settings.Settings
import dev.oneapp.data.Store

/** The five steps a weight can be set to on the Likes screen. A tap on a card moves it one step. */
val TASTE_STEPS = listOf(-0.8, -0.4, 0.0, 0.4, 0.8)

/** The words for a weight, as my taps name them. null = the app decides. */
fun tasteWord(weight: Double?): String = when (weight) {
    null -> "Let the app decide"
    -0.8 -> "Much less"
    -0.4 -> "Less"
    0.0 -> "As usual"
    0.4 -> "More"
    0.8 -> "Much more"
    else -> throw CantDo("That isn't one of the five steps.")
}

/** The names shown for each kind of finding, in the order of FindingKind. */
private val KIND_NAMES = listOf("News", "New releases", "Papers", "Code projects", "Apps", "Phones", "Discussions", "Videos",
    "Podcast episodes", "Newsletter items", "Opportunities", "Big changes", "Write-ups", "Answers")

/** What a taste row is called: a topic's or source's title, or the name of a kind. Null when the thing is gone. */
suspend fun Store.Tx.tasteLabel(tasteId: String): String? = when {
    tasteId.startsWith("topic:") -> get(Tables.topic, tasteId.removePrefix("topic:"))?.title
    tasteId.startsWith("source:") -> get(Tables.source, tasteId.removePrefix("source:"))?.title
    tasteId.startsWith("kind:") -> FindingKind.entries.indexOfFirst { it.name == tasteId.removePrefix("kind:") }.takeIf { it >= 0 }?.let { KIND_NAMES[it] }
    else -> null
}

/** The signals that a taste row weighs: those of its topic, its source, or the findings of its kind. */
suspend fun Store.Tx.signalsOf(tasteId: String): List<Signal> = when {
    tasteId.startsWith("topic:") -> many(Tables.signal, "SELECT * FROM signal WHERE topicId = ? AND deletedAt IS NULL", tasteId.removePrefix("topic:"))
    tasteId.startsWith("source:") -> many(Tables.signal, "SELECT * FROM signal WHERE sourceId = ? AND deletedAt IS NULL", tasteId.removePrefix("source:"))
    else -> many(Tables.signal, "SELECT * FROM signal WHERE itemKind = ? AND deletedAt IS NULL AND itemId IN (SELECT id FROM finding WHERE kind = ?)",
        Kind.FINDING.name, tasteId.removePrefix("kind:"))
}

/** Puts a taste row to a weight. By ME when I set it; by APP, with what the signals say, when I let the app decide. */
suspend fun Store.Tx.writeTaste(tasteId: String, label: String, weight: Double, by: By) {
    val old = any(Tables.taste, tasteId)
    put(Tables.taste, Taste(id = tasteId, label = label, weight = weight, evidence = old?.evidence ?: 0, by = by, updatedAt = now, deletedAt = null))
}

/** The next step up (or down) from a weight; at the top or bottom it stays. */
fun nextStep(from: Double, up: Boolean): Double =
    if (up) TASTE_STEPS.firstOrNull { it > from + 1e-9 } ?: from
    else TASTE_STEPS.lastOrNull { it < from - 1e-9 } ?: from

/** The rhythm of a topic: More checks it 0.67 times as far apart, Less 1.5 times, within the settings' limits. Unchanged when the plan sets a rhythm. */
suspend fun Store.Tx.stepRhythm(topicId: String, up: Boolean) {
    val topic = get(Tables.topic, topicId) ?: return
    if (topic.plan.everyDays != null) return
    if (Settings.aloneRhythm.parse(get(Tables.setting, Settings.aloneRhythm.key)?.value) == "off") return
    val low = Settings.topicDaysMin.parse(get(Tables.setting, Settings.topicDaysMin.key)?.value)
    val high = Settings.topicDaysMax.parse(get(Tables.setting, Settings.topicDaysMax.key)?.value)
    put(Tables.topic, topic.copy(everyDays = (topic.everyDays * (if (up) 0.67 else 1.5)).coerceIn(low, high), updatedAt = now))
}

private const val SIGNALS_NEEDED = 5

/** The weight the app computes for a taste row now, from its signals. With fewer than 5 signals in all, every weight is 0 (05-rules, 9). */
suspend fun Store.Tx.computedWeight(tasteId: String): Double =
    if (many(Tables.signal, "SELECT * FROM signal WHERE deletedAt IS NULL LIMIT $SIGNALS_NEEDED").size < SIGNALS_NEEDED) 0.0
    else Likes.of(signalsOf(tasteId), now)
