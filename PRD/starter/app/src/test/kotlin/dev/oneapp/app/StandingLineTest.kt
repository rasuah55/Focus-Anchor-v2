package dev.oneapp.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")
class StandingLineTest {
    @get:Rule val compose = createComposeRule()

    @Test fun showsTheLine() {
        compose.setContent { MaterialTheme { StandingLine("Nothing urgent.") } }
        compose.onNodeWithText("Nothing urgent.").assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/shots/standing-line.png")
    }
}
