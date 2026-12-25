package dev.oneapp.core.search

import dev.oneapp.core.model.*
import dev.oneapp.core.notes.NoteTags

/** What one row adds to "one box finds anything". Null = this row isn't findable by itself. */
fun searchEntryOf(row: KeptRow): SearchEntry? = when (row) {
    is Note -> entry(Kind.NOTE, row.id, row.title ?: row.text.lineSequence().first(), listOf(row.text, row.summary) + NoteTags.labels(row.tags), row.createdAt)
    is Photo -> row.words?.let { entry(Kind.PHOTO, row.id, "", listOf(it), row.createdAt) }
    is Page -> row.text?.let { entry(Kind.PAGE, row.id, row.title.orEmpty(), listOf(it, row.site, row.author), row.fetchedAt ?: 0) }
    is Project -> entry(Kind.PROJECT, row.id, row.title, listOf(row.purpose, row.nextStep) + row.names, row.updatedAt)
    is Decision -> entry(Kind.DECISION, row.id, row.choice, listOf(row.reason) + row.rejected + row.leansOn, row.decidedAt)
    is Task -> entry(Kind.TASK, row.id, row.text, emptyList(), row.createdAt)
    is Goal -> entry(Kind.GOAL, row.id, row.title, listOf(row.why), row.createdAt)
    is Topic -> entry(Kind.TOPIC, row.id, row.title, listOf(row.sentence) + row.plan.lookFor, row.createdAt)
    is Source -> entry(Kind.SOURCE, row.id, row.title, listOf(row.address, row.home), row.createdAt)
    is Finding -> entry(Kind.FINDING, row.id, row.title, listOf(row.what, row.whyMe, row.body), row.foundAt)
    is StudyCard -> entry(Kind.STUDY_CARD, row.id, row.question, listOf(row.answer, row.explain), row.dueAt)
    is ProfileFact -> entry(Kind.PROFILE_FACT, row.id, row.label, listOf(row.value) + row.words, row.updatedAt)
    is PostIdea -> entry(Kind.POST_IDEA, row.id, row.point, listOf(row.whyNow, row.subject), row.createdAt)
    is ChatTurn -> entry(Kind.CHAT_TURN, row.id, row.question, listOf(row.answer), row.askedAt)
    else -> null
}

private fun entry(kind: Kind, id: String, title: String, body: List<String?>, at: Long) =
    SearchEntry(kind = kind, refId = id, title = title.take(200), body = body.filterNotNull().filter { it.isNotBlank() }.joinToString("\n"), at = at)
