package dev.oneapp.core.money

/** NORMAL: everything. CAREFUL: no digs by itself, fewer paid searches. TIGHT: only the digest's top, my own notes and what I ask for. NONE: rules only. */
enum class Level { NORMAL, CAREFUL, TIGHT, NONE }

/** Who a cost is for. MINE = I asked for it just now, so the day's share doesn't hold it back; the month's limit does. */
enum class For { DIGEST, OTHER, MINE }

/**
 * Money for one calendar month, in rupees with fees and tax. held = set aside for calls that are still running.
 * A call is allowed first (may), held, made, and then booked at its real cost, so even a crash can't go past the limit.
 */
data class Budget(val limit: Double, val spent: Double, val held: Double, val dayOfMonth: Int, val daysInMonth: Int,
    val spentToday: Double, val otherToday: Double, val digestReserve: Double = 0.4) {
    val left: Double get() = maxOf(0.0, limit - spent - held)
    private val daysLeft get() = daysInMonth - dayOfMonth + 1
    /** Today's share, fixed by what was left this morning. What isn't used moves on to the days after. */
    val dayShare: Double get() = (left + held + spentToday) / daysLeft
    /** 1.0 = exactly on course for the month. */
    val pace: Double get() = if (limit <= 0) 0.0 else left / (limit * daysLeft / daysInMonth)

    val level: Level get() = when {
        limit <= 0 || left < 1.0 -> Level.NONE
        pace >= 0.6 -> Level.NORMAL
        pace >= 0.3 -> Level.CAREFUL
        else -> Level.TIGHT
    }

    fun may(cost: Double, what: For): Boolean = cost <= left && when (what) {
        For.MINE -> true
        For.DIGEST -> spentToday + held + cost <= dayShare
        For.OTHER -> otherToday + held + cost <= dayShare * (1 - digestReserve) && spentToday + held + cost <= dayShare
    }
}

/** Turns a price in dollars into what it really costs me. */
fun inrOf(usd: Double, inrPerUsd: Double, feePercent: Double, taxPercent: Double): Double = usd * inrPerUsd * (1 + feePercent / 100) * (1 + taxPercent / 100)
