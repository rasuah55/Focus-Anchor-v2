package dev.oneapp.core.sync

import dev.oneapp.core.model.Kind
import dev.oneapp.core.model.Link
import dev.oneapp.core.model.LinkRole
import dev.oneapp.core.model.Note
import dev.oneapp.core.model.Page
import org.junit.Test
import java.time.ZoneId
import kotlin.test.assertEquals

class NotePageFilesTest {
    private fun page(id: String, url: String, title: String?, text: String?) = Page(id = id, url = url, canonicalUrl = url, title = title, text = text)
    private fun link(id: String, to: String) = Link(id = id, fromKind = Kind.NOTE, fromId = "n", toKind = Kind.PAGE, toId = to, role = LinkRole.HAS_PAGE, createdAt = 0)

    // RO-N1, check 6
    @Test fun aNoteFileEndsWithItsSavedPagesInTheOrderOfTheText() {
        val note = Note(id = "n", text = "https://b.example/pots then https://a.example/kiln", createdAt = 0, updatedAt = 0)
        val book = Book(listOf(note), emptyList(), listOf(link("l1", "a"), link("l2", "b")), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(),
            listOf(page("a", "https://a.example/kiln", null, null), page("b", "https://b.example/pots", "Clay pots", "Frost cracks wet clay."),
                page("c", "https://c.example", "Not mine", "x")))
        val file = Readable.noteFile(note, book, ZoneId.of("Asia/Kolkata"))
        assertEquals(
            "https://b.example/pots then https://a.example/kiln\n\n## Saved page: Clay pots\nhttps://b.example/pots\n\nFrost cracks wet clay." +
                "\n\n## Saved page: a.example\nhttps://a.example/kiln\n",
            file.substringAfter("---\n\n"),
        )
    }
}
