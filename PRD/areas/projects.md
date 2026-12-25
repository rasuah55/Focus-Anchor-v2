# Projects

My projects grow, sleep while I'm away, say where I was when I return, and pass on what I learned.

**How it fits together.** `:core` `projects/` and `notes/Update.kt`: pure rules. `:data`: `ProjectActions`, `ProjectQueries`, `UpdateEffects`, night steps. `:app` `ui/projects/`: list, project, sheets.

## Requirements

### P1.1 · Holds 25 to 50 projects or more, each with everything in it
Must · covers P1-01, P1-02, P1-03

**What happens.** `AddProject` needs only a name. Notes are `IN` it; tasks, decisions and time carry `projectId`; findings `HELPS` it. One made from something sensitive (a note, an opportunity of a sensitive topic) is tagged in the same write: "Started Tax papers. Sensitive, like the note."

**What I see.** List: goals if any, "Working on" (newest `lastWorkAt` first), folded "Asleep · 31", "Finished · 4", "Dropped · 2". Row: name; `nextStep`, else last thing done, else "Nothing yet."; "Last worked on 3 weeks ago". From 15 projects on, the filter row (F1.1) above the list. **New project**: field "Name", **Start project**. Empty: "No projects yet." **Start one**, **Bring in my list**.

A project: name, top lines (P2.3), suggestions (X1.1), offers, then folded sections with counts, 50 then **Show more**:
- Decisions: standing, newest first; "Replaced and withdrawn · 2". "No decisions written yet." **Add a decision**
- Tasks: by `dueOn`, then newest; "Done · 11". "No tasks here." **Add a task**
- Notes, newest first. "No notes here yet."
- Findings, linked ones. "Nothing linked yet."
- Time: this month and in all, then each entry. "No time counted yet." **Add time**

On this page the box says "Add to Photo book, or ask anything", and what I add there belongs to the project. All empty: "Nothing here yet. Add a line about where it stands." After **Start** the card itself becomes the running timer, with **Pause** and **Stop**. **More**: **Rename**, **Share**, "What it's for", **Look for opportunities**, **Put to sleep**, **Finish**, **Drop**, **Download**, **Delete**; folded "Add to it" (**New goal**, **New habit**, **New study subject**, **Check back**) and folded "Settings of this project": "Other names", "Field", "Repository link", "Goal", "Add tasks by itself", "Sensitive".

Folded offers, for 14 days after it's made or woken (never while asleep):
- "Watch for things that help Photo book?" Opening it calls `offerWatch` (areas/topics.md I1.1) and shows its plan. Hidden while a watch that isn't ended or `PLANNED` exists, and for a sensitive project.
- "What your other projects taught you" (X2.1), if any.

**Limits.** Name 1 to 80 characters. Same name, any case: "You already have a project called Photo book."

A task here is the row of the Tasks screen: its box, and a tap opens its card; a done one, behind "Done · 11", can be unticked. **Add a task** reads the line as Tasks does, with the same chips, into this project unless the line names another; a task typed in the box here goes the same way. A linked finding has why it helps under its title; holding the row, or **More** on its card, has **Not for this project**, with Undo. When the project's timer stops, the line that says so has **Add a line** beside **Undo**, on the screen and on the notice; it opens "Where it stands", and what I write after timed work stands first on the page. Nothing is asked.

**Without AI.** All of it.

**Without internet or money.** All but the watch.

**Log and undo.** See Actions.

**Costs.** Nothing.

**It passes when**
1. add "  Photo book " then "photo book": one row "Photo book", then that sentence;
2. 3 active and 40 asleep: 3 rows and "Asleep · 40";
3. a tick makes a task done, the box tapped again opens it anew;
4. **Add a task** "send the proof by Friday 20 min": a deadline, 20 minutes, "send the proof";
5. **Not for this project** takes a finding off the page, keeps it in the digest and it isn't suggested again; Undo puts it back;
6. "call the printer tomorrow" typed on Photo book is a task in Photo book for tomorrow;
7. a stopped timer on Photo book offers **Add a line**, and what I write is first on its page; a timer without a project doesn't.

**For the builder.** With `outsideKey`, id = `Ids.from("project|$outsideKey")`; again adds nothing. Queries hide a binned project's children.

### P1.2 · Lets a quiet project fall asleep, and wakes it when I come back
Should · covers P1-03, P1-04

**What happens.** Night step `projects`. Quiet: `ACTIVE`, `project.sleepDays` since the later of `lastWorkAt` and `stateSince`, no open task dated today to today + 7, no timer running or paused. Opening a sleeper runs `SetProjectState(ACTIVE)` by `APP`, "You opened it", leaving `lastWorkAt`; adding something wakes it (`workedOn()`). Asleep: tasks leave the short list, the watch isn't searched (only P2.2's check), suggestions wait.

**What I see.** Under "Asleep", never marked as behind. `alone.sleepProjects` "ask": "3 projects have been quiet. Put them to sleep?" **Put to sleep**, **Keep awake**.

**Limits.** "off": nothing. If I undo it, left alone for `project.sleepDays`.

**Without AI.** All of it.

**Without internet or money.** All of it.

**Log and undo.** One line, "Nothing for 30 days": "Photo book and Tax papers fell asleep".

**Costs.** Nothing.

**It passes when**
1. 31 quiet days: `ASLEEP`; with a task due in 3 days: `ACTIVE`;
2. opened, or the line undone: still `ACTIVE` next night.

**For the builder.** `Sleep.quiet(project, openTasks, timers, days, now, zone): Boolean`. One `store.write(By.APP, SetProjectState(firstId, ASLEEP))` for all. Undone = such a recent entry with `undoneAt` whose `log_change` has the id: the night leaves that project alone, although undoing brought the old dates back. Waking (also checked nightly) turns its `HELD` asks `WAITING`, `fadesAt` = now + `ask.fadeDays`. The ask is `AskKind.SLEEP_PROJECT`.

### P1.3 · Copes with growth: a side branch, a changed purpose
Should · covers P1-05, P1-06, P1-07

**What happens.** `branch()` finds a word or neighbouring pair (`Words.of`) not in title, names or purpose, in `project.splitNotes` notes or more, 25% to 70% of all, 8 of them from the last 60 days. Pairs first. The night asks (`SPLIT_PROJECT`).

**What I see.** "Make "Drip irrigation" its own project?" "24 notes here are about it." **Look at it**, **Keep it here**. Sheet: editable name, the notes and open tasks ticked, **Make it a project**. Then "Split from Balcony garden" / "Split off: Drip irrigation", tappable. A changed "What it's for" offers "Why did it change?" (optional); folded below: "Before: Sell prints (until 3 May). Because nobody asked."

**Limits.** Never the same phrase after a no.

**Without AI.** All of it.

**Without internet or money.** All of it.

**Log and undo.** See Actions.

**Costs.** Nothing.

**It passes when**
1. 24 of 60 notes say "drip irrigation", 8 recent: found; 19: nothing;
2. purpose "A" to "B" because "R": `project_change(PURPOSE, "A", "B", "R")`;
3. a split moves exactly the ticked notes and tasks and adds `SPLIT_FROM`.

**For the builder.** Skip digits and words under 3 letters. `SplitProject`, one write: new project (sensitive if the old one is); move ticked `IN` links and tasks, with timers that haven't ended (time already counted stays where it was spent); `SPLIT_FROM` new → old; `project_change(SPLIT)`; a waiting split ask becomes `YES` (the sheet runs this action itself). The ask passes the phrase as `ask(round = …)`.

### P1.4 · Finishes or drops a project properly
Should · covers P1-08

**What happens.** `SetProjectState(FINISHED or DROPPED, reason)`, one write: state; reason as `endReason` and as a note `IN` it; `project_change(ENDED)`; an active or paused watch `ENDED` (a planned one stays planned, and one I paused stays off when I open the project again); timer stopped, time counted. Open tasks stay, out of sight.

**What I see.** "Finish Photo book" (or Drop): "What came out of it?" (optional), **Finish it** / **Drop it**, **Keep it open**. Then "Finished on 3 May.", the reason, **Open it again**.

**Limits.** Nothing asked about open tasks.

**Without AI.** All of it.

**Without internet or money.** All of it.

**Log and undo.** Undo restores state, watch and timer.

**Costs.** Nothing.

**It passes when**
1. finish with "Printed 20 copies": `endReason`, one note, watch `ENDED`, tasks unchanged;
2. reopen: `ACTIVE` and `REOPENED`; search still finds its notes.

**For the builder.** Watch: `FOR` link, kind `PROJECT_WATCH`; `stateBy = APP`. Same state twice: nothing. The timer stops by tasks' `Store.Tx.endTimer`.

### P2.1 · Opens on where I left off, then the next step
Must · covers P2-01, P2-03, P2-04, P2-06, P2-07

**What happens.** `summary()` builds the lines. Gap = days from `lastWorkAt` to today, never below 0.
- "Last here 6 days ago"; from 14 days "Last here 1 December, 3 weeks ago".
- Left off: newest day with work, first of `You decided: "…"`, `You finished: "…"`, `You wrote: "…"`, "You saved: <title>", `You added: "…"` (task), "You worked on it for 1 h 20 minutes".
- "Open problem: stuck on the chart", **Solved**; newest two, then "2 more", which opens the rest, each with **Solved**.
- "For: " `purpose`, else my earliest note's first sentence of 4+ words.
- "Changed since: <title> (3 October, <site>)": `CHANGES` findings on standing decisions, newer than `lastWorkAt`; "2 more", which opens the rest. Never checked: no line at all.
- "Decided: Clay pots, not plastic, because it cracked (2 June)": 2 newest, changed first; else "No reason written."
- "Due 29 December: Order soil" (nearest open `dueOn`) or "Closes 5 January: <title>" (linked opportunity).
- "4 open tasks, 11 done".

**Next step**, first that exists:
1. `nextStep`, unless a later done task or decision has all its words: "Next: …"; after 30 days add "· written 24 July".
2. Nearest open task due within 30 days.
3. Open task changed last.
4. First "- [ ]" in the newest note that has one.
5. Newest note line starting next, todo, to do, need to, try, check or ask.
6. A changed decision: "recheck your choice of <choice>".
7. "No next step written.", **Read your last note**.

2 to 6 are guesses: "Maybe next: …" then "a guess, from your tasks" (or "from your note of 12 July", "from an outside change").

**What I see.** Written step: **Start** (`StartWork`), **Change**. Guess: **Start**, **Yes, that's it** (`SetNextStep`), **Not this** (shows the next). Under 2 pieces of work and no step: "All I have is the name." (or "…the name and one note from 24 July."), "No next step or decisions written." **Add a line**. Imported, untouched: "Added from your list on 2 January. Nothing else yet."

**Limits.** 110 characters a line, cut at a word, "…"; tap opens it. My words stay as written. Nothing is asked.

**Without AI.** For something sensitive `back` doesn't run by itself: **Use AI for this** beside the lines is the yes (`sensitive = true`). These lines, always first. From 14 days, job `back` adds below "In short", tagged "Written by AI": what I did, what it's for, and a step ("a guess") only if rules had none.

**Without internet or money.** The lines, and a kept block.

**Log and undo.** Nothing.

**Costs.** One `back` per project per change.

**It passes when**
1. "Line the planters" finished 21 days ago: `You finished: "Line the planters"`;
2. tasks "Order soil" (due in 5 days), "Paint the rail": "Maybe next: Order soil"; **Not this**: "Paint the rail".

**For the builder.** `projects/Return.kt`: `fun summary(f: ReturnFacts, today: LocalDate, zone: ZoneId, skipped: Int = 0): Summary`, pure. My note = origin not `ANSWER`, `FINDING`, `POST_IDEA`. Keep `back` by `StatusBook.ok("back:<id>", json)`; renew when the facts sent have changed, or there is a newer `CHANGES`. Pass `Sensitivity`; drop sentences with numbers not in the input.

### P2.2 · Lets me trace decisions, with what changed since inside them
Must · covers P2-02, P2-05, P2-09

**What happens.** Only the choice is needed. Reason and rejected come from the line or the note it was made from ("matte instead of gloss because it hides marks" fills all three), never asked; `leansOn` follows. Replacing keeps the old one.

**What I see.** Card: choice; "instead of plastic"; "because plastic cracked"; "2 June"; per `CHANGES` finding "Since then: GreenDrop kit discontinued (3 October, greendrop.in)". "Replaced on 3 May by: …". **Add a decision** asks only "What did you choose?". **Change** (three fields: "What you chose", "Instead of", "Because"; the last two may stay empty), **Replace** (asks "What did you choose?"); More: **Withdraw**, then "Withdrawn on 3 May." under "Replaced and withdrawn", **Delete**. "Checking what changed outside…". Sensitive: "Not checked outside, because this is sensitive."

A decision that came from a note has "From your note of 2 June" on its open card, which opens the note.

**The outside check.** Up to 5 `leansOn` names of standing decisions (newest first), each a `NEWS` query; a GitHub `repoUrl` a `REPOS` query "owner/name". Free places only, no topic needed. Every `project.outsideCheckDays` while asleep, and on opening any project not checked for over 7 days (or ever). A result counts if its title has the name and: discontinued, shut down, shutting down, end of life, deprecated, archived, removed, price, pricing, fee, release, version or launches. It becomes a finding (`05-rules.md`, 6), linked `CHANGES`.

**Limits.** 2 findings per name per check.

**Without AI.** All of it.

**Without internet or money.** "Outside changes not checked since 3 October."

**Log and undo.** "Found 1 change for Balcony garden" (`Undo.NEVER`).

**Costs.** Nothing.

**It passes when**
1. `AddDecision(choice = "Printly")`: no reason, `leansOn` ["Printly"]; "": "Write what you chose.";
2. `EditDecision(old, choice = "Blurb", state = REPLACED)`: new standing row; old `REPLACED`, `replacedById` set; `state = WITHDRAWN` alone withdraws it;
3. "Printly raises its price" counts; "Printly sponsors a fair" doesn't;
4. **Add a decision** "matte instead of gloss because it hides marks": "matte", rejected "gloss", reason "it hides marks".

**For the builder.** Empty `leansOn`: `Facts.names("uses " + choice)` (so a first word counts) and of the reason, the note's links, minus rejected, 3 at most. `OutsideCheck.queries(decisions, repoUrl)`: query with decision id, each through `Outgoing.check`. Last check: `StatusBook.ok("outside:<projectId>")`, not on failure; look back to it, else 90 days. Searches use `look(…, freeOnly = true)`; findings are made by research's `findingFrom(item)` (PK-R14).

### P2.3 · Says more the longer I've been away
Should · covers P2-08

**What happens.** The gap picks the tier.

| Tier, days | Lines, in order |
| --- | --- |
| `NOW` 0–2 | Next, problems |
| `SHORT` 3–13 | Last here, Next, problems, Due (7 days); Changed only if the step names that decision (then above it) |
| `MEDIUM` 14–59 | Last here, Left off, Next, problems, Changed, Due (14), counts |
| `LONG` 60+ | Last here, Left off, Next, For, problems, Changed, Decided, Due (30), counts |

`LONG` without a change: "Nothing you rely on changed. Checked 20 December."

**What I see.** Today 22 December.

```
NOW
Next: order two more clay pots

SHORT
Last here 6 days ago
Next: order two more clay pots
Due 29 December: Order soil

MEDIUM
Last here 1 December, 3 weeks ago
You finished: "Line the planters"
Maybe next: Order soil
a guess, from your tasks
4 open tasks, 11 done

LONG
Last here 24 July, 5 months ago
You wrote: "Basil is fine, the mint died in the plastic pot"
Next: move the mint to clay · written 24 July
For: herbs I can cook with all year
Changed since: GreenDrop kit discontinued (3 October, greendrop.in)
Decided: GreenDrop for watering (10 June). No reason written.
Decided: Clay pots, not plastic, because it cracked (2 June)
3 open tasks, 9 done
```

**Limits.** Days under 14, weeks under 60, months under 365, then "over a year ago". Year shown only if not this one.

**Without AI.** The same.

**Without internet or money.** The same.

**Log and undo.** Nothing.

**Costs.** Nothing.

**It passes when**
1. gaps 2, 3, 14, 60: the four tiers in order;
2. these cases give exactly these lines.

**For the builder.** In `Return.kt`.

### P3.1 · Takes a one-line update and works out project and kind
Must · covers P3-01, P3-02, P3-03, P3-04

**What happens.** A line from the box, a project's field, sharing or the in-app AI is saved first (`AddNote`), in the project it was typed in, else by `Filing.guess`. After I put a note right, `applyUpdate` runs for it. `kindsOf` splits it:
- `PROGRESS`: a note. An open task that matches gives "Looks finished: Write the intro", **Tick it off** (`SetTaskState`).
- `PROBLEM`: open until a note about it says solved. **Solved** adds `AddNote("Solved: <part>", aboutKind = NOTE, aboutId)`.
- `DECISION`: `AddDecision`, "because …" as reason.
- `NEXT_STEP`: `SetNextStep`, without "next step", "next time", "next", "then I'll".
- `TASK`: N1.3's rule.

Sample, typed in "Photo book" with task "Write the intro": one note; `PROGRESS` "finished the intro", `PROBLEM` "stuck on the chart"; the note is `PROBLEM`. Shows "Open problem: stuck on the chart" and "Looks finished: Write the intro". No decision, step or new task.

**What I see.** "Saved" and filing chips. No update is ever asked for.

**Limits.** Decisions and steps apply only if filed `SURE` or `BY_ME` in one project; `UNSURE` waits for my confirming. Never for imports or notes over 2 days old.

**Without AI.** `05-rules.md`, 2 and 3. `read_note`, when it runs, replaces kind and decision.

**Without internet or money.** Rules do all of it.

**Log and undo.** Each effect is a line by `APP`.

**Costs.** Nothing beyond filing.

**It passes when**
1. the sample gives those two parts;
2. "going with matte paper instead of gloss because it hides marks": "matte paper", rejected ["gloss"], reason "it hides marks";
3. effects run twice add one decision.

**For the builder.** Don't split "1,200" or "2.5"; split at "।" and "。"; other languages give `NONE`. `decisionFrom` strips "decided on/to", "decided", "going with", "went with", "chose", "choosing", "settled on". Task match: cosine of `Words.of` ≥ 0.6 after dropping `PROGRESS` and `DOING` words from both ("finished the intro" matches "Write the intro"); on screen for 7 days, never stored. Solved: a note about it "Solved: <part>", or starting "Solved"/"Fixed" and naming no part.

### X1.1 · Suggests links, and lets me approve several at once
Must · covers X1-01, X1-02, X1-03, X1-04

**What happens.** Nightly, `LinkGuess` scores new findings, the watch's too, against projects not finished or dropped (`05-rules.md`, 14): `HELPS`, `SUGGESTED`, not asks. A finding with a `leansOn` name and a change word (P2.2) is also linked `CHANGES` at once.

**What I see.** Folded: "2 things might help" ("1 thing might help"). Row: `why`, the matched fact (else `what`), **Yes**, **No**; tap opens the finding. Finding card: "Might help Photo book: mentions photo sorting." **Link it**, **Not this one**. Today's "Two links are waiting for a yes" one card, by project, **Yes to all** last. A woken project shows the best three, then "4 more".

**Limits.** 3 new per project a night. Declined or faded never return.

**Without AI.** All of it.

**Without internet or money.** Yes and no work.

**Log and undo.** "Suggested 3 links". One Undo for **Yes to all**.

**Costs.** Nothing.

**It passes when**
1. a finding naming "Printly", which a decision leans on: "Touches your choice of Printly";
2. `LinkFinding(f, [a, b])`: two `ACTIVE` links, finding `USED`;
3. No: `DECLINED`, not suggested again.

**For the builder.** `LinkFinding` writes a `LINKED` signal; `decisionId` adds `CHANGES`; empty `projectIds` is how the app links a change; refuse `APP` with projects. `UnlinkFinding`: suggested → `DECLINED`, active → `unlink`. Links can't be written `quiet`. Skip a pair whose `linkId` `any()` finds.

### X1.2 · Lets an ignored suggestion fade
Should · covers X1-02, X3-03

**What happens.** At night, `SUGGESTED` turns `FADED` after `ask.fadeDays` from the later of its `createdAt` and the project's `stateSince`. Never while asleep; then a finding with a deadline within 7 days still shows in the digest and Today's list.

**What I see.** It's gone; the finding stays in search.

**Limits.** Finished and dropped projects show none.

**Without AI.** All of it.

**Without internet or money.** All of it.

**Log and undo.** "Let 3 suggestions fade".

**Costs.** Nothing.

**It passes when**
1. 15 days old, default: `FADED` if active, `SUGGESTED` if asleep;
2. just woken after 60 days: `SUGGESTED`.

**For the builder.** One write by `APP`, action `UnlinkFinding` of the first.

### X2.1 · Brings up what other projects taught me
Must · covers X2-01, X2-02, X2-03

**What happens.** `Similar`: a new or woken project against every other, any state, cosine 0.25 or more (`05-rules.md`, 2). Lessons, most similar first: standing decisions with a reason, `endReason`, notes saying worked, didn't work, doesn't work, mistake, learned or not again.

**What I see.** Three at most: "Balcony garden, last spring: chose clay pots because plastic cracked." Else "Tax papers, in March 2025: "…"". **Link to Balcony garden**. While linked, the page keeps a fold "Learned from Balcony garden" with its lines and **Unlink**. A lesson's project name opens that project.

**Limits.** Under 60 days "3 weeks ago"; then the season (spring March to May, and so on); over a year "in March 2025".

**Without AI.** All of it.

**Without internet or money.** All of it.

**Log and undo.** "Linked Photo book to Balcony garden".

**Costs.** Nothing.

**It passes when**
1. choice "clay pots" of 10 April 2026, seen 22 December 2026: that line;
2. cosine 0.2 gives nothing; five lessons give three;
3. 20 days after linking, the lines are still there; gone after **Unlink**.

**For the builder.** `TEACHES`, old → new, by `LinkProjects(fromId, toId, on)`.

### X3.1 · Checks what it knows before searching, and keeps findings for later
Must · covers X3-01, X3-02, X3-03

**What happens.** Before a dig or one-off question, `known()` gives fitting findings and pages of 30 days, shown and used first. A finding can help many projects (X1.1). The same search isn't sent twice in 20 hours, whoever asks. For a sleeper it waits `SUGGESTED`.

**What I see.** "Already found", up to 5 cards, above new results.

**Limits.** Fits: 2 subject words (all, if one) in title and `what`, or page title and text. Most words, then newest; never dismissed.

**Without AI.** All of it.

**Without internet or money.** Still shows.

**Log and undo.** Nothing.

**Costs.** Saves searches.

**It passes when**
1. "clay pot cracking": a 10-day-old "clay pot" finding comes back, a 31-day-old doesn't;
2. one query twice in 3 hours: one request, same items.

**For the builder.** `Known.known(subject, findings, pages, now): List<KnownHit>`, for research and in-app AI. PK-R3 shares by query, place, language; a repeat costs ₹0.

## Actions

| Action | What it changes | The line | Undo |
| --- | --- | --- | --- |
| `AddProject` | Project, `MADE_FROM` | "Started Photo book" | Yes |
| `EditProject` | Fields, `project_change` | "Changed Photo book" | Yes |
| `SetProjectState` | State | "Put Photo book to sleep", "Woke Photo book", "Finished Photo book", "Dropped Photo book", "Opened Photo book again" | Yes |
| `SetNextStep` | `nextStep`, work ("" empties) | "Next step for Photo book: order paper" | Yes |
| `SplitProject` | P1.3 | "Made Drip irrigation from Balcony garden" | Yes |
| `AddDecision` | Decision, work | "Decided: Clay pots" | Yes |
| `EditDecision` | Fields, state; `REPLACED` + choice | "Changed a decision", "Replaced a decision" | Yes |
| `LinkFinding` | `HELPS`, `CHANGES` | "Linked a finding to Photo book" | Yes |
| `UnlinkFinding` | `DECLINED` or unlinked | "Didn't link a finding to Photo book" | Yes |
| `LinkProjects` | `TEACHES`, on or off | "Linked Photo book to Balcony garden" | Yes |

## Decided here

| Decision | Why |
| --- | --- |
| Under 3 days, only step and problems | Asks less of me |
| AI's "In short" replaces no line | My data is safe |
| Sensitive projects aren't checked outside | My data is safe |
| An outside result needs a change word | Asks less of me |
| Offers last 14 days | Asks less of me |
| Reopening doesn't restart the watch | Can be undone |

## Packages

### PK-P1 · Kinds of a line
S · first · covers P3.1
- **Read:** P3.1; `05-rules.md` 3; `text/Words.kt`
- **Write:** `core/.../notes/Update.kt`, `UpdateTest.kt`
- **Do:** `kindsOf`, `decisionFrom(line): FoundDecision?`, `looksFinished(part, tasks): Task?`
- **Passes when:** P3.1, 1 and 2.
- **Check:** `./gradlew :core:test --tests "*UpdateTest"`

### PK-P2 · The return summary
M · first · covers P2.1, P2.3
- **Read:** P2.1; P2.3; `model/Rows.kt`
- **Write:** `core/.../projects/Return.kt`, `ReturnTest.kt`
- **Do:** `summary()`, `ReturnFacts`, `Summary`, `ago(days)`
- **Passes when:** P2.1 and P2.3, all.
- **Check:** `./gradlew :core:test --tests "*ReturnTest"`

### PK-P3 · Quiet and side branches
S · first · covers P1.2, P1.3
- **Read:** P1.2; P1.3; `text/Words.kt`
- **Write:** `core/.../projects/Sleep.kt`, `Branch.kt`, a test each
- **Do:** `quiet()`; `branch(project, notes, splitNotes, now): Branch?`
- **Passes when:** P1.2, 1; P1.3, 1.
- **Check:** `./gradlew :core:test --tests "dev.oneapp.core.projects.*"`

### PK-P4 · Outside queries, what is known
S · after PK-M4 · covers P2.2, X3.1
- **Read:** P2.2; X3.1; `text/Words.kt`
- **Write:** `core/.../projects/OutsideCheck.kt`, `Known.kt`, a test each
- **Do:** `queries()`, `isChange(title, name)`, `known()`
- **Passes when:** P2.2, 3; X3.1, 1.
- **Check:** `./gradlew :core:test --tests "dev.oneapp.core.projects.*"`

### PK-P5 · Link guesses and lessons
S · after PK-P2 · covers X1.1, X2.1
- **Read:** X1.1; X2.1; `05-rules.md` 2, 14; `notes/Filing.kt` (notes area, built first)
- **Write:** `core/.../projects/LinkGuess.kt`, `Similar.kt`, a test each
- **Do:** score = target score of `guess(text, links, listOf(place), now)` or 0, plus 6 and 3; the matched fact; `lessons()`
- **Passes when:** X1.1, 1; X2.1, 1 and 2.
- **Check:** `./gradlew :core:test --tests "dev.oneapp.core.projects.*"`

### PK-P6 · Adding and editing
M · after PK-P1 · covers P1.1, P1.3, P2.2
- **Read:** P1.1; P2.2; Actions; `action/NoteActions.kt`
- **Write:** `data/.../action/ProjectActions.kt`, `ProjectActionsTest.kt`, `AppGraph.kt`
- **Do:** `AddProject`, `EditProject`, `SetNextStep`, `AddDecision`, `EditDecision`
- **Passes when:** P1.1, 1; P1.3, 2; P2.2, 1 and 2.
- **Check:** `./gradlew :data:testDebugUnitTest --tests "*ProjectActionsTest"`

### PK-P7 · State, split, links
M · after PK-P6, PK-T8 · covers P1.3, P1.4, X1.1, X2.1
- **Read:** P1.3, P1.4; X1.1, X2.1; `action/ProjectActions.kt`; `action/Links.kt`
- **Write:** `data/.../action/ProjectState.kt`, `ProjectLinks.kt`, `ProjectActions.kt`, `ProjectStateTest.kt`
- **Do:** `SetProjectState`, `SplitProject`, `LinkFinding`, `UnlinkFinding`, `LinkProjects`
- **Passes when:** P1.3, 3; P1.4; X1.1, 2 and 3.
- **Check:** `./gradlew :data:testDebugUnitTest --tests "*ProjectStateTest"`

### PK-P8 · What a line sets off
S · after PK-P6 · covers P3.1
- **Read:** P3.1; `notes/Update.kt`; `action/ProjectActions.kt`
- **Write:** `data/.../action/UpdateEffects.kt`, `UpdateEffectsTest.kt`
- **Do:** `applyUpdate(noteId, ai: FoundDecision? = null)`; the notes area calls it after filing
- **Passes when:** P3.1, 3.
- **Check:** `./gradlew :data:testDebugUnitTest --tests "*UpdateEffectsTest"`

### PK-P9 · Project queries
M · after PK-P2 · covers P1.1
- **Read:** P1.1; P2.1; X1.2; `query/NoteQueries.kt`
- **Write:** `data/.../query/ProjectQueries.kt`, `ProjectQueriesTest.kt`
- **Do:** list, sections by 50, facts for `summary()`, waiting links (X1.2)
- **Passes when:** P1.1, 2.
- **Check:** `./gradlew :data:testDebugUnitTest --tests "*ProjectQueriesTest"`

### PK-P10 · The Projects list
M · after PK-P9, PK-AP1, PK-AP2, PK-AP7, PK-D2 · covers P1.1
- **Read:** P1.1; `07-screens.md`; `ui/notes/NotesScreen.kt`, `NotesModel.kt`
- **Write:** `app/.../ui/projects/ProjectsScreen.kt`, `ProjectsModel.kt`, `ProjectsScreenTest.kt`, `ui/Screens.kt`
- **Do:** groups, `FilterRow` from 15 projects on, new project, empty, **More**: `project.sleepDays`; put `Projects` in `ui/Screens.kt`
- **Passes when:** P1.1, 2 as pictures.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "*ProjectsScreenTest"`

### PK-P11 · One project
M · after PK-P7, PK-P8, PK-P10, PK-AP1 · covers P1.2, P2.1, P2.3, P3.1
- **Read:** P1.1; P2.1; P2.3; `ProjectsScreen.kt`
- **Write:** `ui/projects/ProjectScreen.kt`, `ProjectTop.kt`, `ProjectModel.kt`, `ProjectScreenTest.kt`, `ui/Screens.kt`
- **Do:** top, sections, the box's words and `here` for this page (`Shell`), what a line added here does (`AddNote`, `FileNote` with `updateKind`, `applyUpdate`), **Solved**, **Tick it off**, wake on open; put `ProjectOf(id)` in `ui/Screens.kt`
- **Passes when:** P2.3, 2 as pictures; P3.1's sample shows both lines.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "*ProjectScreenTest"`

### PK-P12 · Decision cards and sheets
M · after PK-P11 · covers P1.3, P1.4, P2.2
- **Read:** P1.3, P1.4; P2.2; `ProjectScreen.kt`
- **Write:** `ui/projects/DecisionCard.kt`, `ProjectSheets.kt`, `ProjectSheetsTest.kt`, `ui/Screens.kt`
- **Do:** card, **Withdraw** and **Replace**; end, split, purpose, More; the decision's line in `OneThing` (`ui/Screens.kt`)
- **Passes when:** pictures show those words.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "*ProjectSheetsTest"`

### PK-P13 · Suggestions and offers
M · after PK-P5, PK-P11, PK-TP7, PK-TP9, PK-D1 · covers P1.1, X1.1, X2.1
- **Read:** X1.1; X2.1; P1.1; `ProjectScreen.kt`
- **Write:** `ui/projects/Suggestions.kt`, `Offers.kt`, `SuggestionsTest.kt`, `ui/parts/FindingCard.kt`
- **Do:** rows, grouped list (keeps log ids for Undo), the finding card's line and **Link to a project** sheet, offers (the watch: `offerWatch`, then the plan sheet)
- **Passes when:** X1.1, 2 and 3 through the model.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "*SuggestionsTest"`

### PK-P14 · Night: sleep, fade, split
L · after PK-P3, PK-P7, PK-R4 · covers P1.2, P1.3, X1.2
- **Read:** P1.2; X1.2; P1.3; `work/TidyStep.kt`
- **Write:** `data/.../work/ProjectsStep.kt`, `ProjectsStepTest.kt`, `app/AppGraph.kt` (projects' section)
- **Do:** step `projects`; a second run changes nothing
- **Passes when:** P1.2 and X1.2, all.
- **Check:** `./gradlew :data:testDebugUnitTest --tests "*ProjectsStepTest"`

### PK-P15 · Night: suggest links
M · after PK-P5, PK-P9, PK-R4 · covers X1.1
- **Read:** X1.1; `LinkGuess.kt`; `action/Links.kt`; `work/TidyStep.kt`
- **Write:** `data/.../work/LinkStep.kt`, `LinkStepTest.kt`, `app/AppGraph.kt`
- **Do:** step `links`
- **Passes when:** X1.1, 1 and 3.
- **Check:** `./gradlew :data:testDebugUnitTest --tests "*LinkStepTest"`

### PK-P16 · The outside check
L · after PK-P4, PK-P11, PK-R3, PK-R4, PK-R14, PK-R23 · covers P2.2
- **Read:** P2.2; `OutsideCheck.kt`; `core/.../research/Search.kt`; `work/TidyStep.kt`
- **Write:** `data/.../work/OutsideRun.kt`, `OutsideRunTest.kt`, `ProjectModel.kt`, `app/AppGraph.kt`
- **Do:** step `outside` and on open; skip sensitive
- **Passes when:** P2.2, 3 with a fake search; reopening within 7 days sends nothing.
- **Check:** `./gradlew :data:testDebugUnitTest --tests "*OutsideRunTest"`

### PK-P17 · In short, by AI
S · after PK-P11, PK-M3, PK-M4, PK-P16 · covers P2.1
- **Read:** P2.1; `06-ai.md`; `ai/Jobs.kt`; `ProjectTop.kt`
- **Write:** `data/.../work/BackSummary.kt`, `BackSummaryTest.kt`, `ProjectTop.kt`, `ProjectModel.kt`
- **Do:** ask `back`, check, keep, show under the lines. Sensitive: only after **Use AI for this**, alone, `sensitive = true`.
- **Passes when:** no AI: rules' lines only; an invented number is dropped; unchanged asks once.
- **Check:** `./gradlew :data:testDebugUnitTest --tests "*BackSummaryTest"`

### PK-P18 · One project, put together
M · after PK-P12, PK-P13, PK-P17, PK-T11, PK-G8, PK-G9, PK-N13, PK-TP9, PK-A9 · covers P1.1
- **Read:** `07-screens.md` "A project"; `ui/projects/ProjectScreen.kt`; `areas/growth.md` H1.1
- **Write:** `ui/projects/ProjectScreen.kt`, `ProjectModel.kt`, `ProjectMore.kt`, `ProjectsScreen.kt`, `ProjectFullTest.kt`
- **Do:** place suggestions and offers, the running timer in place of the Next card, `TimeSection` (tasks), goals, habits and study (growth; `GrowthSection` on the list too). **More**: folded "Add to it" (**New goal**, **New habit**, **New study subject**, **Check back**), **Goal** under its settings, **Download** (notes), **Look for opportunities** (`PlanTopic`, `OPPORTUNITY`, then the plan sheet). **Delete** opens PK-A9's project sheet. Under **More** on Projects: **New goal**, **New habit**.
- **Passes when:** **Download** asks for a place to save; a picture with nothing from growth shows no goal or habit line.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "*ProjectFullTest"`
