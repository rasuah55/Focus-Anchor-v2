package dev.oneapp.app.ui.parts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.oneapp.app.ui.theme.Look

/** A small choice, already filled in. Tap it to change. selected = the one in use: a thin line round it, on the page colour. */
@Composable fun Chip(text: String, onTap: () -> Unit, modifier: Modifier = Modifier, selected: Boolean = false) {
    val shape = RoundedCornerShape(Look.space.chipCorner)
    val chosen = selected
    Box(
        modifier.defaultMinSize(minHeight = Look.space.touch).clip(shape)
            .background(if (chosen) Look.colors.bg else Look.colors.surfaceAlt)
            .then(if (chosen) Modifier.border(1.dp, Look.colors.ink, shape) else Modifier)
            .clickable(role = Role.Button, onClick = onTap)
            .semantics { this.selected = chosen }
            .padding(horizontal = Look.space.l, vertical = Look.space.s),
        contentAlignment = Alignment.CenterStart,
    ) { Text(text, style = Look.type.body, color = Look.colors.ink) }
}
