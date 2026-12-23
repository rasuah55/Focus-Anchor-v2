package dev.oneapp.app.ui.parts

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import dev.oneapp.app.ui.theme.Look

/**
 * Slides up from the bottom to at most 90% of the screen. One question or one group of settings.
 * Swiping it away, or Back, means "not now" and changes nothing: onDismiss does nothing but close.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun Sheet(onDismiss: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val tallest = LocalConfiguration.current.screenHeightDp.dp * 0.9f
    val density = LocalDensity.current
    val corners = RoundedCornerShape(topStart = Look.space.sheetCorner, topEnd = Look.space.sheetCorner)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
        // Opens at its full height: a half-open sheet would hide its buttons.
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = corners,
        containerColor = Look.colors.surface,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        // A sheet is a window of its own. It takes the text size from the screen under it, so pictures at 200% show large text here too.
        CompositionLocalProvider(LocalDensity provides density) {
            Column(
                // The limit is on what is inside: on the sheet itself it would lift it off the bottom edge. 48 dp is the drag handle.
                Modifier.fillMaxWidth().heightIn(max = tallest - 48.dp).verticalScroll(rememberScrollState()).padding(horizontal = Look.space.side).padding(bottom = Look.space.xl),
                content = content,
            )
        }
    }
}
