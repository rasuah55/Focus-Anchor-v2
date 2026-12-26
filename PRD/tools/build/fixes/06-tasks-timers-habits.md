# 06 · Tasks, timers and habits

Read `00-rules.md` first. **Needs:** 01 (undo of several actions in one), 02-T1 (`Sheet` with title), 03-T2 and T3 (`OpensChip`), 05-T8 (`saidOf`).

**What will be different.** A timer says that it runs, until when, on what; when it is paused it says "Paused". A ticked task shows its tick before it leaves the list, and can be unticked. A ticked habit stays on Today with its tick. The dots of a habit have their days. "Start" says "Start a timer".

## The problems

| Problem | What was seen | Sure? | Task |
| --- | --- | --- | --- |
| W42 | "Start" and "Change" on the next step don't say that a timer starts, or what is changed. (Seen about 5 times, *bothers*) | yes | T3 |
| W43 | "Something else" on Today turns the card into "15 minutes", "Low energy" and so on, without saying what they are for. (Seen 2 times, *bothers*) | yes | T3 |
| W44 | "Make it smaller" opens "Smaller steps" with steps already filled in; nothing says whether they are suggestions, or are added a second time to steps that are there. (Seen about 6 times, *bothers*) | yes | T6 |
| W47 | A task's card and its timer pair a task with a project's name ("Photo book 2 · 25 minutes left") without saying which is which. (Seen about 4 times, *bothers*) | yes | T1 |
| W61 | "Going again" after a timer goes on. (*bothers*) | yes | T2 |
| W62 | "That's all that fits. Rest is fine too." doesn't say what fits into what. (*bothers*) | yes | T3 |
| P04 | The dots of a habit have no days beside them; only a screen reader is told which day a dot is. (Seen 3 times, *bothers*) | yes | T7 |
| P20 | "Edit" on a task changes only its words. Day, project, length and the rest are changed by a tap on their chips; "Edit" doesn't say so. (Seen 3 times, *bothers*) | yes | T5 |
| P33 | After a timer is stopped, "Add a line" isn't beside "Undo". By the code it is, when the task belongs to a project. (Seen once, *bothers*) | `?` | T9 |
| P34 | A running timer started from the box can't be seen anywhere afterwards. (Seen once, *bothers*) | `?` | T9 |
| P35 | The time counted on a project disappears from its page while a timer runs. (Seen once, *bothers*) | `?` | T9 |
| P39 | A deadline of three days or less doesn't stand out in red. By the code it does. (Seen 2 times, *bothers*) | `?` | T9 |
| P40 | A reminder that rang isn't on Today with "Later" and "Done". (Seen once, *stops you*) | `?` | T9 |
| T15 | Ticking a task, a smaller step or a habit does nothing. (Seen about 14 times, *stops you*) | `?` | T4, T9 |
| T16 | The buttons on an opened task do nothing: "Start", "Move", "Make it smaller", "Edit", "More", "Delete". (Seen about 14 times, *stops you*) | `?` | T9 |
| T23 | "All tasks" on Today doesn't open the tasks. (Seen about 5 times, *bothers*) | `?` | T9 |
| T28 | Pulling a task to the left doesn't move it to tomorrow. (Seen 3 times, *bothers*) | `?` | T8 |
| S05 | A paused timer doesn't say so on its card. "25 minutes left" stays, and only "Pause" turns into "Resume"; the message "Paused" is gone after 6 seconds. (Seen about 25 times, *bothers*) | yes | T1 |
| S06 | A running timer has no sign that it runs: no word, no seconds, no end time. "0 minutes so far" stays for a whole minute. (Counted above, *bothers*) | yes | T1 |
| S07 | After "Start" on a task, that task's own card shows nothing of its timer. (Seen about 6 times, *bothers*) | yes | T1 |
| S15 | On Tasks and on a task's own page, the box in front stays empty after the task is ticked, while the message says "Done: …". On a project's page it does show the tick. (Seen about 6 times, *bothers*) | yes | T4 |
| S16 | A ticked habit disappears from Today. It can be unticked only by "Undo" in the first seconds, or on Projects under "All habits". (Seen 3 times, *bothers*) | yes | T7 |
| S17 | For a screen reader every task's box is called "Done: …", also when the task isn't done. (Seen 2 times, *bothers*) | yes | T4 |
| S22 | The dots of a habit have two sizes and three colours. Nothing says that the small ones can't be tapped, or what a pale one means. (Seen 2 times, *bothers*) | yes | T7 |
| E14 | After a task is deleted on its own page, only "That task is gone." is left, with no way on but the bottom bar. (Seen 2 times, *bothers*) | yes | T4 |
| E15 | The project's name on an open task opens the list to change the project. Only the grey line with the same name, further down, opens the project itself. (Seen 2 times, *bothers*) | yes | T5 |
| E18 | "Make it smaller" suggests the same three steps for every task: "Open what you need for it", "Do the first ten minutes", "Write down what's next". (Seen 2 times, *bothers*) | yes | T6 |
| E23 | A short pull on a task ticks or moves it. By the code it takes two fifths of the width. (Seen 3 times, *bothers*) | `?` | T8 |
| E24 | A task that was ticked, moved to tomorrow or let go stays in the list. (Seen 4 times, *bothers*) | `?` | T4, T8 |

## What is there now

- `UI/today/TodayModel.kt`: `runningTimers` and `timerViewOf` make a `TimerView(id, label, muted, paused)`. Two composables draw it nearly the same: `TimerCard` (`TodayScreen.kt`) and `TimerLine` (`TasksScreen.kt`).
- `UI/tasks/TaskCard.kt`: `TaskCard` (row) and `OpenTask` (its inside); used by Tasks, a task's own page and a project's page.
- `UI/tasks/TasksModel.kt`: every tap is a `TasksEvent`; ticking is `Action.SetTaskState(id, DONE)`; back is `SetTaskState(id, OPEN)`.
- `UI/growth/HabitsSheet.kt`, `TodayGrowth.kt`, `HabitsModel.kt`.

## Tasks

### T1 One timer card that says what it does (S05, S06, S07, W47)

**Files:** new `UI/parts/TimerCard.kt`; `UI/today/TodayModel.kt`, `TodayScreen.kt`, `UI/tasks/TasksScreen.kt`, `TaskCard.kt`, `TasksModel.kt`, `UI/projects/ProjectScreen.kt` if it draws one.

1. `TimerView` becomes:

```kotlin
/** task, project = what it runs on, each by its name; null = nothing of that kind. time = how much, in words. until = "until 14:35", countdowns only. */
data class TimerView(
    val id: String, val label: String, val project: String?, val time: String, val until: String?, val paused: Boolean,
    val counts: Boolean, val fromMs: Long, val targetId: String?,
)
```

   `counts`: true = counts up. `fromMs`: for a running one the moment it counts from (`startedAt - leftMs`) or to (`fireAt`); for a paused one the counted or left milliseconds. Keep the order of titles in `timerViewOf`; `project` is only filled when it isn't the title.
2. The card, in `parts`, drawn by both screens (delete the two old ones; the events are handed in as three functions):

```
Running · until 14:35            <- caption, inkMuted; a small dot in ink before "Running"
Order the paper                  <- title
Project: Photo book              <- body, inkMuted; only with a project
24:12 left                       <- body; every second
Pause   Stop
```

   Paused: the first line is "Paused", in SemiBold and `ink`; the time stands still ("24 minutes left"); the buttons are "Go on" and "Stop". Counting up: "Running since 14:10", "12:05 so far".
3. Seconds: `val now by produceState(clock(), t.id, t.paused) { while (!t.paused) { value = clock(); delay(1_000) } }`, with `clock: () -> Long` handed in, so that a test gives its own. Format `mm:ss`, from one hour on `h:mm:ss`. For a screen reader the text is the minutes ("24 minutes left"), or it would read every second: `clearAndSetSemantics { contentDescription = t.time }`.
   In tests a loop like that never ends: with Compose, `mainClock.autoAdvance = false` or `clock` = null, which draws `t.time`. Make `clock` nullable and pass null in pictures.
4. **S07.** `TasksState.timers` is there already. In `Group` and `OneTaskScreen`: `val timer = state.timers.firstOrNull { it.targetId == row.taskId }`, handed to `TaskCard(…, timer = timer)`. The row says "Timer running" or "Timer paused" in place of the reason (`caption`, `ink`); the open card has the timer card's time line and its "Pause"/"Go on" and "Stop" instead of "Start". The same in `ProjectScreen.task(…)`: take the timers from the project's state; if it has none, `runningTimers(graph, …)` as `TasksModel` does.
5. The notification (`notify/Words.kt` `paused`) has the right words already.

**Tests:** new `ui/parts/TimerCardTest`: `aRunningTimerSaysUntilWhen`, `aPausedOneSaysPaused`, `itCountsEverySecond` (a clock that is moved, `mainClock.advanceTimeBy(1_000)`), pictures light, dark, 200%; `TodayModelTest`-like cases for `timerViewOf` (class of `aWorkTimerSaysWhatIAmDoingAndMinutesSoFar`); `TasksScreenTest.theTaskItselfShowsItsTimer`.

### T2 Words of the timer's messages (W61)

`DATA/action/TimerWork.kt`: `pause`: the message (`Outcome`'s line, not `did`) is "Timer paused · 12 minutes left"; `resume`: "Timer goes on · until 14:35". `did` stays "Paused" and "Going again" in the log for old entries; new entries: `did` = "Paused the timer", "Went on with the timer". Look at `TidyStep.kt` `HEADS`/`WORDLESS`: `pause_timer` and `resume_timer` are in `WORDLESS`, so other words are fine as long as they hold nothing of mine.
Find the test that lists them (`grep -rn "Going again" app/*/src/test`) and change the words.

### T3 The Next card says what its buttons do (W42, W43, W62)

**File:** `UI/tasks/NextCard.kt`, `NextNow.kt`, `UI/projects/ProjectTop.kt`.

| Now | Becomes |
| --- | --- |
| "Start" (Next card, open task, project's next step) | "Start a timer". With a length: "Start 25 min" (the length `startActions` uses: `minutes ?: countdownMinutes`; hand it to the card as `startMinutes`). A step without a task counts up: "Start timing" |
| "Change" on a project's next step | "Change this step" |
| "Something else" | "Show me something else" |
| the chips that appear without a word | above them: `Text("I have, or I am:", …)` in two groups with a line each: "I have" 15 minutes, 1 hour; "My energy is" low, high. The names of the chips stay |
| "That's all that fits. Rest is fine too." | with chips chosen: "No task fits “15 minutes” and “Low energy”." and the chips; without: "That was everything on the list. Rest is fine too." and `PlainButton("All tasks")` |

**Tests:** `NextCardTest.kt`: old words changed; `theClosingWordsSayWhatWasAskedFor`; one picture with the chips at 200%.

### T4 A tick is seen, and can be taken back (S15, S17, E14, E24, T15)

**Files:** `UI/tasks/TasksModel.kt`, `TasksScreen.kt`, `TaskCard.kt`, `Sheets.kt` (undo line stays).

1. `TasksState` gets `val finished: Map<String, TaskRow> = emptyMap()`: what I ticked here since the page was opened, by its place. On `Tick(id)`: if the task is open, `SetTaskState(DONE)` and keep its row, with its group and place, in a `MutableStateFlow` for 6 seconds, as long as the message; if it is done, `SetTaskState(OPEN)`. `build()` puts the kept rows back at their old place in their group. The row is drawn with `done = true`: ticked box, words in `inkMuted`, struck through.
   After the 6 seconds it leaves the list. "Moved to tomorrow", "Let go" and "Deleted" rows go at once: the message says so. If one stays, `build()` wasn't called: that is a fault to be found (E24, T8).
2. A task's own page: `focus` is read with `task(focusId)`, which also gives a done one. Give `OneTaskScreen` `done = state.focusDone` (new, from `focusTask.state == DONE`), so its box is ticked and a tap opens it again. Never remove it from its own page.
3. **Steps.** `OpenTask`: `if (!step.done) on(Tick(step.id))` becomes `on(TasksEvent.Tick(step.id))`; `Tick` decides by the state (1.).
4. **S17.** Box: `contentDescription = row.text` and the state from `toggleableState` ("ticked"/"not ticked") that `Tick` already sets with `Role.Checkbox`. The words "Done: " go. Old tests find boxes by "Done: …": `grep -rn "\"Done: " app/app/src/test | grep -i contentDesc`.
5. **E14.** `OneTaskScreen` with `row == null`: "That task is deleted." and `MainButton("Go to my tasks", { go(Route.Tasks) })`; while the message with Undo is there it stays above. After Undo the task must be there again: `task(id)` is a flow, but `build()` only runs on the flows in `changes`; `open()` covers it.

**Tests** in `TasksScreenTest` and its model class: `aTickedTaskShowsItsTickBeforeItGoes`, `aSecondTapOpensItAgain`, `aStepCanBeUnticked`, `aDoneTasksPageShowsTheTick`, `aDeletedTasksPageLeadsToTheTasks`, `theBoxIsReadAsItsTask`.

### T5 The open task says how to change it (P20, E15)

1. "Edit" becomes "Change the words". Above the chips one muted line: "Tap one to change it."
2. The project's chip becomes "Project: Photo book" (or "No project"), a way into the list (`OpensChip`, 03). The muted link further down becomes `Line("Open Photo book", …)`, and the one of the note "Open your note of 2 June". Change the texts in `TasksModel.detailOf` and `madeFrom`; draw them with `Line`.

**Tests:** the pictures; `theProjectsNameChangesAndItsLineOpens`.

### T6 "Smaller steps" says where they come from (W44, E18)

**Files:** `UI/tasks/TasksModel.kt` `openSmaller`, `TasksScreen.kt` `SmallerSheet`, `CORE/tasks/Next.kt`.

1. `SmallerView` gets `from: StepsFrom` (`AI`, `FIXED`, `NONE`) and `already: Int` (steps the task has).
2. Head of the sheet by its source: AI: "Suggested by the AI. Change them or empty a line you don't want."; fixed: "No AI is used, so these are only a start. Write your own."; with `already > 0`: "This task has 2 steps already. These come after them."
3. **E18.** Without AI the three fixed steps say nothing about the task. Fill in only what can be said by rule. In `Next.kt`:

```kotlin
/** Three first steps by rule. The words of the task stand in them, so that they don't read the same for every task. */
fun threeSteps(task: String? = null): List<String> {
    val what = task?.let { cutAtWord(it, 40) }?.let { "“$it”" } ?: "it"
    return listOf("Get out what you need for $what", "Do ten minutes of it", "Write down what comes next")
}
```

   and show under them `PlainButton("Start empty")`, which empties the three fields.
4. The button: "Add 3 steps", with the number of lines that aren't empty; not ready at 0.

**Tests:** `aSmallerStepsSheetSaysWhereTheyComeFrom`, `itSaysThatThereAreStepsAlready`; `withAiOffTheSmallerStepsAreTheThreeFixedOnes` gets the new words; `NextTest` in `:core`.

### T7 Habits: days, ticks that stay (P04, S16, S22)

**Files:** `UI/growth/HabitsSheet.kt`, `HabitsModel.kt`, `TodayGrowth.kt`, `UI/today/TodayScreen.kt`.

1. **Dots.** Above the first week a row of day letters: Mon Tue Wed … (three letters, `caption`, `inkMuted`), in the order of the first week's dots; the 21 dots are three whole weeks, so each column is one weekday. At the left of each week its first day ("8 Dec"), `caption`, 48 dp wide. The last dot is today: a ring round it (`border(1.dp, ink, CircleShape)`) and under the column "today".
2. **S22.** All dots have one size, 20 dp. Ticked: filled with `ink` and a small ✓ in `bg` (the accent colour is only for "tap here"); not done: an empty circle with a line; a break: a short dash "–". Those that can't be tapped any more: the same signs in `inkMuted`, half as strong (`alpha(0.5f)`). Under the dots one legend line for the whole sheet instead of "You can tick today and the 7 days before.": "✓ done · ○ not done · – break. Today and the 7 days before can be changed."
3. **S16.** `HabitsState.due` = due today, **or** done today: `lines.filter { it.dueToday || it.doneToday }`, the ticked ones last. `TodayHabits` shows both; the ticked ones with a tick and muted words. A second tap unticks (the row has `toggleable` already). Where Today counts habits "due" (`grep -rn "\.due" UI`), count only the ones not done. On Projects "Due today: 2" too.
4. The day of a tick is `h.dots.last().day`: right also after midnight, because the model asks again.

**Tests:** `HabitsSheetTest`: pictures; `everyColumnNamesItsDay`, `aBreakIsADash`; `TodayFullTest.aTickedHabitStaysAndCanBeUnticked`; `threeTicksAreDueAndTheFourthTakesItOffTheList` changes: it stays, ticked.

### T8 Pulling a row (T28, E23, E24)

**File:** `UI/parts/PullRow.kt`, new `ui/parts/PullRowTest`.

By the code a pull works from two fifths of the width on. What is missing is that one sees it: the coloured word lies under the row's own background, and nothing says when it is far enough.

1. The word stands at the edge that opens, `width(pulled)`, and turns from `inkMuted` to `ink` SemiBold when the pull is far enough: "Done" / "Tomorrow"; with a short buzz (`LocalHapticFeedback`, `HapticFeedbackType.GestureThresholdActivate`) once when it passes.
2. Tests by touch: `performTouchInput { swipe(…) }`: 30% of the width does nothing; 50% to the right = Done; 50% to the left = Tomorrow; a fast flick of 20% does nothing; up and down scrolls the page. Each at 100% and 200%.
3. After Tomorrow the task isn't in "Soon" any more (model test with `MoveTo.TOMORROW`): `doOn` is tomorrow, and `Next.list` leaves out or sorts by `doOn`: look; if such a task stays in the first group, that is E24: `soon` in `TasksModel.row` only counts `doOn <= today` or `dueOn` within 7 days. A deadline in 3 days keeps it there, rightly: then the message says "Moved to tomorrow. It stays here because it is due on Friday."

### T9 The ones only seen on the emulator

Write the test with real taps on the screen with its real model (`TasksScreen(state, model::on)`), not only on the model.

| ID | Test, class | What it does | If it is real |
| --- | --- | --- | --- |
| T15 | `aTapOnTheBoxTicksIt`, `TasksScreenTest`; `aTapOnAHabitTicksIt`, `HabitsSheetTest` | tap at the edge of the 48 dp box; also a step; the row's state changes | the touch area is smaller than 48 dp, or the message lies on it (01) |
| T16 | `everyButtonOfAnOpenTaskDoesSomething`, `TasksScreenTest` | open; tap Start, Move, Make it smaller, More, then each under More; each gives its event or its sheet is displayed | `Make it smaller` waits for the AI before the sheet opens: open it at once with "One moment" and fill it when the steps come (`StepsFrom.WAITING`) |
| T23 | `allTasksOpensTheTasks`, `TodayScreenTest` | tap "All tasks": `Route.Tasks` | make its row 48 dp high and a `Line` with "›" (do this anyway: now it is muted text) |
| P33 | `afterStoppingAProjectsTimerALineCanBeAdded`, `TodayFullTest` | stop a work timer on a project: "Undo" and "Add a line" | keep. Without a project there is no "Add a line": right |
| P34 | `aTimerFromTheBoxIsOnTodayAndTasks`, `ui.box.BoxModelTest` + `runningTimers` | "set a timer for 10 minutes" → `runningTimers` has it, label "Timer" | on Notes, Projects and Following nothing shows a running timer. Add to `Shell`: a thin row above the box, "Timer · 9 minutes left", a tap goes to Today; not on Today and Tasks |
| P35 | `theCountedTimeStaysWhileATimerRuns`, `ui.projects` | an entry of 20 min, start a timer: `TimeState.totals` still there | show both: "20 min this month · running now: 5 min" |
| P39 | `aDeadlineInThreeDaysIsRed`, `TasksScreenTest` | `row.red` for 0, 1, 2, 3 days, not for 4; and overdue: `dueIn in 0..3` leaves out a **past** deadline | real for overdue: `dueIn <= 3` |
| P40 | there: `aRungReminderSaysWhenItWasForAndDoneStopsIt`; add `aRungReminderHasLaterAndDone` | both buttons are displayed on Today | keep |

## Last check of the group

Classes: `ui.tasks.*`, `ui.today.*`, `ui.growth.*`, `ui.projects.*`, `ui.box.*`, `ui.parts.*`, `ui.LookAuditTest`, `ui.PolishTest`, `DayWidgetTest`, everything in `notify`; in `:data` `action.*`, `work.TidyStep*`; in `:core` `tasks.*`, `growth.*`.
