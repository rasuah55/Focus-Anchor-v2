package dev.oneapp.core.research

import java.time.LocalDate
import dev.oneapp.core.model.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A plan that is filled in before I ask. words = what the topic is about, for filing and matching. knownDates = YYYY-MM-DD. */
@Serializable data class ReadyPlan(
    val key: String, val area: String, val title: String, val sentence: String,
    val lookFor: List<String>, val queries: List<PlanQuery>,
    val must: List<String>, val may: List<String> = emptyList(), val not: List<String> = emptyList(),
    val languages: List<String> = listOf("en"), val everyDays: Double, val depth: Depth = Depth.AUTO,
    val words: List<String> = emptyList(), val knownDates: List<String> = emptyList(),
) {
    val plan: TopicPlan get() = TopicPlan(lookFor = lookFor, queries = queries, must = must, may = may, not = not,
        languages = languages, everyDays = everyDays, depth = depth, knownDates = knownDates)
}

/** A source the app starts with. topics = keys of ready plans; opp is set instead for a source of opportunities. spare = used when another breaks. */
@Serializable data class FirstSource(
    val address: String, val kind: SourceKind, val title: String, val home: String? = null, val language: String = "en",
    val trust: Int, val trustWhy: String, val paidBy: String? = null, val stateRun: Boolean = false, val paywall: String = "none",
    val topics: List<String> = emptyList(), val opp: OppKind? = null, val fields: List<String> = emptyList(), val spare: Boolean = false,
)

/** What is known about a site before anything was read from it. */
@Serializable data class Known(val trust: Int, val why: String, val stateRun: Boolean = false, val paidBy: String? = null, val name: String,
    val rule: SourceRule = SourceRule.NONE)

/** The starter lists, from the files in resources/first. */
object First {
    private val json = Json { ignoreUnknownKeys = true }
    val topics: List<ReadyPlan> by lazy { json.decodeFromString(read("topics.json")) }
    val sources: List<FirstSource> by lazy { json.decodeFromString(read("sources.json")) }
    val known: Map<String, Known> by lazy { json.decodeFromString(read("known.json")) }

    private fun read(file: String): String =
        checkNotNull(First::class.java.getResourceAsStream("/first/$file")) { "Missing first/$file" }.bufferedReader(Charsets.UTF_8).use { it.readText() }
}

/** Some addresses search "since": {day} is today, {day-14} two weeks ago. Filled in just before the request, never saved. */
fun movingDays(address: String, today: LocalDate): String =
    Regex("""\{day(?:-(\d+))?\}""").replace(address) { today.minusDays(it.groupValues[1].ifEmpty { "0" }.toLong()).toString() }
