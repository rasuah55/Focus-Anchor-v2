package dev.oneapp.app.ui.note

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import coil3.compose.AsyncImage
import dev.oneapp.app.ui.parts.PlainButton
import dev.oneapp.app.ui.parts.ShareOut
import dev.oneapp.app.ui.theme.Look
import java.io.File

/** One photo of a note over the whole screen (N1.1): black ground, the whole picture. A swipe goes to the next, Back closes. */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun PhotoViewer(photos: List<PhotoView>, start: Int, sensitive: Boolean, onPage: (Int) -> Unit, onRemove: (String) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val pager = rememberPagerState(initialPage = start.coerceIn(0, photos.lastIndex)) { photos.size }
    var zoomed by remember { mutableStateOf(false) }
    var sharing by rememberSaveable { mutableStateOf(false) }
    val at = pager.currentPage.coerceIn(0, photos.lastIndex)
    val photo = photos[at]
    BackHandler(onBack = onClose)
    LaunchedEffect(pager.currentPage) { onPage(pager.currentPage) }
    // Takes every tap, so that nothing of the note under it is touched.
    Column(Modifier.fillMaxSize().background(Color.Black).clickable(remember { MutableInteractionSource() }, indication = null) {}) {
        Text("${at + 1} of ${photos.size}", Modifier.align(Alignment.CenterHorizontally).padding(Look.space.m), style = Look.type.label, color = Color.White)
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth().clipToBounds(), userScrollEnabled = !zoomed) { i ->
            val words = photos[i].words?.let { ". " + it.trim().split(Regex("\\s+")).take(HEARD_WORDS).joinToString(" ") }.orEmpty()
            Zoomable(photos[i].file, "Photo ${i + 1} of ${photos.size}$words", current = i == pager.currentPage) { zoomed = it }
        }
        FlowRow(Modifier.fillMaxWidth().background(Look.colors.bg).padding(horizontal = Look.space.side), horizontalArrangement = Arrangement.spacedBy(Look.space.m)) {
            PlainButton("Share", { sharing = true })
            photo.words?.let { words -> PlainButton("Copy the words", { copy(context, words) }) }
            PlainButton("Remove", { onRemove(photo.id) })
            PlainButton("Close", onClose)
        }
    }
    if (sharing) ShareOut(sensitive, { sharePhoto(it, photo.file) }) { sharing = false }
}

/** Two fingers or a double tap make the picture bigger; one finger then moves it, else it swipes on. */
@Composable private fun Zoomable(file: File, heard: String, current: Boolean, onZoomed: (Boolean) -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    fun set(next: Float, moved: Offset, width: Int, height: Int) {
        scale = next.coerceIn(1f, MOST)
        val x = width * (scale - 1) / 2
        val y = height * (scale - 1) / 2
        offset = Offset(moved.x.coerceIn(-x, x), moved.y.coerceIn(-y, y))
    }
    LaunchedEffect(current, scale > 1f) {
        if (!current) { scale = 1f; offset = Offset.Zero } else onZoomed(scale > 1f)
    }
    AsyncImage(file, heard, Modifier.fillMaxSize()
        .pointerInput(Unit) { detectTapGestures(onDoubleTap = { set(if (scale > 1f) 1f else TWICE, Offset.Zero, size.width, size.height) }) }
        .pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                do {
                    val event = awaitPointerEvent()
                    if (event.changes.size > 1 || scale > 1f) {
                        set(scale * event.calculateZoom(), offset + event.calculatePan(), size.width, size.height)
                        if (event.calculateZoom() != 1f || event.calculatePan() != Offset.Zero) event.changes.forEach { it.consume() }
                    }
                } while (event.changes.any { it.pressed })
            }
        }
        .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y), contentScale = ContentScale.Fit)
}

private fun copy(context: Context, words: String) =
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Words in a photo", words))

/** The one file, through our own provider, readable by the app I pick and for this once. */
fun sharePhoto(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.share", file)
    val send = Intent(Intent.ACTION_SEND).setType("image/*").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri("", uri)
    context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
}

private const val TWICE = 2.5f
private const val MOST = 5f
private const val HEARD_WORDS = 12
