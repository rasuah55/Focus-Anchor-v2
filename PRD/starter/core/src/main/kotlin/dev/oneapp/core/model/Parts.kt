package dev.oneapp.core.model

import kotlinx.serialization.Serializable

/** The plan of a topic. Shown in plain words; I never see the field names. */
@Serializable data class TopicPlan(
    val lookFor: List<String> = emptyList(),          // plain sentences, shown as written
    val queries: List<PlanQuery> = emptyList(),
    val must: List<String> = emptyList(),             // an item needs at least one of these (empty = no such rule)
    val may: List<String> = emptyList(),              // each one found raises relevance
    val not: List<String> = emptyList(),              // any one found in the title drops the item
    val sitesOnly: List<String> = emptyList(),        // domains: when there are any, nothing from elsewhere counts
    val sitesNot: List<String> = emptyList(),         // domains I don't want for this topic
    val languages: List<String> = listOf("en"),
    val everyDays: Double? = null,                    // null = the app decides
    val depth: Depth = Depth.AUTO,
    val untilDate: String? = null,                    // YYYY-MM-DD
    val untilEvent: String? = null,                   // words, such as "the budget is passed"
    val opp: OppKind? = null,                         // only for TopicKind.OPPORTUNITY
    val startAccount: Boolean = true,                 // first digest gets a short "where things stand"
    val knownDates: List<String> = emptyList(),       // YYYY-MM-DD, such as a rate decision: looked at the evening before and the morning after
)
@Serializable data class PlanQuery(val text: String, val place: Place = Place.NEWS, val language: String = "en")

/** One checkable statement on a card. source = position of the FindingSource it came from. quote = the words there. */
@Serializable data class Fact(val text: String, val source: Int, val quote: String, val guess: Boolean = false)
/** What survives every shortening. dates are YYYY-MM-DD where they could be read, else the words. */
@Serializable data class KeyFacts(val dates: List<String> = emptyList(), val numbers: List<String> = emptyList(), val names: List<String> = emptyList())

@Serializable data class Condition(val text: String, val verdict: Verdict, val why: String? = null)
@Serializable data class Need(val text: String, val by: String? = null)

/** One section of a digest, in the order shown. key = "top", "today", an area's topic id, "opportunities", "posts" or "other". */
@Serializable data class DigestPart(val key: String, val title: String, val entries: List<DigestEntry>, val folded: Boolean = true)
/** kind+id point at the thing; line is the text shown while closed; why is the reason it is here. */
@Serializable data class DigestEntry(val kind: Kind, val id: String, val form: Form, val line: String, val why: String? = null, val groupIds: List<String> = emptyList())

/** One place an idea for a post could go. The first in the list is the best fit. */
@Serializable data class PostFit(val placeId: String, val angle: String, val shape: String)

/** Where an answer came from: something of mine (kind+id) or a web page (url). */
@Serializable data class AnswerSource(val title: String, val kind: Kind? = null, val id: String? = null, val url: String? = null)
