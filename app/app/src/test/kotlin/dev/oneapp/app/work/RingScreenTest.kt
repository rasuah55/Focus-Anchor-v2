package dev.oneapp.app.work

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.oneapp.app.checkRules
import dev.oneapp.app.notify.Press
import dev.oneapp.app.shot
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xhdpi")
class RingScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun showsTheLabelAndBothButtons() {
        val pressed = mutableListOf<Press>()
        compose.shot("ringing") { Ringing(RingState("t", "Call the printer", "Reminder")) { pressed += it } }
        compose.checkRules()
        compose.onNodeWithText("Call the printer").assertExists()
        compose.onNodeWithText("Stop").performClick()
        compose.onNodeWithText("5 more minutes").performClick()
        assertEquals(listOf(Press.STOP, Press.FIVE_MORE), pressed)
    }

    @Test fun atTwiceTheTextSize() {
        compose.shot("ringing-200", dark = true, textSize = 2f) { Ringing(RingState("t", "Call the printer about the poster", "Time's up")) {} }
        compose.checkRules()
    }
}
