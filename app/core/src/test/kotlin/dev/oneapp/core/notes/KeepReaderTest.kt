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

    private val focusAnchor = """
{ "uid": "keep-1699999999000000", "origin": "keep",
  "path": "Google Keep/Recipes/Weekend soup.md",
  "text": "---\nid: \"202311150343\"\ntitle: \"Weekend soup\"\ntype: \"idea\"\nstatus: \"🌱 Seedling\"\ntags:\n  - \"source/google-keep\"\n  - \"area/life\"\ncreated: 2023-11-15T03:43:19\nupdated: 2023-11-16T10:00:00\nkeep_labels:\n  - \"Recipes\"\nkeep_color: \"TEAL\"\nkeep_pinned: true\nkeep_id: \"keep-1699999999000000\"\nkeep_file: \"Weekend soup.json\"\ntitle_source: \"keep\"\n---\nTry this on Sunday.\n\n- [x] buy lentils\n- [ ] buy lemons\n\n![[_attachments/keep/1699999999.abc.jpg]]\n",
  "sha": "0000000000000000000000000000000000000000", "base_sha": null,
  "dirty": false, "deleted": false, "updated_at": "2023-11-16T04:30:00.000Z",
  "fm": { "title": "Weekend soup", "tags": ["source/google-keep","area/life"] } }"""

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
                createdAt = 1797950000000, updatedAt = 1798003200000, tags = listOf("Travel"), summary = null, photos = emptyList(),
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
        val note = KeepReader.read(photo, "Shelf idea.json")!!
        assertEquals(listOf("IMG_20261201_101530.jpg"), KeepReader.place(note, files).photos)
        assertEquals(note.text, KeepReader.place(note, files).text)
    }

    @Test fun focusAnchorRecordKeepsItsTagsAndLabelsWithoutGoogleKeepTag() {
        assertEquals(
            Incoming(key = "keep:1699999999000000", title = "Weekend soup",
                text = "Try this on Sunday.\n\n- [x] buy lentils\n- [ ] buy lemons\n\n![[_attachments/keep/1699999999.abc.jpg]]",
                createdAt = 1699999999000, updatedAt = 1700109000000, tags = listOf("area/life", "Recipes"), summary = null,
                photos = listOf("1699999999.abc.jpg"), projectId = null, origin = NoteOrigin.KEEP),
            KeepReader.read(focusAnchor, "Weekend soup.json"))
    }

    @Test fun sameKeepNoteFromBothFilesHasTheSameKey() {
        assertEquals(KeepReader.read(focusAnchor, "x")!!.key, "keep:1699999999000000")
    }

    @Test fun focusAnchorNoteOfAnotherOriginKeepsItsOwnKey() {
        val app = focusAnchor.replace("\"uid\": \"keep-1699999999000000\", \"origin\": \"keep\"", "\"uid\": \"app-3f2c\", \"origin\": \"app\"")
        val note = KeepReader.read(app, "x")!!
        assertEquals("fa:app-3f2c", note.key)
        assertEquals(NoteOrigin.FOCUSANCHOR, note.origin)
    }

    @Test fun trashedAndArchivedNotesGetTheirTagsInBothReaders() {
        val trashed = """{"createdTimestampUsec": 1797900000000000, "userEditedTimestampUsec": 0, "textContent": "Old", "isTrashed": true, "isArchived": true, "labels": [{"name": "Travel"}]}"""
        assertEquals(listOf("Travel", "keep/trashed", "keep/archived"), KeepReader.read(trashed, "Old.json")!!.tags)
        assertEquals(1797900000000, KeepReader.read(trashed, "Old.json")!!.updatedAt)
        val fa = focusAnchor.replace("keep_pinned: true", "keep_pinned: true\\nkeep_trashed: true\\nkeep_archived: true")
        assertEquals(listOf("area/life", "Recipes", "keep/trashed", "keep/archived"), KeepReader.read(fa, "x")!!.tags)
    }

    @Test fun brokenOrForeignJsonGivesNull() {
        assertNull(KeepReader.read("", "x.json"))
        assertNull(KeepReader.read("{not json", "x.json"))
        assertNull(KeepReader.read("[1, 2]", "x.json"))
        assertNull(KeepReader.read("""{"name": "some other app", "rows": []}""", "x.json"))
        assertNull(KeepReader.read("""{"createdTimestampUsec": 0, "textContent": "x"}""", "x.json"))
        assertNull(KeepReader.read(focusAnchor.replace("---\\nid", "id"), "x"))
        assertNull(KeepReader.read(focusAnchor.replace("\"deleted\": false", "\"deleted\": true"), "x"))
    }

    @Test fun photoNotInTheZipIsNoted() {
        val note = KeepReader.read(photo, "Shelf idea.json")!!
        val placed = KeepReader.place(note, listOf("Other.jpg"))
        assertEquals(emptyList(), placed.photos)
        assertEquals(note.text + "\n[missing photo: IMG_20261201_101530.jpeg]", placed.text)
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

    @Test fun htmlBecomesMarkdown() {
        assertEquals(
            "Buy **milk**\n\nThen [this](https://x.example/a)\nnow",
            KeepReader.htmlToMarkdown("<p>Buy <b>milk</b></p><p>Then <a href=\"https://x.example/a\">this</a><br>now</p>"))
    }
}
