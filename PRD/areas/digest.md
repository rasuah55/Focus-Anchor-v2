# Digest

The daily digest: nothing left out, nearly all folded.

**How it fits together:** `:core` `digest/`: `Returns`, `Carry`, `BuildDigest`, `CatchUp`, `Likes`, `Seen`, `Filters`. `:data`: `action/FindingActions`, `query/FindingQueries`, `DigestBook`, `DigestOpens`, `work/LikesStep`, `DigestStep`. `:app`: `ui/parts/FindingCard`, `ui/digest/`, `ui/likes/`.

## Requirements

### D1.1 · Shortens what I didn't read, keeps its deadline and key facts, and adds it to the next digest
Must · covers D1-01, D1-02, D1-03, D1-04, D1-05, D1-06

**What happens.** `05-rules.md`, 11, when a new day's digest is made. Scrolling past a card isn't reading it. A digest is opened when its screen was open, a card or section of it was tapped on Today, or Today showed it for 5 seconds (`DigestOpens.opened(id)`). Text by `Shorten.line`.

**What I see.** Digests Monday 4 to Friday 8 January 2027.
- A: importance 0.3, title "India's central bank bought more gold", `what` "India's central bank bought 12 tonnes of gold in December. Traders had expected half of that.", number "12 tonnes". Each digest opened:
  1. Full: `what`.
  2. "India's central bank bought 12 tonnes of gold in December."
  3. "India's central bank bought more gold · 12 tonnes", or inside "Six more on gold, mostly about central banks".
  4. and 5. Gone (`RESTED`); still in older digests and search.
- B: importance 0.63, title "Fellowship for climate writers opens", `what` "A fellowship for climate writers in India has opened. It pays ₹60,000 a month for six months.", deadline 29 January. Each opened:
  1. and 2. `what`.
  3. and 4. "A fellowship for climate writers in India has opened · closes on 29 January · ₹60,000"
  5. "Fellowship for climate writers opens · closes on 29 January · ₹60,000"
- C: as A, Monday never opened. Mon full, Tue full, Wed A's 2, Thu A's 3, Fri gone.

**Limits.** A deadline finding is never inside a group line. A group (2 or more one-line findings of a topic) opens to each one's line, with its number.

**Without AI.** Same; `group_lines` only rewords, never for sensitive topics.

**Without internet or money.** Same.

**Log and undo.** Nothing.

**Costs.** `group_lines` only.

**It passes when**
1. A, B, C over five builds give these texts;
2. never opening any digest, a finding is still full after 10, `shown` 0;
3. one opened Monday isn't in Tuesday's.

**For the builder.** `Carry.after(last, opened)`, `NEW` only: if opened, `n = shown + 1`, store `n`, `form = Shorten.next(form, importance, n)`. Only when the day's row doesn't exist yet, never on a rebuild.

### D2.1 · Brings back important things I skipped, and says why
Must · covers D2-01, D2-02, D2-03, D2-04

**What happens.** Each new day, `returns()` applies `05-rules.md`, 11, plus one reason after its second: a suggested `HELPS` link to an active project made since last shown.

**What I see.** The full card, tag "Back again", one line on top:
- "Back because it closes on Friday. You skipped it on 10 December." (or "closes today", "closes tomorrow")
- "Back because it could help Photo book."
- "Back because it touches a decision in Photo book."
- "Back because four more sources report it now." Below: "New: " and the newest source's title.
- "Back because a lot is happening on What moves gold."

Under **More**: **Don't bring this back**.

**Limits.** At most `digest.returnsMax`. Never dismissed, reported, read or past its deadline. None while I'm away.

**Without AI.** Same.

**Without internet or money.** Same.

**Log and undo.** "Brought back 2 things I'd skipped", titles as `why`; undo rests them. **Don't bring this back** runs `DismissFinding`.

**Costs.** Nothing.

**It passes when** (today 4 January 2027)
1. rested, found 9 December, last shown 10 December 2026, deadline 8 January: "Back because it closes on Friday. You skipped it on 10 December 2026.", full, `cameBack` 1;
2. `cameBack` 2, deadline tomorrow: nothing; dismissed: nothing for 90 days;
3. shown yesterday: deadline in 6 days nothing, in 2 days back;
4. one line, `confirms` 4, two sources published since shown: back; one: nothing;
5. found 31 days ago: nothing; over a pretend month every skipped deadline returns before it.

**For the builder.** `fun returns(skipped: List<Finding>, facts: ReturnFacts, today: LocalDate): List<Return>`; `Return(id, line, news)`. Facts: per finding the decision's or link's project and date, sources published since `lastShownAt`, newest title; per topic title and surge (last 24 hours ÷ daily mean of 14 days before; 3 counts). The last reason needs `Weigh.IMPORTANT`. "Skipped" day = `lastShownAt`.

### D3.1 · Leaves nothing out: the top items first, the rest folded into sections and cards
Must · covers D3-01, D3-02, D3-04, D3-05, D3-07, D3-08, D3-10

**What happens.** `05-rules.md`, 10. Every `NEW`, unrested finding is in the digest (entry or `groupIds`) or held for its weekly day. Off topic, old and repeats aren't findings; the topic lists them 31 days.

What belongs to a topic I stopped or deleted isn't in new digests, unless I saved it, linked it to a project or took it up as an opportunity. A digest already built keeps its sections and their names.

**What I see.** Date, standing line, "Most important", "Your day", sections with counts, end line. Closed card: what happened, "site · age · why". An open section ends with **See all**. Four made-up digests:
- Ordinary, "Tuesday, 5 January": "Nothing urgent. One deadline on Friday." 5 cards. Your day: "Next: Order paper · Photo book". "Markets · 9", "Small language models · 6", "Picked by you · 2". "That's everything for today."
- Busy (140), "Wednesday, 6 January": "One thing is urgent. Three deadlines this week. Two links are waiting for a yes." 5 cards. "Reminder 17:00: Call the printer". "Markets · 70", "Small language models · 41", "Picked by you · 15", "Opportunities · 6", "Everything else · 3". Same end.
- Quiet, "Sunday, 10 January": "Nothing urgent.", Your day, "A quiet day. Nothing new worth your time."
- First ever, "Monday, 4 January": "Nothing urgent.", cards "What moves gold: where things stand", "Japanese policy: where things stand", "Small language models: where things stand". "That's everything for today."

A group line such as "Three more on gold" opens in place: one line per finding, each opening its card, then **All on gold**. **All findings** is under **More** and at the end of Following. The standing line also says how many of the top things are neither urgent nor due within 7 days ("Three things are worth a look."), as long as it stays at three sentences; with nothing new at all: "Nothing urgent. A quiet day."

**Limits.** `digest.top` on top; those due within 3 days are among them, even past that number. No third from one source. Per section at most `max(1, floor(digest.topicShareMax × digest.top))`.

**Without AI.** Same, with the sources' own words in quotation marks.

**Without internet or money.** Built from what's on the phone.

**Log and undo.** Not logged.

**Costs.** Nothing.

**It passes when**
1. 140 findings: entry ids plus `groupIds` are those 140, each once;
2. the busy case gives 5, then 70, 41, 15, 6, 3;
3. no findings: quiet line, no empty section;
4. three top candidates from one source: the third goes to its section;
5. "Three more on gold" opens to exactly these three;
6. a topic deleted at noon is not in the next morning's digest, its saved finding is, and no id is shown as a name;
7. five on top, one due today and one in two days: "One thing is urgent. One deadline on Wednesday. Three things are worth a look.".

**For the builder.** `fun build(input: DigestInput): Digest`. Section key: area id, else topic id; `picked` (no topic, picked source), `opportunities` (ids from `OpportunityQueries.urgent` move up, read or not; never `CLOSED` or `NOT_FOR_ME`), `posts` (the part posts' `Section.of` gives, as it is), `other` (the rest). Inside: full, two-line, then singles and groups, by `Weigh.blend` (age from `publishedAt`, else `foundAt`), ties by id. Top takes full and two-line (any form if due), not repeated below. Group line per rule 10, step 8: numbers in words to ten; "gold" = first `must`, else title. Also "Two things are urgent." and "One thing is waiting for a yes." (asks not links). Deadline sentence counts 2 to 7 days ahead.

### D3.2 · Merges the same news from several places into one card
Should · covers D3-06

**What happens.** The research step (`05-rules.md`, 6, step 4) adds a `finding_source` to the card already there.

**What I see.** "5 sources". Open, "Sources": "site · why trusted · age", best trust first, then oldest; forums tagged "Discussion".

**Limits.** A read or dismissed one doesn't return for a new source.

**Without AI.** Same.

**Without internet or money.** Same.

**Log and undo.** Nothing.

**Costs.** Nothing.

**It passes when**
1. trust 2, 5, 4 lists 5, 4, 2;
2. five sources give one entry, "5 sources".

**For the builder.** The card sorts; `position` is unchanged and facts point at it, showing the sorted place.

### D3.3 · Lets me change the order, the folding and when it arrives
Must · covers D3-03, D3-09

**What happens.** **More** → **Change this digest**, saved by `ChangeSetting`.

**What I see.** Sheet: each section with **Up**, **Down**, switch "Starts open"; "Ready at"; "How many on top"; **Let the app decide the order**.

Under "How many on top": "From tomorrow's digest."

**Limits.** "Most important" and "Your day" stay first and open.

**Without AI.** No AI.

**Without internet or money.** Same.

**Log and undo.** "Changed: " and the setting's label; undo.

**Costs.** Nothing.

**It passes when**
1. app order A, B, C, D with `digest.sectionOrder` C, A gives C, B, A, D (listed ones swap places; new ones stay where the app put them);
2. `digest.sectionsOpen` B opens only B.

**For the builder.** Today's view follows at once. App order: sum of three best blends; `posts`, `other` last.

### D4.1 · Keeps older digests, and the full version of everything with its sources
Must · covers D4-01, D4-02, D4-03

**What happens.** Old digests are drawn from `parts`; cards open to today's full version.

**What I see.** **Older digests** by month: "Monday, 4 January · 14 things · A fellowship closed" (end only if a deadline in it passed). **Clear digests older than …**: "6 months", "1 year", "2 years"; "Clear 212 digests? What they showed stays in search." **Clear them**, **Keep them**. "The full version isn't there any more." Empty: "Your first digest will be here tomorrow morning."

A catch-up I opened is kept and listed with its day: "Catch-up · 27 January". With a filter on topic, project, kind, source or deadline, each day lists its matching findings under its line, each opening its card.

**Limits.** Kept for good unless cleared.

**Without AI.** No AI.

**Without internet or money.** All works but **Open the page**.

**Log and undo.** "Cleared 212 old digests"; undo within `bin.days`.

**Costs.** Nothing.

**It passes when**
1. a finding shortened later shows Monday's `line` in Monday's;
2. clearing before 4 January 2027 bins only earlier rows; undo restores;
3. a catch-up I opened is still there after the next one is made.

**For the builder.** `ClearDigests(before)` does it (`Delete` refuses digests). Dismissed ones are hidden only in today's.

### D5.1 · Arrives every day by the set time, with a slower rhythm for items that suit one
Must · covers D5-01, D5-03, D5-04, D5-05

**What happens.** The night runs `BuildDigest(day)` to be ready by `digest.readyAt` if the phone was on and connected; offline it builds from what's there. After a night off, ready within 15 minutes of coming back. Weekly things wait (rule 10, step 2); important or due within 7 days comes the same day. Other rhythms follow how often a topic is looked at.

**What I see.** Under the standing line on the digest screen (its `notice`): "Ready a little later today: the phone was off." Late for another reason: "Ready a little later today."

**Limits.** An opened digest never changes.

**Without AI.** Same.

**Without internet or money.** Still every day.

**Log and undo.** Only returns.

**Costs.** Nothing.

**It passes when**
1. `BuildDigest("2027-01-05")` twice: same `parts`, nothing shrunk twice;
2. opened, new finding, rebuild: unchanged;
3. an unimportant `SHIFT` of a Monday topic found Tuesday waits to Monday;
4. booted after the planned start, built after `digest.readyAt`: the first notice.

**For the builder.** Id = day. A later day exists (clock moved back): do nothing. Unopened row: rebuild, keeping its returned entries. Weekly = `SHIFT` or `plan.everyDays` ≥ 7; released on the weekday of the topic's `createdAt`, or 7 days after found.

### D5.2 · Covers enough to stand in for Claude's morning brief, apart from mail and calendar
Must · covers D5-02, D5-06

**What happens.** "Your day" shows the day itself.

**What I see.** "Next: …", "Due today: …", "Planned today: …", "Reminder 17:00: …", "Check back: …", "Running: …". Left out when empty.

On today's digest and on Today the lines are read when the screen is shown, unfolded, at most five and then "3 more". A finished task leaves them. While Today shows the Next block, it does not repeat "Next: …" among them.

**Limits.** No mail or calendar. As built; Today is live.

**Without AI.** Same.

**Without internet or money.** Same.

**Log and undo.** Nothing.

**Costs.** Nothing.

**It passes when**
1. a task due today and a 17:00 reminder give those two lines;
2. nothing today: no part;
3. a reminder set at noon is on that morning's digest; a ticked task is gone from it.

**For the builder.** Entries `TASK` or `TIMER`; next by `tasks/Next`.

### S1.2 · Shows one short catch-up after weeks away
Must · covers S1-06

**What happens.** `05-rules.md`, 12; daily digests are still made. Away: no digest or catch-up opened for `catchUp.afterDays`. A catch-up is opened as a digest is (D1.1). Then its items shrink as after an opened digest, older others rest, tomorrow is normal.

**What I see.** "Welcome back. Here's what mattered.", "Closing soon", "What mattered", "The rest, by topic", "While you were away", "That's all. Today's digest will be here tomorrow morning." What closes: one line, its day below. What mattered: the title alone, two lines at most. 5 days away: 1 closing, 7 mattered, "What moves gold · 14 new, mostly about central banks", "Japanese policy · 3 new", "Put Balcony garden to sleep". 6 weeks: 4 closing, 4 mattered, 6 topic lines, "And 11 quieter topics", 3 lines on the app.

**Limits.** No other counts, no "unread", nothing marked late. Two 360 × 780 dp screens.

**Without AI.** Rule lines.

**Without internet or money.** Same.

**Log and undo.** Nothing.

**Costs.** Nothing.

**It passes when**
1. last opened 4 January, `catchUp.afterDays` 3: none on the 6th, `back-2027-01-07` on the 7th;
2. 400 findings, 17 topics: closing plus mattered ≤ `catchUp.items`, "And 11 quieter topics", at most 1560 dp high.

**For the builder.** `fun catchUp(input: CatchUpInput): Digest`, parts `closing`, `mattered`, `topics`, `away`. Away = days since the latest `openedAt` of any digest or catch-up, else first digest. Closing: tasks, opportunities due in 0 to 7 days, max 4. No topic: "Your sources · 4 new". `away`: up to 3 APP log lines of `SetProjectState`, `ResumeTopic`. The newer bins the older.

### L1.1 · Ranks by what I engage with, without ratings or surveys
Must · covers L1-01, L1-02, L1-04, L1-05

**What happens.** `05-rules.md`, 9; topic, source and kind weights go into `Weigh.engagement`.

| My tap | Signal (writer) |
| --- | --- |
| open a card | `OPENED` (`OpenFinding`) |
| **Save** | `SAVED` (`SaveFinding`) |
| **Link to a project** | `LINKED` (`LinkFinding`) |
| **Make it a task**, **Add a line** | `MADE_TASK`, `ADDED_LINE` (`AddTask`, `AddNote`) |
| **More like this**, **Less of this** | `MORE`, `LESS` |
| **Don't show this again** | `DISMISSED` |

**What I see.** Only the order.

**Limits.** Under 5 signals in all, weights are 0.

**Without AI.** Rules.

**Without internet or money.** Same.

**Log and undo.** See L2.1.

**Costs.** Nothing.

**It passes when**
1. one `OPENED` gives 0.11, five `LINKED` 0.65;
2. a 45-day-old `LINKED` counts 1.5.

**For the builder.** `fun of(signals: List<Signal>, now: Long): Double`; `REPORTED` is 0. Ids `topic:`, `source:`, `kind:`.

### L1.2 · Tells "no time" from "not interested", and acts at once when I ask for more or less
Should · covers L1-03, L1-04

**What happens.** On screen = half a card for 1 second; opened as in D1.1. Leaving the digest after 20 seconds, with 3 other findings opened since it was built, each unopened one gets `LEFT_CLOSED` if its card was on screen or its topic unfolded. **More**/**Less** rewrite the three weights at once and make `everyDays` × 0.67 or × 1.5.

**What I see.** "More like this from now on" or "Less of this from now on", **Undo**.

**Limits.** Rhythm within `search.topicDaysMin` and `search.topicDaysMax`; unchanged if the plan sets it.

**Without AI.** Same.

**Without internet or money.** Same.

**Log and undo.** Undo takes back signal, weights, rhythm.

**Costs.** Nothing.

**It passes when**
1. 2 opened, or 19 seconds: no `LEFT_CLOSED`;
2. 3 opened, 60 seconds: each seen, skipped one gets one, once over many visits;
3. opening it later removes it; **Less** on 2 days gives 3.

**For the builder.** `fun leftClosed(entries: List<Finding>, seen: Set<String>, unfolded: Set<String>, seconds: Int, builtAt: Long): List<String>`; `unfolded` = topic ids. Signal id `Ids.from("left|<digest>|<finding>")`.

### L2.1 · Shows more or less of a topic by itself, gradually, without hiding important news
Must · covers L2-01, L2-02, L2-03, L2-06

**What happens.** Nightly, a weight moves at most 0.1. Important findings get +1 in the blend.

**What I see.** "Showing more about gold: you opened 8 of 10", "Showing less about gold: you opened 1 of 12". A played-back month, signals each Monday, read each Sunday:

| Week | Gold: 4 opened | Japanese policy: 5 left closed | Signals alone: one `MORE` in week 2 |
| --- | --- | --- | --- |
| 1 | 0.31 | -0.19 | 0 |
| 2 | 0.46 | -0.30 | 0.41 |
| 3 | 0.55 | -0.38 | 0.38 |
| 4 | 0.61 | -0.44 | 0.36 |

**Limits.** `alone.learn` "off": no nightly change. My own weights stay, and so does what a **More** or **Less** on a card sets: that is my word, not a guess.

**Without AI.** Rules.

**Without internet or money.** Same.

**Log and undo.** A line when a weight is 0.2 from what signals gave 7 days ago, weekly at most. After undo it holds 30 days.

**Costs.** Nothing.

**It passes when**
1. the month gives the table to 0.01;
2. from 0 toward 0.6: 0.1 after a night;
3. weight -1, importance 0.7 sorts above weight 1, importance 0.3.

**For the builder.** `nightly(old, target, asked)`; `asked` (`MORE`/`LESS` since `updatedAt`) skips the limit. Unlogged moves use `quiet`, logged ones `write(By.APP, SetTaste(…))`. With "ask", one `AskKind.TASTE` per topic and month: "Show more about gold?" or "Show less about gold?", with "You opened 8 of 10.".

### L2.2 · Shows me what it thinks I care about, and lets me correct it
Should · covers L2-05

**What happens.** Screen `Likes`, from Log and status.

**What I see.** "What it thinks I like": "Topics", "Sources", "Kinds". Lines: name and "You care a lot about this", "You like this", "Nothing special yet" or "You usually skip this", plus "set by you". A tap: **Much less**, **Less**, **As usual**, **More**, **Much more**, **Let the app decide** (`SetTaste` with a null weight). Empty: "Nothing to show yet. It learns from what you open." Kinds: News, New releases, Papers, Code projects, Apps, Phones, Discussions, Videos, Podcast episodes, Newsletter items, Opportunities, Big changes, Write-ups, Answers.

**What it thinks I like** is also under **More** on the digest.

**Limits.** No numbers. On a card, **More**/**Less** move my weight one step.

**Without AI.** No AI.

**Without internet or money.** Same.

**Log and undo.** "Set gold to More"; undo.

**Costs.** Nothing.

**It passes when**
1. **Much less** stores -0.8 by `ME`, still so after 30 nights;
2. **Let the app decide** stores `APP` and the computed weight.

**For the builder.** Weights -0.8, -0.4, 0, 0.4, 0.8; null = let the app decide again.

### L2.3 · Keeps a little room for things outside my usual reading, marked as such
Should · covers L2-04

**What happens.** `05-rules.md`, 10, step 7; picked ones go to `other`.

**What I see.** "Outside your usual reading".

**Limits.** `digest.outsideShare`; 0 marks none.

**Without AI.** Same.

**Without internet or money.** Same.

**Log and undo.** Nothing.

**Costs.** Nothing.

**It passes when**
1. share 0.1: 20 entries mark 2, 10 mark 1, 9 none;
2. a marked one appears once.

**For the builder.** round(share × entries), at least 1 from 10. First unfitted stories (`topicId` null, source not picked, `confirms` ≥ 3), then the best of each topic weighted below -0.15.

### F1.1 · Filters everything by topic, project, kind, source, date, deadline, and read or unread
Must · covers F1-01, F1-02, F1-03

**What happens.** One filter model. All findings open from a topic, **See all** and search.

**What I see.** Chips for the three most used in 30 days (at first "Topic", "Date", "Opened"), then **Filter**: "Topic", "Project", "Kind", "Source", "Date", "Deadline", "Opened". Date: "Today", "Last 7 days", "Last 30 days", "This year", "Pick dates". Deadline: "In the next 7 days", "In the next 30 days", "Has one". "Opened", "Not opened". **Clear filters**. "Nothing matches these filters."

| List | Offers |
| --- | --- |
| Findings, older digests | all (digests: those holding a match; "Opened" = the digest was) |
| Opportunities | all; kinds Work, Funding, To build for, Events |
| Notes | Topic, Project, Kind (update kind), Date |
| Projects | Topic, Kind (state), Date (last work), Deadline (open task) |

Topic, project and source offer those that have findings, most first.

**Limits.** Not kept after leaving.

**Without AI.** No AI.

**Without internet or money.** Same.

**Log and undo.** Nothing.

**Costs.** Nothing.

**It passes when**
1. topic X and "Not opened": only X's with no `openedAt`;
2. Source used on 4 days, more than others: its chip shows;
3. with no opportunity in the app, the topic filter lists the topics that have findings.

**For the builder.** Use is kept by `StatusBook.ok("filter:<key>", days)`. The route is `Findings(topicId, section)`.

### F2.1 · Sorts by relevance, importance, engagement or date, with a blend as the normal order
Must · covers F2-01, F2-02, F2-03

**What happens.** A sort chip on All findings and Opportunities.

**What I see.** "Best first" (normal), "Fits best", "Matters most", "Like what I use", "Newest".

**Limits.** Digests keep their order.

**Without AI.** No AI.

**Without internet or money.** Same.

**Log and undo.** Nothing.

**Costs.** Nothing.

**It passes when**
1. of three findings, each best in relevance, importance or date leads that sort;
2. "Best first" = `Weigh.blend` order.

**For the builder.** Sort light rows of all matches, then page by 50; ties newest, id.

### F3.1 · Jumps to any section, and searches the whole app from one box
Must · covers F3-01, F3-02, F3-03

**What happens.** Sections come from my areas and topics, appearing and going with them.

**What I see.** Once scrolled, a chip per section; a tap jumps and unfolds. **More**: **Search in digests** opens the box.

**Limits.** Search itself is `SearchBook` (PK-A2).

**Without AI.** Same.

**Without internet or money.** Same.

**Log and undo.** Nothing.

**Costs.** Nothing.

**It passes when**
1. the "Picked by you" chip unfolds it at the top;
2. "cafe" finds a rested finding saying "Café", opening `OneThing`.

**For the builder.** `SearchBook` must find unbinned findings in any state by title, `what`, why, body (this covers older digests); a result opens `OneThing(FINDING, id)`.

## Actions

| Action | What it changes | The line | Undo |
| --- | --- | --- | --- |
| `OpenFinding` | `openedAt`, `READ`, `OPENED`; drops `LEFT_CLOSED` | Not logged | No |
| `DismissFinding` | `DISMISSED`, signal | "Won't show “Fellowship for climate writers” again" | Yes |
| `SaveFinding` | note, `USED`, signal | "Saved “…” as a note" | Yes |
| `MoreLikeThis` | signal, weights, rhythm | "More like this from now on" | Yes |
| `LessLikeThis` | the same | "Less of this from now on" | Yes |
| `SetTaste` | one `taste` row | "Set gold to More" | Yes |
| `BuildDigest` | digest, forms, returns | "Brought back 2 things I'd skipped" | Returns |
| `ClearDigests` | bins digests | "Cleared 212 old digests" | Yes |

## Decided here

| Decision | Why |
| --- | --- |
| Opening a card on Today opens the digest too | Asks less of me |
| Deadlines stay out of group lines | My data is safe |
| "Two more sources" = two published since last shown | Simpler |
| Closed catch-up items shrink as usual | Asks less of me |
| Nothing returns while I'm away | Simpler |

## Packages

### PK-D1 · The finding card
M · after PK-AP2 · covers D3.1, D3.2
- **Read:** `07-screens.md` "Shared parts"; `ui/notes/NotesScreen.kt` and its test; research R1.2, R3.2, R4.1
- **Write:** `app/.../ui/parts/FindingCard.kt`, `FindingCardState.kt`, `FindingCardTest.kt`
- **Do:** `FindingCard(state, open, on: (FindingEvent) -> Unit)`. Closed: title, line, "site · age · why", "5 sources", tags; a waiting link as one line, "Might help Photo book", with **Link it** (one tap, card closed; while such a line shows, **Dig deeper** is under **More**); "Closes on Friday" in `deadline` colour within 3 days. Open: `what`, `whyMe`, "Still unclear: …", body, facts with source number and "a guess", "Worth your time: …", "18 min", Sources, "Written by AI"; tag "Check this one" when highlighted (`05-rules.md`, 4). **Open the page** (hidden without url; offline "Needs a connection"), **Save** ("Saved" once used), **Dig deeper**; fact numbers, trust and paywall tags with why, **Original (Japanese)**, "Written again on…" folded, the dig's cost question and running line (research R1.2, R1.4, R3.2, R4.1, words there); **Read it for me**, **Whole issue** (channels); a place for the link suggestion (PK-P13). **More**: **Link to a project**, **Add a line**, **Make it a task**, **Remind me**, **Follow this**, **More like this**, **Less of this**, **Something's wrong with this** (research R3.2), **Don't show this again**, on returns **Don't bring this back**. My lines about the thing, newest first (N1.7).
- **Passes when:** D3.2; pictures closed, open, one line, 200% text.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "dev.oneapp.app.ui.parts.FindingCardTest"`

### PK-D2 · Filters and sorting
M · after PK-AP2 · covers F1.1, F2.1
- **Read:** F1.1, F2.1; `model/Rows.kt`
- **Write:** `core/.../digest/Filters.kt`, `FiltersTest.kt`, `app/.../ui/parts/FilterRow.kt`, `FilterRowTest.kt`
- **Do:** `Filter(topicId, projectId, kinds, sourceId, from, to, deadline: Int?, opened: Boolean?)`, `deadline` 0 = has one; enums `Listing`, `FilterKey`, `Sort`; `offered`, `offered(listing)`, `where(filter, listing, today, zone): QueryPart(sql, args: List<String>)` (`?` only, `deletedAt IS NULL` always, project by `HELPS`/`IN` link, source by `finding_source`), `sort(rows, by, now): List<String>` with `Row(id, relevance, importance, engagement, at)`, `inView(use, listing)` (3). `FilterRow(filter, listing, places, on)` draws the chips of `offered(listing)` and **Clear**, for every list.
- **Passes when:** F1.1, F2.1; a picture with two filters set.
- **Check:** `./gradlew :core:test --tests "dev.oneapp.core.digest.FiltersTest"`; app `ui.parts.FilterRowTest`

### PK-D3 · Bringing skipped things back
S · first · covers D2.1
- **Read:** D2.1; `05-rules.md` 11; `digest/Shorten.kt` and its test
- **Write:** `core/.../digest/Returns.kt`, `ReturnsTest.kt`
- **Do:** `returns()`; days by `Shorten.dayWords`.
- **Passes when:** D2.1, 1 to 5.
- **Check:** `./gradlew :core:test --tests "dev.oneapp.core.digest.ReturnsTest"`

### PK-D4 · Likes and left closed
S · first · covers L1.1, L1.2, L2.1
- **Read:** L1.1, L1.2, L2.1; `05-rules.md` 9
- **Write:** `core/.../digest/Likes.kt`, `Seen.kt`, `LikesTest.kt`
- **Do:** `of`, `nightly`, `words(weight)`, `leftClosed`.
- **Passes when:** L1.1; L1.2 1; L2.1 1, 2.
- **Check:** `./gradlew :core:test --tests "dev.oneapp.core.digest.LikesTest"`

### PK-D5 · Shrinking, lines and catch-up
M · first · covers D1.1, S1.2
- **Read:** D1.1, S1.2; `05-rules.md` 10, 12; `digest/Shorten.kt`
- **Write:** `core/.../digest/Carry.kt`, `CatchUp.kt`, `CarryTest.kt`, `CatchUpTest.kt`
- **Do:** `after`, `mostly(titles): String?`, `groupLine(n, word, titles)`, `standing(urgent, deadlineDays, links, otherAsks, today)`, `catchUp(input)`, `away(lastOpened, today, after)`.
- **Passes when:** D1.1; D3.1's standing lines; S1.2 1.
- **Check:** `./gradlew :core:test --tests "dev.oneapp.core.digest.C*"`

### PK-D6 · Arranging a digest
M · after PK-D3, PK-D5 · covers D3.1, D3.3, D5.1, D5.2, L2.3
- **Read:** D3.1, D3.3, D5.1, L2.3; `05-rules.md` 10
- **Write:** `core/.../digest/BuildDigest.kt`, `DigestInput.kt`, `BuildDigestTest.kt`
- **Do:** `build(input)`; the input holds what `05-rules.md` 10 names, already looked up (section, source, blend, weekly day). A topic's first findings are never held back (`05-rules.md` 10, step 2).
- **Passes when:** D3.1; D3.3; D5.1 3; L2.3.
- **Check:** `./gradlew :core:test --tests "dev.oneapp.core.digest.BuildDigestTest"`

### PK-D8 · Opening, saving, dismissing
M · first · covers L1.1, D4.1
- **Read:** `data/action/NoteActions.kt`, `Links.kt`; `Store.kt`; Actions table
- **Write:** `data/.../action/FindingActions.kt`, `FindingActionsTest.kt`
- **Do:** `OpenFinding` by `quiet`; others one `write`, signal inside. Save: note id `Ids.from("saved|<id>")`, title, `what` and url, origin `FINDING`, page link, `IN` its `HELPS` projects (`workedOn`), else `WAITING`; twice: "Already saved". `ClearDigests`. Gone: `CantDo("That finding is gone.")`.
- **Passes when:** saving twice gives one note; undo of dismiss removes its signal; D4.1 2.
- **Check:** `./gradlew :data:testDebugUnitTest --tests "dev.oneapp.data.action.FindingActionsTest"`

### PK-D9 · More, less, corrections
M · after PK-D4, PK-D8 · covers L1.2, L2.2
- **Read:** L1.2, L2.2; `FindingActions.kt`
- **Write:** `data/.../action/TasteWrites.kt`, `TasteTest.kt`; branches in `FindingActions.kt`
- **Do:** as written; kind `TOPIC` or `SOURCE` changes that one weight.
- **Passes when:** L1.2 3; L2.2.
- **Check:** `./gradlew :data:testDebugUnitTest --tests "dev.oneapp.data.action.TasteTest"`

### PK-D10 · What the screens watch
M · after PK-D2 · covers D4.1, F1.1, F3.1
- **Read:** `data/query/NoteQueries.kt`; `digest/Filters.kt`
- **Write:** `data/.../query/FindingQueries.kt`, `FindingRows.kt`, `FindingQueriesTest.kt`
- **Do:** flows: latest digest, latest catch-up, by day, older by month, card with sources, filtered rows.
- **Passes when:** D4.1 1; F1.1 1.
- **Check:** `./gradlew :data:testDebugUnitTest --tests "dev.oneapp.data.query.FindingQueriesTest"`

### PK-D11 · Building and saving
L · after PK-D6, PK-D8, PK-D9, PK-D10, PK-T9 · covers D1.1, D2.1, D5.1, S1.2
- **Read:** D1.1, D2.1, D5.1; `digest/DigestInput.kt`
- **Write:** `data/.../DigestBook.kt`, `DigestGather.kt`, `DigestBookTest.kt`; `BuildDigest` in `FindingActions.kt`
- **Do:** Stop if opened or a later day. A new day's row and `after`'s forms are saved in one transaction (`quiet`), so a rerun can't shrink twice; returns in one `write`, titles as `why`. Set `lastShownAt`; before arranging, work out `importance` again for all `NEW` findings, with their links and surge (`05-rules.md` 6). Gather tasks and timers for "Your day". Write `OpportunityQueries.urgent` (its one query, opportunities O2.3). The part with ideas for posts is a function given in `AppGraph`: `graph.ideasPart(lastDigestAt)`, null until PK-PO7. Away: build the catch-up too.
- **Passes when:** D5.1 1, 2; D2.1 undo rests.
- **Check:** `./gradlew :data:testDebugUnitTest --tests "dev.oneapp.data.DigestBookTest"`

### PK-D12 · Opened and left
M · after PK-D4, PK-D11 · covers L1.2, S1.2
- **Read:** L1.2, S1.2; `DigestBook.kt`
- **Write:** `data/.../DigestOpens.kt`, `DigestOpensTest.kt`
- **Do:** `DigestOpens.opened(id)`, once (catch-up: shrink, rest, set `lastShownAt`); `left(digestId, seconds, seen, unfolded)`.
- **Passes when:** L1.2 2; an opened catch-up rests an older finding not in it.
- **Check:** `./gradlew :data:testDebugUnitTest --tests "dev.oneapp.data.DigestOpensTest"`

### PK-D13 · The digest screen
M · after PK-D1, PK-D10, PK-D12, PK-AP1, PK-R21 · covers D3.1, D3.3, F3.1
- **Read:** `ui/notes/NotesScreen.kt`, `NotesModel.kt`; D3.1, D3.3
- **Write:** `app/.../ui/digest/DigestScreen.kt`, `DigestModel.kt`, `ChangeSheet.kt`, `DigestScreenTest.kt`, `ui/Screens.kt`
- **Do:** blocks, chips, sheet, seen tracking, `opened(id)`; put `DigestOf(day)` in `ui/Screens.kt`. Card taps go through `FindingEvents` (PK-R21).
- **Passes when:** pictures of D3.1's four; F3.1 1.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "dev.oneapp.app.ui.digest.DigestScreenTest"`

### PK-D14 · Older digests, catch-up view
M · after PK-D13, PK-D15 · covers D4.1, S1.2
- **Read:** D4.1, S1.2; `DigestScreen.kt`
- **Write:** `app/.../ui/digest/DigestsScreen.kt`, `DigestsModel.kt`, `CatchUpView.kt`, `OlderTest.kt`, `ui/Screens.kt`
- **Do:** list, **Filter**, clear question, `CatchUpView(state, on)` for Today (opening it calls `opened(id)`); put `Digests` in `ui/Screens.kt`.
- **Passes when:** S1.2 2's height; D4.1's words.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "dev.oneapp.app.ui.digest.OlderTest"`

### PK-D15 · All findings
M · after PK-D1, PK-D10, PK-R21, PK-AP1 · covers F1.1, F2.1
- **Read:** F1.1, F2.1; `ui/notes/NotesScreen.kt`
- **Write:** `app/.../ui/digest/FindingsScreen.kt`, `FindingsModel.kt`, `FindingsTest.kt`, `ui/Screens.kt`
- **Do:** list, chips, sort, `FilterRow`. In `ui/Screens.kt`: `Findings`, and the finding's line in `OneThing`.
- **Passes when:** pictures full and empty; F1.1 2.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "dev.oneapp.app.ui.digest.FindingsTest"`

### PK-D16 · What it thinks I like
S · after PK-D9, PK-AP1 · covers L2.2
- **Read:** L2.2; `ui/notes/NotesScreen.kt`
- **Write:** `app/.../ui/likes/LikesScreen.kt`, `LikesModel.kt`, `LikesTest.kt`, `ui/Screens.kt`
- **Do:** groups and choices; put `Likes` in `ui/Screens.kt`.
- **Passes when:** **More** sends `SetTaste(id, 0.4)`.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "dev.oneapp.app.ui.likes.LikesTest"`

### PK-D17 · The night's two steps
L · after PK-D11, PK-R4 · covers D5.1, L2.1
- **Read:** D5.1, L2.1; `data/work/TidyStep.kt` and its test
- **Write:** `data/.../work/LikesStep.kt`, `DigestStep.kt`, `DigestStepTest.kt`, `app/AppGraph.kt` (digest's section)
- **Do:** step `likes`, then `digest` (given boot time and planned start, for the notice); safe twice. A late night reaches `digest` within 14 minutes: 10, then `tidy` (3) and `likes` (1).
- **Passes when:** D5.1 4; an undone weight holds 30 days.
- **Check:** `./gradlew :data:testDebugUnitTest --tests "dev.oneapp.data.work.DigestStepTest"`
