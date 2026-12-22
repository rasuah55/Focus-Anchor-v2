package dev.oneapp.core.digest

/** One finding that might be big news. announced = already told me about, so it never counts again. */
data class BigCandidate(
    val findingId: String, val sites: Int, val newIn24h: Int, val usualPerDay: Double, val historyDays: Int,
    val touchesDecision: Boolean, val trust: Int, val announced: Boolean,
)

/** Which findings are big news, and how many of them go out today. */
object BigNews {
    /** A finding that touches a standing decision from a trusted source (level 4 or 5) counts on its own. */
    private const val DECISION_TRUST = 4
    private const val FULL_HISTORY_DAYS = 7

    /** Decision cases first, then the most sites. Only as many as the day has left. */
    fun pick(c: List<BigCandidate>, sentToday: Int, perDay: Int): List<String> {
        val room = perDay - sentToday
        if (room <= 0) return emptyList()
        return c.filter { !it.announced && isBig(it) }
            .sortedWith(compareByDescending<BigCandidate> { decides(it) }.thenByDescending { it.sites })
            .take(room)
            .map { it.findingId }
    }

    private fun isBig(c: BigCandidate): Boolean {
        val spread = if (c.historyDays >= FULL_HISTORY_DAYS) {
            c.sites >= 3 && c.newIn24h >= 5 && c.newIn24h >= 3 * c.usualPerDay
        } else {
            c.sites >= 5
        }
        return spread || decides(c)
    }

    private fun decides(c: BigCandidate): Boolean = c.touchesDecision && c.trust >= DECISION_TRUST
}
