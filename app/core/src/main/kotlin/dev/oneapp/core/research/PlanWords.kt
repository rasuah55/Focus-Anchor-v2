package dev.oneapp.core.research

import dev.oneapp.core.model.*

/** The five chip lines of a plan, in the words the screen shows: what I look for, where, how often, how deep, for how long. */
object PlanWords {
    private val PLACES = mapOf(
        Place.NEWS to "News", Place.WEB to "web pages", Place.PAPERS to "papers", Place.REPOS to "code", Place.APPS to "apps",
        Place.FORUMS to "discussions", Place.VIDEOS to "videos", Place.PODCASTS to "podcasts", Place.JOBS to "jobs",
        Place.FUNDING to "funding", Place.EVENTS to "events",
    )

    fun of(plan: TopicPlan): List<String> = listOf(lookingFor(plan), where(plan), howOften(plan), howDeep(plan), forHowLong(plan))

    private fun lookingFor(plan: TopicPlan) = plan.lookFor.joinToString(" ")

    private fun where(plan: TopicPlan) = plan.queries.map { it.place }.distinct().joinToString(", ") { PLACES.getValue(it) }.replaceFirstChar { it.uppercase() }

    private fun howOften(plan: TopicPlan): String = when (val days = plan.everyDays) {
        null -> "Let the app decide"
        1.0 -> "Daily"
        7.0 -> "Weekly"
        30.0 -> "Monthly"
        else -> "Every ${if (days % 1.0 == 0.0) days.toInt().toString() else days.toString()} days, and I'll adjust"
    }

    private fun howDeep(plan: TopicPlan) = when (plan.depth) {
        Depth.AUTO -> "Quick looks, digging when something is unclear"
        Depth.QUICK -> "Quick looks only"
        Depth.DIG -> "Proper digs"
    }

    private fun forHowLong(plan: TopicPlan): String {
        plan.untilDate?.let { iso ->
            val d = java.time.LocalDate.parse(iso)
            return "Until ${d.dayOfMonth} ${d.month.name.lowercase().replaceFirstChar { it.uppercase() }}"
        }
        plan.untilEvent?.let { return "Until $it" }
        return "Until you stop it"
    }
}
