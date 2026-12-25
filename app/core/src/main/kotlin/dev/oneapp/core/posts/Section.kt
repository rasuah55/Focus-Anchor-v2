package dev.oneapp.core.posts

import dev.oneapp.core.model.DigestEntry
import dev.oneapp.core.model.DigestPart
import dev.oneapp.core.model.Form
import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.PostIdea
import dev.oneapp.core.model.PostIdeaState
import dev.oneapp.core.model.Urgency

/** The "Ideas for posts" section of the daily digest: the good ideas that are new since the last digest, or urgent now (A1.4). */
object Section {
    private const val GOOD = 0.5
    private const val SUBJECT_WEIGHT = 0.2
    private val BASE = mapOf("decision" to 0.8, "solved" to 0.8, "finished" to 0.7, "number" to 0.7, "ai" to 0.7, "join" to 0.6, "old" to 0.5, "plain" to 0.3)

    /** The section, or null when no idea is good enough. NOW ideas come first, then the strongest. */
    fun of(open: List<PostIdea>, lastDigestAt: Long, likes: Likes): DigestPart? {
        val picked = open.filter { it.state == PostIdeaState.NEW && it.deletedAt == null }.mapNotNull { idea ->
            val type = idea.id.split(":").getOrNull(1) ?: return@mapNotNull null
            val base = BASE[type] ?: return@mapNotNull null
            val strength = base + SUBJECT_WEIGHT * (likes.subjects[idea.subject] ?: 0.0)
            if (strength < GOOD - EPSILON) return@mapNotNull null
            if (idea.createdAt <= lastDigestAt && idea.urgency != Urgency.NOW) return@mapNotNull null
            idea to strength
        }
        if (picked.isEmpty()) return null
        val ordered = picked.sortedWith(compareBy<Pair<PostIdea, Double>> { it.first.urgency != Urgency.NOW }.thenByDescending { it.second })
        return DigestPart("posts", "Ideas for posts", ordered.map { (idea, _) -> DigestEntry(Kind.POST_IDEA, idea.id, Form.FULL, idea.point, idea.whyNow) })
    }

    /** The same order without the bar, for the few shown when I ask: NOW first, then the strongest. */
    fun best(ideas: List<PostIdea>): List<PostIdea> =
        ideas.sortedWith(compareBy<PostIdea> { it.urgency != Urgency.NOW }.thenByDescending { BASE[it.id.split(":").getOrNull(1)] ?: 0.0 })

    private const val EPSILON = 1e-9
}
