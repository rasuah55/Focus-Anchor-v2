# 07 · Notes

Read `00-rules.md` first. **Needs:** 01 (keyboard), 02-T8 (the filing sheet, with "Done" above the list). T1 needs nothing and may be done first.

**What will be different.** While I write, bold looks bold and a heading looks like one. The buttons show what is on under the cursor, and a second tap takes it off. A note says that it is pinned, archived or sensitive, in the note and in the list. Several notes can be chosen from a visible word.

## The problems

| Problem | What was seen | Sure? | Task |
| --- | --- | --- | --- |
| W58 | "Look for opportunities", "Check back" and "Earlier wording" in a note's More menu are the app's own words. (*bothers*) | yes | T5 |
| P23 | Filing a note: the search for a place and "Done" are only there once "Another place, or several" is open. (Seen 2 times, *bothers*) | yes | T6 |
| P24 | Choosing several notes, and then "Pin", "Archive" or "Delete", isn't hinted at anywhere on the page. (Seen 2 times, *bothers*) | yes | T7 |
| P36 | After a note is marked sensitive and opened again, nothing on it says so. By the code there is a mark. (Seen 2 times, *bothers*) | `?` | T8 |
| T11 | While a note is being written, Bold, Italic, Heading, List and Checkbox put only marks into the text (`**`, `[ ]`). How it looks shows after leaving the note's text, and nothing says so. (Seen about 10 times, *bothers*) | yes | T3 |
| S12 | Bold, Italic, Heading, List and Checkbox look the same whether they are on for the words under the cursor or not. (Seen about 15 times, *bothers*) | yes | T2 |
| S13 | An open note doesn't say that it is pinned or in the archive. Only the words in its More menu change, to "Unpin" and "Take out of the archive". (Seen about 6 times, *bothers*) | yes | T4 |
| S14 | In the list of notes a card can say "Pinned" or "Not sure", but not that the note is sensitive, so the filter "Sensitive" seems to do nothing. (Seen 4 times, *bothers*) | yes | T4 |
| S24 | The "Sensitive" switch in a note's More menu looks off right after it was turned on. By the code it follows the note. (Seen about 7 times, *stops you*) | `?` | T8 |
| S26 | While filing a note in several places, the ticks are gone after scrolling. (Seen 3 times, *stops you*) | `?` | T6 |
| E03 | In a note, a second tap on Bold or Italic doesn't take the marks away but adds more: `**` becomes `****`, and so on (`core/notes/Markdown.kt:150`). Without selected words, the first tap already leaves empty marks behind. Heading, List and Checkbox do switch back. (Seen about 12 times, *stops you*) | yes | T1 |
| E19 | "Make it a task" on a note takes its first line. When the whole note is one long line, the whole note becomes the task. (Seen 3 times, *bothers*) | yes | T5 |

## Tasks

### T1 A second tap takes the marks off (E03)

**File:** `CORE/notes/Markdown.kt`, function `wrap`; `MarkdownTest`.

```kotlin
/** Puts the mark round the words, or takes it off when it is there. No words chosen: the word the cursor is in. */
private fun wrap(text: String, s: Int, e: Int, mark: String): Pair<String, IntRange> {
    val (from, to) = if (s == e) wordAt(text, s) else trimmed(text, s, e)
    val m = mark.length
    // The marks are part of what is chosen: "**bold**".
    if (to - from >= 2 * m && isMark(text, from, mark) && isMark(text, to - m, mark))
        return (text.substring(0, from) + text.substring(from + m, to - m) + text.substring(to)) to IntRange(from, to - 2 * m - 1)
    // The marks stand round it.
    if (isMark(text, from - m, mark) && isMark(text, to, mark))
        return (text.substring(0, from - m) + text.substring(from, to) + text.substring(to + m)) to IntRange(from - m, to - m - 1)
    val out = text.substring(0, from) + mark + text.substring(from, to) + mark + text.substring(to)
    return out to IntRange(from + m, to + m - 1)
}

/** Exactly this mark at [at]: "*" isn't one half of "**". */
private fun isMark(text: String, at: Int, mark: String): Boolean {
    if (at < 0 || !text.startsWith(mark, at)) return false
    if (mark != "*") return true
    var from = at; while (from > 0 && text[from - 1] == '*') from--
    var to = at; while (to < text.lastIndex && text[to + 1] == '*') to++
    return (to - from + 1) % 2 == 1
}

private fun wordAt(text: String, at: Int): Pair<Int, Int> {
    var s = at; while (s > 0 && text[s - 1].let { it.isLetterOrDigit() || it == '\'' }) s--
    var e = at; while (e < text.length && text[e].let { it.isLetterOrDigit() || it == '\'' }) e++
    return s to e
}

/** Blanks at the ends stay outside: "** word**" isn't bold. */
private fun trimmed(text: String, s: Int, e: Int): Pair<Int, Int> {
    var a = s; while (a < e && text[a].isWhitespace()) a++
    var b = e; while (b > a && text[b - 1].isWhitespace()) b--
    return if (a == b) s to s else a to b
}
```

With the cursor between two blanks (no word): the empty marks are put there, as now, with the cursor between them; a second tap takes them away again (the "round it" case with `from == to`). **An empty range:** `IntRange(x, x - 1)` is how an empty selection is given back; `FormatRow` reads `range.last + 1`, so the cursor is at `x`.
A selection over several lines: `**` doesn't work across lines. Do it per line: split at `\n`, wrap each line that isn't blank; if every such line is bold already, take it off everywhere.

**Tests** (`MarkdownTest`): on, off, on again gives the first result; for both marks; "***both***": Italic off leaves "**both**"; Bold off leaves "*both*"; the cursor in a word; the cursor nowhere, twice: the text is as before; a selection with blanks at its ends; two lines. The old test `boldWrapsTheSelectionAndKeepsItSelected` stays green.

### T2 The buttons show what is on (S12)

**Files:** `CORE/notes/Markdown.kt`, `UI/note/Editor.kt` (`FormatRow`).

1. In `:core`: `fun active(text: String, start: Int, end: Int): Set<Button>`: BOLD/ITALIC when the cursor or the selection stands inside such marks on its line (use `marks` of T3); HEADING, LIST, CHECKBOX when every line touched is one.
2. `FormatRow`: each button becomes `FormatButton(name, on, onTap)`: the size of a `PlainButton`, with `toggleable(on, role = Role.Switch)`; when on: background `ink`, letters `bg` (as a chosen chip, 03-T1). The words "Bold" and "Italic" are drawn in bold and in italics.
3. The row scrolls sideways in one line (`horizontalScroll`) instead of taking two lines at large text.

**Tests:** a table for `active`; `NoteScreenTest.theButtonsShowWhatIsOnUnderTheCursor`; picture.

### T3 The text looks right while I write (T11)

**Files:** `CORE/notes/Markdown.kt`, `UI/note/Editor.kt`.

The marks stay in the text, but pale; the words between them already look as they will. Only colours and letters change, never the text, so the cursor stays right.

1. In `:core`:

```kotlin
enum class Look { BOLD, ITALIC, HEADING, MARK }
/** Which parts of the plain text look how. MARK = the signs themselves. */
data class Styled(val range: IntRange, val look: Look)
fun marks(text: String): List<Styled>
```

   (Name the enum `Shape` if `Look` collides with an import in `Editor.kt`.) Use the regular expressions the file has for `blocks`/`spans`, so that both read the text alike.
2. In `NoteEditor`: `visualTransformation = remember { VisualTransformation { t -> TransformedText(styled(t), OffsetMapping.Identity) } }`. `styled`: BOLD → `FontWeight.Bold`; ITALIC → italic; HEADING → the size of `Look.type.title`; MARK → `inkMuted`. "- [ ] " at the start of a line stays as it is, pale.
   For a text of more than 20,000 letters: only lines near the cursor, or no style at all, so that typing stays quick. Measure: 20,000 letters in under 16 ms in a unit test on `marks`.
3. "Done" for writing: at the right end of the `FormatRow` a `PlainButton("Done")` that ends editing (`LocalFocusManager.current.clearFocus()`).

**Tests:** `marks` as a table; for 200 random texts `marks` never throws and every range is inside the text; `NoteScreenTest.whileWritingBoldIsBold`: read the `TextLayoutResult`s span styles through `SemanticsActions.GetTextLayoutResult`; picture `note-editing`.

### T4 Pinned, archived, sensitive are said (S13, S14)

1. `note/NoteScreen.kt`: under the chips of the places one `FlowRow` with `Tag`s: "Pinned", "In the archive"; `SensitiveTag` and "Not sure" move into the same row.
2. `notes/NotesModel.kt`: `NoteItem` gets `sensitive: Boolean`. Take it from where the chip `NotesChip.SENSITIVE` (`NoteShow.SENSITIVE`) takes it, so that the filter and the word always agree: a note can also be sensitive through its project. `NotesScreen`: `tags` gets `"Sensitive".takeIf { note.sensitive }`, after "Pinned".

**Tests:** `NoteScreenTest.aPinnedNoteSaysSo`, `anArchivedNoteSaysSo`; `NotesModelTest.aNoteUnderASensitiveProjectSaysSensitive`; `everyNoteUnderTheFilterSaysSensitive`.

### T5 The More menu in plain words; "Make it a task" asks (W58, E19)

1. `MoreContent` (`note/FilingSheet.kt`):

| Now | Becomes |
| --- | --- |
| Earlier wording | Look at earlier versions of this note |
| Make it a topic | Follow news about this |
| Look for opportunities | Look for grants, jobs and events that fit |
| Check back | Show it to me again on a day |
| Make it a task / project / goal | stay |

   The same words in the More menus of a project, a topic and a finding: `grep -rn "\"Check back\"\|\"Look for opportunities\"\|\"Earlier wording\"" UI`. "Look for opportunities" is also a typed command: that one stays (`Commands.kt`).
2. **E19.** "Make it a task" opens the sheet `FieldSheet("Make it a task", about = "The note stays as it is.", …)` with the words filled in, to change before "Add task". The words: the first sentence of the first line, `cutAtWord(…, 80)` (05-T1). `NoteEvent.MakeTask` opens it (`ui.askTask = words`), `NoteEvent.MakeTaskOf(words)` runs the action. The same for project (at most 60 letters) and goal.
   `firstLine(…)` itself (`take(140)`) is used for labels too: make it `cutAtWord(…, 140)`.

**Tests:** `NoteScreenTest.makeItATaskShowsTheWordsFirst`; `aLongNoteGivesAShortTask`; the old tests that tap "Make it a task" confirm now.

### T6 Filing: search is there at once, ticks stay (P23, S26)

**File:** `UI/note/FilingSheet.kt`, `FilingContent`.

1. The guesses first, as now, under "Best guesses". Under them, always there: the search field, "Done" (02-T8) and the list of places. The fold "Another place, or several" and `state.another` go, with `NoteEvent.Another`; look at who else uses it (`notes/`).
2. What is ticked stands first in the list, under "Chosen": then a tick that was scrolled away isn't lost from sight. The search doesn't hide what is ticked.
3. By the code the ticks are kept in the model (`FilingState.ticked`). Test: `theTicksStayAfterScrollingAndSearching`: 30 places, tick 2 and 25, scroll up and down, type, empty the field: both ticked; "Done" files under both.

### T7 Choosing several notes (P24)

`notes/NotesScreen.kt`: beside "New note" a second `PlainButton("Choose several")`, only with two notes or more: `on(NotesEvent.StartChoosing)`. Today "choosing" means `chosen.isNotEmpty()`; add `choosing: Boolean` to the state, true also with none chosen yet; the title then says "Tap the notes you want". `ChosenBar` gets its six things in words, "Pin" and "Archive" too, in a `FlowRow`, so the extra sheet (`chosenMore`) goes; with none chosen they aren't ready. "Sensitive" becomes "Mark as sensitive".

**Tests:** `chooseSeveralStartsWithNone`, `backLeavesChoosing`, `theBarHasAllItsButtons`; `aLongPressChoosesATapAddsAndBackLetsGoWithoutLeaving` stays green.

### T8 The ones only seen on the emulator (P36, S24)

- **S24.** `NoteScreenTest.theSensitiveSwitchFollowsTheNote`, with the real `NoteModel`: open More, tap "Sensitive": the switch is on without closing the sheet (`assertIsOn`); close, open again: on; off again. If it is off at first: `MoreSheet` gets `state.sensitive`, which comes from the database with a delay; keep the tapped value in the sheet until the state has it: `var shown by remember(sensitive) { mutableStateOf(sensitive) }`.
- **P36.** `aSensitiveNoteSaysSoWhenItIsOpenedAgain`: `state.marked` isn't null after a new model reads it; "Sensitive" is displayed. `SensitiveTag(it.from)`: with `from` set it says why ("because of Photo book"). If it stands below the fold at 200%: T4 puts it on top.

## Last check of the group

Classes: `ui.note.*`, `ui.notes.*`, `NewNoteTest`, `ui.LookAuditTest`, `ui.box.*`; in `:core` `notes.*`.
