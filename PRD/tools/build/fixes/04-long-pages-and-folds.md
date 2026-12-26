# 04 · Long pages, folded rows and empty parts

Read `00-rules.md` first. **Needs:** 01 (the message); 02-T1 for sheets. **T1 is small and stops people: it may be done before everything else.**

**What will be different.** What I open comes into view. "17 more" says what, and closes again. The important parts of a long page have a way at its top. A part that is empty says what will come there, on one short line, instead of not being there.

## The problems

| Problem | What was seen | Sure? | Task |
| --- | --- | --- | --- |
| W60 | "More" stands alone under a finding's buttons, and on Today it doesn't say that the other parts are behind it. "Less" on an open task folds it. (*bothers*) | yes | T5 |
| W64 | "17 more", "18 more" and "Asleep · 24" don't say what is counted. (*bothers*) | yes | T3 |
| W65 | "Not counted yet" under "How it's going". (*bothers*) | yes | T7 |
| W68 | "Nothing linked yet." and "Nothing from here yet." don't say what would come there. (*bothers*) | yes | T7 |
| P07 | "What it thinks I like" is a dead end while it is empty: only "Nothing to show yet. It learns from what you open.", and nothing to set. (Seen 4 times, *bothers*) | yes | T7 |
| P10 | Projects: "More", with New goal and New habit, stands below all projects, the ones asleep and the goals. Testers said that there is no such menu. (Seen about 10 times, *bothers*) | yes | T6 |
| P11 | A project: its goal, habits and subjects to study stand below all other parts, just above "Add a line". After adding one, only the message is seen. (Seen about 9 times, *bothers*) | yes | T6 |
| P12 | A topic: "Left out", "Where it looks", its sources and "Add a source" stand below all findings. (Seen about 5 times, *bothers*) | yes | T6 |
| P13 | Following: "Opportunities", "Newsletters", "Ready to follow" and "All findings" stand below all areas. (Seen about 12 times, *bothers*) | yes | T6 |
| P14 | Older digests: "Clear digests older than …" stands below every day of every month. (Seen about 7 times, *stops you*) | yes | T6 |
| P15 | Settings: the diary and "Recently deleted" stand at the very end, below all groups. (Seen about 8 times, *stops you*) | yes | T4 |
| P16 | Tasks: "Started", "Next steps" and "Reminders" stand below a long "Soon" and "More". (Seen about 6 times, *bothers*) | yes | T6 |
| P17 | The keys: "What leaves this phone" stands below all services. (Seen 2 times, *bothers*) | yes | T6 |
| P27 | What was spent "By job", "By service", "By day" and in "Earlier months" shows only after something was spent. (Seen 4 times, *stops you*) | yes | T8 |
| P28 | Opportunities: "Done and closed" and "You said no" show only when there is something in them. (Seen about 6 times, *stops you*) | yes | T8 |
| P29 | Projects: "Finished", "Dropped", "Habits" and "Study" show only when there is something in them. (Seen about 5 times, *bothers*) | yes | T8 |
| P30 | A topic's "Left out", and "Not started yet", "Paused" and "Ended" in Following. (Seen about 5 times, *bothers*) | yes | T8 |
| P31 | An opportunity or a post idea without a reason for now, or without missing facts, says nothing about it. (Seen 3 times, *bothers*) | yes | T8 |
| T01 | "99 questions are waiting for a yes" in Settings closes itself whenever the number changes, because the app remembers "open" together with the number (`log/WaitingSection.kt:48`). The number changed by itself during the test. By the code, one answered question closes the list too, so it has to be opened anew for each. (Seen about 20 times, *stops you*) | yes | T1 |
| T09 | A folded row at the bottom of the page opens below the visible part: Habits, Goals, "More", "How to set it up", "How to get one", "The rest is running." Only the little arrow turns; the page doesn't move to show what opened. (Seen about 45 times, *stops you*) | yes | T2 |
| T10 | "1 more" and "3 more" keep the same words once they are open, so it looks as if the rest is still hidden. (Seen once, *bothers*) | yes | T3 |
| E12 | "Nothing urgent. 391 things are waiting for a yes. ›" on Today opens the top of Settings. The questions stand far down that page. (Seen 4 times, *bothers*) | yes | T4 |

## Tasks

### T1 The list of questions stays open (T01)

**File:** `UI/log/WaitingSection.kt`, line `var open by rememberSaveable(group.headline) { mutableStateOf(false) }`.

"Open" is remembered together with the headline, and the headline has the number in it. Remember it by the kind of question:

```kotlin
var open by rememberSaveable(group.kind.name) { mutableStateOf(false) }
```

In `WaitingSection`, both loops need a key, or the memory goes to the wrong group when one disappears: `state.shown.forEach { g -> key(g.kind) { Group(g, on) } }`, the same for `folded`. `Waiting.group` (`CORE/asks/Waiting.kt`) makes one group per kind; check that. If a kind can come twice, use `key(g.kind, i)` and `rememberSaveable("${group.kind}:$i")`.

A group that shrinks to one question is drawn in another way (`if (group.items.size == 1)`) and stands open by itself; that is right.

**Test** in `LogScreenTest`: `answeringOneQuestionKeepsTheListOpen`: a `mutableStateOf` state with three questions of one kind; open it; change the state to two; both are displayed without another tap.

### T2 What I open comes into view (T09)

**File:** `UI/parts/Line.kt`, `TEST/PartsTest.kt`.

Every folded row is a `Line` with `open = true/false`. Do it once, there:

```kotlin
/** When a row is opened by a tap, the page moves so that the row and the first of what it shows are seen. */
@Composable private fun Modifier.showsWhatOpens(open: Boolean?): Modifier {
    if (open == null) return this
    val asker = remember { BringIntoViewRequester() }
    var was by remember { mutableStateOf(open) }
    val room = with(LocalDensity.current) { SHOWN_BELOW.toPx() }
    LaunchedEffect(open) {
        if (open && !was) {
            withFrameNanos { }   // what opened is measured by then
            withFrameNanos { }
            asker.bringIntoView(Rect(0f, 0f, 1f, room))
        }
        was = open
    }
    return bringIntoViewRequester(asker)
}

/** The row itself and about four rows below it. */
private val SHOWN_BELOW = 280.dp
```

Use it as the first modifier of the `Row` in `Line`: `modifier.showsWhatOpens(open).fillMaxWidth()…`. The rectangle is higher than the row on purpose: it asks for the room under it.

`Card` opens in place too: do the same in `UI/parts/Card.kt` on its outer `Column`, with `open`.

**Tests:** `PartsTest.aRowOpenedAtTheBottomBringsItsPartsIntoView`: a scrolling `Column` of height 600 dp with 12 lines, the last a `Section` with 5 texts; `performScrollTo()` on the section, tap; `waitForIdle()`; the first three texts are displayed. The same for a `LazyColumn` where the content is a second item. `aRowThatIsOpenFromTheStartDoesntMoveThePage`.

If only the `LazyColumn` test fails: keep the change for `Column`s, and in each page that opens rows as items of a `LazyColumn` call `listState.animateScrollToItem(index of the row)` on opening, as `StatusScreen` does for its groups. Name those pages in the report.

### T3 "17 more" says what and closes again (W64, T10)

1. New in `UI/parts/Few.kt`:

```kotlin
/** "17 more tasks", and once open "Show fewer". */
internal fun moreWords(n: Int, one: String, many: String, open: Boolean): String = if (open) "Show fewer" else "$n more ${if (n == 1) one else many}"

@Composable fun MoreLine(n: Int, one: String, many: String, open: Boolean, onTap: () -> Unit) = Line(moreWords(n, one, many, open), onTap, open = open)
```

2. `Few` gets `one: String, many: String` as parameters before `item`, and its last line becomes `if (items.size > most) MoreLine(items.size - most, one, many, all) { all = !all }`.
3. Use them:

| Where (`grep` for `more"`) | Words |
| --- | --- |
| `today/TodayScreen.kt` `Few(rung)`, `Few(state.checkBacks)` | reminder, reminders; thing to check, things to check |
| `growth/TodayGrowth.kt` | habit, habits |
| `today/TodayQuestion.kt` | question, questions |
| `today/TodayScreen.kt` `MyDay` | line, lines |
| `tasks/TasksScreen.kt` | task, tasks |
| `log/WaitingSection.kt` | kind of question, kinds of questions |
| `money/MoneyScreen.kt` `Group` | line, lines |
| `projects/Suggestions.kt` | finding, findings; it stays open and gets "Show fewer" |
| `growth/GoalScreen.kt` `finds` | find, finds |
| `parts/FindingCard.kt` sources | source, sources |
| `following/FollowingScreen.kt` `radarMore`, `readyMore` | topic, topics. These load more and never close: only the words change, `"${n} more topics"` |
| `digest/DigestModel.kt`, `else "$rest more"` | `"$rest more ${if (rest == 1) "thing" else "things"}"` |
| `CORE/projects/Return.kt`, the two `"… more"` | "3 more open problems" / "1 more open problem"; "4 more changes" / "1 more change". `ProjectTop.kt` finds them by `MORE = Regex("\\d+ more")`: change it to `Regex("""\d+ more .+""")` |

4. "Asleep · 24": `parts/ProjectChoices.kt`: `Line("Asleep", …, end = "$n projects")`, with n = how many sleep; `ProjectsScreen.kt` `group(…)`: the end is `"24 projects"` / `"1 project"`. "Goals" "Habits" "Study" count what their name says: leave them.

**Tests:** a table for `moreWords` in `PartsTest`; `TasksScreenTest`: "18 more tasks", tap, "Show fewer". Old tests to change: `grep -rn "[0-9] more\"" app/*/src/test`.

### T4 Settings: what waits, the diary and what was deleted come first (P15, E12)

**File:** `UI/status/StatusScreen.kt`, `UI/log/DeletedSection.kt`, `UI/log/LogSection.kt`, `UI/today/TodayScreen.kt`.

New order of the page: title; the health lines; "Add a key for the AI"; **Waiting for a yes** (as now, only when something waits); **What the app did** (folded, holds the diary); **Recently deleted** (folded, its number at the end); a small heading "Settings" over the groups; the groups; Fine tuning; My profile; What it thinks I like; Everything is running; How it's going; Make a report.

1. Two folded rows of their own, in the `LazyColumn`:

```kotlin
blocks.log?.let { log ->
    if (log.waiting.shown.isNotEmpty()) item(key = "waiting") { WaitingSection(log.waiting, onLog) }
    item(key = "diary line") { Line("What the app did", { openDiary = !openDiary }, open = openDiary) }
    if (openDiary) item(key = "diary") { LogSection(log, onLog) }
    item(key = "deleted line") { Line("Recently deleted", { openDeleted = !openDeleted }, end = log.deleted.size.toString().takeIf { log.deleted.isNotEmpty() }, open = openDeleted) }
    if (openDeleted) item(key = "deleted") { DeletedSection(log.deleted, onLog, titled = false) }
}
```

   `openDiary`, `openDeleted`: `rememberSaveable`, closed. Keep `onSearching` if 01-T4 put it there. `DeletedSection` gets `titled: Boolean = true`; the box uses it with its title.
2. The jump to a group counts the items above. Replace the number in `animateScrollToItem(…)` by a function next to `BEFORE_GROUPS`, and keep it in the same order as the items:

```kotlin
/** How many items stand above the first group: the jump to a group counts them. In the order they are drawn. */
private fun itemsAbove(state: StatusState, log: LogState?, openDiary: Boolean, openDeleted: Boolean): Int =
    1 + state.open.size + (if (state.noKey) 1 else 0) +
        (if (log == null) 0 else (if (log.waiting.shown.isNotEmpty()) 1 else 0) + 2 + (if (openDiary) 1 else 0) + (if (openDeleted) 1 else 0)) + 1   // the heading "Settings"
```

3. **E12.** `startGroup == "waiting"`: scroll to the item with the key "waiting": its place is `1 + state.open.size + (if (state.noKey) 1 else 0)`. In Today, `FirstLine(state.title, hold) { go(Route.LogStatus()) }` becomes `go(Route.LogStatus(if ("waiting for a yes" in state.title) "waiting" else null))`. Check `openGroup`: "waiting" is no group's name, so nothing else opens.
4. The box can say "log": `box/BoxRows.kt`, `Spot.SETTINGS, Spot.LOG -> Route.LogStatus()`: `Spot.LOG -> Route.LogStatus("diary")`; the same way: open the diary and scroll to it.

**Tests** in `StatusScreenTest`: `theDiaryAndTheDeletedAreAboveTheSettings` (both rows are displayed without scrolling), `theLineOnTodayOpensWhatWaits` (`startGroup = "waiting"` with 5 health lines: "Waiting for a yes" is displayed), `aHealthLineStillJumpsToItsGroup` with something waiting. `TodayScreenTest`: a tap on the first line with "waiting for a yes" goes to `Route.LogStatus("waiting")`, without it to `Route.LogStatus()`. Old tests that scroll to the diary must open it first.

### T5 "More" on a card says what it holds (W60)

1. `parts/FindingCard.kt`: the button `PlainButton("More", { moreOpen = true })` becomes "More for this finding". Test names that look for "More" there: change.
2. `tasks/TaskCard.kt`: `if (moreOpen) "Less" else "More"` becomes `if (moreOpen) "Fewer buttons" else "More buttons"`. The same in `posts/PostIdeaCard.kt`.
3. On Today nothing says that the other parts of the page can be shown or hidden. At the end of Today (after the blocks, not on the first day): `Quiet("Change what's on Today") { sheet = true }`. The long press stays.

**Tests:** `TodayFullTest.theEndOfTodayLeadsToItsBlocks`.

### T6 A way at the top of each long page

One shared part, `UI/parts/OnThisPage.kt`:

```kotlin
/** The parts of a long page that stand far below, as one row of ways to them. */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun OnThisPage(parts: List<Pair<String, () -> Unit>>) {
    if (parts.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Look.space.l)) { parts.forEach { (words, go) -> PlainButton(words, go) } }
}
```

To move in a list: `val scope = rememberCoroutineScope()` and `scope.launch { list.animateScrollToItem(index) }`. Get the index by counting the items in the order they are drawn, in one small function beside the screen, with a comment that says so, as in T4.

| Problem | Page | What changes |
| --- | --- | --- |
| P10 | `projects/ProjectsScreen.kt` | Right after "New project" (`item(key = "new")`) its neighbours in the same row: "New goal", "New habit". They open the sheets that are there. The fold "More" at the end keeps only the settings and is called "Settings of this page" |
| P11 | `projects/ProjectScreen.kt` | `item(key = "growth")` moves up, right before `item(key = "sections")`. Its first line gets a heading, "Goal, habits and study", only when there is something in it |
| P12 | `topic/TopicScreen.kt` | Under the two buttons of `Top`: `OnThisPage(listOf("Where it looks", "Left out" if any, "What it looks for"))`, only when `state.cards.size > 3` |
| P13 | `following/FollowingScreen.kt` | Under the title, once something is followed: `OnThisPage`: "Opportunities" and "All findings" go to their pages; "Newsletters" and "Ready to follow" scroll there and open it |
| P14 | `digest/DigestsScreen.kt` | `item(key = "clear")` moves up, right after the filter row |
| P16 | `tasks/TasksScreen.kt` | "Add a task" moves up, under the title. `OnThisPage` under it, with "Started", "Next steps", "Reminders" for those that have something, only when `state.soon.size > 5`. This page is a scrolling `Column`: remember each group's place with `Modifier.onGloballyPositioned { places[title] = it.positionInParent().y }` and `scope.launch { scroll.animateScrollTo(y) }` |
| P17 | `money/KeysScreen.kt` | `keysItems`: after the sentence `WITHOUT`, a folded row "What leaves this phone" that holds the text of `Leaves()`; the one at the end goes |

**Tests:** one per row in the class of that screen: the way is displayed without scrolling, and a tap on it shows the part (`assertIsDisplayed()` after `waitForIdle()`).

### T7 Empty parts say what comes there (W65, W68, P07)

| Where | Now | Becomes |
| --- | --- | --- |
| `CORE/status/Going.kt` | four times "Not counted yet" | per line: "How often you open the app: counted from the second day." / "Digests you read: counted once there are a few." / "How fast you are back in a project: counted once you open one." / "What waits for your yes: not counted yet." Keep `NOT_COUNTED` only if a test elsewhere needs it |
| `projects/ProjectScreen.kt` Findings | "Nothing linked yet." | "Nothing linked yet. News that fits this project lands here once you link it or follow a topic for it." |
| `source/SourceScreen.kt` | "Nothing from here yet." | "Nothing from here yet. New things from this source show up after the next look." |
| `digest/FindingsScreen.kt` | "Nothing from here yet." | "Nothing found yet. What the topics you follow bring shows up here." |
| `likes/LikesScreen.kt` | "Nothing to show yet. It learns from what you open." | the same sentence, and under it `Text("On a finding, More has “More like this” and “Less of this”. What you say there shows here at once.", …)`. |

**Tests:** `GoingTest` in `:core` (its table of words); the others in the class of each screen.

### T8 Parts that only show once there is something (P27 to P31)

A part that isn't there can't be found. Each gets one muted line in place of itself while it is empty, all in the same way:

```kotlin
/** A part that has nothing in it yet: its name, and when something comes. */
@Composable fun NotYet(name: String, comes: String) = Column(Modifier.fillMaxWidth().padding(vertical = Look.space.s)) {
    Text(name, style = Look.type.body, color = Look.colors.inkMuted)
    Text(comes, style = Look.type.caption, color = Look.colors.inkMuted)
}
```

(in `UI/parts/Small.kt`)

| Problem | Where | Name · comes |
| --- | --- | --- |
| P27 | `money/MoneyScreen.kt`, when `state.nothing` | "By job, by service, by day · Shown once something was spent." One line for all; "Earlier months · Shown from next month on." when `earlier` is empty |
| P28 | `opps/OpportunitiesScreen.kt`, when `state.all` isn't empty | "Done and closed · Applied for, or past its day." and "You said no · What you turned down, to look at again." |
| P29 | `projects/ProjectsScreen.kt`, when there are projects | one line: "Finished and dropped · A project you end is kept here." only while both are empty. For Habits and Study: `growth/GrowthSection.kt` shows nothing when empty; add at the end of `GrowthParts` one `NotYet` that names the empty ones: "Goals, habits, study · Add one with the buttons above." |
| P30 | `topic/TopicScreen.kt`, `state.left` empty and the topic looked once | "Left out · What it found and didn't show you, with the reason." |
| P30 | `following/FollowingScreen.kt`, after the folded parts, once something is followed | one line for the empty ones of "Not started yet", "Paused", "Ended": "Paused and ended · Topics you pause or stop stay here." |
| P31 | `opps/OppCard.kt` | in the open card, when `item.missing == null`: "Nothing important is missing on its page." When there is no reason for now: nothing is said today; add "Why now: it doesn't say." only if `OppItem` has a field for the reason (`grep -n "why" UI/opps/OppWords.kt`) |
| P31 | `posts/PostIdeaCard.kt` | open and `item.whyNow` empty: "No special reason for now. It keeps."; `item.missing == null`: "Nothing missing." |

Don't show these on a page that is wholly empty: there its own sentence stands.

**Tests:** one per row: with the empty state the name is displayed; with one thing in it the `NotYet` is gone and the real part is there.

## Last check of the group

Classes: `PartsTest`, `SettingsReachTest`, `ui.LookAuditTest`, `ui.PolishTest`, `ui.log.*`, `ui.status.*`, `ui.today.*`, `ui.tasks.*`, `ui.projects.*`, `ui.topic.*`, `ui.following.*`, `ui.digest.*`, `ui.opps.*`, `ui.posts.*`, `ui.money.*`, `ui.growth.*`, `ui.likes.*`, `ui.source.*`; in `:core` `status.*`, `projects.*`.
