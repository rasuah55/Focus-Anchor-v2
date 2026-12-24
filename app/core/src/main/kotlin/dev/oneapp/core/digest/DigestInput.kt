package dev.oneapp.core.digest

import dev.oneapp.core.model.DigestPart
import dev.oneapp.core.model.Finding
import dev.oneapp.core.model.Kind
import dev.oneapp.core.settings.Settings
import java.time.LocalDate
import java.time.ZoneId

/**
 * One finding that may be on the day's digest, with what the night looked up for it. Plain fields: :data fills them from the database.
 * blend = Weigh.blend of relevance, importance, engagement and freshness (age from publishedAt, else foundAt).
 * sourceId = its main source, so that no third finding of one source goes on top. picked = its source is one I picked.
 * firstOfTopic = one of a topic's first findings: never held back. returnLine = set when it comes back in full (D2.1), the line on top.
 */
data class DigestCandidate(
    val finding: Finding,
    val blend: Double,
    val sourceId: String?,
    val picked: Boolean,
    val firstOfTopic: Boolean,
    val returnLine: String? = null,
)

/**
 * A topic or an area. An area has areaId null; a topic in an area has the area's id. mustFirst = the topic's first `must` word, for group lines.
 * everyDays = its plan (null = the app decides); startedOn = the day it was started; knownDates = days of its own (YYYY-MM-DD, read as dates);
 * weight = what I like about it, -1 to 1 (Likes).
 */
data class DigestTopic(
    val id: String,
    val title: String,
    val areaId: String?,
    val mustFirst: String?,
    val everyDays: Double?,
    val startedOn: LocalDate?,
    val knownDates: List<LocalDate>,
    val weight: Double,
)

enum class DayLabel { NEXT, DUE_TODAY, PLANNED_TODAY, REMINDER, CHECK_BACK, RUNNING }

/** One thing of "Your day": a task, a reminder (at = "17:00"), a check-back or a running timer. text = what it is called. */
data class DayItem(val kind: Kind, val id: String, val label: DayLabel, val text: String, val at: String? = null)

/**
 * What the night gathers for one day's digest. day = its date and id; now = when it is built (builtAt); zone = the phone's zone, for days.
 * urgentOpportunities = finding ids of OpportunityQueries.urgent: they move up in "Opportunities". posts = the section "Ideas for posts" as the posts area made it.
 * links and asks = how many links and other things wait for a yes.
 * deadlines = the day of everything still open that has one (tasks, findings, opportunities), for the standing line; null = the candidates' own.
 */
data class DigestInput(
    val day: LocalDate,
    val now: Long,
    val zone: ZoneId,
    val candidates: List<DigestCandidate>,
    val topics: Map<String, DigestTopic>,
    val urgentOpportunities: Set<String> = emptySet(),
    val dayItems: List<DayItem> = emptyList(),
    val posts: DigestPart? = null,
    val links: Int = 0,
    val asks: Int = 0,
    val deadlines: List<String>? = null,
    val settings: DigestSettings = DigestSettings(),
)

/** The digest settings as the phone has them now. sectionOrder empty = the app decides; sectionsOpen = the sections that start unfolded. */
data class DigestSettings(
    val top: Int = Settings.digestTop.default,
    val topicShareMax: Double = Settings.topicShareMax.default,
    val outsideShare: Double = Settings.outsideShare.default,
    val sectionOrder: List<String> = Settings.sectionOrder.default,
    val sectionsOpen: List<String> = Settings.sectionsOpen.default,
)
