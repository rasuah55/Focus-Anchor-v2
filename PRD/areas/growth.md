# Goals, habits and study

Goals, habits and study questions. None shows until I make the first.

**How it fits together.** `:core`: `growth/Habits`, `study/` (`Fsrs`, `StudyTime`, `Gaps`). `:data`: `action/GrowthActions`, `query/GrowthQueries`, `work/StudyStep`. `:app` `ui/growth/`: a Goals section with folded **Habits** and **Study** on Projects, the goal screen, a habits sheet, the study screen.

## Requirements

### H1.1 · Holds goals with milestones, with projects and topics under them
Must · covers H1-01, H1-02

**What happens.** A project, topic, habit or opportunity goes under one goal (link `UNDER`); another goal replaces it.

**What I see.** **New goal** and **New habit** sit under **More** on Projects and on a project, **New study subject** on a project (PK-P18); **Study this** under **More** on a topic (PK-TP12). On Projects, "Goals": title, "3 of 5 done". The goal screen: title, why, "By 12 June" (`Shorten.dayWords`), milestone checkboxes, **Add a milestone**, **Projects**, **Topics**, **Habits**, **Opportunities**, **Put something under it** (projects, topics and habits that haven't ended, and open opportunities; a **Search** field from 15 lines on). A tap on a milestone's words opens **Change** and **Delete**; the box ticks. Holding a row under the goal, or **More**, gives **Take it out**. A search made here stands as "Looking for it: <the search>", with its open opportunities under it, best fit first, three and then "4 more", each with "Closes …"; a project says "Next: …", a topic "Something last came …". The target day is picked in the calendar; "No day" empties it. The search counts for the goal when fit is judged, and for the projects under it when links are. **More**: **Look for opportunities**, **Change**, **Mark as reached**, **Let it go**, **Delete**. When the last milestone is ticked: "You got there. Keep it on the list, or put it away?" **Keep it**, **Put it away**. Put-away and dropped goals fold under "Put away · 2". Empty: "Add a first milestone."

**Limits.** No percent, bar or points. Asked once.

**Without AI.** Same.

**Without internet or money.** Same.

**Log and undo.** Undoable. Deleting a goal keeps what was under it.

**Costs.** Nothing.

**It passes when**
1. "Print the photo book" with 5 milestones, 3 ticked: "3 of 5 done";
2. "Photo book" under goal A, then B: one `ACTIVE` `UNDER` link, to B;
3. **Keep it** leaves it `ACTIVE`; **Put it away** makes it `REACHED`;
4. an opportunity put under a goal stands under "Opportunities", and **Take it out** puts it back, with Undo;
5. a renamed milestone keeps its tick; a deleted one no longer counts in "3 of 5 done";
6. **Look for opportunities** on a goal, and a find that night: the goal's page shows both.

**For the builder.** `link()`, `unlink()` from `Links.kt`; `id` may be a `PROJECT`, `TOPIC`, `HABIT` or `FINDING`. **Look for opportunities** runs `PlanTopic(title, TopicKind.OPPORTUNITY, forKind = GOAL, forId)`. "Asked" is `status` `asked:goal:<id>`. **Change** on a milestone runs `EditMilestone` ("Changed a milestone", undoable; me and the in-app AI).

### H2.1 · Tracks habits so that one missed day breaks nothing
Must · covers H2-01, H2-02

**What happens.** A habit is `times` days in any `windowDays`. It belongs to a goal, a project (both by `UNDER`) or nothing. `Habits.of`, with a day "paused" when a break holds it:
- window = the last `windowDays` days, today included; `done` = ticked days in it;
- `active` = `windowDays` minus paused, unticked days; `need` = 0 if none, else `max(1, round(times*active/windowDays))`, half up;
- `dueToday` = today not paused and not ticked, `need > 0`, ticked days before today in the window `< need`;
- `strength`: start `(times/windowDays)*0.5`; for each day from `max(today-34, createdOn)` to today, skipping paused unticked ones, `s = 0.15*(ticked ? 1 : 0) + 0.85*s`; result `round(min(1, s/(times/windowDays))*100)`.

**What I see.** "4 of the last 7 days. On track." when `done >= need`; due: "3 of the last 7 days. Today keeps it on track."; else "2 of the last 7 days."; on a break: "On a break until Friday." The habits sheet: each habit, its line, **Done today** (ticked: **Done today ✓**), dots for 21 days (tap one of today or the 7 before), **Take a break** (from today to 3 days on, filled in, each day changed in the calendar), **Change**, **Delete**. **New habit**: name, "4 days in 7", **Remind me** (off). Today lists only due habits, weakest `strength` first.

**Limits.** `windowDays` 1 to 30, `times` 1 to `windowDays`. "You can tick today and the 7 days before." Never a streak, a strength number or red.

**Without AI.** Same.

**Without internet or money.** Same.

**Log and undo.** All undoable.

**Costs.** Nothing.

**It passes when** (4 in 7, created 2026-01-01, today 2026-12-22; days of December)
1. no ticks: 0 of 4, due, strength 0;
2. ticks 16, 18, 20, 22: 4 of 4, not due, 69;
3. ticks 17, 19, 21: 3 of 4, due, 50; with 22 added: not due, 76;
4. ticks 16, 17, break 18 to 21: `need` 2, not due, 42;
5. "Habits and study" hidden on Today: the habits aren't on it; their reminders still come.

**For the builder.** `Habits.of(times: Int, windowDays: Int, done: Set<LocalDate>, breaks: List<ClosedRange<LocalDate>>, createdOn: LocalDate, today: LocalDate): HabitNow(done, need, dueToday, onBreakUntil: LocalDate?, strength)`. A day's row id is `"<habitId>:<day>"`: untick bins it, tick takes it out again. `remindAt` notifies only if due (`areas/tasks.md`, T3.1). "" clears `remindAt`.

### H3.1 · Sends short study prompts, timed to when I really study
Must · covers H3-01, H3-02

**What happens.** A subject belongs to a project, goal, topic or nothing. Its sources: notes `IN` its project or topic, or in what is under its goal; a topic's findings I opened or saved; a project's `HELPS` findings. With fewer than 5 `NEW` cards, the night takes the newest source that has no card and makes some:
- **AI** (`study_cards`, one source a request): keep a card only if `AiRequest.quoted` finds its quote and `answer` with 3 `wrong` are 4 different texts.
- **Rules** (`Gaps`): in a sentence of 8 to 40 words, its first of `Facts.numbers`, else `Facts.names`, becomes "____". Wrong choices: 3 others of the same kind (money, share, count, name) from the subject's sources. Fewer: no card.

**When to ask again**: FSRS-6. `w` = 0.212, 1.2931, 2.3065, 8.2956, 6.4133, 0.8334, 3.0194, 0.001, 1.8722, 0.1666, 0.796, 1.4835, 0.0614, 0.2629, 1.6483, 0.6014, 1.8729, 0.5425, 0.0912, 0.0658, 0.1542 (`w0` to `w20`). Rating G: 1 forgot, 2 hard, 3 good, 4 easy. S stability, D difficulty, t whole calendar days since the last answer, r = `study.retention`.
- `decay = -w20`, `factor = 0.9^(1/decay) - 1`
- `R = (1 + factor*t/S)^decay`
- days to wait `I = round(S/factor * (r^(1/decay) - 1))`, 1 to 36500
- first answer: `S = w[G-1]`, `D = D0(G)`, `D0(G) = w4 - e^(w5*(G-1)) + 1`, D kept in 1 to 10
- later, t = 0: `m = e^(w17*(G-3+w18)) * S^-w19`; for G ≥ 2, `m = max(m, 1)`; `S' = S*m`
- later, G ≥ 2: `S' = S*(1 + e^w8 * (11-D) * S^-w9 * (e^(w10*(1-R)) - 1) * h * b)`; `h = w15` if G = 2, else 1; `b = w16` if G = 4, else 1
- later, G = 1: `S' = min(w11 * D^-w12 * ((S+1)^w13 - 1) * e^(w14*(1-R)), S / e^(w17*w18))`
- `d = D - w6*(G-3)*(10-D)/9`; `D' = w7*D0(4) + (1-w7)*d`, kept in 1 to 10 (`D0(4)` here unclamped)
- S is at least 0.001; `S'` uses the old D.

**When of the day.** `StudyTime` counts answers of the last 28 days: morning 05 to 11, afternoon 12 to 16, evening 17 to 21, night else; most wins, a tie goes to the earlier. Questions show from 08:00, 14:00, 18:00 or 21:00. Under 5 answers for the subject, all subjects count; still under 5: all day.

**What I see.** Today: "3 study questions". The screen, one at a time: question, four choices. Tap: "Right." or "The answer: 1,045 tonnes.", the explanation, "From your note of 4 January" or "From a finding: title" (opens it), **Next**, **Not this one**. After a right answer also chips **Hard**, **Easy**. When a subject's questions are through, study goes on with the next subject that has some. End, when none is left: "That's all for today." A subject: **On**, "Questions a day" (3, minus and plus, 1 to 10), **Remind me**, **Delete**. No sources yet: "Questions appear once there's something to ask about."

**Limits.** At most `perDay` (1 to 10) a day: due cards first, oldest due first, then new ones. The rest wait; nothing is counted up. A card whose source is gone isn't asked. A notification only with `remindAt` (`areas/tasks.md`, T3.1). A sensitive source only ever goes to `Gaps`.

**Without AI.** Fill-the-gap cards.

**Without internet or money.** As without AI.

**Log and undo.** Answers are undoable. Cards are added quietly.

**Costs.** One `study_cards` call per source; none at `TIGHT` or `NONE`.

**It passes when** (r = 0.9)
1. first answer 3: S 2.3065, D 2.1181, I 2;
2. that card, 3 after 2 days: R 0.9095, S 10.964, D 2.111, I 11;
3. the same but 1: S 0.608, D 7.394, I 1;
4. the same but 4: S 18.522, D 1.0, I 19;
5. the same but 2: S 7.513, D 4.753, I 8;
6. S 10.964 with r 0.95: I 4; with 0.80: I 36;
7. answers at 19:00, 19:30, 20:00, 09:00, 18:00: shown from 18:00;
8. two subjects with 2 and 3 due questions: "5 study questions" on Today, five in a row on the screen, then "That's all for today.".

**For the builder.** `Fsrs.next(prev: Memory?, rating: Int, days: Int): Memory(s, d)`, `Fsrs.interval(s: Double, r: Double): Int`. `dueAt` = start of day today + I; a new card's `dueAt` is now. State: rating 1 gives `RELEARNING` from `REVIEW`, else `LEARNING`; others `REVIEW`. `reps` + 1; `lapses` + 1 on 1 from `REVIEW`. Each answer adds a `study_review`. **Next** does nothing more: the tap on a choice already ran `AnswerCard` with 3 or 1. **Hard**/**Easy** run `UndoEntry` on it, then `AnswerCard` with 2 or 4. A second answer within 2 s is ignored. Card id `Ids.from("card|<fromId>|<plain question>")`, so a binned one stays binned. Shuffle choices once, when saved.

## Actions

| Action | What it changes | The line | Undo |
| --- | --- | --- | --- |
| `AddGoal` | goal, milestones | "Added a goal: X" | Yes |
| `EditGoal` | title, why, date, state | "Changed a goal" | Yes |
| `AddMilestone` | milestone, last place | "Added a milestone" | Yes |
| `TickMilestone` | `doneAt` | "Done: X" / "Not done yet: X" | Yes |
| `PutUnderGoal` | `UNDER` link | "Put X under Y" / "Took X out of Y" | Yes |
| `AddHabit` | habit, links | "Added a habit: X" | Yes |
| `EditHabit` | habit | "Changed a habit" | Yes |
| `TickHabit` | habit day | "Ticked X" / "Unticked X" | Yes |
| `BreakHabit` | habit break | "Break until 25 December" | Yes |
| `AddStudy` | subject | "Added a study subject: X" | Yes |
| `EditStudy` | subject | "Changed a study subject" | Yes |
| `AnswerCard` | card, review | "Answered a study question" | Yes |

Empty name: "Give it a name first." Deleted meanwhile: "That goal is gone." (habit, subject, question likewise). A break ending before it starts: "The break ends before it starts."

## Decided here

| Decision | Why |
| --- | --- |
| "3 of 5 done" counts milestones only | Simpler |
| Habits and study sit on Projects, with no new tab | Simpler |
| FSRS without learning steps or random spread of days | Simpler |
| Study time is the time of day only, not weekdays | Asks less of me |

## Packages

`core/…` means `core/src/main/kotlin/dev/oneapp/core/`, likewise `data/…`, `app/…`; tests sit in `src/test`.

### PK-G1 · Habit sums
S · first · covers H2.1
- **Read:** H2.1; digest/Shorten.kt
- **Write:** core/…/growth/Habits.kt, HabitsTest.kt
- **Do:** `Habits.of`.
- **Passes when:** H2.1, 1 to 4.
- **Check:** `./gradlew :core:test --tests "dev.oneapp.core.growth.HabitsTest"`

### PK-G2 · FSRS
S · first · covers H3.1
- **Read:** H3.1; digest/Shorten.kt
- **Write:** core/…/study/Fsrs.kt, FsrsTest.kt
- **Do:** `Fsrs`; compare to 0.001.
- **Passes when:** H3.1, 1 to 6.
- **Check:** `./gradlew :core:test --tests "dev.oneapp.core.study.FsrsTest"`

### PK-G3 · Study time and fill the gap
M · first · covers H3.1
- **Read:** H3.1; text/Facts.kt; reference/focusanchor/usagePatterns.ts
- **Write:** core/…/study/StudyTime.kt, Gaps.kt, StudyTest.kt
- **Do:** `StudyTime.from(mine: List<LocalDateTime>, all: List<LocalDateTime>, today): LocalTime`; `Gaps.make(text: String, others: List<String>): List<Gap(question, answer, wrong, quote)>`.
- **Passes when:** H3.1, 7; "Central banks bought 1,045 tonnes of gold in 2024." with others holding "800 tonnes", "12 tonnes", "3,200 tonnes" gives "Fill the gap: Central banks bought ____ of gold in 2024."; with two others, none.
- **Check:** `./gradlew :core:test --tests "dev.oneapp.core.study.StudyTest"`

### PK-G4 · Goal and habit actions
M · after PK-G1 · covers H1.1, H2.1
- **Read:** H1.1, H2.1, Actions; data/action/NoteActions.kt and Links.kt
- **Write:** data/…/action/GrowthActions.kt, GrowthActionsTest.kt
- **Do:** the nine goal and habit actions; others return null.
- **Passes when:** H1.1, 2; tick, untick, tick: one row; 8 days back: refused.
- **Check:** `./gradlew :data:testDebugUnitTest --tests "dev.oneapp.data.action.GrowthActionsTest"`

### PK-G5 · Study actions
M · after PK-G2, PK-G4 · covers H3.1
- **Read:** H3.1, Actions; data/action/GrowthActions.kt; study/Fsrs.kt
- **Write:** data/…/action/StudyWork.kt, GrowthActions.kt, StudyWorkTest.kt
- **Do:** `AddStudy`, `EditStudy`, `AnswerCard`.
- **Passes when:** Good then undo then Easy on a new card: S 8.2956, one review.
- **Check:** `./gradlew :data:testDebugUnitTest --tests "dev.oneapp.data.action.StudyWorkTest"`

### PK-G6 · Growth queries
M · after PK-G3, PK-G5 · covers H1.1, H2.1, H3.1
- **Read:** the three requirements; study/StudyTime.kt; data/query/NoteQueries.kt
- **Write:** data/…/query/GrowthQueries.kt, GrowthQueriesTest.kt
- **Do:** flows for goals, a goal, habits with days, today's questions.
- **Passes when:** `perDay` 3, 5 due, 1 answered today: 2, oldest due first.
- **Check:** `./gradlew :data:testDebugUnitTest --tests "dev.oneapp.data.query.GrowthQueriesTest"`

### PK-G7 · Goal screens
M · after PK-G6, PK-AP1, PK-AP2, PK-TP9 · covers H1.1
- **Read:** H1.1; 07-screens.md; ui/parts/
- **Write:** app/…/ui/growth/GoalScreen.kt, GrowthSection.kt, GoalModel.kt, GoalScreenTest.kt, ui/Screens.kt
- **Do:** goal screen, put at `GoalOf(id)` in `ui/Screens.kt`; **Look for opportunities** then shows the plan sheet; the section Projects places (PK-P18; nothing when empty).
- **Passes when:** pictures; nothing made yet: the section draws nothing.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "dev.oneapp.app.ui.growth.GoalScreenTest"`

### PK-G8 · Habits sheet
M · after PK-G7 · covers H2.1
- **Read:** H2.1; growth/Habits.kt; ui/growth/GrowthSection.kt
- **Write:** app/…/ui/growth/HabitsSheet.kt, HabitsModel.kt, TodayGrowth.kt, HabitsSheetTest.kt, app/…/ui/growth/GrowthSection.kt
- **Do:** sheet and Today's lines. In `GrowthSection`, folded "Habits" with a way to every habit, not only today's.
- **Passes when:** pictures; nothing due: no line.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "dev.oneapp.app.ui.growth.HabitsSheetTest"`

### PK-G9 · Study screen
M · after PK-G6, PK-AP1, PK-AP7, PK-G8 · covers H3.1
- **Read:** H3.1; data/query/GrowthQueries.kt; ui/parts/
- **Write:** app/…/ui/growth/StudyScreen.kt, StudyModel.kt, StudyScreenTest.kt, app/…/ui/growth/GrowthSection.kt
- **Do:** as H3.1; **More**: `study.retention` (`SettingRows`). Put `Study(subjectId)` in `ui/Screens.kt`. In `GrowthSection`, folded "Study" with a way to every subject.
- **Passes when:** pictures; **Easy** after a right answer leaves one review rated 4.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "dev.oneapp.app.ui.growth.StudyScreenTest"`

### PK-G10 · Making questions at night
L · after PK-G3, PK-G6, PK-M3, PK-M4, PK-R4 · covers H3.1
- **Read:** H3.1; 06-ai.md; data/work/TidyStep.kt
- **Write:** data/…/work/StudyStep.kt, StudyStepTest.kt, app/…/AppGraph.kt (growth's section)
- **Do:** night step `study`: `Jobs.studyCards`, else `Gaps`; save quietly.
- **Passes when:** AI off, one note with a number and three of the same kind elsewhere: one card; run again: still one; a made-up quote is dropped.
- **Check:** `./gradlew :data:testDebugUnitTest --tests "dev.oneapp.data.work.StudyStepTest"`
