# 11 · Backup, desktop and bringing in

Read `00-rules.md` first. **Needs:** 02-T1 (`Sheet` with a title). **T1 may lose data: do it before everything else in all plans.** It needs nothing from others.

**What will be different.** "Download everything" either saves a whole file or says that it didn't, and leaves no empty file behind. The backup part says what comes first and how the buttons differ. Bringing something in says what each choice brings, and a refused file is named. The desktop's field shows an example and waits for its switch.

## The problems

| Problem | What was seen | Sure? | Task |
| --- | --- | --- | --- |
| C11 | The field for the desktop copy cuts its own name: "Repository the copy passes through (owner/". The part that says what to type is missing. (Seen 2 times, *bothers*) | yes | T3 |
| W34 | "Bring things in" offers "Choose a file", "FocusAnchor's file", "Google Takeout zip" and "Add many" without a word on what each brings in. "Google Takeout" doesn't say that it is for notes from Keep. (Seen about 11 times, *bothers*) | yes | T4 |
| W35 | "Repository the copy passes through (owner/name)" is not plain, gives no example, and can be typed into while the switch above it is off. (Seen about 10 times, *bothers*) | yes | T3 |
| W36 | "Pick a folder", "Back up now", "Download everything" and "Bring back a copy" don't say what comes first or how they differ. (Seen about 5 times, *bothers*) | yes | T2 |
| W37 | "Bring back a copy" doesn't say on its first page whether it replaces what is there. (Seen 3 times, *bothers*) | yes | T5 |
| W38 | When a file is refused, the message doesn't name the file or say what kind would do: "I don't know this kind of file. Nothing was changed.", and the one about a damaged copy. (Seen 3 times, *bothers*) | yes | T5 |
| W39 | "Add many": "One address or name a line", "Look", "1 found" and "1 I couldn't read" don't say what is looked for, which line was meant, or what was followed. "OPML" and "subscriptions.csv" stand there without plain words. (Seen about 10 times, *bothers*) | yes | T6 |
| T30 | "Back up now" without a folder does nothing; "Pick a backup folder first." stands further down. (Seen 2 times, *bothers*) | `?` | T2 |
| E20 | "Download everything" saves an empty file of 0 B. It happened with two files, at 3:19 and 4:09, while a backup made earlier had 2.08 MB. The code writes the file and removes it when that fails, so the cause isn't known; it may only be the emulator. It matters most here, because it is the copy of everything. (Seen 2 times here and about 5 times in other groups, *stops you*) | `?` | T1 |

## What is there now

`UI/status/BackupRows.kt` holds the rows and `BackupModel`. `phone/Download.kt` (`app/app/src/main/kotlin/dev/oneapp/app/phone/`) writes the zip straight into the file that Android's save dialog has already made: that file is 0 B until something is written. `writeCopy` is in `DATA/work/BackupStep.kt`. The night's backup is another way: `DATA/work/BackupJob.kt`, which writes a ".part" and reads it back. That is why it was whole when the download was empty.

## Tasks

### T1 "Download everything" never leaves an empty file (E20)

By reading the code, three ways lead to a file of 0 B without a word:

1. `BackupModel.say` begins with `if (busy) return`. When "Back up now" (or an earlier download) is still running, the answer of the save dialog is thrown away. Android has made the file already; nothing is ever written, nothing is said. A tester who tapped "Back up now" and then "Download everything" gets just what was seen.
2. The work runs in the model's scope. Leaving Settings stops it, and the half file is deleted only if the phone allows that.
3. Only `Exception` is caught, and whether anything was written is never checked.

**Write these tests first** (they show whether it is real):

| Test, class | What it does |
| --- | --- |
| `aDownloadWhileABackupRunsIsWritten`, `StatusFullTest` | a `BackupModel` whose graph has a backup folder that blocks on a `CompletableDeferred`; send `BackUp`, then `Download(uri)`, then let the folder go: the file holds a zip that `Export.check` calls `Good`, and the line is "Saved the file." words of step 4. Copy `newFile` and the documents provider from `BackupFolderTest` |
| `leavingTheScreenDoesNotStopADownload`, the same | start the download, clear the model (`ViewModelStore().clear()` as in other tests: `grep -rn "\.clear()" TEST`), wait: the file is whole |
| `anEmptyResultIsNoSuccess`, `BackupFolderTest` | a stream that takes the bytes but whose file stays empty (`registerOutputStreamSupplier` with a stream that drops everything): the answer isn't "Saved", the file is gone |

Then the fix, for all three, also if one of the tests passes:

1. `AppGraph.download`: make the zip in the app's own cache first, check it, then copy it:

```kotlin
suspend fun AppGraph.download(uri: Uri, projectId: String?): String = withContext(Dispatchers.IO + NonCancellable) {
    // First here, whole and checked: the file the dialog made is only touched once there is something to put into it.
    val made = File.createTempFile("download", ".zip", context.cacheDir)
    try {
        made.outputStream().use { out -> writeZip(out, projectId) }
        ZipIn(made).use { zip -> if (zip.paths().isEmpty()) throw IOException("The zip is empty") }
        val out = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("Nowhere to write")
        out.use { to -> made.inputStream().use { it.copyTo(to) } }
        val there = sizeOf(uri)
        if (there != null && there != made.length()) throw IOException("Only $there of ${made.length()} bytes arrived")
        "Saved ${nameOf(uri)}, ${sizeWords(made.length())}."
    } catch (e: Throwable) {
        val gone = runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }.getOrDefault(false)
        if (e is VirtualMachineError && e !is OutOfMemoryError) throw e
        if (gone) "Couldn't save the file. Nothing on your phone changed." else "Couldn't save the file. Delete ${nameOf(uri)}: it is empty or only half there."
    } finally {
        made.delete()
    }
}
```

   `writeZip(out, projectId)` is the old middle part (the `if (projectId == null) … else …`), as a private function. `nameOf(uri)` and `sizeOf(uri)` read `OpenableColumns.DISPLAY_NAME` and `OpenableColumns.SIZE` with `contentResolver.query`, in `runCatching`: the name falls back to "the file", the size to null (unknown: no check; also null when the provider gives 0 or less for a file that was just written **and** reading its first byte with `openInputStream` works; if that reads nothing, treat it as 0). `sizeWords`: "0.4 MB", "2.1 MB", below 100,000 bytes "12 kB", `Locale.ENGLISH`.
   `NonCancellable` lets it end when the page is left. Check that the graph outlives the page (`AppGraph` belongs to the app).
2. `BackupModel`: `if (busy) return` only for `BackUp`. `Download` waits its turn and is never dropped: replace `busy` by a `kotlinx.coroutines.sync.Mutex`:
   - `BackUp`: `if (!turn.tryLock()) { line.value = "A backup is already running."; return }`;
   - `Download`: `viewModelScope.launch { turn.withLock { … } }`; `Folder` the same.
   While something runs, `BackupState.running: String?` is "Backing up…" or "Saving the file…", shown in the place of the line, with `liveRegion`. Both buttons stay tappable.
3. The launchers (`rememberLauncherForActivityResult`) stand inside a row of a `LazyColumn`. If that row isn't drawn when the dialog comes back (another group open, the page scrolled), nobody takes the answer: the same empty file. Make the launchers in `StatusScreen` itself, outside the `LazyColumn`, and hand `pickFolder: () -> Unit` and `saveFile: () -> Unit` into `BackupRows`. The project's page has its launcher outside the list already.
4. The words "Saved the file." change in both places that use `download`; old tests: `grep -rn "Saved the file" app/*/src/test`.
5. Memory: `keptLines(db)` holds every row as text. That is as before and out of scope; if `OutOfMemoryError` comes, the message of step 1 says so instead of an empty file.

**Tests after the fix:** the three above; `aProjectsDownloadWritesOnlyItsFiles`, `downloadEverythingIsAWholeCopyWithoutBinnedThingsInTheFiles`, `aFileThatCanNotBeWrittenWholeIsDeleted` pass with the new words; `aRefusedDeleteSaysSo`; the cache holds no `download*.zip` afterwards.

### T2 The backup part says what comes first (W36, T30)

**File:** `UI/status/BackupRows.kt`, `BackupRows`.

Four blocks, each a small heading (`Look.type.label`), a sentence (`caption`, `inkMuted`) and its button, `Look.space.l` between them:

| Heading | Sentence | Buttons |
| --- | --- | --- |
| 1. Backups by themselves | without a folder: "Pick a folder once. From then on a backup goes there every night." With one: "Every night, into the folder ${name}." | "Pick a folder" / "Pick another folder"; "Stop backing up to this folder" (10-T3) |
| 2. A backup now | "The same as at night, right now." Without a folder: "First pick a folder above." | "Back up now", only with a folder |
| 3. One file to take away | "Everything in one zip, saved where you choose. For moving to another phone, or for keeping somewhere else." | "Download everything" |
| 4. Getting things back | | `Line("Bring back a copy", …, under = "Replaces what is here with a backup or a downloaded file.")`, `Line("Bring things in", …, under = "Adds notes, projects and sources from files. Nothing here is replaced.")` |

1. **T30.** By the code "Back up now" without a folder does say "Pick a backup folder first.", but two rows further down, under "Download everything". Without a folder the button isn't drawn now; its sentence says what to do. The model still refuses.
2. The answer of a button stands in **its** block: `BackupState.line` becomes `said: Pair<BackupPart, String>?` with `enum class BackupPart { FOLDER, NOW, FILE }`.
3. Check "every night" and what the backup holds in `BackupStep.kt`; and 10-T5 if it is there already: its line "Set up a backup" jumps to this group.
4. At most one filled button on the page: all of these stay `PlainButton`.

**Tests** in `StatusFullTest`: `withoutAFolderItSaysToPickOne` ("Back up now" isn't there), `withAFolderThereIsBackUpNow`, `eachAnswerStandsUnderItsButton`; `backUpNowRunsBackUp` and the test that waits for "Pick a backup folder first." keep testing the model. Pictures `pictureBackup` anew, also at 200%.

### T3 The desktop's field (C11, W35)

**Files:** `UI/status/DesktopRows.kt`, `CORE/settings/Settings.kt`, `UI/parts/SettingRows.kt`.

1. Labels: `desktop.on` "Keep a copy on my computer" ("Keep a copy on my desktop" can be read as the phone's first screen); `desktop.repo` "GitHub repository". `sync.wifiOnly` stays.
2. The field: label "GitHub repository", placeholder "yourname/one-copy", and under it always "Your GitHub name, a slash, and the repository's name." In `TextRow` there is only `supportingText = problem`; add `HINTS: Map<String, Pair<String, String>>` by key (example, words below) in `SettingRows.kt`; the refusal replaces the hint while it is shown: "Write it as owner/name, or leave it empty." becomes "That doesn't look like name/repository. For example: yourname/one-copy" in `Settings.refusal`.
   "Repository" is explained by the first step of "How to set it up": "On GitHub, make one private repository (a folder for files, kept on GitHub) with a README. Write its name above."
3. With the switch off the field, "Still needed" and "Send now" aren't drawn; only the switch, one sentence and "How to set it up": "An encrypted copy goes to your computer through GitHub. It needs a GitHub account and the program on your computer." A name typed earlier is kept and comes back with the switch.
   `Settings.desktopRepo` in the box's search leads here: with the switch off the page still opens at this group; that is enough.
4. The switch on and something missing: "Still needed: …" stands right under the switch, before the field.

**Tests** in `DesktopRowsTest`: `theFieldWaitsForTheSwitch`, `theFieldShowsAnExample`, `theLabelIsWhole` at 360 dp and 200% (`fetchSemanticsNode().boundsInRoot` of the label lies within the field), `aWrongNameSaysHow`; `aTapOnTheRepository…` (find it with `grep -n "@Test" `) still puts the cursor into the field. Old labels in `SettingRowsTest`, `StatusFullTest`, the desktop program's own texts (`grep -rn "passes through\|on my desktop" app`).

### T4 "Bring things in" says what each choice brings (W34)

**File:** `UI/bringin/ImportScreen.kt`, `start(…)` and `chosen(…)`.

First line of the page: "Adds what is in a file to what you have. Nothing here is replaced, and you see what came in." Check the second half for each way: list files show it with Undo; the notes show a report without Undo.

Then four rows, each `Line(text, tap, under = …)`; no filled button on this first page:

| Row | Under it | Opens |
| --- | --- | --- |
| Notes from Google Keep | The zip you get from Google Takeout. In Takeout choose only Keep. | `pick.zips` |
| Notes and projects from FocusAnchor | The backup file that FocusAnchor makes. | `pick.anchor` |
| Feeds and channels to follow | A list you type, or a file from a feed reader or from YouTube. | `ImportEvent.Many` |
| Another file | A list of projects, topics or tasks made for this app. Not sure which it is? Take this one. | `pick.any` |

1. "Another file" goes through `ImportModel.sort`, which knows FocusAnchor's file, a zip, a backup of this app and the app's own list files (`readOneFile`, `CORE/sync/OneFiles.kt`): read which kinds there are and name them truly.
2. "Not sure" must hold: a file of subscriptions (`.opml`, `subscriptions.csv`) picked here is unknown today. In `sort`, before `UNKNOWN`: `runCatching { FollowLists.file(copy.inputStream()) }.getOrNull()?.takeIf { it.entries.isNotEmpty() }`: then say "This is a list of feeds. Take Feeds and channels to follow, above." instead of refusing it. Only for text that begins with `<` or a file name that ends in `.csv` or `.opml`: any text at all can be read as lines of names.
3. In `chosen`, the two buttons read "Add FocusAnchor's file" and "Add another zip from Google Takeout"; above "Bring them in": "Picked:" before the names.

**Tests** in `ImportScreenTest`: `eachChoiceSaysWhatItBrings`, `aFeedListIsSentToTheRightPlace`; the pictures at 200%. Old words: "Choose a file", "FocusAnchor's file", "Google Takeout zip", "Add many" (`grep -rn`; the first start and the empty Projects page may lead here with the same words).

### T5 "Bring back a copy" says that it replaces, and names the file (W37, W38)

**Files:** `UI/restore/RestoreScreen.kt`, `RestoreModel.kt`, `UI/bringin/ImportModel.kt`.

1. The first page, under the title: "This puts everything back as it was in a backup. What is here now is replaced by it, and is kept in a file first. You are asked before anything changes." On a phone with nothing on it (`graph.restore.holdsSomething()` false): "This puts everything back as it was in a backup." `RestoreState` gets `holds: Boolean = true`, filled in `init`.
2. Buttons: "Pick the backup folder", under it "The folder the nightly backups go to. The newest good one is taken."; "Pick one zip file", under it "A file named backup-2026-12-26.zip or Everything 2026-12-26.zip." Before anything is asked, the card says what was found: "Copy from 26 December, 02:10: 120 notes, 14 photos." That stays.
3. Refusals name the file and the kinds that would do. `Restore.kt` throws `CantDo(BROKEN_COPY)` for a damaged zip, for a folder without any backup and for a zip that is something else. Tell them apart:

| Case | Words |
| --- | --- |
| a folder with no `backup-….zip` in it | There is no backup in the folder "Documents". Backups are named like backup-2026-12-26.zip. |
| a folder where every backup is damaged | The backups in "Documents" are damaged. Nothing was changed. |
| a zip without `manifest.json` | "photos.zip" isn't a copy from this app. Nothing was changed. |
| a zip that can't be read, or fails its check | "backup-2026-12-26.zip" is damaged, or didn't arrive whole. Nothing was changed. Try another one. |
| the file can't be opened (`NOT_SAVED` in `RestoreModel.open`) | Couldn't open "…". Nothing was changed. |

   In `newest`: `if (zips.isEmpty()) throw CantDo(NO_BACKUP)`. Three constants without a name in `Restore.kt`; `RestoreModel.look` gets the name (`nameOf(uri)` of T1; a folder: `folderName` in `BackupRows.kt`, make it `internal`) and puts it into the words. `Restore` itself must not know names of files. The desktop program uses `Restore` or `Export.check` too? `grep -rn "Restore(\|BROKEN_COPY\|This copy is damaged" app/*/src`: keep its words working.
4. In `ImportModel`: `UNKNOWN`, `NEWER`, `TOO_BIG`, `NOT_SAVED` get the file's name: `"I don't know the kind of file \"$name\" is. I can read: a backup from FocusAnchor, a Google Takeout zip with Keep in it, a list file made for this app, and a list of feeds. Nothing was changed."`; `"\"$name\" was made for a newer version of the app. Nothing was changed."`; `"\"$name\" is too big. Nothing was changed."`; `"Couldn't open \"$name\". Nothing was changed."` (without a name: "that file"). Cut a name at 60 letters with "…" in its middle, so that its ending stays.
5. A zip of another kind isn't refused at once: it is taken for Keep's and named in the report (`report.wrong`): "That isn't a FocusAnchor backup or a Keep export." and the name in small letters under it. Make it one sentence: "\"photos.zip\" isn't a FocusAnchor backup or a Google Takeout zip with Keep in it."

**Tests:** `RestoreScreenTest`: `theFirstPageSaysThatItReplaces`, `aFolderWithoutABackupSaysSo`, `aZipOfAnotherKindIsNamed`; `aDamagedZipSaysSoAndChangesNothing` gets the new words. `ImportScreenTest`: `aFileThatSaysHelloIsNotKnown`, `aFileFromALaterVersionSaysSo`, `aWrongFileIsNamed` get the new words. In `data`: tests that expect "This copy is damaged" (`grep -rn "is damaged" app/*/src/test`).

### T6 "Add many" says what it does (W39)

**File:** `UI/following/AddMany.kt`; `DATA/action/ManySources.kt` for one line.

| Now | New |
| --- | --- |
| title "Add many" | Follow many at once |
| (nothing) | under the title: "I look up each line and show you what I found. Nothing is followed until you say so." |
| field "One address or name a line" | "One on each line"; placeholder "theverge.com\nVeritasium\nr/androiddev"; under it: "Websites, YouTube channels, podcasts or their names." Check in `CORE/feeds/SourceFinder.kt` what it can find; take the example out if it can't |
| button "Look" | "Look them up"; not ready while the field is empty |
| "Choose a file", "A list from any feed reader (OPML), or YouTube's subscriptions.csv from Google Takeout, also in its zip." | "Take them from a file instead"; under it: "From a feed reader: export your feeds there, and pick that file (its name ends in .opml). From YouTube: pick the zip from Google Takeout, or subscriptions.csv in it." |
| "Looking…" | "Looking up 12 lines…" (`ManyState.Looking(count)`; from a file: "Reading the file…") |
| "1 found" | "Found 1 of 2. Take off the ones you don't want." |
| "1 I couldn't read" | "1 line I couldn't read", open from the start when there are 3 or fewer; each shown as `"htp:/example": this isn't an address` |
| "2 you follow already" | stays |
| each found row: title, address | under it what it is and, when it differs, the line it came from: "YouTube channel · from “veritasium”". `Listed` has `kind` and `line`. `kind == null`: "Looked up when you follow it" |
| "Follow 3" | "Follow these 3" / "Follow it" for one |
| nothing found | "I found nothing to follow in these lines.", the bad lines, and "Go back to the lines" with the text still in the field |
| done: "Followed 3 sources" | the same line, then the names: `Done` gets `names: List<String>`, and "Their news comes from now on. You find them under Following, Sources." Check where picked sources stand |
| "2 I couldn't read" after following | "2 I couldn't find, so they aren't followed:" and the lines |

1. Whether a name exists is only found out after the yes (`aPageIsLookedIntoOnlyAfterTheYes` in `ManySourcesTest`: no page is asked before). So the page must not say "found" for a name that nobody looked up: rows with `name = true` or no `kind` say "Looked up when you follow it", and the headline counts them apart: "2 found, 1 to look up when you follow." Read `ManySources.check` for what is known when.
2. `ManySources.follow`, "I couldn't find a feed there." → "I couldn't find any of them, so nothing is followed."
3. Undo on the last page stays; after it: "None of them is followed any more."; keep `Done`'s names empty then.
4. `Found` with every row taken off: the button isn't there; say "Tick at least one."

**Tests:** new `TEST/ui/following/AddManyScreenTest.kt`: `itSaysWhatHappensBeforeAnythingIsFollowed`, `aBadLineIsShownWithItsWords`, `eachRowSaysWhereItCameFrom`, `afterFollowingTheNamesAreThere`, `nothingFoundLeadsBackToTheText`; light, dark, 200%. `ManySourcesTest` with the new line. Other places with the words "Add many": `grep -rn "Add many" app/app/src`.

### T7 Look at the whole way once

A test `theWayOutAndBack` in `RestoreScreenTest`: a graph with a project, a note and a photo; `graph.download(uri, null)`; a second, empty graph; `RestoreModel` with that zip: found, brought back, the same three things are there. It is the only test that joins T1 and T5. If one like it exists already (`foundThenBroughtBackOnAnEmptyPhoneWithWhatIsMissing` uses a backup), give it the downloaded file as a second case.

## Last check of the group

`BackupFolderTest`, `StatusFullTest`, `StatusScreenTest`, `DesktopRowsTest`, `ImportScreenTest`, `RestoreScreenTest`, `AddManyScreenTest`, `SettingRowsTest`, `ProjectFullTest`; data: `BackupJobTest`, `RestoreTest`, `ManySourcesTest`, `BringInTest`; core: `FollowListTest`, `ExportTest`, `OneFilesTest`; desktop: `SettingsTest`.

`grep -rn "Saved the file\.\|passes through\|\"Add many\"\|I couldn't read\"" app/*/src/main` finds nothing.
