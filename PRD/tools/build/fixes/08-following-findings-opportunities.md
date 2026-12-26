# 08 · Following, findings and opportunities

Read `00-rules.md` first. **Needs:** 02-T1 and T4 (sheets with a title, fields), 03 (chips), 04-T6 (ways at the top of long pages), 05-T1 (what "follow X" becomes) for T1.

**What will be different.** The sheet to follow something says what happens after the tap and how to stop it. "Not checked yet" says when the first look is. A finding says who judged it and why. The filters say which one hides everything. "Older" goes on where the page stopped.

## The problems

| Problem | What was seen | Sure? | Task |
| --- | --- | --- | --- |
| C14 | The description of the topic "New apps" is cut, and "in October" stands at the far right of the same line, so the two read as one broken sentence. (Seen 2 times, *bothers*) | yes | T4 |
| C15 | "I'll look for" stands at the top of the sheet with nothing after it when there is nothing to list (`PlanSheet.kt:75`). (Seen 2 times, *bothers*) | yes | T1 |
| W02 | A finding says ". Nobody else has reported this yet.", with a full stop in front. It happens when there is no reason for the trust in the source (`FindingCards.kt:88`). (Seen 3 times, *bothers*) | yes | T4 |
| W21 | The sheet to follow something has only the name as its title. It doesn't say that this sets up a search, when the first results come, or how to stop it. (Seen about 10 times, *bothers*) | yes | T1 |
| W49 | "Not checked yet" doesn't say what will check it, or when. (Seen about 7 times, *bothers*) | yes | T2 |
| W50 | "What a key adds" doesn't say which key, or that it leads to the keys. (Seen about 6 times, *bothers*) | yes | T2 |
| W51 | "Where: News, the web" is taken back by the next line: web pages need a search key. (Seen 3 times, *bothers*) | yes | T1 |
| W52 | "Change" beside "Look now", "Paused" or "Stopped" doesn't say what is changed. (Seen about 6 times, *bothers*) | yes | T3 |
| W53 | "Not judged yet" and "Less trusted" don't say who judges, or compared with what. (Seen about 4 times, *bothers*) | yes | T4 |
| W54 | The three ways to sort say little: "Fits best", "Matters most", "Like what I use". "Opened" among the filters is unclear too. (Seen about 4 times, *bothers*) | yes | T5 |
| W55 | "Nothing matches these filters." doesn't say which filter is to blame. (Seen 4 times, *bothers*) | yes | T5 |
| W56 | My profile: "Not filled in 14" doesn't say what opens. The age has chips and an empty field without saying that either will do; "Years of work · 5" has no unit, and other fields have no name in their sheet. (Seen about 8 times, *bothers*) | yes | T7 |
| W57 | "Closes on 1 February" and "Next decision: 27 January" don't say what closes or is decided. (Seen 2 times, *bothers*) | yes | T6 |
| W63 | "One thing worth a look" on Today doesn't name the thing. (*bothers*) | yes | T6 |
| W70 | After "Paused", the page doesn't say until when. (Seen 2 times, *bothers*) | `?` | T3 |
| P26 | "Stop" is only on a source I picked myself. On others there are "Trust it" and "Block it", without a word on why. (Seen 2 times, *bothers*) | yes | T8 |
| P32 | "Move under an area" offers only "New area" and "No area", though there were areas. By the code every other area is listed. (Seen 4 times, *bothers*) | `?` | T3 |
| T20 | Topics and areas in the list on Following don't open. (Seen about 5 times, *stops you*) | `?` | T9 |
| T21 | "Older" on a topic brings no more findings, and the newest "Where things stand" doesn't fold. (Seen about 6 times, *bothers*) | `?` | T9 |
| T22 | "What a key adds" on Following doesn't open the keys. (Seen about 4 times, *bothers*) | `?` | T9 |
| E16 | "Older" on a topic opens a list of all findings, and the ones just seen stand at its top again. (Seen 2 times, *bothers*) | yes | T3 |
| E22 | "Don't show this again" leaves the finding on its topic. By the code it should go. (Seen 2 times, *bothers*) | `?` | T9 |
| E30 | When a feed isn't found, "I couldn't find a feed there." doesn't name the link, and the typed line is gone. (Seen 4 times, *bothers*) | `?` | T8 |

## Tasks

### T1 The sheet that follows something (W21, C15, W51)

**Files:** `UI/following/PlanSheet.kt`, `PlanModel.kt`.

1. Head by what the sheet does; `PlanState` gets `running: Boolean` (the model has a private value of that name) and `firstLook: String`:

| | Title | Under it |
| --- | --- | --- |
| new | Follow “Small language models” | This looks for news about it by itself. The first results come after the next look, tonight. Stop or pause it any time under More on its page. |
| a topic that runs | Change “Small language models” | It goes on as before until you save. |
| opportunities | Look for opportunities: “Design grants” | It looks for grants, jobs, events and calls that fit. The rest as for new. |

   "tonight": the time the app looks at. `TopicScreen` says "The first look is tonight."; use one function for both, `firstLookWords(graph)`: with a connection and "Look now" allowed: "tonight", or "in a few minutes" when starting a topic starts a look at once. Read `Action.StartTopic` in `DATA/action/TopicActions.kt` to see which it is, and write what is true.
2. **C15.** `LookForLine`: with an empty list and `editing == -1`, no heading but the line "I'll look for anything new about “…”."; and always `PlainButton("Add something to look for")`, which opens an empty field; "Done" adds it (`PlanEvent.LookFor(lookFor.size, text)`; let `lookFor(index, text)` in the model accept index == size as "new").
3. **W51.** `state.where` comes from `placeWords(plan)` ("News, the web"). Without a search key: "News. The web too, once there is a search key." and the way to the keys as `PlainButton("Add a search key")`. Then `WEB_NEEDS_KEY` as a line of its own goes, here and in `TopicScreen.Top`. One function `whereWords(plan, hasKey)` in `PlanModel.kt`, used by the sheet and by `TopicModel.places`.
4. The three choices get a word of what they mean: "How often" → "How often it looks"; "How deep" → "How thoroughly it looks"; "For how long" → "Until when".
5. Buttons: new "Follow this"; running "Save the changes"; "Not now" stays.

**Tests:** `PlanSheetTest` or the class that shows the plan (`grep -rln "PlanSheet(" TEST`): `itSaysWhatWillHappen`, `anEmptyPlanHasNoLooseHeading`, `withoutAKeyTheWebIsNotPromised`, `aSentenceCanBeAdded`; pictures light and at 200%.

### T2 "Not checked yet", "What a key adds" (W49, W50)

1. One function, in `UI/following/FollowingModel.kt`, used by `FollowingModel`, `TopicModel` and `SourcesBlock` (three places have the words now):

```kotlin
/** "Checked this morning"; never yet: when it will be. */
fun checkedWords(at: Long?, now: Long, zone: ZoneId, waits: Waits): String = when {
    at != null -> "Checked " + ageWords(at, now, zone)
    waits == Waits.OFFLINE -> "First look when there's a connection"
    waits == Waits.OFF -> "First look when following is on again"
    else -> "First look tonight"
}
```

   Find what can stop the night's look (`grep -rn "RunKind.NIGHT\|following.on\|Settings.followOn" DATA/work CORE/Settings.kt`) and give `Waits` only the cases there are.
2. `Quiet("What a key adds")` becomes `Quiet("Add a key: better summaries, and the web")`. The same words in Settings ("Add a key for the AI") stay.

**Tests:** a table for `checkedWords`; the old "Not checked yet" in tests.

### T3 A topic's page (W52, W70, E16, P32)

**Files:** `UI/topic/TopicScreen.kt`, `TopicModel.kt`, `UI/digest/FindingsModel.kt`, `UI/Routes.kt`.

1. "Change" becomes "Change what it looks for". With a stopped topic the button isn't there; "Follow again" stands in its place (now only for PAUSED and ENDED, under More): add STOPPED and put it on the page.
2. **W70.** `stateLine`: PAUSED without a day: "Paused until you follow it again."; with: "Paused until 3 February."; STOPPED: "Stopped. What it found stays here."; ENDED: "Ended on 1 February.", when the day is known. The message after "Pause" says the day too: `TopicActions.pause`, `Outcome` line "Paused Gold until 3 February".
3. **E16.** "Older" → "Older findings", `Route.Findings(state.id, "older")`. In `FindingsModel`: `section == "older"`: leave out the `NEWEST` first findings of the topic by `foundAt` (the ones on the page: the same SQL order), sort newest first, title "Older findings of ${topic}". `Findings` allows `section` with a `scope`: `inScope` returns before it looks at `section` when there is a scope, so handle it there.
4. **P32.** `Over.MOVE`: a heading "Under which area?", then the areas; the current one with "✓"; without areas a line "No areas yet. An area is a group of topics, such as Money." By the code all others are listed. Test: `everyOtherAreaIsListed` with 6 areas at 200%: each can be scrolled to and tapped (the sheet scrolls: 02-T1).

**Tests:** in the class of the topic's page: `olderGoesOnWhereThePageStops` (12 findings: none of the page's is in the list), `aPausedTopicSaysUntilWhen`, `aStoppedTopicCanBeFollowedAgainFromItsPage`.

### T4 A finding says who judged it (W02, W53, C14)

**Files:** `UI/parts/FindingCards.kt`, `FindingCard.kt`, `UI/box/BoxCards.kt`.

1. **W02.** `checkWhy`: 

```kotlin
checkWhy = main?.takeIf { lessTrusted }?.let { s -> listOfNotNull(s.trustWhy.trim().trimEnd('.').takeIf { it.isNotEmpty() }, "Nobody else has reported this yet").joinToString(". ") + "." }
```

2. **W53.** `"Not judged yet"` → "The app hasn't rated this site yet"; tag "Less trusted" → "Few sources", with the reason on a tap "Only this site has it so far, and it isn't one the app rates highly."; tag "Check this one" → "Check before you rely on it". `Tag(state.trust)` on a source's page: find its words (`SourceModel.kt`) and add who judges: "Rated by the app: medium", "You trust it", "You blocked it".
3. **C14.** The row in the box shows a line cut in the middle and the age beside it. `BoxCards.Found`: the age moves under the title, before the line: `listOfNotNull(row.age, row.line).joinToString(" · ")`, `caption`; `cutAtWord` is in 05-T1.

**Tests:** `FindingCardSourceTest.noFullStopInFrontWithoutAReason` (blank reason, reason with and without a full stop); the class with the box's results: `theAgeStandsWithItsLine`.

### T5 Sorting and filters (W54, W55)

1. Words, in `opps/OpportunitiesModel.kt` and where `Sort` gets its label for findings (`grep -rn "Sort\.\(FITS\|MATTERS\|LIKED\|BEST\)" UI`):

| Now | Becomes |
| --- | --- |
| Fits best | Fits my profile best |
| Matters most | Most important first |
| Like what I use | Closest to what I opened before |
| Opened (filter) | Opened before |

2. **W55.** One part in `UI/parts/FilterRow.kt`:

```kotlin
/** When filters leave nothing: which ones are set, each with a way to take it off, and all at once. */
@Composable fun NothingLeft(f: Filter, places: FilterPlaces, today: LocalDate, on: (Filter) -> Unit)
```

   Title "Nothing fits all of these:"; then for each key that is set (`keysSet(f)`, names from the function that makes the chips' words) `Chip("${name}  ×", { on(without(f, key)) })`; then `PlainButton("Take all filters off", { on(Filter()) })`. If the function that empties one key isn't there, the filter sheet has it (its "Clear"): move it out.
   Used in `ProjectsScreen`, `NotesScreen`, `FindingsScreen`, `DigestsScreen`, `OpportunitiesScreen`: everywhere "Nothing matches these filters." stands now.

**Tests:** `FilterRowTest.nothingLeftNamesTheFilters`, `oneFilterCanBeTakenOff`; the five old tests on the sentence.

### T6 What closes, what is decided, what is worth a look (W57, W63)

1. `FindingCards.kt`: `"Closes "` → "Deadline: " + the day ("Deadline: 1 February"). `OppWords.kt`: `"closes "` → by kind: WORK, FUNDING "apply by Friday", EVENT "register by Friday", GAP "closes Friday". `deadlineWords` (stored) stay as they are.
2. `CORE/research/TopicRules.kt` `nextDecision`: the plan only keeps days (`knownDates`), not what happens on them. Words: "Next date to watch: 27 January". The comment and the test with it.
3. **W63.** `CORE/digest/Carry.kt`, the line "One thing is worth a look.": where this is called, the first thing's title is known (`grep -rn "Carry\." DATA UI`); add a parameter `first: String?`: "Worth a look: “…”" for one, "3 things are worth a look, first: “…”" for more; the title by `cutAtWord(…, 60)`. Something sensitive is never named: then the old sentence.

**Tests:** the tables in `CarryTest`, `TopicRulesTest`, and the class for `oppItem`.

### T7 My profile (W56)

**Files:** `UI/opps/ProfileScreen.kt`, `ProfileModel.kt`, `CORE` `ProfileKeys`.

1. "Not filled in · 14" → "14 more you can fill in", open at once when nothing is filled in; under the title: "It only helps to judge which opportunities fit you."
2. A line shows its unit: a map `UNITS` in `ProfileModel` ("years" → "years", "hours" → "hours a week", "money" → "₹"): "Years of work · 5 years". Read `ProfileKeys.label` for the real labels and what `money` and `hours` mean.
3. The sheet: the field gets `label = { Text(line.label) }` and a placeholder with an example per key ("For example: 5"). With choices and a field: heading over the chips "Tap one", over the field "or write your own". Where the app can only judge the choices (`ageBand`, `remote`): no field at all. Where typing also works ("education": "Studying: …"): both.
4. Save only with a value (`ready`, 02-T2).

**Tests:** the class of the profile screen: `eachLineHasItsUnit`, `anAgeIsPickedNotTyped`, `everyFieldSaysWhatItIs` (all 14 keys: the sheet has a label and an example).

### T8 Sources: stop, trust, block, and a feed that isn't found (P26, E30)

1. `source/SourceScreen.kt`, under the buttons one line each, muted: "Trust it: what it says counts without a second source." / "Block it: nothing from it is shown any more." and, when `!state.canStop`: "It came with a topic you follow. To stop it there, open the topic or tap “Not for this topic”." (only if `state.notFor`); else "You didn't add this one yourself; a search found it."
2. **E30.** `DATA` `SourceFinder.kt` `NOT_FOUND` and the same words in `ManySources.kt`, `SourceActions.kt`: "I found no feed at example.com. Paste the address of the page or of its RSS feed." with the site or the first 40 letters of what was typed. The typed line stays in the box: `CantDo` from an action becomes `BoxReply.Cant`, which keeps the words; the test below shows whether that is so. In the sheet `AddSourceSheet` the field keeps its text by the code.
   A sentence that names what was typed is shown, never written into the log.

**Tests:** `SourceScreenTest.aFoundSourceSaysWhyThereIsNoStop`; `BoxModelTest.aFeedThatIsntFoundKeepsTheLine` with the fake net giving an empty page.

### T9 The ones only seen on the emulator

| ID | Test, class | What it does | If it is real |
| --- | --- | --- | --- |
| T20 | `everyTopicAndAreaOpens`, `FollowingFullTest` | tap an area's name, a topic in it, a loose one, a paused one after unfolding: four `FollowingEvent.Open` | the row's touch area: at least 48 dp over the whole width |
| T21 | `whereThingsStandFolds`, `TopicScreenTest` (for the older ones see T3, `olderBringsOlderOnes`) | open the newest account, tap its title: closed; opened again: open | `Account(…)` only folds when `a.opened && !card.open`; before it was opened once it is shown whole and a tap on it opens the card. Real: give it a fold from the start: `Line("Where things stand", …, open = card.open or not yet opened)` |
| T22 | `theLineAboutKeysOpensThem`, `FollowingFullTest` | tap "Add a key: …": `Route.LogStatus` with the group of the keys, and that group is open (`openGroup` in `StatusScreen`) | the route's word doesn't match a group: use "Keys for AI and search" |
| E22 | `dontShowThisAgainTakesItOffTheTopic`, class of `TopicModel` | finding on a topic → `FindingEvent.DontShowAgain`: gone from `cards`, and not as the account | the account's SQL also leaves out DISMISSED; if it stays, look in `parts/FindingDeck` which action it sends |

## Last check of the group

Classes: `ui.following.*`, `ui.topic.*`, `ui.source.*`, `ui.opps.*`, `ui.digest.*`, `ui.parts.*`, `ui.posts.*`, `ui.box.*`, `ui.today.*`, `ui.LookAuditTest`; in `:core` `research.*`, `digest.*`, `opps.*`; in `:data` `action.*`, `DigestBookTest`.
`grep -rn "Nothing matches these filters\|Not checked yet" app/*/src/main` finds nothing.
