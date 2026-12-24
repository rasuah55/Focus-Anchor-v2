package dev.oneapp.app.ui.note

import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.oneapp.app.ui.parts.Age
import dev.oneapp.app.ui.parts.Empty
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.Sheet
import dev.oneapp.app.ui.theme.Look

/** Earlier wording of one note, newest first, from the last 30 days. Bring this back puts that text in and closes. */
@Composable fun EarlierSheet(items: List<EarlierItem>, on: (NoteEvent) -> Unit) {
    Sheet(onDismiss = { on(NoteEvent.ShowEarlier(false)) }) { EarlierContent(items, on) }
}

@Composable fun EarlierContent(items: List<EarlierItem>, on: (NoteEvent) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Look.space.m)) {
        Text("Earlier wording", Modifier.semantics { heading() }, style = Look.type.title, color = Look.colors.ink)
        if (items.isEmpty()) Empty("No earlier wording in the last 30 days.")
        items.forEach { item ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = Look.space.m)) {
                    Text(item.firstLine, style = Look.type.body, color = Look.colors.ink)
                    Age(item.muted)
                }
                PlainButton("Bring this back", { on(NoteEvent.BringBack(item.text)) })
            }
        }
    }
}
