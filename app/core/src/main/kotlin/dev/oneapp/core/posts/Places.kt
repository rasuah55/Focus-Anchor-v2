package dev.oneapp.core.posts

import dev.oneapp.core.model.PostFit
import dev.oneapp.core.model.PostPlace
import dev.oneapp.core.text.Words

/** The places for ideas that the app starts with, and how an idea is matched to them (A2.1). */
object Places {
    private class Row(val id: String, val name: String, val format: String, val shape: String, val needs: List<String>, val angle: String, val on: Boolean = true)

    private val TABLE = listOf(
        Row("place-substack", "Substack", "essay", "800 to 1,500 words", listOf("steps", "story", "opinion"), "The whole argument, starting with why it matters to you."),
        Row("place-medium", "Medium", "story", "about 1,600 words", listOf("story", "steps", "opinion"), "Name the problem in the headline."),
        Row("place-video", "Short video", "Reels, TikTok, Shorts", "20 to 60 seconds", listOf("number", "picture", "story"), "Open on {number}."),
        Row("place-tweet", "X", "tweet", "under 280 characters", listOf("opinion", "number"), "The one claim, on its own."),
        Row("place-thread", "X", "thread", "4 to 10 posts", listOf("steps", "number"), "Go through the steps, one per post."),
        Row("place-threads", "Threads", "post", "under 500 characters", listOf("opinion", "picture"), "Say it casually and end with a question."),
        Row("place-instagram", "Instagram", "carousel", "4 to 10 slides", listOf("picture", "steps", "number"), "One step per slide, the takeaway last."),
        Row("place-newsletter", "Newsletter", "private issue", "a point and two links", listOf("story", "opinion"), "What you're turning over this week.", on = false),
        Row("place-linkedin", "LinkedIn", "post", "under 3,000 characters", listOf("story", "opinion"), "The lesson for work."),
    )

    /** The starting places, in table order; the newsletter starts switched off. */
    val STARTING: List<PostPlace> = TABLE.mapIndexed { i, r ->
        PostPlace(id = r.id, name = r.name, format = r.format, shape = r.shape, needs = r.needs, position = i, on = r.on)
    }

    /**
     * The places an idea suits, best first, at most four. A place scores 2 for its first trait the idea has and 1 for each other,
     * plus its like weight; below 1 it is left out. Equal scores keep the table's order.
     */
    fun fit(traits: Set<String>, number: String?, subjectWords: Set<String>, places: List<PostPlace>, likes: Likes): List<PostFit> {
        val scored = places.filter { it.on }.sortedBy { it.position }.mapNotNull { place ->
            var score = 0.0
            place.needs.forEachIndexed { i, need -> if (need in traits) score += if (i == 0) 2.0 else 1.0 }
            if (place.subjects.isNotEmpty()) {
                if (place.subjects.none { Words.has(subjectWords, it) }) return@mapNotNull null
                score += 1.0
            }
            score += likes.places[place.id] ?: 0.0
            if (score < 1.0) null else place to score
        }.sortedByDescending { it.second }.take(MAX_PLACES)

        if (scored.isEmpty()) {
            val tweet = places.firstOrNull { it.id == TWEET && it.on } ?: return emptyList()
            return listOf(PostFit(tweet.id, angleOf(tweet, number), tweet.shape))
        }
        return scored.map { (place, _) -> PostFit(place.id, angleOf(place, number), place.shape) }
    }

    private const val MAX_PLACES = 4
    private const val TWEET = "place-tweet"
    private const val QUESTION = "Open on the question."

    /** The angle of the starting row with the same id, else with the same format, else none. */
    private fun angleOf(place: PostPlace, number: String?): String {
        val template = (TABLE.firstOrNull { it.id == place.id } ?: TABLE.firstOrNull { it.format == place.format })?.angle ?: return ""
        return if ("{number}" in template) number?.let { template.replace("{number}", it) } ?: QUESTION else template
    }
}
