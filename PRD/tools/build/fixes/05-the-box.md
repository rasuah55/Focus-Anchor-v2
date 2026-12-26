# 05 · The box and its +

Read `00-rules.md` first. **Needs:** 01 (the message, the keyboard); 03-T2 (`OpensChip`, `SwitchChip`, `SaysChip`); 02-T1 for the two forms of T6.

**What will be different.** Before I send a line, the button says what will happen: "Add task", "Save note", "Find", "Ask". What was understood stands under it: day, length, repeat, place. A command that finds nothing says so. + has the word "New" and also offers a goal and a subject. "follow X" follows X.

## The problems

| Problem | What was seen | Sure? | Task |
| --- | --- | --- | --- |
| C10 | What is to be followed is cut in the middle of a word, without dots: "Write down what the printer charged. Com", "Check the gold price before the meetin". The code cuts such names after 40 letters (`PlanByRules.kt:135`). It can't be opened or changed there. (Seen 3 times, *stops you*) | yes | T1 |
| C12 | The examples under "what can you say" are cut in the middle of a word: "Compared two printers, the cheaper one is f". (Seen once, *bothers*) | yes | T1 |
| C20 | While typing in the box, the page behind it is gone and nearly all is blank: "Answers you get will be kept here." In Settings, on a project and when adding something. (Seen 3 times, *bothers*) | yes | T6 |
| C21 | After +, the keyboard stays up and leaves little room: the ways to add are pushed up or out of sight, and a note's own field is cut in half. (Seen 5 times, *bothers*) | yes | T6 |
| C22 | The help list "what can you say" fills the screen, no Go can be seen, and a tapped example isn't put into the box. (Seen 3 times, *stops you*) | yes | T11 |
| W03 | The word of the command gets into the name of the topic: "Planned Follow", "Following Follow local news", "News and reports about follow." The cause wasn't traced. (Seen about 7 times, *bothers*) | yes | T1 |
| W06 | One field does several jobs: "Add, find or ask anything", "Add to Photo book, or ask anything". Before it is sent, nothing says whether the line becomes a note, a task, a question or a search. (Seen about 15 times, *bothers*) | yes | T4 |
| W07 | The + has no word. Beside or inside the field it adds something new at one time and sends the line at another. With a task, a reminder or a project there is only the +; with a note there is also "Save". (Seen about 18 times, *bothers*) | yes | T4 |
| W08 | "New note ×", "New task ×", "New reminder ×": it isn't clear whether × takes away the kind, the text or the whole note. (Seen about 11 times, *bothers*) | yes | T5 |
| W09 | "Answers you get will be kept here." stands above a note, a task or a project that is being written, where it has nothing to do with it. (Seen about 11 times, *bothers*) | yes | T6 |
| W10 | The kinds "Command" and "Follow" don't say what they do, and the button is called "Go", "Save" or + depending on the kind. (Seen about 9 times, *bothers*) | yes | T4 |
| W11 | A command gets an answer that doesn't say what happened: "Which one?" doesn't say that it is about deleting; after "resume …" there is only a rule; tasks are listed without saying that they are my tasks. (Seen about 5 times, *bothers*) | yes | T8 |
| W12 | "I can't think that through right now, but here's what I found." and "Nothing of yours answers this." don't say why, for example that there is no key for the AI. (Seen about 7 times, *bothers*) | yes | T3 |
| W13 | "Look on the web · about ₹3" doesn't say that this is what a tap will cost. (Seen 3 times, *bothers*) | yes | T8 |
| P01 | The + for something new offers Note, Task, Reminder, Project, Habit and photos, but no goal and no subject to study. A goal is under "More" at the end of Projects or in a project's "Add to it"; a subject is in "Add to it". (Seen about 6 times, *bothers*) | yes | T7 |
| P02 | A habit added with + has one line to type ("Walk 3 times a week"). The form with days, "Out of" and a reminder is only behind "More" and "Add to it". (Seen about 9 times, *stops you*) | yes | T7 |
| P03 | While a task is being typed, only its kind, its place and its day are shown back. The length and the repeat aren't, so one can't see whether they were understood. (Seen 2 times, *bothers*) | yes | T8 |
| P25 | The box: "Go" is there only when a line is taken for a command or a question; before that, or with a note open, there is + or "Save". The list of what one can say comes only after typing "help". (Seen about 12 times, *stops you*) | yes | T4, T6 |
| P42 | The command "show less" doesn't bring its question and choices, and the "Fewer things" choices aren't found. (Seen about 6 times, *bothers*) | `?` | T9 |
| T12 | After + and "Reminder" or "Habit", the grey example ("Call the bank tomorrow at 10:00") looks like typed text. Testers then tapped the + beside it to save it; that only opens the menu again. (Seen about 6 times, *stops you*) | yes | T5 |
| T13 | The + stays beside "Save" while a note is being written. It looks like a way to send the text, but it opens the menu. (Seen about 6 times, *bothers*) | yes | T5 |
| T14 | The box: "Go" does nothing for some commands: "delete project Photo book 3", "wake the podcast plan", "follow small language models", a search such as "find printers". The words stay and nothing is said. (Seen about 20 times, *stops you*) | `?` | T2, T3 |
| T19 | "Follow something new" on Following does nothing visible. By the code it opens the box with "follow" already typed. (Seen about 8 times, *stops you*) | `?` | T11 |
| T29 | The heading of the first example in the help fills nothing in, and an answer about decisions is one block that leads nowhere. (Seen about 5 times, *bothers*) | `?` | T11 |
| E01 | "follow local news" makes a topic called "Follow local news", which looks for "News and reports about follow local". The words "keep up with" and "track" are taken off the start of a line, but "follow" is not (`core/research/PlanByRules.kt:19`). "Following Follow" comes from the same. (Seen about 5 times, *bothers*) | yes | T1 |
| E02 | "follow small language models" answers "You already follow Making AI models efficient". The words are matched to a ready-made topic, and the answer names only that one, not what was typed or why. The same can happen with other lines that begin with "follow". (Seen 5 times, *stops you*) | yes | T1 |
| E04 | A command is offered as a note when the thing it names isn't found, or when nothing is open that "this" could mean: "done with call Asha", "file this under balcony garden", "dig deeper", "save this", "next step: …". The only sign is that the button says "Save" and not "Go". (Seen about 20 times, *stops you*) | yes | T2 |
| E05 | "show less" isn't a command and becomes a note. "This is too much" does bring "Shall I show less?". (Seen about 6 times, *stops you*) | yes | T9 |
| E06 | When a kind is picked for a line, the app keeps it for every later line that begins with the same two words, commands included. Nothing says so, or how to undo it. (From the code; may be behind some of the lines above, *bothers*) | yes | T10 |
| E07 | An open project or topic decides where a typed line goes. A note written there is filed under it, and that is said only in the grey hint. (Seen 2 times, *bothers*) | yes | T4 |
| E08 | A short line with a day or a doing word becomes a task: "call the plumber tomorrow", "Buy milk". Only the small chip says so before it is saved. (Seen 3 times, *bothers*) | yes | T4 |
| E09 | "start work on Tax papers" starts a timer and says "Started timing Tax papers", which isn't what the words suggest. (Seen 2 times, *bothers*) | yes | T8 |
| E10 | "what did I miss" gives a row "Open the digest" and not the digest. (Seen 2 times, *bothers*) | yes | T8 |
| E11 | A habit with "4 times a week" is confirmed as "Added a habit: sketch", without how often. (Seen once, *bothers*) | yes | T8 |
| E13 | "Search in digests" opens the empty box, which says nothing about digests. (Seen 2 times, *stops you*) | yes | T9 |
| E17 | The box itself covers the page it was opened from with an empty screen, "Answers you get will be kept here.", though it says "Add to Photo book, or ask anything". (Seen about 6 times, *bothers*) | yes | T6 |
| E25 | A note begun with + and "Note" is saved as a task. (Seen 2 times, *bothers*) | `?` | T11 |
| E26 | A half-typed line is gone after the app was closed and opened. By the code it is kept. (Seen 2 times, *bothers*) | `?` | T11 |
| E27 | The box keeps the words of the last command, and new words are added to them: "back up nosend to my desktop". (Seen 3 times, *bothers*) | `?` | T3 |
| E28 | "Add a task" on a project loses the length: "by Friday 20 min" shows only the day. (Seen 2 times, *bothers*) | `?` | T8 |
| E29 | "Dig deeper" and "Dig into this" open the sheet for filing a note. (Seen 2 times, *stops you*) | `?` | T11 |

## What is there now

- `CORE/assistant/Router.kt` `route(…)` says what a line is; `Commands.kt` holds the patterns of the commands; `About.kt` the questions about my day and the help.
- `DATA/Assistant.kt`: `preview` (while typing), `submit` (on Go). It answers with a `BoxReply`.
- `UI/box/BoxModel.kt` turns that into a `BoxState`; `BoxScreen.kt` draws it, `BoxCards.kt` the answers.
- `RouterTest` and `TypedLinesTest` in `:core` are tables of typed lines. **No line in them may change its kind** unless a task below says so.

## Tasks

### T1 "follow X" follows X (E01, E02, W03, C10, C12)

**Files:** `CORE/research/PlanByRules.kt`, `CORE/assistant/Router.kt`, `CORE/action/Action.kt`, `DATA/action/TopicActions.kt`, `DATA/Assistant.kt`, `UI/box/BoxModel.kt`, `BoxState.kt`, `BoxCards.kt`; new `CORE/text/Cut.kt`.

1. `LEAD_INS` (`PlanByRules.kt`): add `"follow"`, `"please follow"`, `"i'd like to follow"`. The loop takes them off again and again, so "Follow local news" gives "local news".
   "follow up with Asha" never comes here: it is a task (`isFollowingUp`). Don't touch that.
2. In `Router.kt`, `asKind(LineKind.FOLLOW …)`: with nothing left after the start words, ask back:

```kotlin
LineKind.FOLLOW -> when {
    link != null -> Routed(kind, listOf(Action.FollowSource(link)))
    t.replace(FOLLOW_START, "").isBlank() -> Routed(kind, ask = "What do you want to follow?")
    else -> Routed(kind, listOf(Action.PlanTopic(t)))
}
```

3. **C10, C12.** New file:

```kotlin
package dev.oneapp.core.text

/** The first [most] letters, ending with a whole word; "…" when something was left out. */
fun cutAtWord(text: String, most: Int): String {
    val t = text.trim()
    if (t.length <= most) return t
    val end = t.lastIndexOf(' ', most).takeIf { it > most / 2 } ?: most
    return t.substring(0, end).trimEnd(' ', ',', ';', ':', '.', '-') + "…"
}
```

   `titleOf` in `PlanByRules`: take the first sentence (up to `. `, `! `, `? ` or a line break), then `cutAtWord(…, TITLE_LETTERS)`; `TITLE_LETTERS = 60`. In `BoxRows.kt` `matching`: the three `.take(LINE_LETTERS)` become `cutAtWord(…, LINE_LETTERS)`.
4. **E02.** A ready-made topic is taken although I typed something else. Three steps:
   - `Action.PlanTopic` gets a last field `val ownWords: Boolean = false`. In `TopicActions.rulesPlan` give `PlanByRules.plan` an empty list of ready plans when it is set.
   - In `TopicActions.plan`, the line `throw CantDo("You already follow ${twin.title}")`: throw a new `class AlreadyFollowed(val topicId: String, val title: String, val sentence: String) : CantDo("You already follow $title")` (next to `CantDo`; make that `open` if it isn't).
   - `Assistant.byRules`: a single `PlanTopic` that throws it gives the new reply `BoxReply.Followed(topicId, title, line, ownWords = a.ownWords)`. The box draws a card `BoxCard.Followed`: "You already follow **Making AI models efficient**." If the plain words of the line are not in the title: "It looks for “small language models” too." (the typed words without the start words), then two buttons: "Open it" → `Route.TopicOf`, and "Follow it by itself" → runs `Action.PlanTopic(line, ownWords = true)`; its plan sheet opens. With `ownWords` already set there is only "Open it".

**Tests**
- `PlanByRulesTest`: a table: "follow local news" → title "Local news", no "follow" in any query or in `lookFor`; "keep up with Japanese policy until March" as before; "Write down what the printer charged. Compare it with the second one." → "Write down what the printer charged"; 70 letters without a full stop → ends in "…" after a whole word.
- `RouterTest`: "follow" and "follow " → `ask`.
- `CutTest` (new, `:core` `text`): short, exactly long, one long word, a cut before a comma.
- `AssistantTest`: `followingTwiceSaysWhichAndOffersMyOwnWords`.
- `BoxModelTest`: `alreadyFollowedOffersToOpenIt`.

### T2 A command that finds nothing says so (E04, T14)

**Files:** `CORE/assistant/Router.kt`, `Commands.kt`, `UI/box/BoxModel.kt`, `BoxState.kt`, `BoxScreen.kt`.

The line stays what it is, a note. New is only that I am told why.

1. `Routed` gets `val missed: String? = null`: "One line, when this looks like a command that found nothing."
2. In `Commands.kt`:

```kotlin
private val MISSED = listOf(
    rx("""(?:done with|tick) (.+)""") to "No open task is called “%s”.",
    rx("""(?:resume|unfollow|stop following) (.+)""") to "You don't follow anything called “%s”.",
    rx("""pause (.+?)(?: (?:until|till|til|for) .+)?""") to "You don't follow anything called “%s”.",
    rx("""wake (.+)""") to "Nothing asleep is called “%s”.",
    rx("""put (.+) to sleep""") to "No project is called “%s”.",
    rx("""delete (.+)""") to "Nothing of yours is called “%s”.",
    rx("""(?:move this to|file this under|link this to) (.+)""") to "This works on an open note or finding, with the name of a project.",
    rx("""next step:\s*(.+)""") to "Open a project first: the next step belongs to one.",
    rx("""(save this|dig deeper(?: into this(?: one)?)?|not interested|less like this|more like this)""") to "Open a finding or an answer first, so that I know what “this” is.",
)

/** For a line that reads like a command and named nothing there is. */
internal fun missed(line: String): String? {
    val said = line.replace(Regex("""\s+"""), " ").replace(TAIL, "").replace(ASKING, "").replace(PLEASE_AFTER, "")
    return MISSED.firstNotNullOfOrNull { (rx, words) -> rx.find(said)?.let { words.replace("%s", it.groupValues[1]) } }
}
```

3. In `route(…)`, where `command(t, ctx)` gave null: `val missed = missed(t)`, and the last line becomes `return asKind(kind, t, ctx).copy(missed = missed)`; the same in the `COMMAND_START` branch. Not for a kind I chose, not for a paste.
4. **"delete project Photo book 3".** In `Reading.one`, when nothing is found, try once more without a leading word for the kind: `x.replace(Regex("""^(?:the |my )?(?:project|topic|task|goal|plan) """, IGNORE_CASE), "")`, and without a trailing one: `"""\s(?:project|topic|task|goal|plan)$"""`. "wake the podcast plan" then finds the project Podcast.
5. `wake X` finds a paused topic too: `state(…) ?: one(x, Kind.TOPIC) { does(Action.ResumeTopic(it.id)) }`.
6. `BoxState.missed: String?`, set in `read()` and emptied in `clear`. In `BoxScreen`'s `Chips`, above the chips: `Text("${state.missed} ${KEPT.getValue(kind)}", style = Look.type.caption, color = Look.colors.inkMuted)`; `KEPT`: NOTE "It would be kept as a note.", TASK "It would become a task.", COMMAND "The AI will try to understand it.".

**Tests:** `TypedLinesTest`: every line of E04 with its kind (as today) and its `missed`; "delete project photo book" → the project; ten plain notes that begin like a command ("pause before answering", "tick marks on the ruler are red") keep their kind, and their `missed` may say something: that is accepted. `BoxModelTest.aCommandThatNamesNothingSaysSo`.

### T3 Go always has a visible result (T14, W12, E27)

**Files:** `UI/box/BoxModel.kt`, `BoxState.kt`, `BoxScreen.kt`, `BoxCards.kt`, `DATA/Assistant.kt`, `DATA/AiDesk.kt`.

What happens today: Go on a search only runs the search again that already ran while typing, so nothing changes on the screen. Go on the name of a screen ("opportunities") doesn't go there. When something can't be done, the words stay in the field and the next words are put behind them.

1. `go()`: when the kind is SEARCH and `spotOf(line)` isn't null: `clear(null)` and `_state.update { it.copy(go = routeOf(spot, today)) }`.
2. Every other SEARCH: `BoxState.asked: Int` is raised by one and `searched for` is kept: `val searchedFor: String?`. In `BoxScreen`: `LaunchedEffect(state.asked) { if (state.asked > 0) { keyboard?.hide(); scroll.scrollTo(0) } }`, and over the found list a heading: "12 things with “printers”". `nothing` shows "Nothing of yours has “printers”." with "Save as a note" and, new, `PlainButton("Look on the web · about ₹3", { on(BoxEvent.LookUp(line)) })` when connected.
3. `BoxCard.Cant` and the `busy` branch: whenever a reply leaves the words in the field, the field selects all of them, so that typing replaces them. `BoxState.selectAll: Int`, raised in `show()` for `BoxReply.Cant`; in `Field`: `LaunchedEffect(state.selectAll) { if (state.selectAll > 0) value = value.copy(selection = TextRange(0, value.text.length)) }`.
4. **W12.** `BoxReply.Cant` gets `val keep: Boolean = false`; `BoxModel` uses it instead of comparing with `NO_THOUGHT` (delete that constant there). In `Assistant.noThought` the message depends on the reason. `AiDesk` gets

```kotlin
enum class Quiet { NO_KEY, LIMIT, RESTS }

/** Why the AI can't be asked now; null = it could. The same checks as [ask], without sending anything. */
suspend fun quiet(): Quiet? {
    val key = usableKey() ?: return Quiet.NO_KEY
    return if (hostRests()) Quiet.RESTS else if (keyAtLimit(key)) Quiet.LIMIT else null
}
```

   | Reason | Words |
   | --- | --- |
   | NO_KEY | "That needs the AI, and there is no key for it yet." and a button "Add a key" → `Route.LogStatus("Keys for AI and search")` |
   | LIMIT | "That needs the AI, and its limit is reached for now." |
   | RESTS | "The AI doesn't answer right now. Try again later." |
   | null | "I didn't understand that." |

   With finds: add "Here is what I found." An `ANSWER` without AI ("Nothing of yours answers this."): find where it is made (`grep -rn "Nothing of yours answers" DATA CORE`) and add the same reason sentence.

**Tests:** `BoxModelTest`: `goOnTheNameOfAScreenOpensIt`, `goOnASearchSaysHowMany`, `wordsThatStayAreReplacedByTheNext`; `AssistantTest`: `withoutAKeyItSaysThatAKeyIsMissing`. The fake graph has no key: check the old assertions on "I can't think that through right now".

### T4 The button says what will happen (W06, W07, W10, P25, E07, E08)

**Files:** `UI/box/BoxScreen.kt`, new `UI/box/Words.kt`, `BoxScreenTest.kt`.

1. In `Words.kt`:

```kotlin
/** What the button does with the line, in words. */
internal fun buttonWords(kind: LineKind?, adding: Adding?): String = when {
    adding != null -> when (adding) { Adding.NOTE -> "Save note"; Adding.TASK -> "Add task"; Adding.REMINDER -> "Set reminder"; Adding.PROJECT -> "Start project"; Adding.HABIT -> "Add habit" }
    else -> when (kind) {
        LineKind.TASK -> "Add task"; LineKind.LINK -> "Save link"; LineKind.SEARCH -> "Find"; LineKind.QUESTION -> "Ask"
        LineKind.FOLLOW -> "Follow"; LineKind.COMMAND -> "Do it"; LineKind.NOTE, null -> "Save note"
    }
}

/** What a kind means, for the list to pick from. */
internal fun meaning(kind: LineKind): String = when (kind) {
    LineKind.NOTE -> "Keep it as a note"; LineKind.LINK -> "Keep the link"; LineKind.TASK -> "Make it a task"; LineKind.SEARCH -> "Find it in my things"
    LineKind.QUESTION -> "Ask it"; LineKind.FOLLOW -> "Follow news about it"; LineKind.COMMAND -> "Tell the app to do it"
}
```

2. The new look of `Below`, from the top: the menu or the pictures; "missed" (T2); the line of what is understood (T8); the field over the whole width; under it one `Row`: at the left the kind, `OpensChip(short name)`, and "Sensitive" (03-T4); at the right the button, `MainButton(buttonWords(…))`, only when there is something to send. The button no longer stands in the field, so the field is wider and the words of the button have room at 200%.
3. When the kind is tapped, `kindsOpen` shows not chips but one row each: `MenuLine(meaning(it))`, the chosen one with "✓ " in front. The first row's heading: "What should happen with it?".
4. **E07.** When a note or task goes into the open project or topic, the understood line says "Into Photo book" with `OpensChip("Into Photo book", { on(BoxEvent.NotHere) }, isSet = true)`: a tap leaves the place out. `BoxEvent.NotHere`: `_state.notHere = true`; `read()`, `under()` and `submit` then use `here = null`. Back to false in `clear`.
5. **E08.** With 1. the button says "Add task" before it is tapped. No line changes its kind.
6. **P25.** Without a line: T6.

**Tests:** a table over `buttonWords` for every kind; `BoxScreenTest.kt`: `theButtonSaysWhatHappens` (note, task, search, question), `theKindsSayWhatTheyDo`, `aTapOnThePlaceLeavesItOut` (then the saved note has no project); pictures at 100% and 200%. In the old tests "Save"/"Go" change to the new words.

### T5 + and × (T12, T13, W08)

**Files:** `UI/box/BoxScreen.kt`, `BoxState.kt`, `UI/Shell.kt` if the bar is drawn there.

1. `Plus` gets the word: a row "+ New", `contentDescription = "Add something new"`; in the bar (`BoxBarLook`) too.
2. In the box, "+ New" shows only while the field is empty, no photo is there and nothing was picked. As soon as I type or have picked something, it is gone. For a note or a link its place is taken by `PlainButton("Add photos", { on(BoxEvent.Plus) })`; the menu then holds only the two lines about photos.
3. The example in the field (T12): the hints of `Adding` become "For example: Call the bank tomorrow at 10:00", "For example: Walk 3 times a week", "For example: Order paper on Friday, 20 min", "Name of the project", "Write the note". In that state the button is there but not ready: `MainButton("Set reminder", ready = false)` (02-T2). So nobody looks for it at the +.
4. "New note ×" (W08): `OpensChip("New note", { on(BoxEvent.Plus) }, isSet = true)`: the same menu opens again. When `adding != null` it has one more line at its end: "None of these: let the words decide", `on(BoxEvent.Add(null))`. The words in the field always stay. There is no × any more.

**Tests:** `whileANoteIsWrittenThereIsNoPlus`, `anotherKindCanBePickedAndTheWordsStay`, `anEmptyReminderHasAButtonThatIsNotReady`.

### T6 The box doesn't hide where I am (C20, C21, E17, W09, P25)

**Files:** `UI/box/BoxScreen.kt`, `BoxCards.kt`, `BoxHome.kt`.

The box stays a screen of its own. It gets a head and something to stand on.

1. On top, always: `Text(if (place == null) "Add, find or ask" else "Add to $place, find or ask", style = Look.type.title)` and `PlainButton("Close", …)` at its right, which does what Back does (`BoxEvent.Close`, handled in `BoxHome` with `nav.back()`; look up the name in `UI/Nav.kt`). `BoxState` needs the title of the place: `placeTitle` is in the model already.
2. With an empty field and nothing picked: "Earlier answers" when there are some. Without: `Text("Type anything. The button under the field says what will happen with it.")`. In both cases, nearest to the field, `PlainButton("What can I say?", { on(BoxEvent.Help) })`: the model shows `BoxCard.Help(HelpGroup.entries)`.
3. While something is being added (`state.adding != null`) neither of them is shown. The line about answers ("Answers you get will be kept here.") goes everywhere.
4. **C21.** When the menu opens, the keyboard goes: `LaunchedEffect(state.menu) { if (state.menu) keyboard?.hide() }`. When something was picked, the field gets the focus again. A note may be long: `maxLines = if (state.adding == Adding.NOTE || state.kind == LineKind.NOTE) 10 else 4`, and the area above gives way (it has `weight(1f)`); the page has `imePadding` from 01.

**Tests:** `theBoxSaysWhereItAdds`, `whileANoteIsWrittenNothingStandsAboutAnswers`, `whatCanISayShowsTheExamples`, `openingTheMenuTakesTheKeyboardAway` (a fake `SoftwareKeyboardController` through `LocalSoftwareKeyboardController`), picture `box-empty-on-a-project`, light and at 200%.

### T7 A goal, a subject and a full habit from + (P01, P02)

**Files:** `UI/box/BoxState.kt`, `BoxModel.kt`, `BoxScreen.kt`, `UI/growth/HabitsSheet.kt`.

1. `Adding` gets `GOAL("Goal", "What do you want to reach?", "new goal: ")` and `STUDY("Something to study", "For example: Japanese verbs", "study ")`. Their button words: "Add goal", "Add subject". `CORE` reads both starts already (`new goal:`, `study …`). "study for …" and a line with a day are refused by the rule there: so for `STUDY` don't go through `submit` but run `Action.AddStudy(line)` straight, as `saveNote` does.
   What is added on a project's page belongs to it: after `AddGoal`/`AddStudy` with `here` = a project, look at how `ProjectMore.kt` `NEW_HABIT` and "New goal" do it, and do the same.
2. **P02.** `Adding.HABIT` opens the full form in place of the line: `HabitForm(null, close) { title, times, windowDays, remindAt -> on(BoxEvent.AddHabit(…)) }`. What was typed before is its name. Typing "new habit: walk 3 times a week" stays as it is.

**Tests:** in `whatIPickUnderPlusIsWhatItBecomes`: goal and subject too; `aHabitFromPlusHasDaysAndAReminder`.

### T8 What was understood, and what was done (P03, E28, W11, W13, E09, E10, E11)

1. **P03, E28.** `CORE/tasks/Say.kt` (new): one function that puts a task's settings into words, so that the box, the message and the sheets say the same:

```kotlin
/** "by 8 January", "20 min", "every week": what a typed line set. day = its day in words, made by the caller. */
fun saidOf(day: String?, minutes: Int?, repeat: Repeat, reminds: Boolean): List<String> = listOfNotNull(
    day, minutes?.let { "$it min" },
    when (repeat) { Repeat.NONE -> null; Repeat.DAILY -> "every day"; Repeat.WEEKLY -> "every week"; Repeat.MONTHLY -> "every month" },
    "I'll remind you".takeIf { reminds },
)
```

   (Check the names in `enum class Repeat`.) In `BoxModel.read()`: `day` becomes `understood: List<String>`, drawn with `SaysChip`, one each. In `DATA/action/TaskActions.kt` `add`: `said` is built with it, so the message is "Added a task: send the proof · by 1 January 2027 · 20 min".
   What was typed as "by Friday" and shown as "1 January 2027" is the right day; show the weekday: "Friday, 1 January 2027" (`dayWords` in both files).
2. **E11.** `GrowthActions.addHabit`: the message is `"Added a habit: sketch · 4 days a week"` (`times`, `windowDays`: "days a week" for 7, else "4 days in 10"). `did` stays the short line.
3. **E09.** `TimerWork.startWork`: the message "Timer running on Tax papers", `did` stays. `TidyStep.kt` knows lines by their start: don't touch `did`.
4. **E10.** "what did I miss" opens the newest digest: in `Assistant.answerAbout`, `DayAsk.NEW`: the answer's first row is the digest; if there is one, `BoxReply.Go(null, Kind.DIGEST to its id)`; else the list with "No digest yet.".
5. **W11.** "Which one?" gets the verb: `Reading.one` and `reminder`, `timer` get the question from the pattern: "Delete which one?", "Pause which one?", "Tick which one?", "Start the timer on which one?". Give `one` a parameter `verb: String` and build `"$verb which one?"`; where no verb is given: "Which one do you mean?". The answers about my day have a title ("Your tasks") already: give it `Look.type.title`. After a command whose result is only a line, the card shows "✓ " before it.
6. **W13.** `BoxCards.kt`: the button is "Look on the web for about ₹3"; the caption beside it goes. The same words wherever `grep -rn "about ₹" UI` finds a price beside a button.

**Tests:** `SayTest` in `:core`; `TaskActionsTest`, `GrowthActionsTest` (in `:data`) for the messages; `BoxModelTest.whatALineSetsIsShownBeforeItIsSent` ("send the proof by Friday 20 min every week"); `TypedLinesTest` for the questions. Many old tests look for "Which one?": change them.

### T9 "show less" and "Search in digests" (E05, P42, E13)

1. `CORE/assistant/About.kt`, `TOO_MUCH`: add `|show (?:me )?less|(?:show )?fewer things|less,? please`. `HelpGroup`: a new last entry `LESS("See less", listOf("show less", "pause gold for two weeks"), listOf("less", "fewer", "much"))`.
   "less about mining companies" on a topic stays a correction: test it.
2. `digest/DigestScreen.kt`, its More: "Search in digests" goes to `Route.Digests` and is called "Look in older digests"; there `DigestsScreen` gets a field for words above the filter: the box searches findings, and what a digest showed is a finding, so on Enter: `go(Route.BoxScreen("find $words"))`. A row in the same More: `Line("Show less", { more = false; go(Route.BoxScreen("show less")) })`.

**Tests:** `TypedLinesTest`: "show less", "show me less", "fewer things" → `About.TooMuch`; `DigestScreenTest.olderDigestsAreReachedFromMore`.

### T10 A kind I picked is for this line only, unless I say so (E06)

**Files:** `DATA/Assistant.kt`, `UI/box/BoxModel.kt`, `BoxCards.kt`.

Today: `status.ok("box:" + wording, kind)` at every line I pick a kind for, and for ever.

1. A line whose words are read as a command by the rules (`command(t, ctx) != null`) is never remembered: in `submit`, `if (chosenKind != null && command(…) == null)`. `command` is `internal` in `:core`: use `route(t, context, emptyMap()).kind != LineKind.COMMAND`.
2. Another kind is remembered, and it is said: the message after it has the addition " · Next time, lines like this are a task too", and `Undo` of that message forgets it as well: keep `wording(t)` in `BoxReply.Saved.learned: String?`; the box's `Undo` calls `assistant.forget(learned)`, which deletes the status row (`StatusBook`: look for a function that removes; if none, store "" and treat it as nothing).

**Tests:** `AssistantTest`: `aCommandIsNeverRemembered`, `whatIPickedIsSaidAndCanBeForgotten`.

### T11 The ones only seen on the emulator

Write each test first. The class for the first five is `BoxModelTest` or `BoxScreenTest.kt`.

| ID | Test | What it does | If it fails |
| --- | --- | --- | --- |
| C22, T29 | `aTappedExampleGoesIntoTheField` | help card; tap "find printers": the field holds it, the button "Find" is displayed at 360x640 dp | In `Field`, take the text from `state.line` whenever it differs. The list of examples must scroll above the field |
| T29 | `theFirstExampleAlsoWorks` | tap each of the examples in turn; the field holds it. Headings have no click | Headings stay headings. A decision answer (`BoxCard.Answer.from`) with an id must have an arrow |
| E25 | `aNoteFromPlusIsANoteWhateverItSays` | there: `whatIPickUnderPlusIsWhatItBecomes` | keep |
| E26 | `aHalfTypedNoteComesBackAsANote` | there already: `aHalfTypedLineComesBack`. New: picked "Note", half a line, new model from what was saved | real: `adding` isn't saved. In `BoxHome`: `var adding by rememberSaveable { mutableStateOf<String?>(null) }`, handed to `BoxModel` like `line` |
| E27 | `afterACommandTheFieldIsEmpty` | "back up now", Go, then type: the line holds only the new words | T3.3 |
| T19 | there: `FollowingFullTest`, the test with `Route.BoxScreen("follow ")` | shown is "follow " and the button | With T4 the button is "Follow", not ready until a word follows; the hint above says "What do you want to follow?". `PlainButton("Follow something new")` stays |
| E29 | `DigTest` in `ui.topic`/`ui.digest`: `digDeeperNeverOpensTheFiling` | tap "Dig deeper" and "Dig into this": the price question or the start line appears, `state.linking`/filing stays closed | Look at which `on…` is handed over in `Screens.kt` |

## Last check of the group

Classes: in `:core` `assistant.*`, `research.PlanByRulesTest`, `research.PlannerTest`, `text.*`, `tasks.*`; in `:data` `AssistantTest`, `BoxLinesTest`, `action.*`; in `:app` `ui.box.*`, `ui.following.*`, `ui.digest.*`, `ui.PolishTest`, `ui.LookAuditTest`, `NavTest`, `ShellTest`, `NewNoteTest`, `ShareTest`.
`grep -rn "Answers you get will be kept here\|\"Which one?\"" app/*/src/main` finds nothing.
