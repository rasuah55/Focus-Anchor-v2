package dev.oneapp.app

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import kotlin.test.assertTrue

/**
 * S1.4 rules every screen keeps, checked on what is drawn: at most one filled button (tag "filled") and at most one Question (tag "question").
 * Every screen test calls it.
 */
fun ComposeContentTestRule.checkRules() {
    val questions = onAllNodes(hasTestTag("question")).fetchSemanticsNodes().size
    val filled = onAllNodes(hasTestTag("filled")).fetchSemanticsNodes().size
    assertTrue(questions <= 1, "$questions questions on one screen; at most 1")
    assertTrue(filled <= 1, "$filled filled buttons on one screen; at most 1")
}
