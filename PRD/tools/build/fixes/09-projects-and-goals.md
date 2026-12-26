# 09 · Projects and goals

Read `00-rules.md` first. **Needs:** 02-T1, T2, T6, T7 (`Sheet` with a title, `Missing`, `DayPickerDialog(title =)`). T1 needs nothing and may be done before everything else.

**What will be different.** The delete sheet counts right and says which notes stay. "Put to sleep", "Finish", "Drop" and "Delete" each say what they do and that they can be taken back. Dropping asks why, and both can be given an earlier day. The project's settings explain themselves. My last note on a project is named as that, and opens. A project can be deleted from the list.

## The problems

| Problem | What was seen | Sure? | Task |
| --- | --- | --- | --- |
| C13 | "You wrote: …" on a project and in the digest ends in dots, and nothing there leads to the whole note. (Seen 4 times, *bothers*) | yes | T5 |
| W01 | Deleting a project with "Delete the notes too" says "Its 50 notes go too", but notes that also stand in another place stay. In the test 34 of 50 went. The sheet counts all of them (`DeletedSection.kt:48`, `LogModel.kt:127`). (Seen 3 times, *bothers*) | yes | T1 |
| W40 | "Put to sleep", "Finish", "Drop" and "Delete" stand under each other in the same look, without a word on how they differ or what can be taken back. (Seen about 10 times, *stops you*) | yes | T2 |
| W41 | In a project's settings: "Field", "Repository link" and "Add tasks by itself" aren't plain; "Sensitive" and "Goal" don't say what they do. (Seen about 5 times, *stops you*) | yes | T4 |
| W45 | "Add a line" asks only for "Where it stands" and doesn't say what is saved, or where. (Seen 3 times, *bothers*) | yes | T5 |
| W46 | "You wrote: …" under a project's title doesn't say that it is my last note there. (Seen 3 times, *bothers*) | yes | T5 |
| W67 | "Last worked on" says "7 minutes ago" in one row and "Thursday" in the next. (*small*) | yes | T6 |
| P05 | Finishing or dropping a project shows no date and doesn't let one be set; it is always today. (Seen 3 times, *bothers*) | yes | T3 |
| P06 | Dropping a project asks "What came out of it?" and not why it is dropped. (Seen 2 times, *bothers*) | yes | T3 |
| P22 | A project can be deleted only on its own page under "More", not from the list. (Seen 3 times, *bothers*) | yes | T7 |
| P37 | A replaced decision doesn't say by what it was replaced. By the code it does. (Seen 2 times, *bothers*) | `?` | T8 |
| P38 | After both milestones were ticked, "You got there" didn't come. By the code it does. (Seen once, *bothers*) | `?` | T8 |

## Tasks

### T1 The delete sheet counts right (W01)

**File:** `UI/log/DeletedSection.kt`, `ProjectDeleteSheet`. Notes: `sheet.notes` is all of them, `sheet.onlyHere` the ones in no other place. Only the second ones are deleted (`MoreModel.delete`, `LogModel`, `BoxModel`); that is right and stays.

1. Above the composable:

```kotlin
/** What happens to the notes of a project that is deleted. all = its notes; only = those that stand nowhere else. */
internal fun notesWords(all: Int, only: Int, delete: Boolean): String {
    fun n(count: Int) = if (count == 1) "1 note" else "$count notes"
    val elsewhere = all - only
    return when {
        all == 0 -> "It has no notes."
        !delete -> if (all == 1) "Its note stays." else "Its ${n(all)} stay."
        only == 0 -> "Its notes stay, because each is in another place too."
        elsewhere == 0 -> if (all == 1) "Its note goes too." else "Its ${n(all)} go too."
        else -> "${n(only)} ${if (only == 1) "goes" else "go"} too. ${n(elsewhere)} ${if (elsewhere == 1) "stays" else "stay"}, because ${if (elsewhere == 1) "it is" else "they are"} in another place too."
    }
}
```

2. The `Text(if (sheet.deleteNotes) …)` becomes `Text(notesWords(sheet.notes, sheet.onlyHere.size, sheet.deleteNotes), …)`, same style.
3. The switch row is drawn only when `sheet.onlyHere.isNotEmpty()`: with none, it would do nothing.
4. Under the switch, before the buttons, a caption in `inkMuted`: "You can bring it back from Recently deleted, in Settings, for 30 days." The 30 is `Settings.binDays`: give `ProjectDelete` a last field `binDays: Int = 30` and fill it at the three places that build one (`grep -rn "ProjectDelete(" app/app/src/main`) with `graph.settings.get(Settings.binDays)`.

**Tests** in `LogScreenTest`: `theDeleteSheetCountsWhatGoes`: 50 notes, 34 only here, switch on: "34 notes go too. 16 notes stay, because they are in another place too."; switch off: "Its 50 notes stay."; none only here: no switch. A plain test of `notesWords` with (0,0), (1,1), (1,0), (3,2), (3,3). Old tests to change: `grep -rn "notes go too\|notes stay" app/*/src/test`.

### T2 Four ways to end a project, each with its words (W40)

**File:** `UI/projects/ProjectMore.kt`, `MoreSheet`. `Line` has the parameter `under` for a small line below its words.

| Row | Under it |
| --- | --- |
| Put to sleep | It leaves the list until you open it again. Nothing is lost. |
| Finish | It is done. Its open tasks and notes stay. You can open it again. |
| Drop | You won't go on with it. Its open tasks and notes stay. You can open it again. |
| Delete | It goes to Recently deleted. You choose what happens to its notes. |

1. The four stand together under a small heading `Text("When you stop working on it", Modifier.padding(top = Look.space.l).semantics { heading() }, style = Look.type.label, color = Look.colors.inkMuted)`, after "Settings of this project", as the last part of the sheet. "Download" moves above that heading: it ends nothing.
2. Check each sentence against `DATA/action/ProjectState.kt` before you write it: finishing changes the state, stops timers and ends the project's watch; it touches no task or note. If a sentence isn't true, write what is and report it.
3. The words "Look for opportunities", "Ideas for posts" and so on are given by plan 07 for all More menus; don't change them here.

**Tests** in `ProjectFullTest`: `eachWayToStopSaysWhatItDoes` (the four small lines are displayed after a scroll); the pictures `moreAsAPicture`, `moreDark`, `moreLarge` are drawn anew: look at them.

### T3 Finish and drop: why, and which day (P05, P06)

**Files:** `UI/projects/ProjectSheets.kt` (`EndSheet`), `ProjectScreen.kt`, `ProjectModel.kt`, `CORE/action/Action.kt`, `DATA/action/ProjectState.kt`, `UI/projects/ProjectTop.kt`.

1. `Action.SetProjectState` gets a last field: `val day: String? = null` (an ISO date; null = now). It is only a field with a default, so old log lines are still read.
2. In `setProjectState`, before `ctx.store.write`:

```kotlin
val clock = ctx.store.clock
val day = a.day?.let { runCatching { LocalDate.parse(it) }.getOrNull() ?: throw CantDo("I don't know that day.") }
if (day != null && day > clock.today()) throw CantDo("Pick today or an earlier day.")
// Noon of that day: a time of its own that no change of the clock moves into another day.
val at = day?.takeIf { it < clock.today() }?.atTime(12, 0)?.atZone(clock.zone())?.toInstant()?.toEpochMilli()
```

   Inside the write use `at ?: now` for `ProjectChange.at` when `ends`, and for `stateSince`. `updatedAt` stays `now`. Everything else stays.
3. `ProjectEvent.End` gets `val day: LocalDate? = null`; the model passes `event.day?.toString()`.
4. `EndSheet` becomes (title and about through `Sheet`, 02-T1):

| | Finish | Drop |
| --- | --- | --- |
| title | Finish this project | Drop this project |
| about | the project's name | the project's name |
| first line | Its open tasks and notes stay. You can open it again. | the same |
| field | What came out of it? You can leave this empty. | Why do you drop it? You can leave this empty. |
| row | `Line("Finished on", { picking = true }, end = dayWord)` | `Line("Dropped on", …)` |
| button | Finish it | Drop it |
| second button | Keep it open | Keep it open |

   `dayWord` = "Today", or "3 December" (`DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH)`, with the year when it isn't this one). `picking` opens `DayPickerDialog(title = "Finished on" / "Dropped on", start = chosen)`. `EndSheet` gets `today: LocalDate`: `more.today` isn't known in `Sheets`; add `today` to `ProjectPage` from `graph.clock.today()` if it has no such field.
   A day after today: under the row `Missing("Pick today or an earlier day.")` and the button isn't ready.
5. The answer is stored as before (`endReason`, and one note in the project). `Readable.kt` writes "Ended because: ": that reads wrongly after "What came out of it?". Make it "Ended because: " for DROPPED and "What came out of it: " for FINISHED.
6. "drop Photo book" typed into the box (`Commands.kt`, `state(…)`) drops at once, without a question; it can be undone. That stays.

**Tests:** `ProjectStateTest` (data): `anEarlierDayIsKept` (`stateSince` and the change are on that day), `aLaterDayIsRefused`, `undoBringsTheOldDayBack`. `ProjectSheetsTest`: `droppingAsksWhy`, `theDayCanBeChanged`; the old `endSheetKeepsItOpenWithoutAReason` and `finishKeepsTasksAndReopenMakesItActive` get the new words. If a test compares every action with a written list (`grep -rln "set_project_state" app/*/src/test`), add the field there.

### T4 The project's settings explain themselves (W41)

**File:** `UI/projects/ProjectSheets.kt`, `SettingsSheet`.

| Now | New label | Under it, caption in `inkMuted` |
| --- | --- | --- |
| Other names | Other names you use for it | A note with one of these names is filed here. Put commas between them. |
| Field | Subject area, such as cooking | Used to find fitting opportunities and ideas for posts. |
| Repository link | Link to its code on GitHub | Only for projects with code. The page then shows when something last changed there. |
| Goal | Which goal is it part of? | (nothing) |
| Add tasks by itself | Make tasks from my notes here | When a note says something is to be done by a day, a task is added. You can undo each one. |
| Sensitive | Keep this project private | Its notes are not sent to the AI, not searched for on the web and not used for posts. |

1. The two last ones are `TickRow`s now; use `SwitchRow(text, on, onChange = …)` of plan 03-T4 if it is there, else keep `TickRow`; the caption is a `Text` of its own right under it.
2. **Check before you write.** "Make tasks from my notes": read `DATA/action/TaskFromNote.kt` and `CORE` `AutoTask.decide`; "private": read `DATA/query/Sensitivity.kt` and who asks it (`grep -rn "sensitivity\.\(of\|why\)" app/data/src/main`). On the page there is a button "Use AI for this" for such a project: so the sentence is "… not sent to the AI unless you ask". Write what the code does.
3. "None" among the goals becomes "No goal". Without any goal nothing is shown, as now.
4. "Sensitive" is also a word in the box, on notes and in topics. Don't rename it there: the tag on the page stays "Sensitive". So that both are found, the label here is "Keep this project private (sensitive)".

**Tests** in `ProjectSheetsTest`: `theSettingsSayWhatTheyDo` (all captions there after scrolling), a picture at 200%; and the old labels in tests.

### T5 My last note, and "Add a line" (C13, W46, W45)

**Files:** `CORE/projects/Return.kt`, `UI/projects/ProjectModel.kt`, `ProjectTop.kt`, `ProjectScreen.kt`, `UI/today/TodayScreen.kt`.

1. In `Return.kt` "You wrote: \"…\"" is made in two places: `afterWork` and `leftOff`. Both become `Your last note here: "…"`: put `const val LAST_NOTE = "Your last note here: "` in the file and use it in both. In `leftOff` the line is the newest thing done on that day; for a note that is its newest note, so the words are true.
2. `Summary` gets a last field `noteId: String? = null`: the id of the note whose words stand in that line. `afterWork` and `leftOff` return their note's id with the line (a `Pair<String, String?>`); all other lines have none.
3. `ProjectPage` gets `lastNoteId: String?` from it. (`newestNote` is another thing: it may be a page I saved.) In `ProjectTop`, before `else -> Said(…)`:

```kotlin
line.startsWith(LAST_NOTE) && state.lastNoteId != null ->
    Line(line, { go(Route.NoteOf(state.lastNoteId)) }, modifier = Modifier.semantics { onClick(label = "Read the whole note", action = null) })
```

   So a tap on the cut line opens the whole note, not a longer line.
4. On Today, "Pick up again" says "Left off: …" with the first line of the newest note, and a tap opens the project. That stays, now that the project's page leads to the note. Search the digest for the quoted words: `grep -rn "You wrote" app/*/src/main`. The testers saw them in a digest too: if a row there quotes a note, its tap must open that note; if grep finds only `Return.kt`, `Posts` and `OppChecks`, write "in the digest it was the project's line" in the report.
5. **W45.** `FieldSheet("Add a line", "Where it stands", "Save")` becomes title "Add a line", about the project's name, label "Where does it stand? For example: cover is done, pages next", `missing = "Write a few words."`, and under the field the caption "Saved as a note in this project. It is shown first when you come back." (the parameter `below`). Button "Save the line".
   The message after it: read what `addLine` in `ProjectModel.kt` returns; it must say "Saved a note in Photo book", with Undo.

**Tests:** `ReturnTest` and `ProjectPageRulesTest`: the new words, `theLastNoteHasItsId`. `ProjectScreenTest`: `myLastNoteOpens` (a tap sends `Route.NoteOf`), and for a cut one too. `ProjectPageTest`: `aLineSaysWhereItGoes`. Old words in `MomentsTest`, `ProjectPageTest`, `ProjectScreenTest`, `ReturnTest`, `ProjectPageRulesTest`. `Readable` or a golden file may hold them too: `grep -rn "You wrote: " app`.

### T6 "Last worked on" reads the same in every row (W67)

**File:** `UI/projects/ProjectsModel.kt`, `item(…)`. The sentence says "Last worked on" and then "7 minutes ago". Take the "on" out of the sentence and leave `ageWords` as it is:

```kotlin
muted = "Last worked " + ageWords(r.lastWorkAt, now, zone).let { if (it == "just now") "a moment ago" else it },
```

It then reads "Last worked 7 minutes ago", "Last worked on Thursday", "Last worked in October". Remove the comment above the old line and the `removePrefix`.

**Tests** in `ProjectsScreenTest`: `theAgeReadsAsASentence` for minutes, this morning, on Thursday, last week, in October; old words "Last worked on " in tests.

### T7 Delete a project from the list (P22)

**Files:** `UI/projects/ProjectsScreen.kt`, `ProjectsModel.kt`.

1. Holding a row already means "do something with this" elsewhere in the app (`Line(onHold =, holdLabel =)`, `Modifier.combinedClickable`). `ProjectRowItem` gets `onHold: () -> Unit`; its `clickable` becomes `combinedClickable(role = Role.Button, onLongClickLabel = "More", onLongClick = onHold, onClick = onTap)`.
2. Holding alone isn't found. So the row also gets a visible way: at the right, in place of "›", `PlainButton("More", onHold)` with `contentDescription = "More: ${p.title}"`. The whole row still opens the project. The button must be outside `semantics(mergeDescendants = true)`, or a screen reader and a test can't find it: put that modifier on the inner `Column` with the words.
3. A sheet `Sheet(title = "This project", about = p.title)` with four lines: "Open it", then "Put to sleep" (only when ACTIVE) or "Wake it" (only when ASLEEP) or "Open it again" (FINISHED, DROPPED), then "Rename", then "Delete", with the small lines of T2 under "Put to sleep" and "Delete". Finish and Drop are not here: they ask something, and the project's page does that.
4. `ProjectsEvent` gets `Sleep(id)`, `Wake(id)`, `Rename(id, name)`, `AskDelete(id)`, `SetDeleteNotes(on)`, `ConfirmDelete`, `CancelDelete`; `ProjectsState` gets `delete: ProjectDelete? = null`. Move the work out of `MoreModel.askDelete` into one function and use it in all four places that do the same now (`MoreModel`, `LogModel`, `BoxModel`, here):

```kotlin
/** What the delete sheet asks about: the project's notes, and which of them stand nowhere else. */
suspend fun projectDelete(graph: AppGraph, id: String): ProjectDelete? {
    val project = graph.store.get(Tables.project, id) ?: return null
    val notes = graph.db.projectQueries().notes(id).map { it.id }
    val only = notes.filter { graph.db.logQueries().otherPlaces(it, id) == 0 }
    return ProjectDelete(id, project.title, notes.size, only, deleteNotes = false, binDays = graph.settings.get(Settings.binDays))
}
```

   in `UI/log/DeletedSection.kt`. Deleting and its one Undo: as `MoreModel.delete` does it, with `Undoing.together` of plan 01-T5 if it is there.

**Tests** in `ProjectsScreenTest`: `aProjectIsDeletedFromTheList`: "More" on its row, "Delete", the sheet, "Delete": the row is gone, Undo brings it back; `aRowStillOpens`; pictures light and at 200%: the title isn't squeezed to one letter a line.

### T8 The ones only seen on the emulator

| ID | Test, class | What it does | If it is real |
| --- | --- | --- | --- |
| P37 | `aReplacedDecisionNamesItsFollower`, `ProjectSheetsTest` | with a model: add "Print at Printly", replace it with "Print at home"; open "Replaced and withdrawn · 1" and the card: "Replaced on … by: Print at home" is displayed | `ProjectModel.item` looks for the new one in `facts.decisions`; if it isn't in there (a limit in the query, a deleted follower), read it with `graph.store.get(Tables.decision, id)`. In any case show this line on the closed card too: `line =` in `DecisionCard` takes `item.note` when it isn't null, so nobody needs to open it |
| P38 | `bothMilestonesTickedAsks`, `GoalScreenTest` | with a model: a goal with two milestones; tick one, then the other: "You got there. Keep it on the list, or put it away?" is displayed; Undo, tick again: it is there again; tap "Keep it", untick and tick: it is not asked again | `askReached` needs all ticked, the goal ACTIVE and no status `asked:goal:<id>`. The tester's goal may have been answered before. The question stands above the milestones: when the last one is ticked further down, it is out of sight. Put it, in `GoalScreen`, right after the milestones instead (after `items(state.milestones…)`), which is where I am looking. Do this move also when the test passes |

## Last check of the group

`ProjectFullTest`, `ProjectPageTest`, `ProjectScreenTest`, `ProjectSheetsTest`, `ProjectsScreenTest`, `ProjectRepoTest`, `LogScreenTest`, `GoalScreenTest`, `BoxModelTest`, `MomentsTest`; data: `ProjectStateTest`, `ProjectActionsTest`; core: `ReturnTest`, `ProjectPageRulesTest`, `ExportTest`, `OneFilesTest`.

`grep -rn "You wrote: \|Last worked on\|\"Repository link\"\|\"Add tasks by itself\"" app/*/src/main` finds nothing.
