# Gaps: notes

Paths: app/ = app/app/src/main/kotlin/dev/oneapp/app, data/ = app/data/src/main/kotlin/dev/oneapp/data, core/ = app/core/src/main/kotlin/dev/oneapp/core.

### 1. A web address in a note can't be opened
Kind: broken       Size: S       Sure: shown in the code
Words: "I share an article to the app... It keeps the link and the text"; N1.6 "Reading view shows ... links"
Now: only "[words](url)" becomes a link (core/notes/Markdown.kt:33, 44-47). A shared link is saved as "title, new line, https://..." (app/ui/share/ShareModel.kt, noteText), so it shows as plain words and a tap opens the editor (app/ui/note/Editor.kt:69). "Saved page" has no address and no button either (app/ui/note/NoteScreen.kt:114-122; PageLine has no url, data/query/NoteQueries.kt:75).
Should: bare http(s) addresses are tappable in the reading view, and "Saved page" has a button "Open the page".

### 2. A photo in a note can't be looked at
Kind: missing       Size: M       Sure: shown in the code
Words: "Text, links and photos all go in."
Now: photos are 120 dp squares, cropped, with no tap (app/ui/note/NoteScreen.kt:110). A screenshot or a page of print can't be read anywhere in the app, and can't be passed on (Share sends words only).
Should: a tap shows the whole photo full screen, with zoom, swiping between the note's photos, and "Share".

### 3. Old notes never get filed into a project or topic made later
Kind: weak       Size: M       Sure: shown in the code
Words: "Old notes come back when they help: in a search, inside a project they belong to..."
Now: Keep notes arrive before any project exists (projects wait for a yes, data/work/Importer.kt:62-67) and are filed once. The only second look takes notes under 90 days old (data/work/FileJob.kt:110-118, by createdAt). So a project "Balcony" made today never shows 40 Keep notes about balconies; 3,000 notes stay "Not filed".
Should: when a project or topic is made (and once after an import's projects and topics are in), look through all unfiled notes by rules and ask once: "12 older notes may belong to Balcony." with "File them here", "Look first", "No". One undo for all.

### 4. A shared article is filed without its title or text
Kind: weak       Size: M       Sure: shown in the code
Words: "It keeps the link and the text, files it under the right project, and shows where it went."
Now: the share sheet and the filing job read only note.text and its addresses (app/ui/share/ShareModel.kt:252-254; data/work/FileJob.kt:53, 160). The page is fetched separately (data/work/PageJob.kt) and nothing files again afterwards. An article shared as a bare link ends "Not filed".
Should: when a page's text arrives for a note that is still UNSURE or NOWHERE and not filed by me, file it again with the page's title and first paragraphs (marked as outside text for AI).

### 5. Saved links show as raw addresses in every list
Kind: weak       Size: S       Sure: shown in the code
Words: "A link keeps the page's title and text"; "Simple enough to keep using"
Now: a row's line is the note's own title or first line (app/ui/notes/NotesModel.kt:118; the query never joins page, data/query/NoteQueries.kt:108-117). The page title, once fetched, is seen only inside the folded "Saved page". A list of shares reads "https://www...".
Should: where the first line is only an address, lists (Notes, project Notes) and the note use the saved page's title, with the site in the muted line.

### 6. Binned and archived Keep notes stand among the live ones
Kind: broken       Size: M       Sure: shown in the code
Words: "My notes... all in one place"; importing Keep notes
Now: they get the tags "keep/trashed" / "keep/archived" (core/notes/KeepReader.kt:96) and nothing reads these tags: the list (data/query/NoteQueries.kt:93-117), search, AI answers and post ideas treat a thrown-away note like any other.
Should: trashed ones go into Deleted (30 days to take back; the report says "41 notes you had thrown away in Keep are in Deleted"). Archived ones are left out of Notes by default and shown by a chip "Archived", still found by search. (PRD "Decided here" keeps both as tagged; its tag is invisible.)

### 7. My Keep labels and tags are never shown
Kind: missing       Size: M       Sure: shown in the code
Words: "Tags that are already there are kept, not worked out again."
Now: note.tags is filled by the import and used only by the search text (core/search/SearchText.kt:7) and the download. No row or note screen shows them, and Notes filters offer only topic, project, kind, date (core/digest/Filters.kt:40).
Should: a note shows its labels; a filter "Label" lists them (without the internal keep/ ones).

### 8. Nothing can be done to several notes at once
Kind: missing       Size: M       Sure: shown in the code
Words: "bringing in my Google Keep notes"; "Very little input"
Now: a tap opens one note; there is no selecting (app/ui/notes/NotesScreen.kt, NotesEvent in NotesModel.kt). Marking 30 private Keep notes sensitive is 30 rounds of open, More, switch, back. "Not sure where" holds every unfiled import.
Should: a long press selects, search and filters narrow first, "Select all", then "File under", "Sensitive", "Delete", one Undo. (comforts.md put this off "until the app is in use"; 3,000 imported notes make it day one.)

### 9. A note's saved page can show "try:1"
Kind: broken       Size: S       Sure: shown in the code
Words: "Couldn't read that page. The link is saved."
Now: PageJob keeps its retry count in page.why as "try:N" (data/work/PageJob.kt:75); the note screen prints why as it is (NoteQueries.kt:75 -> NoteModel.kt:298 -> NoteScreen.kt:117). While waiting offline, or behind a paywall, the section opens empty.
Should: "Not read yet. I'll try again." / "Only part of this page can be read." Never the counter. After FAILED a button "Try again".

### 10. A link added by editing a note, or typed on the share sheet, saves no page
Kind: broken       Size: S       Sure: shown in the code
Words: "A link keeps the page's title and text, so it can still be found and read if the page disappears."
Now: page rows are made only by AddNote (data/action/NoteActions.kt:43). EditNote writes the text alone (54-59), and the share sheet's line is saved by EditNote (ShareModel.saveLine).
Should: EditNote adds a page row and link for every new address (and drops the link of a removed one).

### 11. A note with several links shows only one saved page
Kind: weak       Size: S       Sure: shown in the code
Words: "A link keeps the page's title and text"
Now: up to 5 pages are fetched per note (NoteActions.kt:43), the screen asks for one, "ORDER BY p.id LIMIT 1", which is a random one (NoteQueries.kt:75-77). Keep notes of link collections show one.
Should: one folded section per page, titled by the page's title, in the order of the text.

### 12. Editing starts at the top, and the format buttons sit below the whole text
Kind: weak       Size: S       Sure: shown in the code
Words: "I can edit a note whenever I like."; N1.6 "Above the keyboard: Bold, Italic..."
Now: the editor's cursor starts at 0 wherever I tapped (TextFieldValue(text), app/ui/note/Editor.kt:77). The five buttons are a row after the text inside the scrolling column (87-97), so on a long note they are off screen.
Should: the cursor goes where I tapped (at least to the end), and the buttons stay pinned above the keyboard.

### 13. A list doesn't go on when I press Enter
Kind: weak       Size: S       Sure: shown in the code
Words: "Simple formatting, lists and checkboxes are kept, including the ones from Google Keep."
Now: the editor passes typed text through (Editor.kt:88). Each new line of a shopping list from Keep needs "Checkbox" again, and the raw "- [ ]" shows.
Should: Enter after a list or checkbox line starts the next one; Enter on an empty one ends the list.

### 14. No photo can be added to, or removed from, a note that exists
Kind: missing       Size: M       Sure: shown in the code
Words: "I can edit a note whenever I like."
Now: photos come in only with AddNote (NoteActions.kt:42) or an import; the note screen and its More sheet have no photo event (NoteEvent, NoteModel.kt; MoreContent in FilingSheet.kt). A wrong or private photo stays unless the whole note goes.
Should: More has "Add a photo"; the full-screen photo (entry 2) has "Remove", with Undo.

### 15. The box shows 50 finds at most and doesn't say there are more
Kind: weak       Size: S       Sure: shown in the code
Words: "Old notes come back when they help: in a search"
Now: ranked, then cut (data/query/SearchBook.kt:26); FoundList has no "more" and no count. Among 3,000 notes a common word hides most matches.
Should: a last row "Show more" (and "50 of 212" beside it).

### 16. Pinned Keep notes lose their pin
Kind: missing       Size: S       Sure: shown in the code
Words: bringing in my Google Keep notes
Now: isPinned is never read (core/notes/KeepReader.kt:93-101) and the app has no pin. The few notes I kept on top are lost among 3,000.
Should: at least keep a label "Pinned" that the label filter (entry 7) finds; better, "Pin" in More and pinned notes above the newest.

### 17. Nothing says that Keep reminders don't come over
Kind: missing       Size: S       Sure: likely
Words: "lists any that didn't" arrive
Now: the Takeout note has no reminder field as read (PRD/research/keep-takeout.md 2), and the report names only notes and photos (app/ui/bringin/ImportScreen.kt:102). I would expect a reminder to ring and it never does.
Should: one line after a Keep import: "Reminders don't come from Keep. Set the ones you still need with Check back on the note."

### 18. From a note I can't get to its project
Kind: hard to find       Size: S       Sure: shown in the code
Words: "shows where it went"
Now: a tap on the project chip opens "Where does this belong?" (app/ui/note/NoteScreen.kt:98); nothing on the note opens the project or topic.
Should: the filing sheet, or the chip's long press, has "Open Photo book"; better, tap opens and a small "Change" files.

### 19. The downloaded and backup text files leave out the saved pages
Kind: weak       Size: S       Sure: shown in the code
Words: "They come out as ordinary text files"; "can still be found and read if the page disappears"
Now: a note's .md holds its text and photos only (core/sync/Readable.kt:55-74). The page text is only in the restore data, unreadable in other programs and on the desktop's copy.
Should: each note file ends "## Saved page: <title>" with the address and text (or a pages/ file it links to).
