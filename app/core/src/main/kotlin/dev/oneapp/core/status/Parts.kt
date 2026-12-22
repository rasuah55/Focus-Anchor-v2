package dev.oneapp.core.status

/** A part of the app that Today and the menus can show. Hidden until something of mine makes it. */
enum class Part { GOALS, HABITS, STUDY, POSTS, OPPORTUNITIES }

/** The parts to show: each one whose count of rows not binned is above zero. The caller counts; deleting the last row hides the part again. */
fun shownParts(goals: Int, habits: Int, subjects: Int, ideas: Int, opportunities: Int): Set<Part> = buildSet {
    if (goals > 0) add(Part.GOALS)
    if (habits > 0) add(Part.HABITS)
    if (subjects > 0) add(Part.STUDY)
    if (ideas > 0) add(Part.POSTS)
    if (opportunities > 0) add(Part.OPPORTUNITIES)
}
