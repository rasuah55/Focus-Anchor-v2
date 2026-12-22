package dev.oneapp.core.tasks

/** Time counted on a project, in words: "3 h 20 min this month, 14 h in all". Minutes in. */
object TimeWords {
    fun spent(month: Int, all: Int): String = "${length(month)} this month, ${length(all)} in all"

    private fun length(minutes: Int): String = when {
        minutes < 60 -> "$minutes min"
        minutes % 60 == 0 -> "${minutes / 60} h"
        else -> "${minutes / 60} h ${minutes % 60} min"
    }
}
