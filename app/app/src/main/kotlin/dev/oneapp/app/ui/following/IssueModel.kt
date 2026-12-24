package dev.oneapp.app.ui.following

import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.oneapp.app.AppGraph
import dev.oneapp.core.AppClock
import dev.oneapp.core.dayOf
import dev.oneapp.core.model.Page
import dev.oneapp.core.model.Tables
import dev.oneapp.core.today
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.format.DateTimeFormatter
import java.util.Locale

/** A kept issue as its page: MailStep wrote the text as Markdown blocks with an empty line between them. */
fun issueState(page: Page, clock: AppClock): IssueState {
    val day = page.publishedAt?.let(clock::dayOf)
    val date = day?.format(DateTimeFormatter.ofPattern(if (day.year == clock.today().year) "d MMMM" else "d MMMM yyyy", Locale.ENGLISH))
    return IssueState(page.title.orEmpty(), page.author ?: page.site.orEmpty(), date.orEmpty(), issuePieces(page.text.orEmpty()))
}

private val IMAGE = Regex("""!\[((?:\\.|[^\]\\])*)\]\(([^)]*)\)""")
/** A bracket that belongs to the words is written with a backslash and starts no link. */
private val IMAGE_OR_LINK = Regex("""!\[((?:\\.|[^\]\\])*)\]\(([^)]*)\)|(?<!\\)\[((?:!\[(?:\\.|[^\]\\])*\]\([^)]*\)|\\.|[^\]\\])*)\]\(([^)]*)\)""")

private fun plain(md: String) = md.replace("\\[", "[").replace("\\]", "]")

private fun isWeb(url: String) = url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)

fun issuePieces(markdown: String): List<IssuePiece> = markdown.split("\n\n").flatMap { block ->
    when {
        block.isBlank() || block == "---" -> emptyList()
        block.startsWith("## ") -> pieces(block.removePrefix("## "), heading = true)
        block.startsWith("- ") -> pieces("• " + block.removePrefix("- "), heading = false)
        else -> pieces(block, heading = false)
    }
}

/** One block: its words with their links, then its pictures. A picture that is a link gets a line to open it. */
private fun pieces(md: String, heading: Boolean): List<IssuePiece> {
    val words = StringBuilder()
    val links = mutableListOf<InLink>()
    val after = mutableListOf<IssuePiece>()
    fun picture(alt: String, url: String) {
        if (isWeb(url)) after += IssuePiece.PictureSlot(plain(alt), url)
    }
    var from = 0
    for (m in IMAGE_OR_LINK.findAll(md)) {
        words.append(plain(md.substring(from, m.range.first)))
        from = m.range.last + 1
        val target = m.groups[4]?.value
        if (target == null) {
            picture(m.groupValues[1], m.groupValues[2])
            continue
        }
        val inside = m.groupValues[3]
        val images = IMAGE.findAll(inside).toList()
        images.forEach { picture(it.groupValues[1], it.groupValues[2]) }
        val text = plain(inside.replace(IMAGE, ""))
        if (text.isNotBlank()) {
            if (isWeb(target)) links += InLink(words.length, words.length + text.length, target)
            words.append(text)
        } else if (isWeb(target)) {
            after += IssuePiece.LinkLine(images.firstOrNull()?.groupValues?.get(1)?.let(::plain)?.ifBlank { null } ?: "Open link", target)
        }
    }
    words.append(plain(md.substring(from)))
    val text = words.toString()
    val first = when {
        text.isBlank() || text == "• " -> null
        heading -> IssuePiece.Heading(text)
        else -> IssuePiece.Paragraph(text, links)
    }
    return listOfNotNull(first) + after
}

/** state = null while it loads; issue = false when the page is no newsletter issue. */
data class IssueScreen(val issue: Boolean = true, val state: IssueState? = null)

class IssueModel(private val graph: AppGraph, pageId: String, private val openLink: (String) -> Unit = { openInBrowser(graph.context, it) }) : ViewModel() {
    private val _state = MutableStateFlow(IssueScreen())
    val state: StateFlow<IssueScreen> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val page = graph.store.get(Tables.page, pageId)?.takeIf { it.url.startsWith("mail:") }
            _state.value = IssueScreen(page != null, page?.let { issueState(it, graph.clock) })
        }
    }

    fun on(event: IssueEvent) {
        when (event) {
            is IssueEvent.OpenLink -> openLink(event.url)
            is IssueEvent.ShowPicture -> show(event.index)
        }
    }

    /** The only place a picture from a letter is fetched: my tap. */
    private fun show(index: Int) {
        val slot = _state.value.state?.parts?.getOrNull(index) as? IssuePiece.PictureSlot ?: return
        viewModelScope.launch {
            val done = try {
                val got = graph.http.get(slot.url)
                val image = if (got.ok) withContext(Dispatchers.Default) { decode(got.bytes) } else null
                slot.copy(image = image, note = if (image == null) "Couldn't read that picture." else null)
            } catch (e: IOException) {
                slot.copy(note = "Needs a connection")
            } catch (e: IllegalArgumentException) {
                slot.copy(note = "Couldn't read that picture.") // an address a letter wrote wrong
            }
            _state.update { s -> s.copy(state = s.state?.let { it.copy(parts = it.parts.toMutableList().apply { set(index, done) }) }) }
        }
    }

    /** Scaled down on the way in: a huge picture must not fill the phone's memory. */
    private fun decode(bytes: ByteArray): ImageBitmap? {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, size)
        var sample = 1
        while (size.outWidth / sample > WIDEST || size.outHeight / sample > WIDEST * 2) sample *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
    }

    private companion object { const val WIDEST = 1440 }
}

/** The screen of a kept issue; other() for a page that isn't one. */
@Composable fun IssueOf(graph: AppGraph, pageId: String, other: @Composable () -> Unit) {
    val model = viewModel<IssueModel>(key = "page:$pageId") { IssueModel(graph, pageId) }
    val screen by model.state.collectAsStateWithLifecycle()
    if (!screen.issue) other() else screen.state?.let { IssueView(it, model::on) }
}
