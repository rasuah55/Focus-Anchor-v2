# audit-look: handoff

**Done, in main at 53c435f** (1399 tests green): Back closes an open card; side margin once (Shell no longer pads: every screen pads its own sides); long row ends at 200%; TalkBack names/states; More closes after acting; earlier-wording button; note links open, empty note tappable; full dates.

**audit-look2** (copy w28): branch made from main, nothing changed, nothing to commit. All six points left:
1. Notes row tap opens `NoteOf(id)`, Delete gone. Plan: new `NotesEvent.Open`; `Card(open = null)` for a row that leads away. **Trap:** `Screens.NoteOf` goes back on delete, so the Undo line is never seen. Plan: stay, show "You deleted this note." with Undo.
2. `PlanSheet.PlainLine`: Text, not Chip.
3. `res/drawable/ic_notify.xml` from ic_mark (shapes span x 35..74, y 33..72.5); `Notifier.post`.
4. `SettingRows.TextRow`: save on focus lost and dispose; validate `ai.model` (no spaces), `desktop.repo` (empty or owner/name) in one `core` function used by `CommonActions` too. Fine tuning has no text settings; Status does (w19 in progress).
5. Texts in core/data: only action lines and a word search read.
6. Against `drawings/notes.png`: month should omit this year; "Not filed anywhere" vs note's "Not filed"; "Not sure" tag belongs inside card; chips, filter, pictures are PK-N21.

PK-N21's sheet should mention opening a note. No PRD sentences to change.
