package dev.oneapp.core.posts

import dev.oneapp.core.DAY_MS
import dev.oneapp.core.model.PostIdea
import dev.oneapp.core.model.PostIdeaState
import kotlin.math.abs
import kotlin.math.pow

/** What I like about post ideas, each from -1 to 1: by subject, by first place and by first shape. */
class Likes(val subjects: Map<String, Double> = emptyMap(), val places: Map<String, Double> = emptyMap(), val shapes: Map<String, Double> = emptyMap())

/** What I like, from what I kept, used, turned down or let fade (A1.3). */
object PostLikes {
    private const val FADE_DAYS = 45.0
    private const val SOFTENING = 8.0

    /** Points an idea's decision is worth. A new idea counts for nothing. */
    private fun points(state: PostIdeaState): Double = when (state) {
        PostIdeaState.USED -> 6.0
        PostIdeaState.KEPT -> 3.0
        PostIdeaState.TURNED_DOWN -> -3.0
        PostIdeaState.FADED -> -0.4
        PostIdeaState.NEW -> 0.0
    }

    /** Each point fades by half every 45 days, from the decision (or from when the idea was made). sum / (|sum| + 8) keeps each weight within -1 and 1. */
    fun of(ideas: List<PostIdea>, now: Long): Likes {
        val subjects = HashMap<String, Double>()
        val places = HashMap<String, Double>()
        val shapes = HashMap<String, Double>()
        for (idea in ideas) {
            val base = points(idea.state)
            if (base == 0.0) continue
            val ageDays = maxOf(0L, now - (idea.decidedAt ?: idea.createdAt)).toDouble() / DAY_MS
            val point = base * 0.5.pow(ageDays / FADE_DAYS)
            subjects.merge(idea.subject, point, Double::plus)
            idea.fits.firstOrNull()?.let { first ->
                places.merge(first.placeId, point, Double::plus)
                shapes.merge(first.shape, point, Double::plus)
            }
        }
        return Likes(subjects.mapValues { weight(it.value) }, places.mapValues { weight(it.value) }, shapes.mapValues { weight(it.value) })
    }

    private fun weight(sum: Double): Double = sum / (abs(sum) + SOFTENING)
}
