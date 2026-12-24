package dev.oneapp.core.posts

import dev.oneapp.core.Ids
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.PostIdea
import dev.oneapp.core.model.PostIdeaState
import dev.oneapp.core.text.Words
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** A candidate post idea, before it is saved. Its id is the same for the same type and sources. */
data class Draft(
    val type: String, val point: String, val whyNow: String, val missing: String?, val basedOn: List<Pair<Kind, String>>,
    val fields: List<String>, val subject: String,
) {
    val id: String = "post:$type:" + Ids.from(basedOn.map { it.second }.sorted().joinToString("|"))
}

/** An idea already saved, with the ids of what it is based on. */
data class Past(val idea: PostIdea, val basedOn: List<String>)

/** Whether a draft may be offered again: refused when it repeats an idea, a source already used or turned down, or a subject used recently. */
fun ok(draft: Draft, past: List<Past>, today: LocalDate, subjectDays: Int, zone: ZoneId = ZoneId.systemDefault()): Boolean {
    val draftIds = draft.basedOn.map { it.second }
    if (past.any { it.idea.id == draft.id }) return false
    val closed = past.filter { it.idea.state == PostIdeaState.USED || it.idea.state == PostIdeaState.TURNED_DOWN }
    if (closed.any { p -> p.basedOn.any { it in draftIds } }) return false
    if (past.any { it.idea.state in OPEN && it.basedOn.toSet() == draftIds.toSet() }) return false
    val draftWords = Words.of(draft.subject).toSet()
    if (draftWords.isEmpty()) return true
    val recentlyUsed = past.filter { it.idea.state == PostIdeaState.USED }.any { p ->
        val used = Words.of(p.idea.subject).toSet()
        val day = dayOf(p.idea.decidedAt ?: p.idea.createdAt, zone)
        ChronoUnit.DAYS.between(day, today) <= subjectDays && draftWords.count { it in used } * 2 >= draftWords.size
    }
    return !recentlyUsed
}

private val OPEN = setOf(PostIdeaState.NEW, PostIdeaState.KEPT)

private fun dayOf(at: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
