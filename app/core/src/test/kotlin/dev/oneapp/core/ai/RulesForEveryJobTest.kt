package dev.oneapp.core.ai

import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val SOURCES = "src/main/kotlin/dev/oneapp/core"

/** C4.1: every AI job has an answer by rules. "path under core/: function". */
private val RULES = mapOf(
    "read_note" to "notes/Filing.kt:guess",
    "plan_topic" to "research/PlanByRules.kt:plan",
    "write_card" to "research/CardRules.kt:card",
    "read_long" to "digest/Shorten.kt:keySentences",
    "split_issue" to "mail/SplitIssue.kt:split",
    "next_queries" to "research/Dig.kt:nextQueries",
    "write_account" to "research/Dig.kt:account",
    "group_lines" to "digest/BuildDigest.kt:groupEntry",
    "back" to "projects/Return.kt:summary",
    "check_fit" to "opps/Conditions.kt:check",
    "post_ideas" to "posts/Ideas.kt:byRules",
    "understand" to "assistant/Router.kt:route",
    "answer" to "assistant/Passage.kt:best",
    "study_cards" to "study/Gaps.kt:make",
    "split_task" to "tasks/Next.kt:threeSteps",
)

class RulesForEveryJobTest {
    /** The jobs among [ids] that have no rules, or whose rules function isn't there. */
    private fun without(ids: List<String>): List<String> = ids.filter { id ->
        val (path, name) = RULES[id]?.split(':') ?: return@filter true
        val file = File(SOURCES, path)
        !file.isFile || !Regex("""\bfun $name\(""").containsMatchIn(file.readText())
    }

    @Test fun everyJobNamesARulesFunctionThatExists() {
        assertEquals(emptyList(), without(Jobs.all.map { it.id }), "give each new job its answer by rules, and name it here")
        assertEquals(Jobs.all.map { it.id }.toSet(), RULES.keys, "a job that is gone leaves its line here")
    }

    @Test fun aJobWithoutAnEntryFails() {
        assertEquals(listOf("a_new_job"), without(Jobs.all.map { it.id } + "a_new_job"))
    }

    /** [Jobs.all] is what the other checks walk: a job left out of it would pass them unseen. */
    @Test fun everyJobIsInTheList() {
        val declared = Jobs::class.java.declaredFields.filter { it.type == Job::class.java }.map { it.apply { isAccessible = true }.get(Jobs) as Job<*> }
        assertTrue(declared.isNotEmpty())
        assertEquals(declared.map { it.id }.sorted(), Jobs.all.map { it.id }.sorted())
    }
}
