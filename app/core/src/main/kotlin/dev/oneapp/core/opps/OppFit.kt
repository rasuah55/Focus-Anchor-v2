package dev.oneapp.core.opps

import dev.oneapp.core.text.Words
import kotlin.math.min

/**
 * What a fit score is worked out from. profile keys: skills, field, wants, workKinds, hours (my hours a week), money (what I can put in), city.
 * hours and fee are what the opportunity asks; fee null = no fee. declined = titles I said are the wrong subject.
 */
class FitInput(
    val title: String, val text: String, val topicWords: List<String>, val profile: Map<String, String>,
    val where: String?, val remote: Boolean, val hours: Double?, val fee: Double?, val declined: List<String>,
)

/** How well an opportunity fits me, from 0 to 1. A part with nothing to compare counts as 0.5. */
object OppFit {
    private const val NEUTRAL = 0.5
    private const val SUBJECT_WEIGHT = 0.35
    private const val SKILLS_WEIGHT = 0.25
    private const val WANTS_WEIGHT = 0.2
    private const val PLACE_WEIGHT = 0.1
    private const val MONEY_WEIGHT = 0.1
    private const val DECLINED_PENALTY = 0.15
    private const val SUBJECT_SHARE = 3.0
    private const val PAIR_SHARE = 2.0

    fun score(input: FitInput): Double {
        val words = Words.of(input.title + " " + input.text).toSet()
        val subject = share(words, listOf(input.topicWords.joinToString(" ")), SUBJECT_SHARE)
        val skills = share(words, listOfNotNull(input.profile["skills"], input.profile["field"]), PAIR_SHARE)
        val wants = share(words, listOfNotNull(input.profile["wants"], input.profile["workKinds"]), PAIR_SHARE)
        if (subject == null && skills == null && wants == null) return NEUTRAL
        var score = SUBJECT_WEIGHT * (subject ?: NEUTRAL) + SKILLS_WEIGHT * (skills ?: NEUTRAL) + WANTS_WEIGHT * (wants ?: NEUTRAL) +
            PLACE_WEIGHT * place(input) + MONEY_WEIGHT * money(input)
        if (input.declined.any { Words.of(it).toSet().intersect(Words.of(input.title).toSet()).size >= 2 }) score -= DECLINED_PENALTY
        return score.coerceIn(0.0, 1.0)
    }

    /** Shared words over [divisor], at most 1; null when there is nothing to compare with. */
    private fun share(words: Set<String>, mine: List<String>, divisor: Double): Double? {
        val mineWords = Words.of(mine.joinToString(" ")).toSet()
        if (mineWords.isEmpty()) return null
        return min(1.0, words.intersect(mineWords).size / divisor)
    }

    /** Asks more hours a week than I have: 0.2. Online or in my city: 1. Anywhere else: 0.2. */
    private fun place(input: FitInput): Double {
        val myHours = input.profile["hours"]?.toDoubleOrNull()
        if (input.hours != null && myHours != null && input.hours > myHours) return 0.2
        val city = input.profile["city"]?.trim().orEmpty()
        val inMyCity = city.isNotEmpty() && input.where?.contains(city, ignoreCase = true) == true
        return when {
            input.remote || inMyCity -> 1.0
            input.where == null -> NEUTRAL
            else -> 0.2
        }
    }

    /** No fee: 1. A fee within what I can put in: 0.8. Above it: 0.2. */
    private fun money(input: FitInput): Double {
        val fee = input.fee ?: return 1.0
        val money = input.profile["money"]?.toDoubleOrNull() ?: return NEUTRAL
        return if (fee <= money) 0.8 else 0.2
    }
}
