package dev.oneapp.core.notes

import dev.oneapp.core.model.NoteOrigin
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class KeepReaderTest {
    private val plain = """
{
  "color": "DEFAULT",
  "isArchived": false,
  "isTrashed": false,
  "isPinned": false,
  "textContent": "Call the plumber on Monday about the kitchen tap.",
  "title": "Plumber",
  "userEditedTimestampUsec": 1797916800000000,
  "createdTimestampUsec": 1797900000000000
}"""

    private val checklist = """
{
  "color": "YELLOW",
  "isArchived": false,
  "isTrashed": false,
  "isPinned": true,
  "title": "Packing list",
  "listContent": [
    {"text": "Passport", "isChecked": true},
    {"text": "Charger", "isChecked": false},
    {"text": "Umbrella", "isChecked": false}
  ],
  "labels": [{"name": "Travel"}],
  "userEditedTimestampUsec": 1798003200000000,
  "createdTimestampUsec": 1797950000000000
}"""

    private val photo = """
{
  "color": "DEFAULT",
  "isArchived": false,
  "isTrashed": false,
  "isPinned": false,
  "title": "Shelf idea",
  "textContent": "Use this bracket for the hall shelf.",
  "attachments": [
    {"filePath": "IMG_20261201_101530.jpeg", "mimetype": "image/jpeg"}
  ],
  "annotations": [
    {
      "url": "https://example.com/bracket",
      "title": "Wall bracket",
      "description": "Steel, 30 cm",
      "source": "example.com"
    }
  ],
  "userEditedTimestampUsec": 1798089600000000,
  "createdTimestampUsec": 1798060000000000
}"""

    @Test fun plainKeepNoteIsReadWordForWord() {
        assertEquals(
            Incoming(key = "keep:1797900000000000", title = "Plumber", text = "Call the plumber on Monday about the kitchen tap.",
                createdAt = 1797900000000, updatedAt = 1797916800000, tags = emptyList(), summary = null, photos = emptyList(),
                projectId = null, origin = NoteOrigin.KEEP),
            KeepReader.read(plain, "Plumber.json"))
    }

    @Test fun checklistNoteGetsBoxesAndItsLabelAsTag() {
        assertEquals(
            Incoming(key = "keep:1797950000000000", title = "Packing list", text = "- [x] Passport\n- [ ] Charger\n- [ ] Umbrella",
                createdAt = 1797950000000, updatedAt = 1798003200000, tags = listOf("Travel", "keep/pinned"), summary = null, photos = emptyList(),
                projectId = null, origin = NoteOrigin.KEEP),
            KeepReader.read(checklist, "Packing list.json"))
    }

    @Test fun photoAndLinkNoteKeepsTheLinkAtTheEnd() {
        assertEquals(
            Incoming(key = "keep:1798060000000000", title = "Shelf idea",
                text = "Use this bracket for the hall shelf.\n\n## Links\n- [Wall bracket](https://example.com/bracket) — Steel, 30 cm",
                createdAt = 1798060000000, updatedAt = 1798089600000, tags = emptyList(), summary = null,
                photos = listOf("IMG_20261201_101530.jpeg"), projectId = null, origin = NoteOrigin.KEEP),
            KeepReader.read(photo, "Shelf idea.json"))
    }

    @Test fun jpegInTheJsonMatchesJpgInTheZip() {
        val files = listOf("IMG_20261201_101530.jpg", "other.png")
        assertEquals("IMG_20261201_101530.jpg", KeepReader.match("IMG_20261201_101530.jpeg", files))
    }

    @Test fun trashedAndArchivedNotesGetTheirTagsInBothReaders() {
        val trashed = """{"createdTimestampUsec": 1797900000000000, "userEditedTimestampUsec": 0, "textContent": "Old", "isTrashed": true, "isArchived": true, "labels": [{"name": "Travel"}]}"""
        assertEquals(listOf("Travel", "keep/trashed", "keep/archived"), KeepReader.read(trashed, "Old.json")!!.tags)
        assertEquals(1797900000000, KeepReader.read(trashed, "Old.json")!!.updatedAt)
    }

    @Test fun brokenOrForeignJsonGivesNull() {
        assertNull(KeepReader.read("", "x.json"))
        assertNull(KeepReader.read("{not json", "x.json"))
        assertNull(KeepReader.read("[1, 2]", "x.json"))
        assertNull(KeepReader.read("""{"name": "some other app", "rows": []}""", "x.json"))
        assertNull(KeepReader.read("""{"createdTimestampUsec": 0, "textContent": "x"}""", "x.json"))
    }

    @Test fun matchGoesStepByStepAndNeverGuesses() {
        assertEquals("a/IMG.jpg", KeepReader.match("a/IMG.jpg", listOf("b/IMG.jpg", "a/IMG.jpg")))
        assertEquals("img.JPG", KeepReader.match("IMG.jpg", listOf("img.JPG")))
        assertNull(KeepReader.match("a.gif", listOf("a.jpg", "a.png")))
        assertEquals("IMG_20261201_101530_edited.jpg", KeepReader.match("IMG_20261201_101530.jpg", listOf("IMG_20261201_101530_edited.jpg")))
        assertEquals("photo (1).jpg", KeepReader.match("photo.jpg", listOf("photo (1).jpg")))
        assertEquals("photo-2.jpg", KeepReader.match("photo.jpg", listOf("photo-2.jpg", "unrelated.png")))
        assertNull(KeepReader.match("photo.jpg", listOf("photo.png.txt")))
    }

    @Test fun htmlIsPreferredAndBecomesMarkdown() {
        val html = """{"createdTimestampUsec": 1797900000000000, "textContent": "plain", "textContentHtml": "<p>Buy <b>milk</b></p><p>Then <a href=\"https://x.example/a\">this</a><br>now</p>"}"""
        assertEquals("Buy **milk**\n\nThen [this](https://x.example/a)\nnow", KeepReader.read(html, "x.json")!!.text)
    }

    @Test fun aNoteWithoutATitleHasNone() {
        assertNull(KeepReader.read("""{"createdTimestampUsec": 1797900000000000, "title": "", "textContent": "x"}""", "2026-12-20T10_00_00.json")!!.title)
    }

    @Test fun aLinkAlreadyInTheTextIsNotRepeated() {
        val json = """{"createdTimestampUsec": 1797900000000000, "textContent": "See https://a.example/p", "annotations": [{"url": "https://a.example/p"}]}"""
        assertEquals("See https://a.example/p", KeepReader.read(json, "x.json")!!.text)
    }
}
