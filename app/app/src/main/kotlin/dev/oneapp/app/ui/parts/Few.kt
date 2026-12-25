package dev.oneapp.app.ui.parts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

/** At most [most] of a list, the rest behind "N more" (05-rules: nothing piles up). */
@Composable fun <T> Few(items: List<T>, most: Int = 3, item: @Composable (T) -> Unit) {
    var all by rememberSaveable { mutableStateOf(false) }
    (if (all) items else items.take(most)).forEach { item(it) }
    if (!all && items.size > most) Line("${items.size - most} more", { all = true }, leads = false)
}
