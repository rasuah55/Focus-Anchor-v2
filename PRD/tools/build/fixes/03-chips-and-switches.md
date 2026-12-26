# 03 · Chips, switches and what looks tappable

Read `00-rules.md` first. **Needs:** nothing; better after 02, because both change `FilterRow.kt` and `tasks/Sheets.kt`.

**What will be different.** One look means one thing. A chosen chip is dark with light letters. A chip that opens a sheet ends in ⌄. A switch says "on" or "off". Words that only tell something have no box round them. What looks like a heading but does something, does it on a tap.

## The problems

| Problem | What was seen | Sure? | Task |
| --- | --- | --- | --- |
| T05 | The headings of the blocks on Today, such as "Today's digest", take a tap and do nothing with it; only holding them down works. The way to the digest is "Open the digest", further down. (Seen 6 times, *bothers*) | yes | T7 |
| T06 | The lessons under "What your other projects taught you" are plain words. Only the project's name and "Link to …" under them can be tapped. (Seen 3 times, *bothers*) | yes | T8 |
| T07 | What was spent, "₹0 of ₹1,500 this month", and the names of the models are plain words, though they look like the rows around them. (Seen 3 times, *bothers*) | yes | T8 |
| T08 | "Your day" on Today is a heading that doesn't fold, though other headings do. (Seen 3 times, *bothers*) | yes | T7 |
| T27 | "Low energy" on Next can't be switched off again. (Seen once, *bothers*) | `?` | T9 |
| S01 | A chosen chip differs from the others only by a thin line around it and bolder letters; the fill is the same. Seen on filters, sort orders, the kinds in the box, "Alone", "Ask first" and "Off", and what a topic is followed for. In dark colours it is harder still. (Seen about 80 times, *bothers*) | yes | T1 |
| S02 | The same look is used for four things: a choice, a switch, a button that opens a sheet, and a plain label. So a chip doesn't say whether it can be on at all: "Filter" beside "Topic", "Best first" under them, "New note ×" beside "Sensitive". (Counted above, *bothers*) | yes | T1, T2, T3 |
| S03 | "Sensitive" beside the box is a switch drawn as such a chip. It doesn't show whether it is on, or that it is a switch. (Seen about 35 times, *stops you*) | yes | T4 |
| S04 | The suggested topics on Following are chips too, and a tap opens a plan. Nothing says whether a topic is already followed. (Seen about 7 times, *bothers*) | yes | T5 |
| S10 | "Let the app decide the order" for the digest is a plain word; it doesn't show whether the app decides now. (Seen 2 times, *bothers*) | yes | T6 |
| S23 | Switches have no word for on and off, and the grey one that is off is easily taken for one that can't be used. "Sensitive" on a topic is a word at the end of the row instead, "On" or "Off", and doesn't look like a switch. (Seen about 15 times, *bothers*) | yes | T4 |
| S27 | A chip under Next ("An hour", "Low energy") doesn't light up, and the card stays the same. (Seen 4 times, *bothers*) | `?` | T9 |
| S28 | The row "Tell me about deadlines coming up" shows no switch. (Seen 3 times, *stops you*) | `?` | T9 |
| S29 | After "Show less", the choice that was used isn't marked. (Seen 2 times, *bothers*) | `?` | T10 |

## Tasks

### T1 A chosen chip is dark

**File:** `UI/parts/Chip.kt`, `TEST/PartsTest.kt`.

Now chosen and not chosen have the same fill (`surfaceAlt`) and differ by a line of 1 dp. Change only what is drawn: the fill of a chosen one is `Look.colors.ink`, its letters `Look.colors.bg`; the border goes.

```kotlin
Text(
    text,
    Modifier.clip(shape).indication(taps, ripple()).background(if (chosen) Look.colors.ink else Look.colors.surfaceAlt)
        .padding(horizontal = Look.space.m, vertical = Look.space.s),
    style = if (chosen) Look.type.chip.copy(fontWeight = FontWeight.SemiBold) else Look.type.chip, color = if (chosen) Look.colors.bg else Look.colors.ink,
)
```

Don't use the accent colour: it means "tap here" and nothing else. Comment of `Chip`: "One of several choices. selected = the one in use: dark, with light letters."

**Test:** `PartsTest`, the pictures `chips-light` and `chips-dark`: look at them. In both, the chosen one is seen at once.

### T2 Three more kinds, each with its own look

**File:** `UI/parts/Chip.kt`, `TEST/PartsTest.kt`. Add below `Chip`:

```kotlin
/** A way into a sheet or a list of choices: it ends in ⌄. isSet = something is chosen in there: a dark line round it and bolder letters. */
@Composable fun OpensChip(text: String, onTap: () -> Unit, modifier: Modifier = Modifier, isSet: Boolean = false) {
    val shape = RoundedCornerShape(Look.space.chipCorner)
    val taps = remember { MutableInteractionSource() }
    Box(
        modifier.defaultMinSize(minWidth = Look.space.touch, minHeight = Look.space.touch)
            .clickable(taps, indication = null, role = Role.Button, onClick = onTap).padding(vertical = Look.space.xs),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            Modifier.clip(shape).indication(taps, ripple()).border(1.dp, if (isSet) Look.colors.ink else Look.colors.outline, shape)
                .padding(horizontal = Look.space.m, vertical = Look.space.s),
            horizontalArrangement = Arrangement.spacedBy(Look.space.xs), verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text, Modifier.weight(1f, fill = false), style = if (isSet) Look.type.chip.copy(fontWeight = FontWeight.SemiBold) else Look.type.chip, color = Look.colors.ink)
            Text("⌄", Modifier.clearAndSetSemantics { }, style = Look.type.chip, color = Look.colors.accent)
        }
    }
}

/** Something that is on or off. It says which, and is dark while it is on. */
@Composable fun SwitchChip(text: String, on: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(Look.space.chipCorner)
    Box(
        modifier.defaultMinSize(minWidth = Look.space.touch, minHeight = Look.space.touch)
            .toggleable(on, role = Role.Switch, onValueChange = onChange).padding(vertical = Look.space.xs),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            "$text: ${if (on) "on" else "off"}",
            Modifier.clip(shape).background(if (on) Look.colors.ink else Look.colors.bg).border(1.dp, if (on) Look.colors.ink else Look.colors.outline, shape)
                .padding(horizontal = Look.space.m, vertical = Look.space.s),
            style = Look.type.chip, color = if (on) Look.colors.bg else Look.colors.ink,
        )
    }
}

/** Something the app understood from what I typed. It only says it: no box, nothing to tap. */
@Composable fun SaysChip(text: String, modifier: Modifier = Modifier) =
    Text("✓ $text", modifier.padding(vertical = Look.space.s, horizontal = Look.space.xs), style = Look.type.chip, color = Look.colors.inkMuted)
```

**Tests:** `aSwitchChipSaysOnAndOff` (text "Sensitive: off"; tap; the call got `true`; `assertIsOff()`), `whatIsOnlySaidCantBeTapped` (`assertHasNoClickAction()`), and one picture `chips-four-kinds`, light, dark and at 200%, with all of them in a row.

### T3 Every chip gets the kind it is

Go through this table; `grep -rn "Chip(" UI | grep -v import` shows them all. What isn't in the table stays a `Chip`.

| Where | Is now | Becomes |
| --- | --- | --- |
| `parts/FilterRow.kt`, the row's chips | `Chip(…, selected = isSet(…))` | `OpensChip(…, isSet = isSet(…))` |
| … "Filter" | `Chip` | `OpensChip` |
| … "Pick dates" | `Chip` | `OpensChip` |
| `digest/FindingsScreen.kt` and `opps/OpportunitiesScreen.kt`, `Chip(state.sort.label, { sorting = true })` | `Chip` | `OpensChip` |
| `tasks/TaskCard.kt`, `d.chips.forEach` | `Chip(c.label, …)` | `OpensChip(c.label, …)`; `isSet = !c.label.startsWith("No ")` |
| `following/PlanSheet.kt`, `Chip(choice.now, { open = !open })` | `Chip` | `OpensChip` |
| … `lookFor.forEachIndexed` | `Chip` | `OpensChip(sentence, …, isSet = i == editing)` |
| `topic/TopicScreen.kt`, `state.lookFor.forEach` | `Chip` | followed: `OpensChip`; stopped: `SaysChip` |
| `note/NoteScreen.kt`, `state.filed` | `Chip(…, selected = state.unsure)` | `OpensChip(place.title, …, isSet = !state.unsure)` |
| … "Not filed", "Somewhere else" | `Chip` | `OpensChip` |
| `share/ShareSheet.kt`, "Somewhere else" | `Chip` | `OpensChip` |
| … "Make it a task", "Look into it" | `Chip` | `PlainButton` |
| `growth/StudyScreen.kt`, "Hard", "Easy" | `Chip` | `PlainButton` |
| `digest/DigestsScreen.kt`, `ClearSpan` | `Chip(s.label, …)` | `Chip(…, selected = state.ask?.span == s)` if `ask` knows its span; else leave it |
| `tasks/TasksScreen.kt` `AddSheet` and `projects/ProjectScreen.kt` `ADD_TASK`, `readLine(line)` | `Chip(words, {})` | `SaysChip(words)` |
| `box/BoxScreen.kt`, the kind | see 05-T4 | leave it here |
| `parts/SettingRows.kt`, the words of a list (`moveLater`) | `Chip(…)` | leave it |

**Tests:** old tests that tap these still find them by text. A test that asked for `isSelected()` on a filter chip: use the chip's words instead. New: `FilterRowTest.filterChipsLookLikeWaysIn` (picture), `TasksScreenTest.whatALineSetsCantBeTapped`.

### T4 Switches say on or off

1. **S23.** In `UI/parts/SettingRows.kt`, the `default is Boolean` row: between the label and the `Switch` put `Text(if (on) "On" else "Off", Modifier.padding(horizontal = Look.space.s), style = Look.type.caption, color = Look.colors.inkMuted)` with `val on = item.value as Boolean`. A screen reader would read it twice: `Modifier.clearAndSetSemantics { }` on that text.
2. The same words beside the other switches: make one part in `UI/parts/Small.kt` and use it everywhere, also in 1.:

```kotlin
/** A whole row that is a switch: its words, On or Off, and the switch. */
@Composable fun SwitchRow(text: String, on: Boolean, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) = Row(
    modifier.fillMaxWidth().toggleable(value = on, role = Role.Switch, onValueChange = onChange).heightIn(min = Look.space.touch),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Look.space.s),
) {
    Text(text, Modifier.weight(1f), style = Look.type.body, color = Look.colors.ink)
    Text(if (on) "On" else "Off", Modifier.clearAndSetSemantics { }, style = Look.type.caption, color = Look.colors.inkMuted)
    Switch(checked = on, onCheckedChange = null)
}
```

   Use it in: `SettingRows.kt`; `note/FilingSheet.kt` "Sensitive"; `today/TodayScreen.kt` `BlocksSheet`; `digest/ChangeSheet.kt` "Starts open"; `posts/PlacesSheet.kt` "Use it"; `log/DeletedSection.kt` (its switch for the notes); any other `grep -rn "Switch(" UI` finds.
3. **S23, topic.** `topic/TopicScreen.kt` `More`: `Line("Sensitive", …, end = "On"/"Off", …)` becomes `SwitchRow("Sensitive", state.sensitive) { on(TopicEvent.Sensitive(it)) }`. It leaves the sheet open, so that the change is seen.
4. **S03, the box.** `box/BoxScreen.kt`: `Chip("Sensitive", { on(BoxEvent.Sensitive) }, selected = state.sensitive)` becomes `SwitchChip("Sensitive", state.sensitive, { on(BoxEvent.Sensitive) })`.

**Tests:** `SettingRowsTest.aSwitchSaysOnOrOff`; `TopicScreenTest.sensitiveIsASwitch`; `BoxScreenTest.kt` (`sensitiveBesideTheBoxSaysWhetherItIsOn`) ("Sensitive: off", tap, "Sensitive: on"). Old tests that look for "Sensitive" in the box: "Sensitive: off".

### T5 Suggested topics say that they aren't followed yet (S04)

**File:** `UI/following/FollowingScreen.kt`, `UI/topic/TopicScreen.kt`.

The four places that show plans as chips (`Radar`, `Ready`, `ReadyLeft`, `AlsoIn`; in the topic `area`, `state.also`) use a new private look. In `Chip.kt`:

```kotlin
/** A topic I could follow: a tap shows its plan first. The + says that it isn't followed. */
@Composable fun FollowChip(title: String, onTap: () -> Unit) = Chip("+ $title", onTap, Modifier.semantics { contentDescription = "Not followed yet: $title. Shows its plan." })
```

Above each group of them stands one muted line, `Text("Not followed yet. A tap shows the plan first.", style = Look.type.caption, color = Look.colors.inkMuted)`. `Radar` opens a topic page that is not started; the same words fit.

**Tests:** `FollowingScreenTest.suggestionsSayTheyArentFollowed`. Old tests that look for a chip by its bare name now look for "+ Name" (`grep -rn "onNodeWithText(\"" TEST/ui/following | grep -v "Follow"`).

### T6 "Let the app decide the order" says whether it does (S10)

**Files:** `UI/digest/DigestModel.kt`, `UI/digest/ChangeSheet.kt`.

1. `ChangeState` gets `val appOrders: Boolean = true`; fill it where `ChangeState(` is made: `graph.settings.get(Settings.sectionOrder).isEmpty()`.
2. In the sheet, `PlainButton("Let the app decide the order", …)` moves to the top, above the rows, and becomes `SwitchRow("The app decides the order", state.appOrders) { on(if (it) DigestEvent.AppOrder else DigestEvent.MyOrder) }`. Under it, muted: "Up and Down below make it your own order." when on.
3. New event `data object MyOrder : DigestEvent`: it stores the order as it is now: `change(Settings.sectionOrder.key, storedValue(Settings.sectionOrder, _state.value.change.rows.map { it.key }))`. Look at how `DigestEvent.Move` builds its list and do the same.

**Tests:** in `DigestScreenTest`: `theOrderSaysWhoDecides`; in the class that tests the digest's model: `movingASectionTurnsTheAppsOrderOff` and `switchingItOnEmptiesMyOrder`.

### T7 Headings on Today do what they look like (T05, T08)

**File:** `UI/today/TodayScreen.kt`.

1. `BlockName` gets `onTap: (() -> Unit)? = null`. With one: `combinedClickable(role = Role.Button, onClick = onTap, …)`, a muted "›" after the text (`clearAndSetSemantics { }`), height at least `Look.space.touch`. Without one: only the long press, through `Modifier.pointerInput`, so that a tap makes no ripple and a screen reader doesn't call it a button:

```kotlin
val holds = Modifier.pointerInput(onHold) { detectTapGestures(onLongPress = { onHold() }) }.semantics { heading(); customActions = listOf(CustomAccessibilityAction("Change what's shown") { onHold(); true }) }
```

2. "Today's digest" passes `onTap = open` (the same as "Open the digest"). "Pick up again" passes `onTap = { go(Route.Projects) }`.
3. **T08.** `MyDay` becomes foldable, open at first: `var shown by rememberSaveable { mutableStateOf(true) }`; its heading is `Line("Your day", { shown = !shown }, end = d.mine.size.toString(), open = shown)`; the lines show only when `shown`.

**Tests:** `TodayFullTest.theDigestsNameOpensIt`, `yourDayFolds`, `aLongPressStillOpensTheBlocks`.

### T8 What is only said doesn't look like a row (T06, T07)

1. **T07.** `money/MoneyScreen.kt`: rows with `onChange == null` are `Line(row.line, null, end = …)`: a rule and the height of a row, but no tap. Draw them without the rule and lower: a `Row` with the line's text in `Look.type.body`, the amount at the end in `inkMuted`, `padding(vertical = Look.space.xs)`. The model's rows keep their buttons "Use"; their name gets no rule either, only one after the last button.
2. The health line about money at the top of Settings ("₹0 of ₹2,000 this month.") is a `Line` that opens its group; it stays.
3. **T06.** `projects/Offers.kt`: a lesson is a sentence from another project. Make the whole card lead there: the lines of `t.lines` stay plain text, and the `Line(t.project, …)` moves **above** them as the card's title, `Line("From ${t.project}", { go(Route.ProjectOf(t.projectId)) })`. Then the words under it are read as what that project taught. Do it in both places (`learned`, `offered`).

**Tests:** `MoneyScreenTest.whatWasSpentHasNoButtonLook` (`assertHasNoClickAction()`; picture); `ProjectFullTest.aLessonStandsUnderItsProject`.

### T9 The ones only seen on the emulator (T27, S27, S28)

- **T27, S27.** By the code, `NextModel.toggleChip` turns a chip off on the second tap and `NextCard` draws `selected = chip in state.chosen`. In `NextCardTest.kt` (it has the model): `lowEnergyGoesOnAndOffAgain`: tap "Low energy": `state.chosen == setOf(ChipKind.LOW)`; tap again: empty. `aChipThatChangesNothingSaysSo`: one task that fits every chip.
  With one task the card can't change, and nothing says why. That part is real: in `NextCard.kt`, under the chips, when `state.chosen.isNotEmpty() && card != null`: `Text("This is what fits best.", style = Look.type.caption, color = Look.colors.inkMuted)`.
- **S28.** `SettingRowsTest.everySwitchIsDrawnAlsoAtLargeText`: the row "Tell me about deadlines coming up" at `textSize = 2f` and width 360: `onNode(isToggleable())` is displayed and its right edge is inside the screen. What was seen is the message on top of the row (01-T1).

### T10 "Shall I show less?" marks what was done (S29)

`box/BoxCards.kt`, `is BoxCard.Less`: a choice that was used is replaced by its message, so its name is gone. Keep the name: `Text("✓ ${choice.label}", style = Look.type.label, color = Look.colors.ink)`, under it `done.line`, then Undo.

After Undo the choice must be there again as a button. In `BoxModel.undoResult`, `is BoxCard.Less`: set `done = null` for the undone one instead of the line "Undone".

**Tests** in `BoxScreenTest.kt`: `aUsedChoiceKeepsItsNameWithATick`, `undoBringsTheChoiceBack`.

## Last check of the group

Classes: `PartsTest`, `SettingRowsTest`, `LookTest`, `ui.LookAuditTest`, `ui.PolishTest`, `ui.parts.*`, `ui.today.*`, `ui.digest.*`, `ui.following.*`, `ui.topic.*`, `ui.box.*`, `ui.tasks.*`, `ui.money.*`, `ui.note.*`, `ui.projects.*`, `ui.growth.*`, `ShareTest`, `ShareThenTest`.
