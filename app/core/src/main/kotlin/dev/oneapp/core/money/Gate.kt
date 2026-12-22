package dev.oneapp.core.money

/** What the app wants to spend money on, for allows(). */
enum class Doing { AI_CARD, PAID_SEARCH, AUTO_DIG, AUTO_EXTRA, ASKED }

/**
 * What may run at each level (C2.1). Notes, search and the free digest always run, so they are not asked here.
 * ASKED at NONE is "by rules": the money part is off and the caller answers from the rules alone.
 */
fun allows(level: Level, doing: Doing): Boolean = when (doing) {
    Doing.AI_CARD -> level != Level.NONE
    Doing.PAID_SEARCH -> level == Level.NORMAL || level == Level.CAREFUL
    Doing.AUTO_DIG -> level == Level.NORMAL
    Doing.AUTO_EXTRA -> level == Level.NORMAL || level == Level.CAREFUL
    Doing.ASKED -> level != Level.NONE
}

/** How many cards the AI may write at this level. */
fun cardsByAi(level: Level): Int = when (level) {
    Level.NORMAL -> Int.MAX_VALUE
    Level.CAREFUL -> 15
    Level.TIGHT -> 5
    Level.NONE -> 0
}
