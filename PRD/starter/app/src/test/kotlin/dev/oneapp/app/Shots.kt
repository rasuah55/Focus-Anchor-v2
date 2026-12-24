package dev.oneapp.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.captureRoboImage
import dev.oneapp.app.ui.theme.OneTheme

/** Draws a screen and leaves a picture in app/build/shots. Call it once per test. Look at the pictures: they show what tests can't. */
fun ComposeContentTestRule.shot(name: String, dark: Boolean = false, textSize: Float = 1f, content: @Composable () -> Unit) {
    setContent {
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, textSize)) { OneTheme(dark) { content() } }
    }
    onRoot().captureRoboImage("build/shots/$name.png")
}
