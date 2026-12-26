# 01 · Messages, page edges and keyboard

Read `00-rules.md` first. **Needs:** nothing. **Do it first:** every other group's pictures change with it.

**What will be different.** The message after a change ("Changed: … Undo") no longer lies on top of the page. For its six seconds it stands **in the place of the box**, at the bottom of the shell, so it covers nothing and nothing jumps. A thin line shows where the page stops. The box row goes away while I type in a page's own field. A sheet moves up above the keyboard.

## The problems

| Problem | What was seen | Sure? | Task |
| --- | --- | --- | --- |
| C01 | In Settings and Fine tuning, the message after a change hides the next setting: its name, its value and its switch or − and +. (Seen about 90 times, *stops you*) | yes | T1 |
| C02 | On the other screens it hides the last card or row: a finding's headline, a task and its box, a project's Notes and Findings rows, Link and Not this. (Seen about 100 times, *stops you*) | yes | T1 |
| C03 | Sometimes it hides the very thing that was just changed, so the new state can't be seen: "Use AI", "Ring timers and reminders", the price limit. (Counted above, *bothers*) | yes | T1 |
| C04 | The last row of a list can't be moved clear of it: the free room at the end of a list is lower than the message. (From the code, *bothers*) | yes | T1 |
| C05 | On a project, two messages can stand on top of each other ("Started timing …" and "Paused") and hide the lessons and their link. (Seen 2 times, *bothers*) | yes | T1 |
| C06 | Nothing shows where the list stops and the "Add, find or ask anything" box begins: no line, shadow or fade. A half row looks broken, or like the end of the page. On nearly every screen. (Seen about 240 times, *bothers*) | yes | T2 |
| C16 | While typing under "Say what to change" for a topic, "Save changes" and "Not now" are hidden behind the keyboard. (Seen 3 times, *bothers*) | yes | T3 |
| C17 | While typing in "Search the log", only half a line of the log is left, so the results can't be read. (Seen 3 times, *stops you*) | yes | T2, T4 |
| C18 | When typing a number in Fine tuning, the lower part of the sheet is covered and the typed number can't be seen. (Seen once, *bothers*) | yes | T3 |
| C19 | When typing the minutes of a time in the first start, no number keys can be seen. (Seen once, *bothers*) | yes | T3 |
| C23 | On Today of a new phone, the headline of a finding runs behind "Follow" or "Question" and can't be read to its end. (Seen 3 times, *bothers*) | yes | T7 |
| C24 | With letters at 150%, only one and a half notes fit between the filters and the box. (Seen once, *small*) | yes | T2 |
| C25 | With letters at 150%, the next step under "Your day" is cut: "Next: Apply for Fellowship for". (Seen once, *bothers*) | yes | T7 |
| C28 | Settings can't be scrolled to its end: the diary and "Recently deleted" stay out of reach. (Seen 3 times, *stops you*) | `?` | T6 |
| C29 | The keys can't be scrolled past Exa or Tavily to Brave, GitHub, Mail and the desktop passphrase. (Seen 2 times, *bothers*) | `?` | T6 |
| C30 | "Ready to follow" opens, but only its first row can be reached. (Seen once, *bothers*) | `?` | T6 |
| C31 | The More menu, the Filter sheet and the last card of an older digest can't be scrolled to their end. (Seen 4 times, *bothers*) | `?` | T6 |
| C32 | The first finding of an older digest shows only the last word of its headline, "opens". It may only have been scrolled. (Seen 2 times, *stops you*) | `?` | T6 |
| T24 | "Undo" after removing a photo doesn't bring it back. The same was seen for an added task, for smaller steps and for a deleted answer. (Seen about 7 times, *bothers*) | `?` | T5 |

`?` means: only seen on the emulator. Settle it as `00-rules.md` says.

## What is there now

- `UI/parts/Small.kt`: `UndoLine(line, onUndo, modifier, onAddLine)` draws the message. About 40 places call it, most of them as `Box(Modifier.align(BottomCenter)…) { UndoLine(…) }` over a list. That is why it hides the last row.
- `UI/Shell.kt`: `Shell(route, go, box, content)`: a column of `content` (all the free height), the row with the box and the Settings gear, and `Places` (the four tabs).
- `UI/parts/Sheet.kt`: `Sheet`, the one panel every sheet uses. Nothing in it knows about the keyboard.

## Tasks

### T1 The message stands where the box stands

**Files:** `UI/parts/Messages.kt` (new), `UI/parts/Small.kt`, `UI/Shell.kt`, `UI/box/BoxScreen.kt`, `TEST/ShellTest.kt`.

1. Make `UI/parts/Messages.kt`:

```kotlin
package dev.oneapp.app.ui.parts

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/** One message a screen wants to show: what was done, with its Undo. */
class Message(val line: String) {
    var onUndo by mutableStateOf<(() -> Unit)?>(null)
    var onAddLine by mutableStateOf<(() -> Unit)?>(null)
}

/** The messages that are up. Only the newest is drawn, by the shell, in the place of the box: it covers nothing of the page. */
class Messages {
    private val up = mutableStateListOf<Message>()
    val newest: Message? get() = up.lastOrNull()
    fun show(message: Message) { up.remove(message); up.add(message) }
    fun hide(message: Message) { up.remove(message) }
}

/** Null in a test or a preview without the shell: the message is then drawn where it is called. */
val LocalMessages = staticCompositionLocalOf<Messages?> { null }
```

2. In `Small.kt`, rename the present `UndoLine` to `internal fun MessageRow` (same parameters, same body) and put this above it. Move the comment of `UndoLine` to the new function.

```kotlin
/** What was just done, with the way back. The shell draws it in the place of the box; the model takes it away after 6 seconds or with the next one. here = draw it right where it is called. */
@Composable fun UndoLine(line: String, onUndo: (() -> Unit)?, modifier: Modifier = Modifier, onAddLine: (() -> Unit)? = null, here: Boolean = false) {
    val messages = LocalMessages.current
    if (messages == null || here) return MessageRow(line, onUndo, modifier, onAddLine)
    val message = remember(messages, line) { Message(line) }
    SideEffect { message.onUndo = onUndo; message.onAddLine = onAddLine }
    DisposableEffect(message) {
        messages.show(message)
        onDispose { messages.hide(message) }
    }
}
```

3. In `Shell.kt`, inside `Shell`: put `val messages = remember { Messages() }` at the top. Wrap the content: `CompositionLocalProvider(LocalMessages provides messages) { content() }`. Replace the `if (route !is Route.FirstStart && …) Row( … )` block by:

```kotlin
val message = messages.newest
val boxed = route !is Route.FirstStart && route !is Route.BoxScreen && route !is Route.NoteOf && !typing
Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
    // The box keeps its place and its height under a message, so nothing jumps; it can't be reached meanwhile.
    if (boxed) Row(
        Modifier.fillMaxWidth().padding(horizontal = Look.space.side, vertical = Look.space.s)
            .then(if (message != null) Modifier.alpha(0f).clearAndSetSemantics { } else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) { box() }
        if (route !is Route.LogStatus) SettingsButton { go(Route.LogStatus()) }
    }
    if (message != null) MessageRow(
        message.line, message.onUndo,
        // A tap beside the words must not reach the box under them.
        Modifier.padding(horizontal = Look.space.side, vertical = Look.space.s).pointerInput(Unit) { detectTapGestures { } },
        message.onAddLine,
    )
}
```

   Update the comment of `Shell`: say that the box row is also gone while I type, and that a message takes its place.

4. Three callers draw their message where they are, because the shell is hidden there: add `here = true` in `UI/box/BoxScreen.kt` (right above the box's own field), `UI/growth/HabitsSheet.kt` and `UI/posts/PlacesSheet.kt` (both stand inside a sheet, which covers the shell).
5. Leave all other callers as they are. Their empty `Box(Modifier.align(…))` draws nothing now.

**Tests**, in `ShellTest`:

- `aMessageStandsWhereTheBoxStands`: `Shell(Route.Today, go = {}, box = { Text("the box") }, content = { Box(Modifier.fillMaxSize()) { Text("last row", Modifier.align(Alignment.BottomStart)); UndoLine("Changed: Use AI", {}) } })`. "Changed: Use AI" and "Undo" are displayed, "the box" does not exist, and the bottom of "last row" (`getUnclippedBoundsInRoot().bottom`) is not below the top of "Changed: Use AI".
- `onlyTheNewestMessageIsShown`: two `UndoLine`s, "Started timing Photo book" and then "Paused". Only "Paused" exists.
- `theBoxComesBackWhenTheMessageGoes`: a `mutableStateOf(true)` shows the `UndoLine`; set it to false, `waitForIdle()`: "the box" is displayed.
- `undoOnTheMessageIsCalled`: tap "Undo", the list of calls has one entry.

**Done when** these four and `ShellTest`, `LookTest`, `ComeBackTest`, `LookAuditTest`, `PolishTest` pass. Look at `shell-today` and a new picture `shell-message`: the message is as wide as the box and its gear together.

**Don't** change the six seconds in `Undoing.kt`, or the words of any message.

### T2 A line above the box, no strip of nothing, no box while I type

**File:** `UI/Shell.kt`, `TEST/ShellTest.kt`.

1. Directly above the `Box` of T1: `if (route !is Route.FirstStart) HorizontalDivider(color = Look.colors.divider)`. Remove the `HorizontalDivider` inside `Places`: one line is enough, and it now stands above the box.
2. Every screen uses `safeDrawingPadding()`. It adds the height of the phone's own bottom bar although `Places` stands between, so an empty strip is left under each list. Tell the content that the shell has dealt with it. The content's box becomes:

```kotlin
// The places stand on the phone's own bar. Without this, each screen leaves room for that bar a second time.
Box(Modifier.weight(1f).fillMaxWidth().then(if (route is Route.FirstStart) Modifier else Modifier.consumeWindowInsets(WindowInsets.navigationBars))) { … }
```

3. `!typing` in `boxed` (T1) already takes the box row away while I type in a page. Check that no page has its own field inside `box()`: `BoxBar` only leads to the box's screen, so nothing I type in is lost.

**Tests:** `aLineStandsAboveTheBox`: give the divider `Modifier.testTag("page end")` and check that it exists once and that its bottom is not below the top of "the box". The keyboard can't be shown in Robolectric; say so in the report and check part 3 by reading.

**Done when** `ShellTest`, `LookAuditTest` pass and the picture `shell-today` shows one line above the box and none above the places.

### T3 Sheets move above the keyboard

**Files:** `UI/parts/Sheet.kt`, `UI/following/PlanSheet.kt`, `UI/parts/SettingRows.kt`.

1. `Sheet.kt`, the inner `Column`: the modifier starts `Modifier.fillMaxWidth().imePadding().heightIn(max = tallest - 48.dp)…`. `imePadding()` must stand **before** `verticalScroll`.
2. A field deep in a sheet must come into view when I type in it. In the same file add:

```kotlin
/** For a text field in a sheet and its buttons: when the keyboard comes, all of it is brought into view. */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun Modifier.staysInView(): Modifier {
    val asker = remember { BringIntoViewRequester() }
    var here by remember { mutableStateOf(false) }
    val typing = WindowInsets.isImeVisible
    LaunchedEffect(here, typing) { if (here && typing) { delay(150); asker.bringIntoView() } }
    return this.bringIntoViewRequester(asker).onFocusChanged { here = it.hasFocus }
}
```

3. `PlanSheet.kt`: take `if (state.say) SayLine(state.said) { … }` out of the inner `Column`. After that column stands one new `Column(Modifier.padding(top = Look.space.l).staysInView(), verticalArrangement = Arrangement.spacedBy(Look.space.m))` with, in this order: `SayLine`, `state.problem`, and the `Row` with the main button and "Not now". So the field and its buttons come into view together.
4. `SettingRows.kt`, `NumberTyped` (the sheet of a number): the same `Column(Modifier.staysInView())` round its field and Save.
5. **C19** is already gone: `grep -rn "TimeRow\|TimeInput" UI/firststart` finds nothing, so the first start asks for no time. Write that in the report. The time sheet itself is `02-T5`.

**Tests:** the keyboard can't be shown in Robolectric. In `PlanSheetTest` add `theFieldAndItsButtonsStandTogether`: with a full plan at 360 × 780, `performScrollTo()` on "Not now"; then the field's label and the main button are displayed as well.

**Done when** `PlanSheetTest`, `SettingRowsTest`, `PartsTest` pass.

### T4 Searching the log shows its results

**File:** `UI/status/StatusScreen.kt`, `UI/log/LogSection.kt`, `TEST/ui/log/LogScreenTest.kt`.

The search field is one item with the whole diary, far down the list. While I type, only a sliver under the field is free.

1. `LogSection` gets a parameter `onSearching: () -> Unit = {}`; its `OutlinedTextField` gets `.onFocusChanged { if (it.isFocused) onSearching() }`.
2. In `StatusScreen` give the item a key, `item(key = "diary") { LogSection(log, onLog, onSearching = { searching = true }) }`, and add `var searching by remember { mutableStateOf(false) }` with

```kotlin
// The keyboard takes half the page: the field goes to the top, so that what it finds has the rest.
LaunchedEffect(searching) {
    if (!searching) return@LaunchedEffect
    delay(300)   // until the keyboard is up
    val at = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "diary" }?.index
    if (at != null) list.animateScrollToItem(at)
    searching = false
}
```

**Test**, in `StatusScreenTest`: `searchingTheLogBringsItsFieldToTheTop`: a state with a diary of 30 lines; `onNode(hasScrollAction()).performScrollToNode(hasText("Search the log"))`; tap the field; `compose.mainClock.advanceTimeBy(1_000)`; the field's top is less than 120 dp from the top of the screen.

### T5 Undo takes back everything that one tap did (T24)

**What the code shows.** `Undoing.run` keeps only the **last** entry. "Add a task" with a time or with steps runs two or three actions (`addTyped`: `AddTask`, then `SplitTask`, then `SetReminder`), so Undo takes back only the reminder and the task stays. That is the real part of T24.

**Files:** `UI/parts/Undoing.kt`, `UI/tasks/TasksModel.kt`, `UI/projects/ProjectModel.kt`, `TEST/ui/tasks/TasksScreenTest.kt` (the model tests are in the same file).

1. `UndoState` gets `val also: List<String> = emptyList()` as its last value: entries that belong to the same tap, oldest first.
2. In `Undoing`:

```kotlin
private var gathered: MutableList<Outcome>? = null

/** All that [block] runs came from one tap: one message, the first one's, and one Undo for all of it. */
suspend fun <T> together(block: suspend () -> T): T {
    val all = mutableListOf<Outcome>()
    gathered = all
    val result = try { block() } finally { gathered = null }
    val done = all.filter { it.logId != null }
    if (done.size > 1) show(UndoState(done.first().line, done.first().logId, done.first().project, also = done.drop(1).map { it.logId!! }))
    return result
}

/** Takes back what the message is about: the newest entry first. */
suspend fun undo() {
    val now = line.value ?: return
    val first = now.logId ?: return
    now.also.asReversed().forEach { run(Action.UndoEntry(it)) }
    run(Action.UndoEntry(first))
}
```

   In `run`, after `val out = …`: `gathered?.add(out)`. `Outcome.line` of an action without a log entry stays as it is now.
3. `TasksModel.on`: `TasksEvent.Undo -> viewModelScope.launch { undoing.undo() }`; `addLine` becomes `undoing.together { addTyped(…) }`; `TasksEvent.Start` runs its `startActions(…)` inside `undoing.together { … }`.
4. `ProjectModel.kt`, where `addTyped(graph, line, names, { acts.run(it) }, …)` stands: `acts.together { addTyped(…) }`, and its Undo event calls `acts.undo()`. Check with `grep -n "acts" UI/projects/ProjectModel.kt` that `acts` is an `Undoing`.

**Tests** (model tests, `testGraph()`):

- `undoTakesBackATypedTaskWithItsStepsAndReminder`: `Add("Sort photos tomorrow 9am: pick, print, glue")`. If `QuickLine` doesn't read steps from that line, take a line from `QuickLineTest` that has both steps and a time. Wait until the task is there, send `Undo`: `graph.db.taskQueries().open()` is empty and no timer waits.
- `undoTakesBackSmallerSteps`: `AddSteps(id, listOf("a", "b"))`, `Undo`: `taskQueries().steps(id)` is empty.
- In `NoteScreenTest` (or `NotePagesModelTest`, where a note with a photo is made): `undoBringsAPhotoBack`: `RemovePhoto`, then `Undo`: the photo is in `state.photos` again.
- In `BoxScreenTest.kt`: `undoBringsADeletedAnswerBack`: delete an answer through the model, `Undo`: `graph.store.get(Tables.chatTurn, id)?.deletedAt` is null.

The last two are expected to pass at once. Then they only stay as tests, and the report says so.

### T6 Can every page be scrolled to its end? (C28 to C32)

By the code each of these is one `LazyColumn` or one scrolling sheet, so the end can be reached. Prove it. Each test uses `compose.onNode(hasScrollAction()).performScrollToNode(hasText("…"))` and then `assertIsDisplayed()`.

| Problem | Test and class | Show | Scroll to |
| --- | --- | --- | --- |
| C28 | `StatusFullTest.settingsReachTheirEnd` | `StatusScreen` with a diary of 30 lines and 5 deleted things, inside `Shell` | "Recently deleted", then the last deleted row |
| C29 | `KeysScreenTest.allServicesCanBeReached` | `KeysScreen` with every service (`KeysModel` or the test's full state) | each service's title in turn, then "What leaves this phone" |
| C30 | `FollowingFullTest.readyToFollowReachesItsLastChip` | `FollowingScreen` with 26 topics in `readyLeft` and `FollowSection.READY` open | the 26th title |
| C31 | `OlderTest.anOlderDigestReachesItsLastCard`, `FilterRowTest.theFilterSheetReachesItsLastChoice`, `NoteScreenTest.moreReachesDelete` | a digest with 12 cards; a filter with 30 topics; a note's More | the last title; the last choice; "Delete" |
| C32 | `OlderTest.anOlderDigestOpensAtItsTop` | open an older digest whose first title is "Fellowship for climate writers opens" | no scrolling: the title of the page and that whole title are displayed |

In a sheet, take the scrolling node with `compose.onAllNodes(hasScrollAction()).onLast()`.

**If one fails:** the usual cause is a list inside a list, or an item with a fixed height. Take the inner `verticalScroll` or the fixed height away; nothing else. For C32: in `DigestScreen.kt`, `LaunchedEffect(jumpTo, shown.size)` may only scroll when `jumpTo` isn't null; make it `if (jumpTo != null && at >= 0)`.

### T7 Headlines and next steps are read to their end (C23, C25)

1. **C25.** "Your day" is `MyDay` in `UI/today/TodayScreen.kt`. Its `Text` has no `maxLines`, so it wraps; what was seen is the lower edge of the page, which T2 now marks with a line. Prove it: `TodayFullTest.aLongNextStepWrapsAtLargeText`: `textSize = 1.5f`, a day line "Next: Apply for Fellowship for climate writers opens"; scroll to it; read its `TextLayoutResult` (`performSemanticsAction(SemanticsActions.GetTextLayoutResult) { … }`) and check `hasVisualOverflow == false`.
   In "Pick up again" the `muted` text of `Card` has no limit either; check it the same way with the same words.
2. **C23.** The first day's Today. Write `TodayFullTest.aFindingsHeadlineDoesNotRunBehindItsButtons`: the first-day state with one finding card whose title is 90 letters long and, above it, the question card with its two buttons. For the title and for each button take `getUnclippedBoundsInRoot()`: no button's box overlaps the title's box. Do the same at `textSize = 1.5f`.
   If it fails: the row that holds title and buttons is the cause. Put the buttons under the title in a `FlowRow` as in `parts/Question.kt`.

## Last check of the group

Classes: `ShellTest`, `LookTest`, `ComeBackTest`, `PartsTest`, `SettingRowsTest`, `SettingsReachTest`, `ui.LookAuditTest`, `ui.PolishTest`, `ui.status.*`, `ui.tasks.*`, `ui.projects.*`, `ui.following.*`, `ui.digest.*`, `ui.note.*`, `ui.box.*`, `ui.today.*`, `ui.money.*`, `ui.log.*`.

Then search for a message that is still drawn over a page: `grep -rn "UndoLine(" UI` should show `here = true` only in `BoxScreen.kt`, `HabitsSheet.kt` and `PlacesSheet.kt`.
