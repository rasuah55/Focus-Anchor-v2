package dev.oneapp.core.notes

import dev.oneapp.core.model.NoteOrigin
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AnchorReaderTest {
    private val weekendSoup = """
{ "uid": "keep-1699999999000000", "origin": "keep",
  "path": "Google Keep/Recipes/Weekend soup.md",
  "text": "---\nid: \"202311150343\"\ntitle: \"Weekend soup\"\ntype: \"idea\"\nstatus: \"🌱 Seedling\"\ntags:\n  - \"source/google-keep\"\n  - \"area/life\"\ncreated: 2023-11-15T03:43:19\nupdated: 2023-11-16T10:00:00\nkeep_labels:\n  - \"Recipes\"\nkeep_color: \"TEAL\"\nkeep_pinned: true\nkeep_id: \"keep-1699999999000000\"\nkeep_file: \"Weekend soup.json\"\ntitle_source: \"keep\"\n---\nTry this on Sunday.\n\n- [x] buy lentils\n- [ ] buy lemons\n\n![[_attachments/keep/1699999999.abc.jpg]]\n",
  "sha": "0000000000000000000000000000000000000000", "base_sha": null,
  "dirty": false, "deleted": false, "updated_at": "2023-11-16T04:30:00.000Z",
  "fm": { "title": "Weekend soup", "tags": ["source/google-keep","area/life"] } }"""

    private fun backup(vault: String, notes: String = "[]") = """{"backup_version": 2, "exported_at": "2026-12-20T10:00:00.000Z", "vault_notes": [$vault], "notes": $notes}"""

    @Test fun inventedExampleGivesTitleTagsBoxesAndPhoto() {
        val notes = AnchorReader.notes(backup(weekendSoup))
        assertEquals(
            listOf(Incoming(key = "keep:1699999999000000", title = "Weekend soup",
                text = "Try this on Sunday.\n\n- [x] buy lentils\n- [ ] buy lemons",
                createdAt = 1699999999000, updatedAt = 1700109000000, tags = listOf("area/life", "Recipes"), summary = null,
                photos = listOf("1699999999.abc.jpg"), projectId = null, origin = NoteOrigin.KEEP)),
            notes)
        assertEquals(2, notes[0].text.lines().count { it.startsWith("- [") })
        assertEquals(1, notes[0].photos.size)
        assertEquals(listOf("area/life", "Recipes"), notes[0].tags)
    }

    @Test fun trashedAndArchivedKeepFlagsBecomeTags() {
        val record = weekendSoup.replace("keep_pinned: true", "keep_pinned: true\\nkeep_trashed: true\\nkeep_archived: true")
        assertEquals(listOf("area/life", "Recipes", "keep/trashed", "keep/archived"), AnchorReader.notes(backup(record))[0].tags)
    }

    @Test fun photoLinesOfAnyFolderNameTheirPhotosAndLeaveTheText() {
        val record = weekendSoup.replace("![[_attachments/keep/1699999999.abc.jpg]]", "![[_attachments/app/pic.png]]\\n![[_attachments/keep/second.jpg]]")
        val note = AnchorReader.notes(backup(record))[0]
        assertEquals(listOf("pic.png", "second.jpg"), note.photos)
        assertEquals("Try this on Sunday.\n\n- [x] buy lentils\n- [ ] buy lemons", note.text)
    }

    @Test fun hashIsShownAsHashAndNoLinkedNoteIsCopiedTwice() {
        val record = """{"uid": "app-7f", "origin": "app", "text": "---\ntitle: \"Plan\"\ncreated: 2023-11-15T03:43:19\nlegacy_note_id: \"n-1\"\n---\nIssue \\# 4 is open\n"}"""
        val old = """[
          {"id": "n-1", "title": "Plan", "body_md": "old copy", "note_type": "note", "created_at": "2023-01-02T03:04:05.000Z", "updated_at": "2023-01-03T03:04:05.000Z"},
          {"id": "n-2", "title": "Old", "body_md": "Old body", "note_type": "note", "project_id": "p-9", "created_at": "2023-01-02T03:04:05.000Z", "updated_at": "2023-01-03T03:04:05.000Z"}
        ]"""
        val notes = AnchorReader.notes(backup(record, old))
        assertEquals(listOf("fa:app-7f", "fa:n-2"), notes.map { it.key })
        assertEquals("Issue # 4 is open", notes[0].text)
        assertEquals(NoteOrigin.FOCUSANCHOR, notes[0].origin)
        assertEquals(Incoming(key = "fa:n-2", title = "Old", text = "Old body", createdAt = 1672628645000, updatedAt = 1672715045000,
            tags = emptyList(), summary = null, photos = emptyList(), projectId = "p-9", origin = NoteOrigin.FOCUSANCHOR), notes[1])
    }

    @Test fun aNoteWithoutDatesOrHeaderStillComesIn() {
        val bare = """{"uid": "path-ab", "origin": "vault", "text": "Just words\n", "updated_at": "2023-01-02T03:04:05.000Z"}"""
        val note = AnchorReader.notes(backup(bare)).single()
        assertEquals("Just words", note.text)
        assertEquals(1672628645000, note.createdAt)
    }

    @Test fun breadcrumbsAndOldNotesWithoutADateComeIn() {
        val old = """[
          {"id": "n-3", "title": "Breadcrumb · Book", "body_md": "14:05 — stopped at chapter two", "note_type": "breadcrumb", "project_id": "p-9",
           "created_at": "2023-01-02T03:04:05.000Z"},
          {"id": "n-5", "title": "Undated", "body_md": "y", "note_type": "note"}
        ]"""
        val notes = AnchorReader.notes(backup("", old))
        assertEquals(listOf("14:05 — stopped at chapter two", "y"), notes.map { it.text })
        assertEquals("p-9", notes[0].projectId)
        assertEquals(1672628645000, notes[0].createdAt)
        assertEquals(0, notes[1].createdAt)
    }

    @Test fun samplesAndDeletedRecordsAreSkipped() {
        val sample = weekendSoup.replace("\"deleted\": false", "\"deleted\": true")
        val old = """[
          {"id": "n-4", "title": "Sample", "body_md": "x", "note_type": "note", "sample": true, "created_at": "2023-01-02T03:04:05.000Z", "updated_at": "2023-01-02T03:04:05.000Z"}
        ]"""
        val demo = weekendSoup.replace("keep_pinned: true", "sample: true")
        assertTrue(AnchorReader.notes(backup("$sample, $demo", old)).isEmpty())
    }

    @Test fun onlyVersionTwoBackupsAndWorkingJsonGiveNotes() {
        assertTrue(AnchorReader.notes("""{"backup_version": 1, "vault_notes": []}""").isEmpty())
        assertTrue(AnchorReader.notes("""{"name": "other app"}""").isEmpty())
        assertTrue(AnchorReader.notes("{broken").isEmpty())
        assertTrue(AnchorReader.notes("").isEmpty())
    }

    @Test fun whatTheOldFieldsSayBeyondTheDefaultIsKeptForALastLine() {
        val record = """{"uid": "app-1", "origin": "app", "path": "Vault/Archived/Old.md",
          "text": "---\ntitle: \"Drip kit\"\ntype: \"reference\"\nstatus: \"🌳 Evergreen\"\naliases:\n  - \"Drip kit\"\n  - \"Watering\"\ndomain_id: \"d1\"\ntask_id: \"t1\"\n---\nAsk\n"}"""
        val json = """{"backup_version": 2, "domains": [{"id": "d1", "name": "Home"}], "tasks": [{"id": "t1", "title": "Water the herbs"}], "vault_notes": [$record]}"""
        val note = AnchorReader.notes(json).single()
        assertEquals("Was: reference · evergreen · Watering · Home · Water the herbs", note.was)
        assertEquals(listOf("Archived"), note.tags)
        assertEquals("Ask", note.text)
        assertEquals(null, AnchorReader.notes(backup(weekendSoup)).single().was)
    }
}
