package dev.oneapp.core.research

/** Sets how often a topic is looked at, by itself. */
object Rhythm {
    /**
     * now = days between looks today. kept = new findings from the last look. openedShare = opened out of shown over the last 14 days,
     * null when fewer than 5 were shown or I was away. A rhythm I set myself (plan.everyDays) never comes here.
     */
    fun next(now: Double, kept: Int, openedShare: Double?, min: Double = 1.0, max: Double = 30.0): Double {
        val byNews = when { kept == 0 -> 1.5; kept >= 5 -> 0.7; else -> 1.0 }
        val byMe = when { openedShare == null -> 1.0; openedShare >= 0.5 -> 0.8; openedShare == 0.0 -> 1.3; else -> 1.0 }
        return (now * byNews * byMe).coerceIn(min, max)
    }

    /** Minutes until a feed is asked again: half the usual gap between its items, never more often than hourly. picked = a source I chose. */
    fun feedMinutes(itemsLastMonth: Int, picked: Boolean, fails: Int = 0, pickedMax: Int = 360, max: Int = 4320): Int {
        val usual = if (itemsLastMonth == 0) max else 30 * 24 * 60 / itemsLastMonth / 2
        val base = usual.coerceIn(60, if (picked) pickedMax else max)
        return if (fails == 0) base else (base.toLong() shl minOf(fails, 5)).coerceAtMost(7L * 24 * 60).toInt()
    }
}
