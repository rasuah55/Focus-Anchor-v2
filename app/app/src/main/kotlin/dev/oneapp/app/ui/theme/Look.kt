package dev.oneapp.app.ui.theme

import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Every colour, text style and space in the app (07-screens.md, "Look"). Screens never write a number or a colour of their own. */
@Immutable data class LookColors(
    val bg: Color, val surface: Color, val surfaceAlt: Color, val ink: Color, val inkMuted: Color,
    val accent: Color, val onAccent: Color,     // "tap here", and nothing else
    val deadline: Color,                        // a real deadline 3 days away or less, always with words
    val outline: Color, val divider: Color)

val LightLook = LookColors(Color(0xFFFAF8F4), Color(0xFFFFFFFF), Color(0xFFF1EEE7), Color(0xFF1F1D1A), Color(0xFF5C5850), Color(0xFF1F5FAD), Color(0xFFFFFFFF), Color(0xFFB3261E), Color(0xFF878278), Color(0xFFE4E0D8))
val DarkLook = LookColors(Color(0xFF141311), Color(0xFF1D1C19), Color(0xFF282622), Color(0xFFE6E2DA), Color(0xFFADA89E), Color(0xFF8AB8F0), Color(0xFF0B2545), Color(0xFFFF9C91), Color(0xFF7D786F), Color(0xFF34322D))

object LookType {
    val display = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold, fontSize = 26.sp, lineHeight = 34.sp)
    val title = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 28.sp)
    val reading = TextStyle(fontFamily = FontFamily.Serif, fontSize = 18.sp, lineHeight = 28.sp)
    val body = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 16.sp, lineHeight = 24.sp)
    val label = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp)
    val chip = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 14.sp, lineHeight = 20.sp)
    val caption = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 13.sp, lineHeight = 18.sp)
}

object LookSpace {
    val xs = 4.dp; val s = 8.dp; val m = 12.dp; val l = 16.dp; val xl = 24.dp; val section = 32.dp; val xxl = 48.dp
    val side = 20.dp; val touch = 48.dp; val row = 56.dp
    val chipCorner = 8.dp; val cardCorner = 16.dp; val sheetCorner = 28.dp
}

private val LocalColors = staticCompositionLocalOf { LightLook }
private val LocalMotion = staticCompositionLocalOf { true }

object Look {
    val colors: LookColors @Composable get() = LocalColors.current
    /** False when animations are switched off in the phone. Then nothing moves. */
    val motion: Boolean @Composable get() = LocalMotion.current
    val type = LookType
    val space = LookSpace
}

/** Goes around everything on screen, in the app and in tests. */
@Composable fun OneTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val colors = if (dark) DarkLook else LightLook
    val resolver = LocalContext.current.contentResolver
    val motion = remember { Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f }
    CompositionLocalProvider(LocalColors provides colors, LocalMotion provides motion) {
        MaterialTheme(colorScheme = colors.toMaterial(dark), typography = Typography(bodyLarge = LookType.body, bodyMedium = LookType.body, titleLarge = LookType.title, labelLarge = LookType.label), content = content)
    }
}

/** Material's own parts follow the same colours. Its red for errors is plain ink: red belongs to deadlines. */
private fun LookColors.toMaterial(dark: Boolean): ColorScheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
    primary = accent, onPrimary = onAccent, background = bg, onBackground = ink, surface = surface, onSurface = ink, surfaceVariant = surfaceAlt, onSurfaceVariant = inkMuted,
    surfaceContainerLowest = surface, surfaceContainerLow = surface, surfaceContainer = surface, surfaceContainerHigh = surfaceAlt, surfaceContainerHighest = surfaceAlt, secondaryContainer = surfaceAlt, onSecondaryContainer = ink,
    outline = outline, outlineVariant = divider, error = ink, onError = bg, errorContainer = surfaceAlt, onErrorContainer = ink)
