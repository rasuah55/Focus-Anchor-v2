package dev.oneapp.core.opps

import dev.oneapp.core.model.*
import dev.oneapp.core.net.Outgoing
import dev.oneapp.core.research.PlanByRules

/** Plans a search for opportunities from an idea, a project, a topic, a note or a goal. Rules only. */
object OppPlan {
    private const val SUBJECT_LETTERS = 40
    private const val MAX_QUERIES = 5
    private const val EVERY_DAYS = 2.0

    /** What the search is about: the title, or a note's first line. A sensitive thing gives its field only, else nothing. */
    fun subject(kind: Kind?, title: String, field: String?, text: String, sensitive: Boolean): String? {
        val base = when {
            sensitive -> field
            kind == Kind.NOTE -> text.lineSequence().firstOrNull()
            else -> title
        }
        return base?.trim()?.takeIf { it.isNotEmpty() }?.take(SUBJECT_LETTERS)?.trim()
    }

    /** The kinds of opportunity to look for: the sentence's own kind if it has one, else the kinds that suit where it came from, else all. */
    fun fitting(sentence: String, from: Kind?): Set<OppKind> {
        PlanByRules.kindOf(sentence).second?.let { return setOf(it) }
        return when (from) {
            Kind.GOAL -> setOf(OppKind.FUNDING, OppKind.EVENT)
            Kind.PROJECT -> setOf(OppKind.WORK, OppKind.FUNDING, OppKind.GAP)
            Kind.NOTE -> setOf(OppKind.GAP, OppKind.FUNDING)
            else -> setOf(OppKind.WORK, OppKind.FUNDING, OppKind.GAP, OppKind.EVENT)
        }
    }

    /** The plan for [subject] with the chosen kinds. One query per kind's place; [opp] is set only when exactly one kind is chosen. */
    fun make(subject: String, kinds: Set<OppKind>, country: String, city: String?): TopicPlan {
        val (must, may) = PlanByRules.termsOf(subject)
        val queries = listOf(OppKind.WORK, OppKind.FUNDING, OppKind.GAP, OppKind.EVENT).filter { it in kinds }.flatMap { kind ->
            when (kind) {
                OppKind.WORK -> listOf(PlanQuery("$subject freelance $country", Place.JOBS))
                OppKind.FUNDING -> listOf(PlanQuery("$subject fellowship deadline $country", Place.FUNDING))
                OppKind.GAP -> listOf(PlanQuery("\"is there an app\" $subject", Place.FORUMS))
                OppKind.EVENT -> listOf(PlanQuery("$subject meetup ${city ?: country}", Place.EVENTS), PlanQuery("$subject online event free", Place.EVENTS))
            }
        }
        return TopicPlan(
            must = listOfNotNull(must), may = may,
            queries = queries.filter { Outgoing.check(it.text) != null }.take(MAX_QUERIES),
            everyDays = EVERY_DAYS, opp = kinds.singleOrNull(),
        )
    }
}
