package dev.oneapp.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import dev.oneapp.app.ui.Route
import dev.oneapp.app.ui.Shell
import dev.oneapp.app.ui.parts.Question
import dev.oneapp.app.ui.theme.DarkLook
import dev.oneapp.app.ui.theme.LightLook
import dev.oneapp.app.ui.theme.LookColors
import dev.oneapp.app.ui.theme.OneTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.pow
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** S5.1 checks 1 and 4, and S1.4 check 1 (two questions on a screen fail). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class LookTest {
    @get:Rule val compose = createComposeRule()

    /** WCAG relative luminance and contrast ratio. */
    private fun luminance(c: Color): Double {
        fun channel(v: Float): Double = v.toDouble().let { if (it <= 0.03928) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * channel(c.red) + 0.7152 * channel(c.green) + 0.0722 * channel(c.blue)
    }

    private fun ratio(a: Color, b: Color): Double {
        val (hi, lo) = listOf(luminance(a), luminance(b)).sortedDescending()
        return (hi + 0.05) / (lo + 0.05)
    }

    private fun failuresOf(name: String, look: LookColors): List<String> {
        val backgrounds = listOf("bg" to look.bg, "surface" to look.surface, "surfaceAlt" to look.surfaceAlt)
        val texts = listOf("ink" to look.ink, "inkMuted" to look.inkMuted, "accent" to look.accent, "deadline" to look.deadline)
        val out = mutableListOf<String>()
        for ((bgName, bg) in backgrounds) {
            for ((textName, text) in texts) if (ratio(text, bg) < 4.5) out += "$name: $textName on $bgName is ${"%.2f".format(ratio(text, bg))}, needs 4.5"
            if (ratio(look.outline, bg) < 3.0) out += "$name: outline on $bgName is ${"%.2f".format(ratio(look.outline, bg))}, needs 3"
        }
        return out
    }

    @Test fun textAndLinesReachTheContrastInBothThemes() {
        val failures = failuresOf("light", LightLook) + failuresOf("dark", DarkLook)
        assertTrue(failures.isEmpty(), failures.joinToString("\n"))
    }

    @Test fun placesAndBoxSitInTheLowestQuarter() {
        compose.setContent {
            OneTheme { Shell(Route.Today, go = {}, box = { Text("Add, find or ask anything") }, content = { Text("This comes later.") } ) }
        }
        val height = compose.onRoot().fetchSemanticsNode().boundsInRoot.height
        val lowestQuarter = height * 0.75f
        val box = compose.onNodeWithText("Add, find or ask anything").fetchSemanticsNode().boundsInRoot.top
        val places = compose.onNodeWithText("Projects").fetchSemanticsNode().boundsInRoot.top
        assertTrue(box >= lowestQuarter, "the Box starts at $box px; the lowest quarter starts at $lowestQuarter px")
        assertTrue(places >= lowestQuarter, "the places start at $places px; the lowest quarter starts at $lowestQuarter px")
    }

    @Test fun twoQuestionsOnOneScreenFail() {
        compose.setContent {
            OneTheme {
                Column(Modifier.padding(20.dp)) {
                    Question("Two links are waiting for a yes", "A tool that sorts photos by day", "Yes to all", "Not this", {}, {})
                    Question("Order paper?", "Next in Photo book", "Start", "Something else", {}, {})
                }
            }
        }
        val failure = assertFailsWith<AssertionError> { compose.checkRules() }
        assertTrue(failure.message.orEmpty().contains("2 questions"), failure.message)
    }

    @Test fun oneQuestionOnAScreenPasses() {
        compose.setContent { OneTheme { Question("Two links are waiting for a yes", "A tool that sorts photos by day", "Yes to all", "Not this", {}, {}) } }
        compose.checkRules()
    }
}
