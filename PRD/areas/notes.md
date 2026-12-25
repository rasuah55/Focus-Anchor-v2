# Notes

Everything I save goes here, is filed by itself and comes back out as ordinary files. Backup, restore and import too.

**How it fits together.** `:core`: `notes/` (`Filing`, `TaskFinder`, `Markdown`, `KeepReader`, `AnchorReader`), `sync/Export`. `:data`: `NoteActions`, `BackupActions`, `work/` (`FileJob`, `PageJob`, `BackupJob`, `Restore`, `Importer`). `:app`: `ShareActivity`, screens, `phone/`, small workers.

## Requirements

### N1.1 · Takes in text, links and photos in one step, from inside the app or by sharing to it
Must · covers N1-01, N1-02, N1-04, N1-12

**What happens.** `ShareActivity` takes `ACTION_SEND` (`text/plain`, `image/*`) and `ACTION_SEND_MULTIPLE` (`image/*`), runs `AddNote` (`SHARED`) at once, then shows a small sheet. The box does the same inside the app (`TYPED`). Text that is only a link, with a shared subject, is saved as subject, new line, link.

**What I see.** In the app, the box's **+**: **Take a photo**, **Choose photos**, small pictures above the field. After sharing: "Saved", then "Filed under Photo book" if the rules are sure. A field **Add a line about it** (joined below the note), the filing chips and a switch **Sensitive**. For a channel, podcast or blog link: **Follow it instead**. A tap on a photo of a note opens it over the whole screen, on black: "2 of 5"; two fingers or a double tap make it bigger, a swipe goes to the next; **Share** (a sensitive note asks first), **Copy the words** (when words were read in it), **Remove** ("Removed a photo", Undo; a note that had nothing else goes to Deleted with it) and **Close**. More has **Add a photo**: "Added a photo", "Added 3 photos".

**Limits.** 10 photos ("I kept the first 10 photos."). Closes after 4 s if untouched, never while TalkBack is on.

**Without AI.** Same.

**Without internet or money.** Same.

**Log and undo.** "Saved a note". **Follow it instead** runs `FollowSource`, then `Delete` of the note; if following fails the note stays.

**Costs.** Nothing.

**It passes when**
1. "https://example.com/a" with subject "Printing guide" gives "Printing guide\nhttps://example.com/a" and one `page` row;
2. 12 shared photos give one note with 10;
3. rotating the sheet leaves one note.
4. photo 2 of 3 opens as "2 of 3", a swipe shows "3 of 3", Back leaves the note as it was;
5. the provider that shares a photo hands out a file in `photos/` and refuses any other path, also one with `..`;
6. removing the only photo of a note without words leaves no note in the list, and Undo brings both back;
7. "Added 3 photos" keeps their order after the ones that were there, and one Undo takes all three away.

**For the builder.** Manifest as in `research/android-platform.md`, 5. Make the note id once, keep it in saved state. Copy photos before `finish()`. "Couldn't read that photo. The rest is saved." "Not saved. The phone is full." Nothing to keep: "There's nothing here I can keep." While the sheet is open the id is in `SmallJobs.held`, so no AI sees the note before **Sensitive** is set.

### N1.2 · Saves each one word for word before anything else happens, with or without internet
Must · covers N1-05, N1-08

**What happens.** Photos are copied first (`03-data.md`), then `AddNote` writes `filing = WAITING`. Later work goes by state columns, so a crash loses nothing.

**What I see.** "Saved" within a second.

**Limits.** A note holds at most 200,000 characters. A longer text becomes several notes, split between paragraphs, each starting "1 of 3". An edit that would pass it is refused: "That's more than one note holds."

**Without AI.** Same.

**Without internet or money.** Same.

**Log and undo.** "Saved a note". Undo bins it.

**Costs.** Nothing.

**It passes when**
1. `"  बगीचा\r\nplants  "` reads back character for character;
2. 500,000 characters in paragraphs give 3 notes starting "1 of 3\n" to "3 of 3\n", which without those lines join to the original;
3. the same `id` twice leaves one note and changes nothing.

**For the builder.** Split at the last blank line before 200,000, else the last newline, else there, never inside a surrogate pair. The importer splits the same way. Later ids `Ids.from("$id|2")` and on, all in one write. Only `EditNote` changes `note.text`.

### N1.3 · Files it by itself, and picks out tasks and dates
Must · covers N1-03, N1-06

**What happens.** `FileJob` takes each `WAITING` note: `Filing.guess` (`05-rules.md`, 2), then `read_note` only if the result is `UNSURE` or `NOWHERE` or the note has 120 words or more. No AI for imported or sensitive notes, or a sensitive target. Then tasks (`TaskFromNote`, areas/tasks.md T1.2, which decides add, ask or nothing), `FileNote` by the app, and `applyUpdate` (areas/projects.md P3.1). A note with `aboutId` goes, `SURE`, to that thing's topic and projects ("About <title>").

**What I see.** The chips. **Tasks in this note**: each waiting `ADD_TASK` ask with **Add it**, **No**.

**Limits.** 5 task lines a note; imported notes none. `alone.fileNotes` "off": nothing is filed.

**Without AI.** `Filing.guess`, `kindsOf`, `TaskFinder`; no summary.

**Without internet or money.** As without AI; not redone later.

**Log and undo.** "Filed under Photo book" or "Not filed anywhere", with why. Undo.

**Costs.** One `read_note` per long or doubtful note.

**It passes when**
1. "Paper for the photo book: 170 g, matte", project "Photo book": `SURE`, "Mentions Photo book";
2. a sensitive note sends nothing to the fake AI;
3. running twice adds no second task or ask.

**For the builder.** Tasks come before `FileNote`, so a killed job redoes them. When a project or topic was made since the last night, the `tidy` step ends with `lookAgain()`: rules only, `UNSURE` and `NOWHERE` notes under 90 days old, moved only if the new place is a target.

### N1.4 · Shows where it went, marks the ones it's unsure of, and learns from a one-tap fix
Must · covers N1-07

**What happens.** A fix is `FileNote` with `BY_ME`. The app never moves that note again, and its words count for the place.

**What I see.** A chip per place, tagged "Not sure" when `UNSURE`; "Not filed" when none. While it is unsure, and in the share sheet always, the two next best guesses stand beside it as chips (one tap moves the note there), then **Somewhere else**. That, or a tap on its own chip, opens **Where does this belong?**: the three best guesses as buttons, the likeliest first and filled (one tap files it and closes), and **Nowhere**; folded below, **Another place, or several**: a search field, all projects and topics with tick boxes, **Done**. Notes has the filter **Not sure where** (`UNSURE`, `NOWHERE`); empty: "Every note has its place." Pinned notes (**More**: **Pin**, **Unpin**) stand above the newest, tagged "Pinned". Archived notes (**Archive**, **Take out of the archive**) are only under the chip **Archived**, there only when there are any; search, projects, topics and answers still find them. A note shows its labels under the text: "Labels: Recipes, Garden"; the filter **Label** lists them, most used first. A long press chooses a note, then a tap chooses or lets go: "3 chosen", **All** (everything the chip and filter show), **Cancel**; below **File under**, **Sensitive**, **More** (**Pin**, **Archive**), **Delete** (no question, it can be undone). Back lets go. TalkBack: "Choose", "Chosen".

**Limits.** Fewer than three guesses: filled with the last worked-on projects.

**Without AI.** Same.

**Without internet or money.** Same.

**Log and undo.** "Filed under Photo book". Undo. Several at once: one line and one Undo, "Filed 30 notes under Balcony garden", "Marked 30 notes as sensitive", "Deleted 12 notes"; done in portions, so stopped halfway it leaves whole notes.

**Costs.** Nothing.

**It passes when**
1. after two printer notes are moved to "Photo book", "Compared two printers" guesses it;
2. `lookAgain` leaves a `BY_ME` note alone;
3. three of five notes chosen and filed are in the project, `BY_ME`; one line, and one Undo puts each back where it was;
4. 3,000 notes under "Not sure where", **All**, **Sensitive**: 3,000 marked, one line, one Undo, under 20 s;
5. turning the phone keeps what is chosen;
6. a note labelled Recipes and Garden is found by **Label**, Recipes, with a date filter; no `keep/` tag shows anywhere, also not in the download.

**For the builder.** `Filing.scores` also gives places below 2.5.

### N1.5 · Keeps the text of a linked page, and makes the words in photos searchable
Should · covers N1-09, N1-10

**What happens.** `PageJob` fetches each `WAITING` page (`Http`, `PageText`). YouTube and Spotify titles come from `https://www.youtube.com/oembed?format=json&url=` and `https://open.spotify.com/oembed?url=`. ML Kit reads photos on the phone. `Store` makes both searchable.

**What I see.** **Saved page**, folded. "Couldn't read that page. The link is saved." "That page is gone. The link is saved." There is one fold per page, in the order of the addresses in the text, headed by the page's title (else **Saved page**) with the site under it: **Open the page** (offline "Needs a connection"), then "Not read yet. I'll try again.", "Only part of this page can be read." with the words, or "Couldn't read that page. The link is saved." with **Try again**, also for a page that is gone. An address added by editing gets its page and one taken out loses it. Where a note's first line is only an address, lists and what the box finds show the page's title and the site. A note still "Not sure" or not filed is looked at once more with the page's title and first 100 words: "The page mentions Photo book". The note's downloaded file ends with `## Saved page: <title>`, the address and the words.

**Limits.** One at a time. First try at once, then after 1, 6 and 24 hours. 200,000 characters a page. Japanese in photos isn't read.

**Without AI.** Same.

**Without internet or money.** Pages wait; photos don't.

**Log and undo.** Not logged.

**Costs.** Nothing.

**It passes when**
1. four answers of 500 give `FAILED` with the first sentence; a 404 gives `GONE` at once;
2. a word only in the page's text finds it in search.
3. "See https://example.com/a. Then call" shows one link, without the full stop;
4. a note with three addresses shows three folds in the order of the text, and a retry count is never shown;
5. an address added by editing gets a page, one taken out loses its link, and Undo of either puts it back;
6. a shared bare link reads in Notes as its page's title, with the site below, and the text stays the address;
7. that note, not filed at first, is filed under a topic it names once the page is there; one I filed, or whose filing I undid, stays.

**For the builder.** `store.quiet`; tries in `page.why` as "try:2", time in `fetchedAt`; offline isn't a try. Paywall: `PAYWALL`, keeping what could be read. Photos: longest side 2,000 px; the Devanagari result if it has a Devanagari letter, else Latin; `wordsState` `DONE`, `NONE` or `FAILED`. Remove ML Kit's `com.google.android.datatransport` services and receivers.

### N1.6 · Lets me edit a note, and keeps simple formatting and checklists
Must · covers N1-11

**What happens.** Reading view shows bold, italic, headings, lists, numbered lists, checkboxes and links. A tap on a box flips it (`EditNote`). A tap on the text edits it as plain text.

**What I see.** Above the keyboard: **Bold**, **Italic**, **Heading**, **List**, **Checkbox**. **More** has **Earlier wording**, by date, with **Bring this back**; empty: "No earlier wording in the last 30 days." A tap on the text puts the cursor in the line tapped, and the buttons stand right above the keyboard. Enter after a list, number or checkbox line starts the next one; on an empty one it takes the mark away. The sheet behind a chip starts with **Open Photo book**, one line per place.

**Limits.** 30 days (`03-data.md`).

**Without AI.** Same.

**Without internet or money.** Same.

**Log and undo.** One "Edited a note" per visit. Undo.

**Costs.** Nothing.

**It passes when**
1. ticking the second box of "- [ ] a\n- [ ] b" gives "- [ ] a\n- [x] b";
2. typing, then killing the app 1 s later, keeps the text;
3. opening and leaving writes nothing.
4. a tap on the last line of a 60-line note puts the cursor there, and **Bold** is on screen;
5. Enter after "- [ ] milk" gives "- [ ] "; Enter again leaves an empty line without a mark.

**For the builder.** After 800 ms, write `files/drafts/<noteId>.txt`. On leaving the note or app: `EditNote`, then delete the draft. At start apply left drafts; if the note is gone, save one as a new note.

### N1.7 · Lets me add a line of my own to anything
Should · covers N1-12

**What happens.** A field on an opened card runs `AddNote` with `aboutKind`, `aboutId` (a project passes `projectId` too).

**What I see.** **Add a line**, "Saved"; the thing shows its lines, newest first.

**Limits.** None.

**Without AI.** Same.

**Without internet or money.** Same.

**Log and undo.** "Saved a note". Undo.

**Costs.** Nothing.

**It passes when**
1. a line on a finding writes a `signal` `ADDED_LINE` with its topic;
2. it is filed under that topic.

**For the builder.** `NoteActions` writes the signal; cards only run the action.

### N3.1 · Lets me download every note, photo and project as ordinary files
Must · covers N3-01, N3-03, N3-06

**What happens.** One zip through Android's save dialog, as `03-data.md` says. A project's holds its `projects/` folder, notes and photos.

**What I see.** Log and status: **Download everything**. A project: **Download**. "Saved the file." or "Couldn't save the file. Nothing on your phone changed."

**Limits.** No binned things in `.md` files. Sensitive ones are in, unencrypted.

**Without AI.** Same.

**Without internet or money.** Same.

**Log and undo.** Not logged.

**Costs.** Nothing.

**It passes when**
1. a note of 4 January 2027 starting "Balcony planters" is `notes/2027/2027-01-04 Balcony planters.md`, showing `![](../../photos/<sha>.jpg)`;
2. a second with that name ends " 2.md";
3. "Photo book" gives `Photo book.md`, `decisions.md`, `findings.md`.

**For the builder.** `ACTION_CREATE_DOCUMENT`: "Everything 2027-01-04.zip", "Photo book 2027-01-04.zip". Stream it; delete a half file.

### N3.2 · Backs itself up on the phone, outside the app, and restores from that copy or the one on my desktop
Must · covers N3-02, N3-04, N3-05

**What happens.** Night step `backup` and `BackUp` write to my picked folder: new `photos/`, then `backup-YYYY-MM-DD.zip.part`, read back, renamed, then `readable/`. Old zips are cleared. Restore takes a folder or zip, the desktop's too.

**What I see.** **Back up now**, "Backed up". After 48 hours without one, Today's line (`notice()`, areas/app.md S4.1): "No backup since Monday." Restore: "Copy from 4 January, 08:12: 812 notes, 240 photos." **Bring it back**, **Cancel**; when the app isn't empty, one question first: "This replaces everything here with the copy. What's here now is kept in a file first." **Replace it**, **Leave it**. Afterwards anything missing by name, and "Still to do: type the keys, pick the backup folder, allow notifications." and **Go to Today**. What I do elsewhere while a copy comes back waits: "Bringing a copy back. This is saved once it's in." The first start then asks what this phone still needs. If the phone switched off in the middle, Restore opens with "The copy is back. Everything here is from it." or "The copy wasn't brought back. Everything here is as it was." Damaged: "This copy is damaged. Nothing was changed."

**After a new install.** The first backup into a folder whose newest backup has more than twice the notes on the phone isn't made: "This folder has a backup with 812 notes, and this phone has 3. Restore it first, or pick another folder." The folder stays as it is.

**Limits.** `backup.keepDays` newest, then the newest of each of `backup.keepWeeks` further weeks. `photos/` only grows.

**Without AI.** Same.

**Without internet or money.** Same.

**Log and undo.** "Backed up 812 notes and 240 photos", `Undo.NEVER`. A restore isn't undone; the file made first goes to the backup folder, or `files/before-restore/` without one.

**Costs.** Nothing.

**It passes when**
1. backup, empty database, restore: equal rows in every kept table and equal photos;
2. one changed byte in `data/note.jsonl` refuses the copy and changes nothing;
3. a half-written zip leaves yesterday's, and the next run removes the `.part`;
4. a higher `schema` shows the sentence in `03-data.md`.

**For the builder.** Rewrite only changed `readable/` files, by `files/backup-index.json` (cleared with a new folder). Restore: verify, copy photos, replace all kept rows in one transaction, empty local tables (counters too, so the desktop gets a full copy), set counter `rev` to the highest, rebuild search, empty `backup.folder`. PK-N14 adds `Store.replaceAll` (rows written as they are, no log).

### N4.1 · Brings in my Google Keep notes with their tags and photos, and lists anything that didn't arrive
Must · covers N4-01, N4-02, N4-03, N4-04

**What happens.** I pick FocusAnchor's file and the Takeout zip (or parts); either alone works. Matching as in `research/keep-takeout.md`. Notes come at once, with habits and their days, goals with milestones, interests (paused), past findings and study subjects (off). Projects, tasks and time wait for a yes; projects come asleep, finished or dropped. Tags stay. Filing is by rules only.

**What I see.** **FocusAnchor's file**, **Google Takeout zip**, **Bring them in**. "Bringing them in. You can leave this screen." "There are also 4 projects and 12 tasks in this file. Bring them in?" **Bring them in**, **Leave them**. At the end "812 notes and 240 photos came in. 3 didn't:" with name and reason: "Its photo isn't in the zip.", "It's empty.", "Only photos are kept, not other files.", "The file is damaged." Wrong file: "That isn't a FocusAnchor backup or a Keep export." Notes in Keep's bin go straight into Deleted, not filed, read by AI or found by search: "41 you had thrown away in Keep are in Deleted." ("One you had thrown away in Keep is in Deleted."). Pin and archive come along. After a Keep import: "Reminders don't come along from Keep. Set the ones you still need with Remind me on the note."

**Limits.** Batches of 200.

**Without AI.** Everything.

**Without internet or money.** Everything; linked pages wait.

**Log and undo.** "Brought in 200 notes" per batch. Undo bins the batch.

**Costs.** Nothing.

**It passes when**
1. both files give each Keep note once, with FocusAnchor's tags and the zip's photo (named `.jpeg`, stored `.jpg`);
2. the same files again add nothing;
3. a killed import, run again, ends with the same counts;
4. a trashed note arrives tagged "keep/trashed", in Deleted;
5. one live, one archived, one pinned and two binned notes give two rows in Notes, the pinned one first, one under **Archived**, two in "Recently deleted", and the report says how many; the same file again adds nothing and brings back nothing I deleted.

**For the builder.** A uid `keep-<usec>` and the JSON's `createdTimestampUsec` make one `outsideKey` "keep:<usec>"; other notes "fa:<uid>"; `id = Ids.from(outsideKey)`. A missing photo leaves "[missing photo: name]". Each batch is logged as `BringIn(from, count)`, `from` "Keep" or "FocusAnchor" (areas/app.md B3.4).

## Actions

| Action | What it changes | The line | Undo |
| --- | --- | --- | --- |
| `AddNote` | `note`, `photo`, `page`, links, a `signal` | "Saved a note" | Yes |
| `EditNote` | `note.text` | "Edited a note" | Yes |
| `FileNote` | `note.filing`, `IN` links | "Filed under Photo book" | Yes |
| `BackUp` | files in the backup folder | "Backed up 812 notes and 240 photos" | Never |

## Decided here

| Decision | Why |
| --- | --- |
| Trashed and archived Keep notes come in as tagged notes | My data is safe: the bin empties after 30 days |
| Interests, findings and study subjects come too, interests paused | B2-06; asks less of me |
| A line typed on the share sheet joins that note | Simpler |
| The copy before restoring stays inside the app | My data is safe: it can't overwrite the copy being restored |

## Packages

`core/…` is `core/src/main/kotlin/dev/oneapp/core/`; `data/…`, `app/…` alike. "Arch" is `02-architecture.md`; "the FocusAnchor file" is `reference/focusanchor-carryover.md`. **Check** `core x`: `./gradlew :core:test --tests "dev.oneapp.core.x"`; `data x`, `app x`: `./gradlew :data:testDebugUnitTest --tests "dev.oneapp.data.x"` (or `app`).

### PK-N1 · Export, one format
M · first · covers N3.1, N3.2
- **Read:** `03-data.md`; starter `model/Tables.kt`; N3.1
- **Write:** `core/sync/Export.kt`, `CopyFiles.kt`, `Readable.kt`, `ExportTest.kt`
- **Do:** `interface CopyOut { fun file(path: String, write: (OutputStream) -> Unit) }`; `interface CopyIn { fun paths(): List<String>; fun open(path: String): InputStream? }`; `ZipOut(stream)` (also `Closeable`), `ZipIn(File)`, `FolderOut(dir)`, `FolderIn(dir)`.
  `class CopyWriter(out: CopyOut, app: String, schema: Int, madeAt: Long) { fun data(table: String, lines: Sequence<String>); fun photo(name: String, input: InputStream); fun text(path: String, content: String); fun finish(): Manifest }`: `finish` writes `manifest.json` last, with hashes of data and photos.
  `object Export { fun check(copy: CopyIn, photosElsewhere: Set<String> = emptySet(), schema: Int): Checked; fun rows(copy: CopyIn, table: String): Sequence<String> }`; `Checked` is `Good(manifest, missingPhotos)` or `Bad(why)`.
  `class Book(notes, photos, links, projects, topics, decisions, findings, findingSources, tasks)`; `object Readable { fun notePath(note: Note, zone: ZoneId, taken: Set<String>): String; fun noteFile(note: Note, book: Book, zone: ZoneId): String; fun projectFiles(project: Project, book: Book, zone: ZoneId): Map<String, String> }`. Project files: title, purpose, state, next step, tasks, note links; decisions; `HELPS` findings.
- **Passes when:** N3.1, 1 to 3; a written zip is `Good`.
- **Check:** core `*.ExportTest`

### PK-N2 · Filing by rules
S · first · covers N1.3, N1.4
- **Read:** `05-rules.md` 2; starter `text/Words.kt`, `text/Urls.kt`
- **Write:** `core/notes/Filing.kt`, `FilingTest.kt`
- **Do:** `guess` as there, and `fun scores(text: String, links: List<String>, places: List<Place>, now: Long): List<Target>`, best first. `repoUrl` goes into `Place.links`.
- **Passes when:** N1.3, 1; N1.4, 1.
- **Check:** core `notes.FilingTest`

### PK-N3 · Task lines, source links, Markdown
S · after PK-P1 · covers N1.3, N1.6
- **Read:** `05-rules.md` 3; N1.6
- **Write:** `core/notes/TaskFinder.kt`, `Markdown.kt`, `TaskFinderTest.kt`, `MarkdownTest.kt`
- **Do:** `fun taskLines(text: String): List<String>`: unticked "- [ ]" lines and `TASK` parts of `kindsOf`, no repeats, 5 at most. `fun isSourceLink(url: String): Boolean`: YouTube "/@", "/channel/", "/c/", Spotify "/show/", an Apple podcast, or a front page. `fun blocks(text: String): List<Block>`, `fun tick(text: String, line: Int): String`, `fun apply(text: String, start: Int, end: Int, button: Button): Pair<String, IntRange>`. Unknown marks stay.
- **Passes when:** N1.6, 1; a ticked line is no task; "a * b" stays plain.
- **Check:** core `notes.*`

### PK-N4 · Note handler
S · first · covers N1.2, N1.7
- **Read:** starter `action/NoteActions.kt`, its test; N1.2, N1.7
- **Write:** `data/action/NoteActions.kt`, `NoteActionsTest.kt`
- **Do:** split long texts; a known `id` returns "Saved", no write; `ADDED_LINE` by `signal` (`Books.kt`). `AddNote.outsideKey` goes to `note.outsideKey`.
- **Passes when:** N1.2, 1 to 3; N1.7, 1.
- **Check:** data `action.NoteActionsTest`

### PK-N5 · The filing job
M · after PK-N2, PK-N3, PK-N4, PK-M3, PK-M4, PK-P8, PK-T9 · covers N1.3, N1.4, N1.7
- **Read:** N1.3; `06-ai.md`; starter `ai/Jobs.kt` (`readNote`)
- **Write:** `data/work/FileJob.kt`, `Places.kt`, `FileJobTest.kt`, `app/AppGraph.kt`
- **Do:** `suspend fun run(noteId: String)`, `suspend fun lookAgain()`. `Places` builds `05-rules.md` 2's list. AI input `TODAY`, `NOTE`, `PLACES` (40, newest work first, no sensitive ones). No answer or no places: keep the rules'. Write `summary` quietly; pass `kind` to `FileNote`, `decision` to `applyUpdate`. `TaskFromNote` gets `taskLines` plus the AI's task texts. Call `lookAgain` after `TidyStep` in `AppGraph`'s `tidy` step.
- **Passes when:** N1.3, 2, 3; N1.4, 2; N1.7, 2.
- **Check:** data `work.FileJobTest`

### PK-N6 · Page text
M · after PK-R1, PK-R2 · covers N1.5
- **Read:** N1.5; Arch "Shared parts"
- **Write:** `data/work/PageJob.kt`, `PageJobTest.kt`
- **Do:** `PageJob(store, http, connected)`, `suspend fun run(): Long?`: every due page; returns when the next is due.
- **Passes when:** N1.5, 1, 2, with `FakeNet` and `testGraph`.
- **Check:** data `work.PageJobTest`

### PK-N7 · Photo files and words
M · first · covers N1.2, N1.5
- **Read:** N1.5; `research/android-platform.md` 8
- **Write:** `app/phone/PhotoFiles.kt`, `PhotoWords.kt`, `PhotoFilesTest.kt`
- **Do:** `suspend fun keep(input: InputStream): Kept` (`sha, ext, width, height, bytes`): temp file, hash, rename; jpg, png, gif, webp, heic by first bytes, else `CantDo`. `suspend fun readWaiting()`.
- **Passes when:** equal bytes give one file; no datatransport in the merged manifest. By hand: share English and Hindi print, search a word of each.
- **Check:** app `phone.PhotoFilesTest`

### PK-N8 · Small jobs
M · after PK-N5, PK-N6, PK-N7, PK-AP12, PK-R22 · covers N1.2, N1.3, N1.5
- **Read:** Arch "Background work"; N1.1
- **Write:** `app/work/SmallJobs.kt`, `app/AppGraph.kt` (notes' section), `app/OneApp.kt`, `SmallJobsTest.kt`
- **Do:** unique works "file", "pages", "words" (`APPEND_OR_REPLACE`), kicked at app start and when `store.changed` has `note`, `page` or `photo`. "file" skips `held` ids; "pages" needs a network and waits for `PageJob`'s time.
- **Passes when:** a note left `WAITING` by a kill is filed at start; a held one isn't.
- **Check:** app `work.SmallJobsTest`

### PK-N9 · Sharing in
L · after PK-N3, PK-N8, PK-AP2, PK-CH4, PK-P8 · covers N1.1
- **Read:** N1.1; `research/android-platform.md` 5
- **Write:** `app/ShareActivity.kt`, `ui/share/ShareSheet.kt`, `AndroidManifest.xml`, `ShareTest.kt`
- **Do:** N1.1. The typed line is saved by `EditNote` when the sheet closes or the app is left. After I put a note's filing right, run `applyUpdate` for it.
- **Passes when:** N1.1, 1 to 3. By hand: share in aeroplane mode from browser and gallery.
- **Check:** app `ShareTest`

### PK-N10 · Note screen and filing sheet
M · after PK-N3, PK-N5, PK-AP2, PK-AP1, PK-P8 · covers N1.4, N1.5, N1.7
- **Read:** `07-screens.md` "A note"; `app/ui/notes/NotesScreen.kt`; N1.4
- **Write:** `data/query/NoteQueries.kt`, `app/ui/note/NoteScreen.kt`, `NoteModel.kt`, `FilingSheet.kt`, `NoteScreenTest.kt`
- **Do:** text by `blocks`, chips, photos, saved page, "Short version", task asks, lines about it; put `NoteOf(id)` in `ui/Screens.kt`. **More**: **Sensitive**, make it a task or a project, **Check back**, **Delete**; the rest comes with PK-N21. After I put a note's filing right, run `applyUpdate` for it.
- **Passes when:** state pictures; a tapped guess sends `FileNote` `BY_ME`.
- **Check:** app `ui.note.NoteScreenTest`

### PK-N11 · Editing and earlier wording
M · after PK-N10 · covers N1.6
- **Read:** N1.6; `03-data.md` "Undo"
- **Write:** `app/ui/note/Editor.kt`, `Drafts.kt`, `EarlierSheet.kt`, `NoteModel.kt`, `DraftsTest.kt`
- **Do:** N1.6. Earlier wording: this note's `log_change` rows with another `before.text`.
- **Passes when:** N1.6, 2 and 3.
- **Check:** app `ui.note.DraftsTest`

### PK-N12 · Making a backup
L · after PK-N1 · covers N3.2
- **Read:** N3.2; `03-data.md` "One format"; PK-N1
- **Write:** `data/work/BackupJob.kt`, `data/action/BackupActions.kt`, `app/AppGraph.kt` (give it its section's arguments), `BackupJobTest.kt`
- **Do:** `interface Folder : CopyOut, CopyIn { fun rename(from: String, to: String); fun delete(path: String) }`; `BackupJob(db, store, folder: () -> Folder?, photo: (String) -> InputStream?, app, index)` with `suspend fun run()`, status `backup`; `fun toDelete(names: List<String>, days: Int, weeks: Int): List<String>`. No folder: `CantDo("Pick a backup folder first.")`.
- **Passes when:** N3.2, 3; 60 daily zips leave 7 and 4.
- **Check:** data `work.BackupJobTest`

### PK-N13 · Folder, night step, downloads
M · after PK-N12, PK-R4 · covers N3.1, N3.2
- **Read:** N3.1, N3.2; `research/android-platform.md` 6
- **Write:** `app/phone/BackupFolder.kt`, `Download.kt`, `data/work/BackupStep.kt`, `app/AppGraph.kt`, `BackupFolderTest.kt`
- **Do:** `Folder` over the picked tree with a kept grant; `NightStep("backup")`; `suspend fun download(uri, projectId: String?)`. Today's line is `notice()`'s; this package only keeps status `backup`.
- **Passes when:** a run writes `backup` to a folder on disk and stamps status `backup`; `download` with a project writes only its files. By hand: back up, open the zip.
- **Check:** app `phone.BackupFolderTest`

### PK-N14 · Restoring
L · after PK-N12 · covers N3.2
- **Read:** N3.2; `03-data.md` "Restoring"; starter `Store.kt`
- **Write:** `data/work/Restore.kt`, `Store.kt`, `RestoreTest.kt`
- **Do:** `suspend fun look(copy: CopyIn, photos: CopyIn?): Found`; `suspend fun apply(found: Found): List<String>` (what's missing). A folder with `manifest.json` is a full copy; else its newest good zip with `photos/`.
- **Passes when:** N3.2, 1, 2, 4.
- **Check:** data `work.RestoreTest`

### PK-N15 · Restore screen
M · after PK-N13, PK-N14, PK-AP1 · covers N3.2
- **Read:** N3.2; `app/ui/notes/NotesScreen.kt`
- **Write:** `app/ui/restore/RestoreScreen.kt`, `RestoreModel.kt`, `RestoreScreenTest.kt`, `ui/Screens.kt`
- **Do:** route `Restore`, put in `ui/Screens.kt`: **Pick a folder**, **Pick a zip** (copied to the cache first); "Bringing it back. Keep the app open.". N3.2's question when the app isn't empty, and the file made first.
- **Passes when:** pictures of found, damaged, done. By hand: reinstall and restore.
- **Check:** app `ui.restore.RestoreScreenTest`

### PK-N16 · Reading a Keep export
M · first · covers N4.1
- **Read:** `research/keep-takeout.md` 2 to 4; N4.1
- **Write:** `core/notes/Incoming.kt`, `KeepReader.kt`, `KeepReaderTest.kt`
- **Do:** `class Incoming(key, title, text, createdAt, updatedAt, tags, summary, photos: List<String>, projectId, origin)`; `fun read(json: String, name: String): Incoming?`; `fun match(ref: String, files: List<String>): String?`. HTML to Markdown by jsoup; lists to "- [ ]", "- [x]"; labels to tags; links missing from the text go at its end.
- **Passes when:** the research file's three examples, the `.jpeg` match included.
- **Check:** core `notes.KeepReaderTest`

### PK-N17 · Reading FocusAnchor's notes
M · after PK-N16 · covers N4.1
- **Read:** the FocusAnchor file 1.1 to 1.4; N4.1
- **Write:** `core/notes/AnchorReader.kt`, `AnchorReaderTest.kt`
- **Do:** `fun notes(json: String): List<Incoming>`, only `backup_version` 2. Take `text` without header and `![[…]]` lines (those name photos); `\#` is `#`; `created` is Asia/Kolkata. Old `notes` only if no `legacy_note_id` matches. Tags (without `source/google-keep`) plus `keep_labels`, "keep/trashed", "keep/archived". Skip `sample`.
- **Passes when:** the invented example gives title, 2 tags, 2 boxes, 1 photo.
- **Check:** core `notes.AnchorReaderTest`

### PK-N18 · Reading FocusAnchor's other records
M · after PK-N17 · covers N4.1
- **Read:** the FocusAnchor file 1.4, 1.5; starter `model/Rows.kt`
- **Write:** `core/notes/AnchorRest.kt`, `AnchorRestTest.kt`
- **Do:** `fun rest(json: String, now: Long): Rest`: rows, ids `Ids.from("fa|<table>|<old id>")`. Habit (`target_reps`, `window_days`, days, breaks); goal (`achieved` `REACHED`, `archived` `DROPPED`) with milestones; interest: `PAUSED` topic, "From FocusAnchor"; development: `READ`, `RESTED` finding with sources; study subject off; attachments by name. Apart: projects (`done` `FINISHED`, `archived` `DROPPED`, else `ASLEEP`; area name in `field`; goal by `UNDER`), tasks (`done` `DONE`, `archived` `DROPPED`, `is_started` `STARTED`, else `OPEN`), `focus_finished` as time.
- **Passes when:** a small file gives these states; links to missing ids are left out.
- **Check:** core `notes.AnchorRestTest`

### PK-N19 · Bringing them in
L · after PK-N4, PK-N18 · covers N4.1
- **Read:** N4.1; `research/keep-takeout.md` 4; starter `Store.kt`
- **Write:** `data/work/Importer.kt`, `ImporterTest.kt`
- **Do:** `suspend fun run(anchor: File?, zips: List<File>, withProjects: Boolean): Report`, FocusAnchor first. A zip note joins by `key`, else by the research file's 4c; a known note gains only missing photos and tags. Photos before each batch; a `page` row per link, with the title and text of the file's `link_previews`. A vault note's type, status, aliases, area and task, where they say more than the default, become a last line of the note ("Was: idea · done · Photo book"; `AnchorReader` and `Incoming` get what that needs), folder "Archived" a tag. A breadcrumb note is linked to its project. Report in status `import`.
- **Passes when:** N4.1, 1 to 4.
- **Check:** data `work.ImporterTest`

### PK-N20 · Import screen
M · after PK-N7, PK-N19, PK-AP16 · covers N4.1
- **Read:** N4.1; `areas/app.md` B3.4
- **Write:** `app/ui/bringin/ImportScreen.kt`, `ImportModel.kt`, `app/work/ImportWorker.kt`, `ImportScreenTest.kt`
- **Do:** add the two Keep choices to the screen of PK-AP16, which is already in `ui/Screens.kt`. Copy picked files to `files/import/`; a unique worker that can restart; delete the copies at the end.
- **Passes when:** pictures of running, question, report. By hand: the real files, counts compared.
- **Check:** app `ui.bringin.ImportScreenTest`

### PK-N21 · The notes list, and the rest of More
M · after PK-N10, PK-N20, PK-PO8, PK-D2, PK-TP9 · covers N1.4
- **Read:** `07-screens.md` "Notes"; `app/ui/notes/NotesScreen.kt`; `areas/digest.md` F1.1
- **Write:** `app/ui/notes/NotesScreen.kt`, `NotesModel.kt`, `data/query/NoteQueries.kt`, `app/ui/notes/NotesListTest.kt`
- **Do:** a tap on a row opens the note (`NoteOf(id)`). Chips **All**, **Not sure where**, **Ideas for posts**, **With photos**, **Sensitive**; **Filter** (`FilterRow`); small pictures; **Bring in my Keep notes** (opens `Import`). The chip "Ideas for posts" shows `PostIdeasList` above the kept notes. In the note's **More** (`NoteScreen.kt`): make it a topic or a goal, **Look for opportunities** (`PlanTopic`, `OPPORTUNITY`, then the plan sheet).
- **Passes when:** each chip gives only its notes; a picture of the empty list shows both sentences of `07-screens.md`.
- **Check:** app `ui.notes.NotesListTest`
