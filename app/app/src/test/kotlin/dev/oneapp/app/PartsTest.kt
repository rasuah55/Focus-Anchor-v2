package dev.oneapp.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import dev.oneapp.app.ui.parts.Chip
import dev.oneapp.app.ui.parts.Line
import dev.oneapp.app.ui.parts.Sheet
import dev.oneapp.app.ui.parts.Notice
import dev.oneapp.app.ui.parts.Question
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** S5.1 checks 2 and 3: every tap area is 48 × 48 dp or more with words; at 200% text and 360 dp nothing is wider than the screen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class PartsTest {
    @get:Rule val compose = createComposeRule()

    private val sentence = "Two links are waiting for a yes"
    private val why = "A tool that sorts photos by day"
    private val money = "This month's money is used up. The digest keeps coming, in plainer words."

    @OptIn(ExperimentalLayoutApi::class)
    @Composable private fun Shelf(content: @Composable FlowRowScope.() -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)

    @Test fun chipsAreTapAreasOf48WithWords() {
        compose.shot("chips-light") { Shelf { Chip("What moves gold", {}); Chip("Japanese policy", {}, selected = true) } }
        compose.onNodeWithText("What moves gold").assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp).assertHasClickAction()
        compose.onNodeWithText("Japanese policy").assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp).assertIsSelected()
    }

    @Test fun aChipTapChangesIt() {
        val taps = mutableListOf<String>()
        compose.setContent { Shelf { Chip("The world economy", { taps += "economy" }) } }
        compose.onNodeWithText("The world economy").performClick()
        assertEquals(listOf("economy"), taps)
    }

    @Test fun questionHasOneSentenceOneReasonAndTwoButtonsWithWords() {
        val events = mutableListOf<String>()
        compose.shot("question-light") { Question(sentence, why, yes = "Yes to all", no = "Not this", onYes = { events += "yes" }, onNo = { events += "no" }) }
        compose.onNodeWithText(sentence).assertIsDisplayed()
        compose.onNodeWithText(why).assertIsDisplayed()
        compose.onNodeWithText("Yes to all").assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp).performClick()
        compose.onNodeWithText("Not this").assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp).performClick()
        assertEquals(listOf("yes", "no"), events)
    }

    @Test fun aThirdButtonIsThereOnlyForASlippingTask() {
        compose.shot("question-third") { Question(sentence, why, "Do it now", "Not today", {}, {}, third = "Make it smaller", onThird = {}) }
        compose.onNodeWithText("Make it smaller").assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp).assertHasClickAction()
    }

    @Test fun noThirdButtonWithoutASlippingTask() {
        compose.setContent { Question(sentence, why, "Yes to all", "Not this", {}, {}) }
        compose.onNodeWithText("Make it smaller").assertDoesNotExist()
    }

    @Test fun noticeIsOneLineAndItsTapAreaIs48() {
        var opened = 0
        compose.shot("notice-light") { Notice(money, { opened++ }) }
        compose.onNodeWithText(money).assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp).assertHasClickAction().performClick()
        assertEquals(1, opened)
    }

    @Test fun sheetShowsItsRowsAtTwoHundredPercent() {
        compose.shot("sheet-200", textSize = 2f) { Sheet(onDismiss = {}) { Line("Rename", {}); Line("What it's for", {}, end = "Herbs I can cook with all year") } }
        compose.onNodeWithText("Rename").assertIsDisplayed()
    }

    @Test fun at200PercentAndWidth360NothingIsWiderThanTheScreen() {
        compose.shot("parts-200", textSize = 2f) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Question(sentence, why, "Yes to all", "Not this", {}, {}, third = "Make it smaller", onThird = {})
                Notice(money, {})
                Shelf { Chip("What moves gold", {}); Chip("Japanese policy", {}); Chip("The world economy", {}) }
            }
        }
        val width = compose.onRoot().fetchSemanticsNode().boundsInRoot.width
        val texts = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).fetchSemanticsNodes()
        assertTrue(texts.isNotEmpty())
        texts.forEach { n -> assertTrue(n.boundsInRoot.right <= width + 0.5f, "a text is wider than the screen: ${n.boundsInRoot.right} > $width") }
    }
}
