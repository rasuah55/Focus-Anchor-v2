package dev.oneapp.core.research

import dev.oneapp.core.model.TopicPlan
import dev.oneapp.core.text.Words
import java.time.LocalDate

/** What I change in "I'll look for" changes what is searched: by rules, so it stands at once. */
object LookLines {
    private val LEAD = Regex("""(?i)^(?:news|news and reports|news and data|reports) (?:about|on|of) """)

    /**
     * The plan with line [index] rewritten as [text], or taken out when [text] is empty. A line that goes takes along the queries and words
     * that hold one of its rarer words: those in no other line and not in the title. A new or rewritten line adds a query and its words,
     * planned as a typed sentence is. The last line can't be taken out.
     */
    fun change(plan: TopicPlan, title: String, index: Int, text: String, country: String, today: LocalDate): TopicPlan {
        val old = plan.lookFor.getOrNull(index) ?: return plan
        val line = text.trim()
        if (line == old || line.isEmpty() && plan.lookFor.size == 1) return plan
        val lines = plan.lookFor.toMutableList().also { if (line.isEmpty()) it.removeAt(index) else it[index] = line }
        val others = plan.lookFor.filterIndexed { i, _ -> i != index } + title + line
        val gone = Words.of(old).toSet() - others.flatMap { Words.of(it) }.toSet()
        fun stays(s: String) = Words.of(s).none { it in gone }
        fun planned(sentence: String) = PlanByRules.plan(sentence.replace(LEAD, ""), emptyList(), country, today).plan

        var queries = plan.queries.filter { stays(it.text) }
        var must = plan.must.filter(::stays)
        var may = plan.may.filter(::stays)
        if (line.isNotEmpty()) {
            val made = planned(line)
            queries = queries + made.queries.take(1)
            // An item needs one of the musts: without the new line's words there, what it asks for would be dropped.
            if (plan.must.isEmpty()) may = may + made.must + made.may else {
                must = must + made.must
                may = may + made.may
            }
        }
        if (queries.isEmpty()) queries = planned(lines.first()).queries.take(1)
        if (plan.must.isNotEmpty() && must.isEmpty()) must = planned(lines.first()).must
        return plan.copy(lookFor = lines, queries = queries.distinct(), must = must.distinct(), may = may.distinct())
    }
}
