package dev.oneapp.app.ui.parts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.PaddingValues
import dev.oneapp.app.ui.theme.Look

/**
 * One sentence, one reason, two buttons; the first one is filled in accent, the others are plain.
 * third is only for a task that keeps slipping. At most one on a screen.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun Question(
    text: String, why: String, yes: String, no: String, onYes: () -> Unit, onNo: () -> Unit,
    third: String? = null, onThird: () -> Unit = {}, modifier: Modifier = Modifier,
) {
    Column(
        modifier.testTag("question").fillMaxWidth().clip(RoundedCornerShape(Look.space.cardCorner)).background(Look.colors.surface).padding(Look.space.l),
        verticalArrangement = Arrangement.spacedBy(Look.space.s),
    ) {
        Text(text, style = Look.type.title, color = Look.colors.ink)
        Text(why, style = Look.type.caption, color = Look.colors.inkMuted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.m), verticalArrangement = Arrangement.spacedBy(Look.space.xs)) {
            MainButton(yes, onYes)
            Action(no, onNo)
            if (third != null) Action(third, onThird)
        }
    }
}

/** A plain choice that starts on the text's left edge, as in the drawings: no inner padding pushes it in. */
@Composable private fun Action(text: String, onTap: () -> Unit) = TextButton(
    onTap, Modifier.defaultMinSize(minHeight = Look.space.touch), contentPadding = PaddingValues(horizontal = 0.dp, vertical = Look.space.s),
) { Text(text, style = Look.type.label, color = Look.colors.accent) }
