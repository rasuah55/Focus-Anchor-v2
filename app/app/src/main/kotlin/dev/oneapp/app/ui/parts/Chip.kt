package dev.oneapp.app.ui.parts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.oneapp.app.ui.theme.Look

/**
 * A small choice, already filled in. Tap it to change. selected = the one in use: bold, with a thin line round it.
 * It is drawn smaller than what can be tapped, so rows of chips need no space of their own between them.
 */
@Composable fun Chip(text: String, onTap: () -> Unit, modifier: Modifier = Modifier, selected: Boolean = false) {
    val shape = RoundedCornerShape(Look.space.chipCorner)
    val chosen = selected
    val taps = remember { MutableInteractionSource() }
    Box(
        modifier.defaultMinSize(minWidth = Look.space.touch, minHeight = Look.space.touch)
            .clickable(taps, indication = null, role = Role.Button, onClick = onTap)
            .semantics { this.selected = chosen }.padding(vertical = Look.space.xs),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text,
            Modifier.clip(shape).indication(taps, ripple()).background(Look.colors.surfaceAlt)
                .border(1.dp, if (chosen) Look.colors.ink else Look.colors.surfaceAlt, shape)
                .padding(horizontal = Look.space.m, vertical = Look.space.s),
            style = if (chosen) Look.type.chip.copy(fontWeight = FontWeight.SemiBold) else Look.type.chip, color = Look.colors.ink,
        )
    }
}
