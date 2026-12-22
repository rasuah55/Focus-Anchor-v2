package dev.oneapp.app.ui.parts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import dev.oneapp.app.ui.theme.Look

/** One muted line on Today. A tap opens the matching part of Log and status; the arrow at the end is muted, it only shows that. */
@Composable fun Notice(text: String, onTap: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().heightIn(min = Look.space.touch).clickable(role = Role.Button, onClick = onTap).padding(vertical = Look.space.s),
        horizontalArrangement = Arrangement.spacedBy(Look.space.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, Modifier.weight(1f), style = Look.type.body, color = Look.colors.inkMuted)
        Text("›", Modifier.clearAndSetSemantics {}, style = Look.type.label, color = Look.colors.inkMuted)
    }
}
