# Small comforts

Anything on my phone that belongs in the app gets there through one small window, and what takes one tap gets one tap: in the notification, on the home screen, in a list. Nothing here adds a place I have to look after.

**How it fits together.** The small window is `ShareActivity` with `ShareModel` and `ShareSheet` (`areas/notes.md`, N1.1), both for what another app sends and for a new note. `phone/NewNoteTile.kt` and `res/xml/shortcuts.xml` open it. `notify/NoticeReceiver.kt` takes the buttons of notifications and the ticks of the widget, `phone/DayWidget.kt`. Everything is in `:app` and runs actions that exist already. What other apps do and what Android allows: `research/quick-capture.md`.

## Requirements

### K1.1 · Takes selected text from any app, and never loses or doubles what I send
Must · covers K1-01, K1-02

**What happens.** `ShareActivity` also takes `ACTION_PROCESS_TEXT`, so the menu over selected text in other apps has "Save to One". From there it goes on as after sharing (N1.1): saved at once, then the small window. A photo that comes with words or an address (a screenshot of a page) keeps both in one note. If I share something while the window is still open, what I typed there is saved first, then the new thing gets its own note. When all I send is a link that a note of mine already holds, no second note is made: the window opens on that note.

**What I see.** "Save to One" in the menu. In the window "Saved", beside it **Undo**; then "Taken back." For a link I have: "You saved this on 4 January." with **Open it**, and the field, whose line joins that note.

**Limits.** Only a link by itself, with or without a title, counts as the same; with words of mine around it, it's a new note. A deleted note doesn't count. Nothing is ever sent back into the other app.

**Without AI.** Same.

**Without internet or money.** Same.

**Log and undo.** "Saved a note". **Undo** in the window deletes the note, and the log's own Undo brings it back. A link I already have logs nothing until I add a line.

**Costs.** Nothing.

**It passes when**
1. the selected text "Order the paper by Friday" gives one note with exactly these words, and the other app gets nothing back;
2. "https://example.com/a?utm_source=x" after "https://example.com/a" gives no second note, and "read this first", typed in the window, stands in the first one;
3. a second share while the window is open leaves two notes, the first with its typed line;
4. a picture that comes with "https://example.com/a" gives one note with both;
5. **Undo** leaves no note, and the log's own Undo brings it back.

**For the builder.** Own `intent-filter`: `PROCESS_TEXT`, `DEFAULT`, `text/plain`, label `@string/save_to`; read `EXTRA_PROCESS_TEXT`, set no result. A second share can arrive as a new copy of the activity or in `onNewIntent`: handle both. The same link: `Ids.from("page|" + Urls.canonical(url))` and the notes that link to that page. An app that draws its own menu may not show the entry: nothing to do about it.

### K1.2 · Does with it what I say, in one tap
Should · covers K1-02

**What happens.** Under the places, the window has a second row of chips. **Make it a task** runs `AddTask` with the note's first line (for a link its title), `fromKind = NOTE`, in the note's project, on the day its words name. Then I can choose the day. **Look into it** runs `LookUpOnce` with the first line. The note stays in both cases, and both say where they went.

**What I see.** **Make it a task**, **Look into it**. After the first "It's a task." and the chips **Today**, **Tomorrow**, **At the weekend**; the day from my words is chosen already, as its own chip if it is another one ("Friday"). After the second the line `LookUpOnce` gives: "Looking up: Are clay pots frost safe".

**Limits.** With **Sensitive** on, **Look into it** is gone. The weekend is the next Saturday. The window doesn't close by itself once I have touched it.

**Without AI.** The task is the same. Looking into it is a quick look by rules (areas/research.md, R1.2).

**Without internet or money.** The task is the same. The look waits, as every look does.

**Log and undo.** An entry each, with Undo.

**Costs.** A quick look, under the month's limit.

**It passes when**
1. "Call the printer", **Make it a task**, **Tomorrow** gives one task from that note for tomorrow, and **Today** after it moves the same task;
2. "Call the printer on Friday" has "Friday" chosen;
3. with **Sensitive** on there is no **Look into it**;
4. turning the phone makes no second task.

**For the builder.** Days in my words: the reader of typed tasks (T1.1), nothing new. The task's id is kept in saved state like the note's. A changed day is `EditTask(doOn = …)`.

### K1.3 · A new note or task from anywhere, without opening the app
Should · covers K1-01

**What happens.** The same window, empty, with the keyboard open. Two ways lead to it: the button "New note" in the phone's quick settings, and holding the app's icon, which offers **New note**, **New task** and **Find** (the app's own box, ready to type). However I leave the window, what I typed is saved; an empty one saves nothing.

**What I see.** "New note", a field "What do you want to keep?", **Save**, and **Paste** while something is copied. After **Save** the window looks as after sharing: "Saved", the places, K1.2's row. **New task** has "New task", "What do you want to do?", and shows the days after saving. In Log and status, under Phone: "A button for new notes in quick settings" with **Add it**, until it is there.

**Limits.** A locked phone asks to be unlocked first. What is copied is read only when I tap **Paste**. Nothing opens while an update has failed.

**Without AI.** Same.

**Without internet or money.** Same.

**Log and undo.** "Saved a note" or "Added a task", as from the box.

**Costs.** Nothing.

**It passes when**
1. "Buy tape" and Back gives one note in my words, origin `TYPED`;
2. an empty window leaves nothing, not even a log entry;
3. **New task** with "Call the printer on Friday" gives one task for Friday and no note;
4. the button works on Android 13 and on 14 and later, which need different calls.

**For the builder.** `TileService`: from API 34 `startActivityAndCollapse(PendingIntent)`, on 33 the form with an `Intent`; `unlockAndRun` when locked; label at most 18 letters. **Add it** is `StatusBarManager.requestAddTileService`. `shortcuts.xml` hangs on `MainActivity`. Is anything copied: `primaryClipDescription`, which shows no message; read the text only on the tap. The window's model gets a mode (`SHARED`, `NEW_NOTE`, `NEW_TASK`) instead of a second screen.

### K2.1 · I can deal with a notification without opening the app
Should · covers K1-03

**What happens.** A notification about one task has **Done** and **Tomorrow**, one about a habit **Done**. They run what the same tap in the app runs. **Tomorrow** moves the day I do it, never its deadline.

**What I see.** The buttons. After a tap the notification says "Done: Order the paper" or "Tomorrow: Order the paper" with **Undo**, and goes by itself after 10 seconds. If the thing is gone: "That isn't there any more."

**Limits.** On a sensitive thing the buttons stay, the words don't. None of it runs while an update has failed.

**Without AI.** Same.

**Without internet or money.** Same.

**Log and undo.** The same entries as in the app, by me, with Undo.

**Costs.** Nothing.

**It passes when**
1. **Done**, tapped twice, finishes the task once, with one log entry;
2. **Tomorrow** on a task for today with a deadline on Friday changes the day and leaves the deadline;
3. **Undo** puts it back;
4. a task that was deleted since changes nothing and says so.

**For the builder.** `notify/NoticeReceiver.kt`, not exported, `goAsync()`, the actions through `graph.runner`: `SetTaskState`, `EditTask`, `TickHabit`, `UndoEntry`. One `PendingIntent` per thing and button (`data` differs), `FLAG_IMMUTABLE`. The answer is posted silently under the same tag, `setTimeoutAfter(10_000)`.

### K2.2 · My day on the home screen
Should · covers K1-03

**What happens.** One widget, "My day": a bar that opens K1.3's window, up to three tasks from "Your day" with a box to tick, and the first line of today's digest. A tap on a line opens that thing.

**What I see.** "Add a note"; the tasks as on Today; under them the digest's first headline. Without tasks: "Nothing planned for today." In its smallest size only the bar.

**Limits.** Nothing sensitive ever stands there. It follows the phone's light or dark setting. Without a widget on the home screen none of this costs any work.

**Without AI.** Same.

**Without internet or money.** Same.

**Log and undo.** A tick there is a tick in the app, by me, with Undo in the log.

**Costs.** Nothing.

**It passes when**
1. a tick finishes the task, and the next one moves up;
2. a task from a sensitive project isn't there;
3. after midnight the new day's tasks are there;
4. with no widget placed nothing is worked out.

**For the builder.** `RemoteViews` with two sizes, no new library, no pictures. The tasks come from the query behind "Your day". Drawn again when a task or a digest changes, at most once a second, and with the day's first alarm (`AlarmCalls`). The box is a button for `NoticeReceiver` (K2.1).

### K2.3 · A task moves with one pull
Should · covers K1-03

**What happens.** In Tasks and in "Your day", pulling a task to the right ticks it, to the left puts it on tomorrow. The buttons stay where they are.

**What I see.** **Done** or **Tomorrow** in the space that opens behind the row, then the line with **Undo** as always.

**Limits.** Only past two fifths of the row's width; less, and it slides back. A pull never deletes. A screen reader offers both as actions of the row.

**Without AI.** Same.

**Without internet or money.** Same.

**Log and undo.** As with the buttons.

**Costs.** Nothing.

**It passes when**
1. a pull over a quarter of the width changes nothing;
2. a full pull to the right ticks the task, and **Undo** brings it back to its place;
3. a full pull to the left changes the day and never the deadline.

**For the builder.** One part, `ui/parts/PullRow.kt`, around the rows that are there; its own horizontal drag, because a short flick passes a `SwipeToDismissBox`. The row's `customActions` for TalkBack.

### K2.4 · Passes things on as clean text
Should · covers K1-03

**What happens.** **Share** opens Android's own share menu, with copying in it.

**What I see.** **Share** in **More** of a note, a finding, a decision and a project. What goes out is plain: the title, my words or the summary, the links, each on its own line. For a project: its name, what it's for, where it stands, the next step.

**Limits.** Words and links only; photos stay here. A sensitive thing asks first: "This is marked sensitive. Share it anyway?" with **Share** and **Not now**.

**Without AI.** Same.

**Without internet or money.** Same.

**Log and undo.** Nothing to log: nothing here changes.

**Costs.** Nothing.

**It passes when**
1. a finding goes out as headline, summary and link, with no marks, ids or scores;
2. a note goes out word for word as I wrote it;
3. a sensitive note goes nowhere before I say **Share**.

**For the builder.** `ui/parts/ShareOut.kt`: `fun plain(…): String` for each of the four, pure and tested, and one function that starts `Intent.createChooser`.

### K2.5 · Comes back to where I was
Should · covers K1-03

**What happens.** When I return on the same day, I'm on the same screen, at the same place in it, with my half-typed line, also if Android closed the app in between. On a new day it opens on Today.

**What I see.** Nothing new: it just hasn't moved.

**Limits.** A notification or a search result still opens its own thing. If what I had open was deleted, the screen before it shows.

**Without AI.** Same.

**Without internet or money.** Same.

**Log and undo.** Nothing to log.

**Costs.** Nothing.

**It passes when**
1. after the state is saved and restored, a project opened from Projects is still open, Back leads to Projects, and its list stands where it stood;
2. a half-typed line in the box and in the notes' search is still there;
3. restored on the next day, the app shows Today.

**For the builder.** The path of screens and the day go into the saved state (`Route` can be written as JSON), each screen's own state through a `SaveableStateHolder` keyed by its route. Test with `StateRestorationTester`.

## Actions

This area has none of its own. It runs `AddNote`, `EditNote`, `AddTask`, `EditTask`, `SetTaskState`, `TickHabit`, `LookUpOnce`, `Delete` and `UndoEntry` of the other areas.

## Decided here

| Decision | Why |
| --- | --- |
| Saved first, asked afterwards, also for selected text | My data is safe |
| A link I already have opens its note, with no second one | Asks less of me |
| New notes use the window that sharing has | Simpler |
| Days as chips, no clock times, in the small window | Asks less of me |
| A pull never deletes | Can be undone |
| No voice notes and no files such as PDFs: my first document leaves both out | My words |
| No projects as targets in the share menu: filing by itself does most of it, and their names would show there | Simpler |
| Reading the digest aloud and handling several notes at once wait until the app is in use | Simpler |
| No note from the lock screen, no lasting notification, no floating button, no watching of what I copy or of my screenshots | Asks less of me |

## Packages

### PK-K1 · Selected text, and nothing twice
M · after PK-N9 · covers K1.1
- **Read:** K1.1; `areas/notes.md` N1.1; `research/quick-capture.md` 3; `ShareModel.kt` with `ShareTest.kt`
- **Write:** `AndroidManifest.xml`, `res/values/strings.xml`, `app/ShareActivity.kt`, `ui/share/ShareModel.kt`, `ui/share/ShareSheet.kt`, `SelectedTextTest.kt`
- **Do:** K1.1. **Undo** beside "Saved".
- **Passes when:** K1.1, 1 to 5; `ShareTest` stays green; pictures of "Saved" and of a link I have.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "*SelectedTextTest" --tests "*ShareTest"`

### PK-K2 · What to do with it
S · after PK-K1, PK-T1 · covers K1.2
- **Read:** K1.2; T1.1 in `areas/tasks.md`; `ui/share/ShareModel.kt`
- **Write:** `ui/share/ShareModel.kt`, `ui/share/ShareSheet.kt`, `ShareThenTest.kt`
- **Do:** K1.2's row and what follows it. As long as nothing handles `LookUpOnce` (PK-R16 brings that), leave its chip out.
- **Passes when:** K1.2, 1 to 4; pictures light and at 200%.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "*ShareThenTest"`

### PK-K3 · A new note from anywhere
M · after PK-K2, PK-AP10 · covers K1.3
- **Read:** K1.3; `research/quick-capture.md` 3; `ui/status/StatusModel.kt`
- **Write:** `phone/NewNoteTile.kt`, `res/xml/shortcuts.xml`, `AndroidManifest.xml`, `app/ShareActivity.kt`, `ui/share/ShareModel.kt`, `ui/share/ShareSheet.kt`, `ui/status/StatusScreen.kt`, `NewNoteTest.kt`
- **Do:** K1.3.
- **Passes when:** K1.3, 1 to 4; pictures of the empty window and of **New task**.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "*NewNoteTest"`

### PK-K4 · Buttons on notifications
M · after PK-T3 · covers K2.1
- **Read:** K2.1; `notify/Notifier.kt` with `NotifierTest.kt`; `work/AlarmReceiver.kt`
- **Write:** `notify/Notifier.kt`, `notify/NoticeReceiver.kt`, `AndroidManifest.xml`, `NoticeReceiverTest.kt`
- **Do:** K2.1.
- **Passes when:** K2.1, 1 to 4.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "*NoticeReceiverTest" --tests "*NotifierTest"`

### PK-K5 · My day on the home screen
M · after PK-K3, PK-K4, PK-AP6 · covers K2.2
- **Read:** K2.2; `ui/today/TodayModel.kt`; `research/quick-capture.md` 3, Widgets
- **Write:** `phone/DayWidget.kt`, `res/layout/day_widget.xml`, `res/xml/day_widget.xml`, `AndroidManifest.xml`, `OneApp.kt`, `DayWidgetTest.kt`
- **Do:** K2.2.
- **Passes when:** K2.2, 1 to 4; a picture of both sizes, light and dark.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "*DayWidgetTest"`

### PK-K6 · Pull a task aside, pass things on
M · after PK-T10, PK-N10, PK-P11, PK-D1 · covers K2.3, K2.4
- **Read:** K2.3, K2.4; `ui/tasks/TasksScreen.kt`; `ui/today/TodayScreen.kt`; `ui/parts/FindingCard.kt`
- **Write:** `ui/parts/PullRow.kt`, `ui/parts/ShareOut.kt`, `ui/tasks/TasksScreen.kt`, `ui/today/TodayScreen.kt`, `ui/note/NoteScreen.kt`, `ui/parts/FindingCard.kt`, `ui/projects/DecisionCard.kt`, `ui/projects/ProjectScreen.kt`, `PullRowTest.kt`, `ShareOutTest.kt`
- **Do:** K2.3 and K2.4.
- **Passes when:** K2.3, 1 to 3; K2.4, 1 to 3.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "*PullRowTest" --tests "*ShareOutTest"`

### PK-K7 · Back to where I was
S · after PK-AP6 · covers K2.5
- **Read:** K2.5; `ui/Nav.kt`, `ui/Shell.kt`; `02-architecture.md` "Moving between screens"
- **Write:** `ui/Nav.kt`, `ui/Shell.kt`, `ui/App.kt`, `ComeBackTest.kt`
- **Do:** K2.5.
- **Passes when:** K2.5, 1 to 3.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "*ComeBackTest" --tests "*NavTest"`
