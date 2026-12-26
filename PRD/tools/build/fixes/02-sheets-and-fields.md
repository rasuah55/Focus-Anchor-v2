# 02 · Sheets and fields

Read `00-rules.md` first. **Needs:** `01-T3` (keyboard) in `Sheet.kt`; if it isn't there, do it first, it is small.

**What will be different.** Every sheet says what it does and what it is about. A sheet that goes on below shows that it does. A choice that is already set has a ✓. A Save that can't save looks quiet and says why. Day and time pickers start at what is set, and a time that doesn't exist is refused.

## The problems

| Problem | What was seen | Sure? | Task |
| --- | --- | --- | --- |
| C07 | The More menu of a note is longer than the screen, about 11 rows. "Delete" is cut in half at the bottom, and nothing shows that the menu scrolls. Also on an idea for a post and on a habit or finding. (Seen about 23 times, *bothers*) | yes | T1 |
| C08 | The list of topics to choose from (28) is cut in the middle of its last row, and nothing shows that there is more. (Seen 7 times, *bothers*) | yes | T1 |
| C09 | "Another place, or several": nothing shows whether the list of places goes on, and no Done is in sight. (Seen once, *bothers*) | yes | T1, T9 |
| C26 | "A habit needs a name." appears at the bottom of Projects, far from the field it is about. (Seen once, *small*) | yes | T7 |
| C27 | "Take a break" doesn't say which habit it is for; the name is behind the sheet. (Seen once, *bothers*) | yes | T3 |
| W05 | "Give it a name and a format." stays when the format is filled and only the name is missing (adding a place for posts). (Seen once, *bothers*) | yes | T7 |
| W14 | The More menu of a note has no title and doesn't name the note, though "Delete" and "Sensitive" are in it. (Seen about 8 times, *bothers*) | yes | T3 |
| W15 | The More menu of a topic, a project and a card on Today doesn't name it either, though "Stop", "Drop" and "Delete" are in it. (Seen about 7 times, *bothers*) | yes | T3 |
| W16 | "Move" names neither the task nor that it is about the day. (Seen 3 times, *bothers*) | yes | T3 |
| W17 | "Check back" doesn't name the note, decision or project, nor which day "In two weeks" is. Afterwards "Check back on 28 December" doesn't say what will happen on that day. (Seen about 7 times, *bothers*) | yes | T4 |
| W18 | "Replace it" doesn't name the decision that is replaced. (Seen about 4 times, *bothers*) | yes | T3 |
| W19 | The sheet for filing doesn't name the note it files. (Seen about 4 times, *bothers*) | yes | T3, T9 |
| W20 | The sheets to choose a topic or a project say only "Topic", or nothing. (Seen about 6 times, *bothers*) | yes | T3 |
| W22 | "Take a break" and "New habit" don't say that they are about a habit, or which one. The day picker for the break doesn't say whether it is for the start or the end. (Seen about 6 times, *bothers*) | yes | T3, T6 |
| W23 | "Pause" shows only "Until I say" and "Until a date". (Seen 2 times, *bothers*) | yes | T3 |
| W24 | Adding a place for posts has no title; a saved place looks like a new one. (Seen 2 times, *bothers*) | yes | T3 |
| W48 | "Let it go" and "Delete" stand among harmless words in the same look. (Seen 3 times, *bothers*) | yes | T10 |
| W69 | A typed number outside its range seems to be taken: 9 where 0 to 5 is allowed. By the code it is marked as wrong and not saved. (Seen once, *bothers*) | `?` | T5 |
| P08 | The Filter sheet shows headings such as "Topic", "Project" and "Source" with nothing under them when there is nothing to choose. (Seen 2 times, *bothers*) | yes | T8 |
| P19 | The list of topics to filter by has no "All topics". A second tap on the chosen topic takes the filter away, or "Clear filters" outside the sheet; the sheet says neither. (Seen 2 times, *bothers*) | yes | T8 |
| P21 | "Change time": another day can be picked by a tap on the date that is shown, which looks like a chosen answer and not like a button. (Seen once, *bothers*) | yes | T6 |
| T02 | A sheet with an empty field: "Add it", "Add goal", "Look", "Rename it" or "Save" does nothing and doesn't say that something is missing. The one for a decision does say it. (Seen about 6 times, *bothers*) | yes | T7 |
| T03 | A number in Settings that is empty or out of range: "Save" does nothing. The field turns to its error look, and only the small "From 0 to 5" gives the reason. (Seen 4 times, *stops you*) | yes | T5 |
| T17 | The filter chips "Date", "Topic", "Opened" and "Filter" open nothing. By the code each opens a sheet; Topic and Project are empty when there is nothing to choose. (Seen about 9 times, *bothers*) | `?` | T11 |
| T18 | "More" on a project, a topic, a note, an idea for a post and a finding opens nothing. (Seen about 15 times, *stops you*) | `?` | T11 |
| T25 | "Make it a goal" and "Make it a topic" in a note's More leave the sheet open. By the code it closes. (Seen 3 times, *bothers*) | `?` | T11 |
| T26 | "Earlier wording" shows nothing. By the code a sheet opens, and says so when there is none. (Seen 3 times, *bothers*) | `?` | T11 |
| S08 | A task's Project, Day, Move, Deadline, Energy and Repeat open without a mark on what is set now. Length opens empty. (Seen about 18 times, *bothers*) | yes | T4 |
| S09 | "Move under an area" doesn't mark the area a topic is in. (Seen once, *bothers*) | yes | T4 |
| S11 | A calendar opened from a task starts without the day that is set. (Seen 2 times, *bothers*) | yes | T6 |
| S18 | "In two weeks" under Check back is filled blue like a choice already made. It is only the suggested one. (Seen 4 times, *bothers*) | yes | T4 |
| S19 | When filing a note, the first guess is filled blue, also when the note is filed somewhere else. (Seen 3 times, *bothers*) | yes | T9 |
| S20 | "Save" and "Replace it" stay bright blue while the field is empty or wrong. (Seen 5 times, *bothers*) | yes | T2, T7 |
| S25 | The calendar says "Selected date" and shows no date. (Seen 5 times, *bothers*) | `?` | T6 |
| E21 | A time that isn't possible is taken all the same: hour 25 became 02:00, minute 75 became 07. (Seen 4 times, *bothers*) | `?` | T5 |

## Words used everywhere

- **Title** of a sheet: what I do here ("Pause", "Move to another day"). **About**: the name of the thing, as it is written, in a muted line under the title. No quotes, at most two lines.
- A More sheet has the title "This note", "This topic", "This project", "This finding", "This opportunity", "This digest" and the thing's name as about.
- What is set now has `✓` at its end.

## Tasks

### T1 `Sheet` gets a title, an about line and a sign that it goes on

**File:** `UI/parts/Sheet.kt`, `TEST/PartsTest.kt`.

1. New signature; the order matters, so that all old callers still compile:

```kotlin
@Composable fun Sheet(onDismiss: () -> Unit, modifier: Modifier = Modifier, title: String? = null, about: String? = null, content: @Composable ColumnScope.() -> Unit)
```

2. The inner part (inside `CompositionLocalProvider`) becomes:

```kotlin
val scroll = rememberScrollState()
Box {
    Column(
        // The limit is on what is inside: on the sheet itself it would lift it off the bottom edge. 48 dp is the drag handle.
        Modifier.fillMaxWidth().imePadding().heightIn(max = tallest - 48.dp).verticalScroll(scroll).padding(horizontal = Look.space.side).padding(bottom = Look.space.xl),
    ) {
        if (title != null) SheetTitle(title, about)
        content()
    }
    // Words that end exactly at the edge look like the end. The fade says that there is more.
    if (scroll.canScrollForward) Box(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(Look.space.xxl).testTag("more below")
            .background(Brush.verticalGradient(listOf(Look.colors.surface.copy(alpha = 0f), Look.colors.surface))),
        contentAlignment = Alignment.BottomCenter,
    ) { Text("⌄", Modifier.clearAndSetSemantics { }, style = Look.type.title, color = Look.colors.inkMuted) }
}
```

   and below `Sheet`:

```kotlin
/** What a sheet does, and the name of the thing it is about. */
@Composable fun SheetTitle(title: String, about: String? = null) {
    Text(title, Modifier.padding(top = Look.space.s).semantics { heading() }, style = Look.type.title, color = Look.colors.ink)
    if (!about.isNullOrBlank()) Text(about.trim(), Modifier.padding(top = Look.space.xs), style = Look.type.body, color = Look.colors.inkMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
    Spacer(Modifier.height(Look.space.m))
}
```

   The fade lies over the last words but takes no taps (a `Box` without `clickable` lets them through).

**Tests** in `PartsTest`: `aLongSheetSaysThatItGoesOn`: a `Sheet` with 40 lines: the node with tag "more below" exists; scroll to line 40: it doesn't exist. `aShortSheetHasNoSign`. `aSheetNamesItselfAndItsThing`: title and about are displayed.

This settles C07, C08 and the first half of C09, on every sheet.

### T2 A main button that isn't ready

**File:** `UI/parts/Small.kt`, `TEST/PartsTest.kt`.

`MainButton` gets a last parameter `ready: Boolean = true`. Not ready: it looks quiet but can still be tapped, so that a tap can say what is missing.

```kotlin
@Composable fun MainButton(text: String, onTap: () -> Unit, modifier: Modifier = Modifier, ready: Boolean = true) = Button(
    onTap, modifier.testTag("filled").defaultMinSize(minHeight = Look.space.touch).semantics { if (!ready) stateDescription = "Something is missing" },
    colors = if (ready) ButtonDefaults.buttonColors() else ButtonDefaults.buttonColors(containerColor = Look.colors.surfaceAlt, contentColor = Look.colors.inkMuted),
) { Text(text, style = Look.type.label) }
```

And beside it the one way to say what is missing:

```kotlin
/** Why nothing was saved, right under the field it is about. */
@Composable fun Missing(text: String) = Text(text, Modifier.padding(top = Look.space.xs).semantics { liveRegion = LiveRegionMode.Polite }, style = Look.type.body, color = Look.colors.ink)
```

**Test:** `aButtonThatIsntReadyStillTakesATap`.

### T3 Every sheet gets its title

For each row: pass `title = …, about = …` to `Sheet(…)` and delete a `Text(…, style = Look.type.title …)` that stood for the title. Where a composable has no name to pass, give it a parameter `name: String` (or `about: String? = null` if several callers exist) and pass it from its caller. Keep every other word of the sheet.

| Where (`grep` for it) | Title | About |
| --- | --- | --- |
| `note/FilingSheet.kt` `MoreSheet` | This note | the note's first line. `NoteScreen.kt` passes `state.text.lineSequence().firstOrNull { it.isNotBlank() }`, as it does for `RemindAsk` |
| `note/FilingSheet.kt` `FilingSheet` | Where does this belong? | the note's first line. `FilingState` gets `val about: String = ""` as its last value; fill it where `FilingState(` is made (`grep -rn "FilingState(" UI`): the note's text, or for several notes "3 notes" |
| `topic/TopicScreen.kt` `More` | This topic (an area: This area) | `state.title` |
| … `Over.PAUSE` | Stop looking for a while | `state.title` |
| … `Over.STOP` | Stop following | `state.title` |
| … `Over.MOVE` | Put under an area | `state.title` |
| `projects/ProjectMore.kt` `MoreSheet` | This project | `state.title`; give `MoreSheet` the title as a parameter |
| `projects/ProjectScreen.kt`, `if (held.isNotEmpty()) Sheet(` | This finding | `state.findings.firstOrNull { it.id == held }?.title` |
| `projects/ProjectsScreen.kt`, `if (newOpen) Sheet(` | New project | none |
| `projects/ProjectScreen.kt`, `OpenSheet.REPLACE_DECISION` | Replace a decision | the old choice (see T7 for `FieldSheet`'s `about`). The button stays "Replace it" |
| `projects/ProjectSheets.kt` `PurposeSheet` | What it's for | the project's title |
| … `SplitSheet` | Make it a project of its own | none |
| `parts/FindingCard.kt`, `if (moreOpen) Sheet(` | This finding | `state.title` |
| … `LinkSheet` | Link to a project | the finding's title: new parameter `about: String? = null` |
| … `factShown` | Where this is from | none |
| `parts/FindingDeck.kt`, `if (reminding) Sheet(` | Check back | `view.card.title` |
| `opps/OppCard.kt`, `if (more)` | This opportunity | `item.title` |
| … `if (asking)` | Why not? | `item.title` |
| `digest/DigestScreen.kt`, `if (more) Sheet(` | This digest | none |
| `digest/ChangeSheet.kt` | keep its title | none |
| `notes/NotesScreen.kt`, `state.chosenMore` | The chosen notes | "3 notes", from the number chosen |
| `posts/PostIdeasList.kt`, `if (more) Sheet(` | Ideas for posts | none |
| `posts/PlacesSheet.kt` | "Places and formats" for the list; "Add a place" for a new one; "Change this place" for a saved one | for a saved one `placeName(place)` |
| `source/SourceScreen.kt`, `if (picking) Sheet(` | Add to a topic | the source's name |
| `growth/HabitsSheet.kt` `HabitForm` | "New habit", or "Change this habit" | the habit's title when one is changed |
| … `BreakForm` | Take a break | the habit's title: new parameter `name: String` |
| `growth/GoalScreen.kt`, `putOpen` | Put something under it | `state.title` |
| … the milestone's sheet | "This milestone" / while changing "Change this milestone" | `m.title` |
| … `milestoneOpen` | New milestone | `state.title` |
| … `changeOpen` | Change this goal | none |
| `growth/GrowthSection.kt`, `if (addOpen) Sheet(` | New goal | none |
| `parts/Reminders.kt`, `if (choosing) Sheet(` | This reminder | `about` |
| `today/Waiting.kt`, `if (later) Sheet(` | Remind me later | the reminder's label |
| `tasks/Sheets.kt` `MoveSheet` | Move to another day | the task's text |
| … `FieldSheet` | Edit: "Change the words"; Project: "Put in a project"; Day: "When will you do it?"; Deadline: "When must it be done?"; Length: "How long does it take?"; Energy: "How much energy does it take?"; Repeat: "How often does it come back?" | the task's text, but not for "Change the words" |
| … `RemindSheet` | Remind me | new parameter `about: String? = null` |
| … `CheckBackSheet` | Check back | new parameter `about: String? = null` |
| `tasks/TimeSection.kt` both | "Add time", "Change time" | none, the entry's line |
| `parts/FilterRow.kt` | Show only | none |

`CheckBackSheet` and `RemindSheet` are called from several places (`grep -rn "CheckBackSheet(\|RemindSheet(\|CheckBackAsk(\|RemindAsk(" UI`). Pass the thing's name in all: `RemindAsk` and `CheckBackAsk` have it as `label`; the topic has `state.title`; the project `state.title`; the note its first line; a task its text.

For a task's text add to `TasksState`:

```kotlin
/** The words of a task, for the title of a sheet about it. */
fun textOf(taskId: String): String? = detail?.takeIf { it.taskId == taskId }?.text
    ?: (soon + started + next + moreRows).firstOrNull { it.taskId == taskId }?.text ?: focus?.takeIf { it.taskId == taskId }?.text
```

**Order:** do it in four commits: tasks and habits; notes and topics; projects, goals; the rest. **Tests:** one per commit that opens three of its sheets and checks title and about with `assertIsDisplayed()`. Old tests to change: `grep -rn '"Move"\|"Day"\|"Length"\|"Edit"\|"Rename"' app/app/src/test`; the button on the task is still "Move" and the menu's line still "Edit", only the titles changed.

### T4 What is set now has a ✓

1. In `UI/parts/Line.kt` add:

```kotlin
/** One choice of a sheet. The one in use has a ✓ at its end; a tap chooses. */
@Composable fun Pick(text: String, chosen: Boolean, onTap: () -> Unit) =
    Line(text, onTap, Modifier.semantics { selected = chosen }, end = if (chosen) "✓" else null, leads = false)
```

2. **S08.** `TaskDetail` gets `val now: Map<TaskField, String> = emptyMap()` as its last value. In `TasksModel.detailOf` fill it with the values `saveAction` takes:

```kotlin
now = mapOf(TaskField.TEXT to t.text, TaskField.PROJECT to t.projectId.orEmpty(), TaskField.DAY to t.doOn.orEmpty(), TaskField.DEADLINE to t.dueOn.orEmpty(),
    TaskField.LENGTH to t.minutes?.toString().orEmpty(), TaskField.ENERGY to t.energy?.name.orEmpty(), TaskField.REPEAT to t.repeat.name)
```

   In `tasks/Sheets.kt` `FieldSheet`: `val now = state.detail?.takeIf { it.taskId == taskId }?.now?.get(field).orEmpty()`. Then:
   - PROJECT: `Pick(p.title, p.id == now) { save(p.id) }`; "No project" is a `Pick` with `now.isEmpty()`.
   - DAY: `Pick("Tomorrow", now == tomorrow.toString())`, `Pick("Next week", now == nextWeek.toString())` with `val tomorrow = today(state).plusDays(1)`, `val nextWeek = today(state).plusDays(7)`; "Pick a day" shows the day when another one is set: `Pick(other?.let { "Another day: ${it.format(PICKED)}" } ?: "Pick a day", other != null) { picking = true }`; `Pick("No day", now.isEmpty())`.
   - DEADLINE: the same with "Pick a day" / "Another day: …" and "No deadline".
   - LENGTH: `text` starts with `now` for TEXT and for LENGTH.
   - ENERGY, REPEAT: `Chip(…, selected = e.name == now)`.
   - `MoveSheet`: the same `Pick`s for Tomorrow, This weekend, Next week, Pick a day. This weekend is `today(state).with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY))`, as in `TasksModel.moveDay`.
3. **S09, topic.** `Over.MOVE`: `Pick(a.title, a.id == state.areaId)`, "No area" with `state.areaId == null`. If `TopicState` has no such value, add `val areaId: String? = null` and fill it from the topic's `parentId` in `TopicModel`.
4. **W17, S18, Check back.** `CheckBackSheet`: each line names its day, and none is filled:

```kotlin
listOf("In a week" to today.plusWeeks(1), "In two weeks" to today.plusWeeks(2), "In a month" to today.plusMonths(1)).forEach { (words, day) ->
    Line(words, { back(day) }, end = day.format(PICKED), leads = false)
}
Line("Pick a day", { picking = true })
Text("It then stands on Today that day. It doesn't ring.", style = Look.type.caption, color = Look.colors.inkMuted)
```

   Update its comment. The days of a finding (`FindingDeck.kt`, `remindDays`) get their day at the end in the same way.
5. **The message after it.** `DATA/action/TimerWork.kt`, `checkBack`: what is stored (`did = line`) stays. What is shown becomes `Outcome("I'll show it on Today on ${LocalDate.parse(a.day).format(DATE)}", log, …)`. Old tests to change: `TimerWorkTest` "Check back on 18 January", and in `ReminderActionsTest` only the ones that check the outcome of `Action.CheckBack` (not of `MoveReminder`).

**Tests**, `TasksScreenTest`: `theProjectInUseIsMarked`, `lengthOpensWithWhatIsSet` ("30" in the field), `theDayInUseIsMarked`, `checkBackNamesItsDays` (today 26 December: "2 January", "9 January", "26 January"). `TopicScreenTest.theAreaItIsInIsMarked`.

### T5 Numbers and times that can't be

1. **T03, W69.** `SettingRows.kt`, `NumberTyped`: add `var tried by rememberSaveable(s.key) { mutableStateOf(false) }`. `save` sets `tried = true` first. `val wrong = typed.isNotBlank() && (number == null || number !in from..to)`. `isError = wrong || (tried && typed.isBlank())`. `supportingText`: `if (wrong || tried && typed.isBlank()) "Type a number from $from to $to. Nothing is saved yet." else "From $from to $to"`. Save becomes `MainButton("Save", save, ready = number != null && number in from..to)`; it is the only filled button of that sheet.
2. **E21.** Replace the two clock fields by one typed field that refuses a time that doesn't exist. New file `UI/parts/TimeField.kt`:

```kotlin
/** "9:05", "09:05", "0905" and "905" are 09:05. "25:00", "8:75" and "9" are nothing: a guess would be saved without a word. */
internal fun readTime(typed: String): LocalTime? {
    val t = typed.trim()
    val m = Regex("""(\d{1,2})[:.](\d{2})""").matchEntire(t) ?: Regex("""(\d{1,2})(\d{2})""").matchEntire(t) ?: return null
    val (hour, minute) = m.destructured
    return runCatching { LocalTime.of(hour.toInt(), minute.toInt()) }.getOrNull()
}

/** A time I type. What isn't one says so under the field. */
@Composable fun TimeField(typed: String, onType: (String) -> Unit, modifier: Modifier = Modifier) {
    val wrong = typed.isNotBlank() && typed.count(Char::isDigit) >= 3 && readTime(typed) == null
    OutlinedTextField(
        typed, { onType(it.take(5)) }, modifier.fillMaxWidth(), singleLine = true, label = { Text("Time, like 09:00") }, isError = wrong,
        supportingText = { if (wrong) Text("There is no such time. Hours go to 23, minutes to 59.") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
}
```

   `TimeRow`: the sheet has `title = label`, `var typed by rememberSaveable { mutableStateOf(value) }`, `TimeField`, and `MainButton("Save", { readTime(typed)?.let { open = false; change("%02d:%02d".format(it.hour, it.minute)) } }, ready = readTime(typed) != null)`. Remove `rememberTimePickerState`, `TimeInput` and their imports. In `RemindSheet` use `TimeField` and `readTime(clock)` too; drop its line "Use a time like 09:00.".
   `"%02d:%02d".format` must use `Locale.ENGLISH`, or a phone in Hindi may save other digits: `String.format(Locale.ENGLISH, "%02d:%02d", …)`.

**Tests:** new `TEST/ui/parts/TimeFieldTest.kt`: a table for `readTime`: "9:05", "09:05", "0905", "905" → 09:05; "23:59" → 23:59; "00:00" → 00:00; "25:00", "24:00", "8:75", "9", "", "ab" → null. In `SettingRowsTest`: `aTimeThatDoesntExistIsNotSaved` (type 25:00, tap Save: no change was sent, the sheet is still open), `aNumberOutOfRangeSaysWhyAndIsNotSaved` (9 where 0 to 5 is allowed; this is W69), `anEmptyNumberSaysWhatIsMissing`. Old tests that used the two clock fields type into the one field now.

### T6 Calendars start at the day that is set

1. **S25.** `DayPickerDialog` in `tasks/Sheets.kt`: give the calendar its own words instead of "Selected date":

```kotlin
val picked = picker.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
DatePicker(state = picker, title = { Text(title, Modifier.padding(start = Look.space.xl, top = Look.space.l), style = Look.type.label, color = Look.colors.inkMuted) },
    headline = { Text(picked?.format(FULL) ?: "No day picked yet", Modifier.padding(start = Look.space.xl, bottom = Look.space.m), style = Look.type.title, color = Look.colors.ink) })
```

   with a new parameter `title: String = "Pick a day"` and `private val FULL = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ENGLISH)`. Save with no day picked does nothing now: while `picked == null` it must stay open; put `if (picked != null) { onPick(picked); onDismiss() }`.
2. **S11.** Pass `start`: `MoveSheet` and `FieldSheet` (`now` of T4 for DAY and DEADLINE, read with `runCatching { LocalDate.parse(now) }.getOrNull()`), `RemindSheet` (`start = day`), `CheckBackSheet` (none), `TimeSection` (both: `day ?: entry.day`, `day ?: today`), the topic's Pause (none), `FindingDeck` (none).
3. **W22.** `BreakForm`: `title = if (which == "From") "The break starts on" else "The break ends on"`. The two rows read "First day" and "Last day" instead of "From" and "Until"; `picking` keeps its own two keys.
4. **P21.** `TimeSection.kt`, both sheets: replace the `Row` of two buttons by one line that looks like a way into something: `Line("Day", { picking = true }, end = if (shown == today) "Today" else shown?.format(PICKED))`. `AddTimeSheet` needs `today: LocalDate?`: pass `state.today`; its day starts as `today`.

**Tests:** `TasksScreenTest.theCalendarStartsAtTheDayThatIsSet` (the headline shows it), `anEmptyCalendarSaysThatNoDayIsPicked`; `HabitsSheetTest.theCalendarOfABreakSaysWhichEnd`; in the test class that holds `TimeSection` (`grep -rln "TimeSection(" app/app/src/test`): `anotherDayIsOneLine`.

### T7 A field that is empty says so

1. `projects/ProjectSheets.kt`, `FieldSheet`: add `about: String? = null` after `title`'s group (as a named, last parameter before `onSave`), use `Sheet(onDismiss, title = title, about = about)`; `missing: String = "Write something first."` (not null any more); under the field `if (tried && text.isBlank()) Missing(missing)`; the button gets `ready = text.isNotBlank()`. A field that starts with the old words (Rename) is ready.
2. The callers keep their words and pass a `missing` that fits: Rename "Give it a name.", New goal and New area "Give it a name.", Add a task "Write what to do.", Next step "Write the next step.", Look for "Write a few words.", New study subject "Write the subject.", decisions keep "Write what you chose.".
3. The same three things (`tried`, `Missing`, `ready`) in the sheets with fields of their own:

| Where | Not ready when | It says |
| --- | --- | --- |
| `HabitForm` | the title is blank | "A habit needs a name." under the name field (C26) |
| | `times` or `windowDays` isn't 1 to 30, or `times > windowDays` | "Days go from 1 to 30, and not above the second number." under the two fields |
| `GoalScreen` milestone new and change, goal change; `GrowthSection` new goal | title blank | "Give it a name." |
| `projects/ProjectsScreen.kt` new project | name blank | "Give it a name." and the sheet stays open |
| `tasks/TasksScreen.kt` `AddSheet` | line blank | "Write what to do." and the sheet stays open: `onDone()` only after a line was sent |
| `tasks/Sheets.kt` words and length | blank; not 1 to 1440 | "Write what to do."; "Type 1 to 1440 minutes." |
| `TimeSection.kt` both | not 1 to 1440 | "Type 1 to 1440 minutes." and the sheet stays open |
| `ProjectSheets.kt` `PurposeSheet`, `SplitSheet`, `ChangeDecisionSheet` | blank | "Write what it's for."; "Give it a name."; "Write what you chose." |
| `PlaceForm` (W05) | name or format blank | under the field that is empty: "Give it a name." / "Say the format, like post or article." Remove "Give it a name and a format." |

   `GrowthActions` still refuses a habit without a name; that stays as the last guard.

**Tests:** one per row in the class of that screen: open, tap the button with an empty field, the words are displayed, nothing was sent, the sheet is still there. For `HabitForm` also that nothing appears at the bottom of Projects.

### T8 The filter sheet

`UI/parts/FilterRow.kt`.

1. **P08.** A key without choices isn't offered:

```kotlin
val none = buildSet {
    if (places.labels.isEmpty()) add(FilterKey.LABEL)
    if (places.topics.isEmpty()) add(FilterKey.TOPIC)
    if (places.projects.isEmpty()) add(FilterKey.PROJECT)
    if (places.sources.isEmpty()) add(FilterKey.SOURCE)
}
```

   A key that is set stays, or it could not be taken off: `.filterNot { isSet(filter, it) }` on that set.
2. **P19.** The first chip of each key takes that filter off: `Chip(allOf(key), { sheetKeys = null; on(cleared(filter, key)) }, selected = !isSet(filter, key))` with

```kotlin
private fun allOf(key: FilterKey) = when (key) {
    FilterKey.TOPIC -> "All topics"; FilterKey.PROJECT -> "All projects"; FilterKey.SOURCE -> "All sources"; FilterKey.KIND -> "All kinds"
    FilterKey.LABEL -> "All labels"; FilterKey.DATE -> "Any day"; FilterKey.DEADLINE -> "Any deadline"; FilterKey.OPENED -> "Opened or not"
}
private fun cleared(f: Filter, key: FilterKey) = when (key) {
    FilterKey.TOPIC -> f.copy(topicId = null); FilterKey.PROJECT -> f.copy(projectId = null); FilterKey.SOURCE -> f.copy(sourceId = null)
    FilterKey.KIND -> f.copy(kinds = emptySet()); FilterKey.LABEL -> f.copy(label = null); FilterKey.DATE -> f.copy(from = null, to = null)
    FilterKey.DEADLINE -> f.copy(deadline = null); FilterKey.OPENED -> f.copy(opened = null)
}
```

   A second tap on the chosen one still takes it off.

**Tests** in `FilterRowTest`: `aKeyWithNothingToChooseIsntThere`, `allTopicsTakesTheFilterOff`, `aSetFilterStaysOfferedWithoutChoices`.

### T9 Filing a note

`UI/note/FilingSheet.kt`, `FilingContent`.

1. **S19.** The first guess is filled only while the note is nowhere: `if (i == 0 && state.open.isEmpty() && state.ticked.isEmpty()) MainButton(…)`. A guess the note is in already: `PlainButton("${place.title} ✓", …)` when `place in state.ticked || state.open.any { it.id == place.id }` (compare as `PlaceChip` does; look at its fields with `grep -n "class PlaceChip" -r UI`).
2. **C09.** "Done" stands under the search field, above the places, so that it is always in sight: `PlainButton(if (state.ticked.isEmpty()) "Done" else "File in ${state.ticked.size} ${if (state.ticked.size == 1) "place" else "places"}", …)`. Remove the one at the end. The fade of T1 shows that the list goes on.

**Tests** in `NoteScreenTest`: `aFiledNotesGuessIsntFilled`, `doneStandsAboveThePlaces` (30 places; "File in 2 places" is displayed without scrolling).

### T10 "Let it go" and "Delete" stand apart (W48)

1. New part in `UI/parts/Small.kt`:

```kotlin
/** The end of a menu: what takes a thing away stands under a line of its own, with what then happens. */
@Composable fun TakesAway(says: String, content: @Composable () -> Unit) = Column(Modifier.fillMaxWidth().padding(top = Look.space.l)) {
    HorizontalDivider(color = Look.colors.divider)
    Text(says, Modifier.padding(top = Look.space.m), style = Look.type.caption, color = Look.colors.inkMuted)
    content()
}
```

2. Use it, always as the last thing:
   - `tasks/TaskCard.kt`, More: after the other buttons `TakesAway("Let it go: not doing it. Delete: to Recently deleted.") { FlowRow { "Let it go", "Delete" } }`.
   - `projects/ProjectMore.kt` `MoreSheet`: "Finish", "Drop", "Delete" move to the end, after "Settings of this project": `TakesAway("Finish and Drop keep everything. Delete puts it into Recently deleted.")`.
   - `topic/TopicScreen.kt` `More`: "Stop" last, `TakesAway("What it found stays searchable.")`.
   - `note/FilingSheet.kt` `MoreContent`: "Delete" last, `TakesAway("It goes to Recently deleted.")`.
   - `growth/HabitsSheet.kt`: "Delete" of a habit moves into its Change sheet, at the end, with "It goes to Recently deleted. Its days go with it." `HabitForm` gets `onDelete: (() -> Unit)? = null`.
   Don't colour these words: red means a deadline in this app.

**Tests:** `TasksScreenTest.deleteStandsUnderALineOfItsOwn`; in the project, topic and note classes: the last clickable words of the sheet are Delete or Stop. `HabitsSheetTest`: Delete is reached through Change.

### T11 The ones only seen on the emulator

Each is expected to pass on the code as it is; then the test stays and nothing else changes.

| Problem | Test | What it does |
| --- | --- | --- |
| W69 | `SettingRowsTest.aNumberOutOfRangeSaysWhyAndIsNotSaved` | written in T5 |
| T17 | `FilterRowTest.everyChipOpensItsSheet` | for each chip of `FilterRow` and for "Filter": tap, "Show only" is displayed, press Back |
| T18 | `moreOpens…` in the class of each screen: project, topic, note, idea for a post, finding | tap "More" once: "This project" (and so on) is displayed. For a finding the card must be open first |
| T25 | `NotePagesModelTest.makingAGoalClosesMore`, `…ATopicClosesMore` | open More, send `NoteEvent.MakeGoal`: `state.more == false`; the same with `NoteEvent.Plan(false)` |
| T26 | `NoteScreenTest.earlierWordingOpensAlsoWhenThereIsNone` | `earlier = emptyList()`: "No earlier wording in the last 30 days." is displayed |

If T18 fails for a finding: a second tap that comes while the first sheet opens closes it again. Then `onDismissRequest` runs on that tap; report it, don't build a delay.

## Last check of the group

Classes: `PartsTest`, `SettingRowsTest`, `ui.parts.*`, `ui.tasks.*`, `ui.projects.*`, `ui.growth.*`, `ui.topic.*`, `ui.note.*`, `ui.notes.*`, `ui.opps.*`, `ui.posts.*`, `ui.source.*`, `ui.digest.*`, `ui.today.*`, `ui.LookAuditTest`, `ui.PolishTest`; in `:data` `action.TimerWorkTest`, `action.ReminderActionsTest`.

Then: `grep -rn "Sheet(" UI --include=*.kt | grep -v "title ="` and go through what is left: each sheet either passes its title further down, or is in the table of T3.
