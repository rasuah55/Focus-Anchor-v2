# Tasks, timers and notifications

My tasks, one pick when I can't choose, timers, and every notification.

**How it fits together.** `:core`: `text/DateReader`, `tasks/` (`QuickLine`, `Next`, `TimeWords`, `AutoTask`), `digest/` (`BigNews`, `Quiet`). `:data`: `action/TaskActions`, `TimerWork`, `TaskFromNote`, `query/TaskQueries`. `:app`: `ui/tasks/`, `work/AlarmPlanner`, `work/RingService`, `notify/Notifier`.

## Requirements

### T1.1 · Shows what needs doing across all projects in one short list
Must · covers T1-01, T1-03, T1-06

**What happens.** `Next.list` puts each open or started task in the first group it fits:
1. **Soon:** `dueOn` within 7 days or past, or `doOn` today or earlier.
2. **Started.**
3. **Next steps:** one per `ACTIVE` project with no row yet, and one for tasks without a project. A written `nextStep` is that step (the task with the same `Words.plain` text, else the sentence as a row); otherwise the highest score.

A later `doOn` keeps a task out of the short list, even when due soon; it stays under "more", by date. Open sub-steps show instead of their parent, the first only. Sleeping, finished or dropped projects: only dates 14 days back to 7 ahead.

**Score** (never shown), a sum:
- `dueOn` x days ahead. Over 14: `max(0.5, 2-(x-14)*0.05)`; 0 to 14: `2+10*((14-x)/14)^1.6`; -1, -2: 12; -3 to -16: `12-10*(-x-2)/14`; older: 2.
- `doOn` today or past: 5. Started: 4. Active project: 2. `minutes` 1 to 15: 1.5. `min(2, days old / 7)`. A written step: 2 plus that for `nextStepAt`.

**What I see.** **Soon**, **Started**, **Next steps**, at most `task.shortList` rows, then "18 more". Row: checkbox, text, reason, "20 min"; a written-step row has **Make it a task** instead of a box. Opened: chips (project, day, deadline, length, energy, repeat), sub-steps, **Start**, **Move**, **Make it smaller**; **More**: **Edit**, **Check back**, **Remind me**, **Let it go** (`DROPPED`), **Delete**. Bottom: **Add a task** (`Sheet` "What needs doing?", chips for what was read, **Add**). Empty: "Nothing to do right now."

Reason, first that fits:
- `dueOn` ahead: "Due today", "Due tomorrow", "Due on Friday", "Due on 18 January". Red (`deadline`) only 0 to 3 days ahead.
- `dueOn` or `doOn` past: "From yesterday", "From Tuesday" (2 to 6 days), "From last week" (7 to 13), "From 12 December".
- `doOn` today: "Planned for today".
- "Started today", "Started yesterday", "Started on Monday", "Started on 12 December".
- "Next in Photo book", or "Next on your list".

**Limits.** One level of sub-steps.

**Without AI.** Same.

**Without internet or money.** Same.

**Log and undo.** Same text and project within 5 seconds: one task. A tick also stops its countdown, clears a matching `nextStep` and counts as work; the last sub-step ticks its parent.

**Costs.** Nothing.

**It passes when** (today 2027-01-04)
1. "Send the form" (due 01-05) and "Order paper" (started yesterday, "Photo book") give "Due tomorrow", "Started yesterday", no second Photo book row;
2. a sleeping project's task due 01-09 is listed; undated, not;
3. "Balcony garden", `nextStep` "Measure the ledge", no tasks: that row, "Next in Balcony garden";
4. 25 loose undated tasks: one row and "24 more".

**For the builder.** `Next.list(tasks: List<NextTask>, projects: List<NextProject>, today: LocalDate, short: Int): NextList(shown, more)`, both `List<Item>`. `Item(key, taskId?, projectId?, text, reason, score, dueOn?, minutes?, energy?, createdAt)`; `key`: task id or `"step:<projectId>"`. Ties: older first.

### T1.2 · Adds tasks alone only where I've allowed it, or when a deadline or opportunity calls for one
Must · covers T1-02, T1-04

**What happens.** `AutoTask.decide(date, today, autoTasks, alone, origin)` gives `ADD`, `OFFER` or `NOTHING` (`autoTasks`: `project.autoTasks`; `alone`: `alone.addTasks`):

| From | Result |
| --- | --- |
| Note from `KEEP` or `FOCUSANCHOR`, or any past date | `NOTHING` |
| Other origin than `TYPED` (shared, file, desktop) | `OFFER` |
| `TYPED` note with a fixed date | `autoTasks` or alone: `ADD`; ask: `OFFER`; off: `NOTHING` |
| `TYPED` task line, no fixed date | `autoTasks`: `ADD`; else `OFFER` |

`ADD`: `AddTask` `By.APP` with `fromKind`, `fromId`, why. `OFFER`: `ask(AskKind.ADD_TASK, …)` with it.

**What I see.** "Added a task: Send the form", or "Add “Send the form” as a task?" with "Your note has a date: 15 January." or "Your note reads like something to do.", **Add it**, **No**.

**Limits.** One task per sentence. A deleted or undone one is never made again.

**Without AI.** Task lines are `kindsOf` parts of kind `TASK`; dates come from `DateReader`.

**Without internet or money.** Same.

**Log and undo.** Undo bins it.

**Costs.** Nothing.

**It passes when**
1. typed "Send the form by 15 January", alone: task "Send the form", `dueOn` 2027-01-15, `by` APP;
2. shared from another app: one question, no task;
3. run again, also after Undo: no second task.

**For the builder.** Whoever reads a note calls `TaskFromNote(runner, store, settings).run(noteId: String, lines: List<String>)`; lines go through `QuickLine`. `AddTask` does nothing when a task, binned or not, has the same `fromId` and plain text. The step for an opportunity I marked interested is added by `areas/opportunities.md`, O2.3.

### T1.3 · Takes a task as one typed line, and offers to shrink, move or drop one that keeps slipping
Should · covers T1-05, T1-06

**What happens.** `QuickLine.parse` reads 500 characters and cuts what it read; if nothing is left, the line is the text.
- **Days:** today, tonight (20:00), tomorrow, day after tomorrow; weekday, "next Friday" too (next after today); "fri" and other short names only after on, by, before, due, next; next week (+7), next month; "in two weeks" (digits, a, one to twelve; days, weeks, months); this weekend (Saturday); end of the week (Sunday), month, year; "15 January", "Jan 15 2028", 2027-01-15; "4/1", "4/1/2028" (day first; only at the end, before a time, or after on, by, before, due). No year: next such day, today included. Impossible dates stay text.
- **Times:** "at 5", "5pm", "5:30 pm", "17:00", "noon"; "at 1" to "at 7" are pm, 8 to 11 am. Alone: today, or tomorrow if past. "in 20 minutes", "in 2 hours".
- **Fixed:** by, before, due, deadline (then optional "on", "the") fills `dueOn`; other dates `doOn`. First of each.
- **Length:** "20 min", "20 minutes", "20m", "1h", "1h30", "1.5 hours", to 1440.
- **Repeat:** every day, week, month; every monday (this one also sets `doOn`); daily, weekly, monthly only at the end.
- **Project:** "#photo" (title without spaces, or a title word of 3+ letters) is removed. A title or other name sets the project and stays, except "for …" or "in …" at the end. Longest wins; a tie sets none.
- **Sub-steps:** "Text: step; step".
- **"remind me to …"** also sets `remindAt` (no time: 09:00).

**Slipping.** An `EditTask` moving `doOn` later adds 1 to `putOff`; at `task.slipTimes` it makes the ask `SLIPPING_TASK`, once per task.

**Repeating.** A tick makes one next task, counted from the day it was due (`dueOn`, else `doOn`, else today): the first repeat of that day that is after today.

**What I see.** **Move**: **Tomorrow**, **This weekend**, **Next week**, **Pick a day**. "“Call the printer” has moved three times." ("two" to "ten"), "Making it smaller often helps.", **Make it smaller**, **Pick a day**, **Let it go**. **Make it smaller**: `Sheet` "Smaller steps", editable lines, **Add these**. On a sub-step: "That's already a small step."

**Limits.** 2 to 5 steps. Nothing turns red for being late.

**Without AI.** For something sensitive `split_task` doesn't run by itself: the three steps show with **Use AI for this**, which is the yes (`sensitive = true`). Steps "Open what you need for it", "Do the first ten minutes", "Write down what's next".

**Without internet or money.** Same.

**Log and undo.** Undo of a tick bins the next one.

**Costs.** One small `split_task` request per tap.

**It passes when**
1. every table line (now Monday 4 January 2027, 10:00; projects "Photo book", "Balcony garden") gives exactly that, other fields empty;
2. three later moves give one question;
3. ticking on 01-04 a weekly task due 2026-12-14 gives one new one, due 2027-01-11.

`on` = `doOn`, `due` = `dueOn`, `at` = `dueAt`, year 2027.

|#|Line|Result|
|-|-|-|
|1|buy milk|"buy milk"|
|2|call the printer tomorrow|"call the printer", on 01-05|
|3|call dentist tomorrow 3pm 15m|"call dentist", on 01-05, at 15:00, 15|
|4|submit taxes by Friday|"submit taxes", due 01-08|
|5|team sync every monday|"team sync", WEEKLY, on 01-11|
|6|review deck next week|"review deck", on 01-11|
|7|renew passport in two weeks|"renew passport", on 01-18|
|8|send invoice by end of the month|"send invoice", due 01-31|
|9|sketch cover tonight|"sketch cover", on 01-04, at 20:00|
|10|pay rent by 4/1|"pay rent", due 01-04|
|11|pay fee 4/2|"pay fee", on 02-04|
|12|order paper for Photo book 20 min|"order paper", Photo book, 20|
|13|measure ledge #balcony|"measure ledge", Balcony garden|
|14|Photo book pick cover 1h30|"Photo book pick cover", Photo book, 90|
|15|record intro Saturday at 5|"record intro", on 01-09, at 17:00|
|16|apply before 15 January|"apply", due 01-15|
|17|plan trip Jan 3|"plan trip", on 2028-01-03|
|18|check oven in 20 minutes|"check oven", on 01-04, at 10:20|
|19|remind me to stretch at 9|"stretch", on 01-05, at 09:00, `remindAt`|
|20|draft script tomorrow, due Friday|"draft script", on 01-05, due 01-08|
|21|add 1/2 cup of milk|"add 1/2 cup of milk"|
|22|Send the book: export pages; write note|"Send the book", steps "export pages", "write note"|
|23|दूध लाना tomorrow|"दूध लाना", on 01-05|
|24|book hall 30/2|"book hall 30/2"|
|25|water plants daily|"water plants", DAILY|

**For the builder.** `DateReader.find` as in `02-architecture.md`; `range` includes "by" or "on". `QuickLine.parse(line: String, now: LocalDateTime, projects: List<ProjectName>): Quick(text, projectId, doOn, dueOn, dueAt, minutes, repeat, steps, remindAt)`. A sensitive task's `split_task` gets no project name. Next repeat's id: `Ids.from("repeat|<id>")`, unbinned if there. `ProjectName(id, title, names)`; other names count like titles. `remindAt` is "HH:mm", its day is `doOn`.

### T2.1 · Runs countdowns, reminders and "check back" timers, several at once, while the app is closed
Must · covers T2-01, T2-02, T2-03, T2-04

**What happens.** `AlarmPlanner.plan()` keeps one alarm per moment: `RING` (next of `WAITING` reminders, `RUNNING` countdowns), `NIGHT` (`digest.readyAt` minus `night.leadMinutes`), `DIGEST`, `DEADLINES` (09:00, or quiet hours' end if later), `HABIT`, `STUDY` (their `remindAt`), `QUIET_END`. `RING` uses `setAlarmClock`, others `setExactAndAllowWhileIdle`. Runs as `02-architecture.md` says, after a restore, and on changes to timers, tasks, habits, study or settings.

A countdown keeps `fireAt`; paused, `leftMs`. A check back keeps noon of its day and never rings.

Under 1 hour late, a timer rings. Later: silent "This was for 14:00." ("This was for yesterday, 14:00.", or the date), state `RANG`; over 24 hours late: `RANG` only. An ended countdown also runs `StopTimer` `By.APP`, which counts its time. A timer whose target is binned, gone or done is skipped unchanged, so Undo revives it.

**What I see.** Ringing: alarm sound, vibration; over the lock screen the label, "Time's up" or "Reminder", **Stop**, **5 more minutes** (a new countdown, or the reminder moved). After 5 minutes it goes quiet; the notification stays.
Each countdown and `WORK` timer: an ongoing notification with running time, **Pause** or **Resume**, **Stop**; paused "Paused · 12 minutes left".
**Start**: a countdown of the task's `minutes`, else `timer.countdownMinutes`; task `STARTED`. **Remind me** (task, project, note, topic, finding, opportunity): day and time, it rings, and what rang opens its thing. **Check back** (the same, a decision and a goal): **In a week**, **In two weeks** (filled in), **In a month**, **Pick a day**. From that day Today shows "Check back: Balcony garden", **Open**, **Done**, and the digest's "Your day" has it. A rung timer not stopped shows on Today: "This was for 14:00: Call the printer", **Done**, **Later** ("In an hour", "This evening" at 18:00, not after 17:00, "Tomorrow morning" at 09:00, "Pick a time") and, if it is about something, **Open**. While it rings nothing changes.

A thing with a reminder or check back says so on its card or page: "Reminder on Friday at 14:00", "Check back on 8 January"; a tap has **Move it** and **Take it away**. Tasks ends with the fold "Reminders · 3": all that wait, soonest first, also those about nothing. One on a binned or gone thing doesn't show, nor a check back on a finding dismissed since. Today shows three rung reminders, three check backs and three habits, the rest behind "2 more"; an opened group of questions shows five, then "35 more". In a catch-up, those that rang more than a day ago are one line, "Five reminders rang while you were away".

An open task has "From your note of 2 June" (or "From the finding of …", "From the opportunity of …"), which opens it, and its project's name, which opens the project. Choosing a project, for a task or with **Link to a project**: active ones first, newest worked on, "Asleep" folded, finished and dropped left out, a search field from 15 on. Linking doesn't wake a project.

**Limits.** 1 to 1440 minutes. Past reminder: "That time has passed." One waiting check back per thing. `notify.timers` off: no sound or notification; Today still shows.

**Without AI.** Same.

**Without internet or money.** Same.

**Log and undo.** See Actions.

**Costs.** Nothing.

**It passes when**
1. countdowns ending 10:10 and 10:30: one alarm at 10:10, then 10:30;
2. reminder 14:00, phone on 14:40: rings; 15:05: "This was for 14:00.", silent;
3. reminder on a binned note: nothing; delete undone: planned again;
4. paused with 12 minutes left, resumed an hour later: `fireAt` = now + 12 minutes;
5. "remind me to call mum Friday" is under "Reminders · 1"; moved to Saturday 10:00 it rings then and not on Friday; taken away it never rings; Undo sets it again;
6. **Remind me** on a note rings at that minute and the tap opens the note; deleting the note takes the reminder along, Undo brings both back;
7. "In an hour" at 14:20 gives 15:20; at 17:30 there is no "This evening";
8. ten rung reminders on Today show three and "7 more";
9. with 40 projects the task's list starts with those worked on this week and has no dropped one; all asleep, a finding can still be linked to one.

**For the builder.** Pure `AlarmPlanner.times(input: PlanInput): List<Planned(moment, at, ids)>`; `plan()` sets one `PendingIntent` per moment and cancels the rest. `AlarmReceiver` calls what `OneApp` registered per moment and after a restart (research's `NightReceiver` takes `NIGHT`). **Stop** runs `StopTimer` (`DONE`). `RingService`: `systemExempted`, `USAGE_ALARM` looping. Running notifications follow the table (`setUsesChronometer`, `setSilent`).

### T2.2 · Counts time spent on each project, and lets me add or correct it afterwards
Must · covers T2-01, T2-05

**What happens.** A countdown on a task or project, or a `WORK` timer, ends in a `TimeEntry` on the day the timer was created, rounded to the nearest minute: `lengthMs` minus what is left, or (`WORK`) `leftMs` plus time since `startedAt`; never below 0. It counts as work.

**What I see.** **Change** has the minutes and "Today" or "Pick a day", as **Add time** has. Project `Section` "Time": "3 h 20 min this month, 14 h in all", entries "Monday, 4 January · 25 min" (tap: **Change**, **Delete**), **Start timing**, **Add time**. Empty: "No time counted yet." On Today, `WORK` over 4 hours: "Still working on Photo book?" **Still on it**, **Stop**.

**Limits.** Under 60 seconds isn't kept. By hand 1 to 1440 minutes; "That day hasn't come yet." Asked once per timer, never cut off. Two timers at once both count. `StartWork` twice: "Already counting."

**Without AI.** Same.

**Without internet or money.** Same.

**Log and undo.** Undo of a stop removes the entry and runs the timer again.

**Costs.** Nothing.

**It passes when**
1. `WORK` from 23:30 on 4 January to 00:30: 60 minutes on 2027-01-04;
2. stopped after 40 seconds: no entry;
3. 200 minutes this month, 640 before: "3 h 20 min this month, 14 h in all".

**For the builder.** `TimeWords.spent(month: Int, all: Int)`. Entry id `Ids.from("time|<timerId>")`; `AddTime` sets `byHand`. "Asked": `status` `asked:<timerId>`. `suspend fun Store.Tx.endTimer(t: Timer)` (in `TimerWork`) stops one and writes its time inside another area's write.

### T3.1 · Notifies me only about deadlines, the digest, big news, and timers and reminders
Must · covers T3-01, T3-02, T3-05, T3-07

**What happens.** `Notifier` has channels `deadlines` "Deadlines", `digest` "Digest", `bignews` "Big news", `timers` "Timers and reminders", and the silent `work` "Work in the background". Nothing else notifies. Deadlines: open tasks with `dueOn`, opportunities `INTERESTED` or `IN_PROGRESS`, 7 days and 1 day before, once a day (late if the phone was off). Habits and study only with `remindAt`, on `timers`, no sound.

**What I see.**

|Kind|Title · text|Opens|
|-|-|-|
|One task|"Due in a week" or "Due tomorrow" · "Send the form · 15 January"|`OneThing`|
|One opportunity|"Closes in a week" or "Closes tomorrow" · title, date|`OneThing`|
|Several dates|"3 dates are coming up" · "Send the form, Print fellowship and 1 more"|Tasks (all opportunities: Opportunities)|
|Digest|"Today's digest is ready" · standing line|`DigestOf(day)`|
|Big news, one each|topic · finding title|`OneThing`|
|Ringing, one each|label · "Time's up" or "Reminder"|`OneThing`|
|Habit|title · "Your reminder."|Today|
|Study|"3 study questions" · subject|`Study(subjectId)`|

Sensitive (`Sensitivity.of`): "Reminder about something you marked as sensitive", no text ("something sensitive" in a list); big news "Something on a topic you follow". All `VISIBILITY_PRIVATE`.

**Limits.** While I'm away (`05-rules.md`, 12) the digest's notification stops; reminders and deadlines I'm interested in go on. A date set under 7 days ahead gets only the day-before one. An opportunity with a task made from it is announced once, by the task.

**Without AI.** Same.

**Without internet or money.** Same.

**Log and undo.** Not logged.

**Costs.** Nothing.

**It passes when**
1. `dueOn` 2027-01-15: posts on 8 and 14 January only;
2. three such tasks: one notification;
3. a sensitive project's task: neither its text nor the project's name appears.

**For the builder.** `Notifier.deadlines(List<Due>)`, `digest(day, standing)`, `bigNews(findingId, topic, line, sensitive)`, `missed`, `ringing`, `habit`, `study`; each checks its switch.

### T3.2 · Works out what counts as big news for each topic
Must · covers T3-03

**What happens.** Every 2 hours `Feeds` calls `BigNews.pick` (`05-rules.md`, 13) and posts the result.

**What I see.** T3.1's big news notification.

**Limits.** `notify.bigNewsPerDay`; once per finding; none read or dismissed; decision cases first, then most sites.

**Without AI.** Counting only.

**Without internet or money.** Free sources still count.

**Log and undo.** Not logged.

**Costs.** Nothing.

**It passes when** (sites, new in 24 h, usual day, history days):
1. 3, 9, 3.0, 30: big;
2. 3, 8, 3.0, 30: not (under three times);
3. 4, 4, 0.5, 30: not (under 5 new);
4. 5, 5, 0, 3: big; 4 sites: not;
5. 1 site, touches a standing decision of an active project, trust 4: big; trust 3: not;
6. three big, 2 a day, none sent: two.

**For the builder.** `BigNews.pick(c: List<BigCandidate>, sentToday: Int, perDay: Int): List<String>` (ids); `BigCandidate(findingId, sites, newIn24h, usualPerDay, historyDays, touchesDecision, trust, announced)`. 7+ history days: `sites >= 3 && newIn24h >= 5 && newIn24h >= 3*usualPerDay`; fewer: `sites >= 5`; or `touchesDecision && trust >= 4`. `announced`: `status` `big:<findingId>`, written when posted, so quiet hours only delay.

### T3.3 · Keeps quiet hours, and lets me switch each kind off by itself
Should · covers T3-04

**What happens.** From `quiet.from` to `quiet.until`, deadlines, digest and big news wait. Timers and reminders I set, habit and study ones too, come through.

**What I see.** Log and status: "Quiet from", "Quiet until", `notify.deadlines`, `notify.digest`, `notify.bigNews`, `notify.timers` under their labels.

**Limits.** Equal times: no quiet hours. An opened digest isn't announced.

**Without AI.** Same.

**Without internet or money.** Same.

**Log and undo.** As any setting.

**Costs.** Nothing.

**It passes when** (22:00 to 08:00)
1. `Quiet.until` at 23:00: 08:00 next day; at 07:59: 08:00; at 08:00 and 21:59: null;
2. a reminder at 02:00 rings;
3. `notify.digest` off: no digest notification, deadlines still post.

**For the builder.** `Quiet.until(now: LocalDateTime, from: LocalTime, until: LocalTime): LocalDateTime?`; may cross midnight.

### T3.4 · Shows problems and money warnings on Today, never as a notification
Should · covers T3-06

**What happens.** Today's one notice line is `notice()` in `areas/app.md`, S4.1. This area adds the rule that none of it notifies, and that habits and study only notify with `remindAt`.

**What I see.** The words and order are in S4.1.

**Limits.** `Notifier` has no function or channel for problems or money.

**Without AI.** Same.

**Without internet or money.** Same.

**Log and undo.** Nothing to log.

**Costs.** Nothing.

**It passes when**
1. offline for two days with no money left: nothing is posted;
2. a habit and a study subject without `remindAt`: no `HABIT` or `STUDY` alarm.

**For the builder.** Held by `Notifier` (PK-T4) and `AlarmPlanner.times` (PK-T3).

### H4.1 · Picks one thing for me to do, with a reason
Must · covers H4-01, H4-02

**What happens.** `Next.pick` takes all of `Next.list`, drops swapped-away items, those over the chosen time, and with "Low energy" those of `MEDIUM` or `HIGH` energy. "Lots of energy" adds 3 to `HIGH`. Highest score wins; nothing is random.

**What I see.** Today's **Next** card: text, project, length, T1.1's reason (plus "· fits 15 minutes" when both are known), **Start**, **Something else**. The first tap on **Something else** also brings the chips **15 minutes**, **An hour**, **Low energy**, **Lots of energy**; they stay for that day. After five swaps, or none left: "That's all that fits. Rest is fine too." A running timer takes its place: what I'm doing (the task's text, else the project's `nextStep`, else its name), below it "Photo book · 12 minutes left" (`WORK`: "Photo book · 25 minutes so far"), **Pause**, **Stop**. No tasks or steps: no card.

**Limits.** Chips last 3 hours, swaps the day.

**Without AI.** Same.

**Without internet or money.** Same.

**Log and undo.** Only **Start** is logged.

**Costs.** Nothing.

**It passes when**
1. one due tomorrow (60 min), a Photo book step (10 min): the first; with **15 minutes**: "Next in Photo book · fits 15 minutes";
2. six items: five swaps each give another, the sixth the closing sentence;
3. after midnight swapped ones return.

**For the builder.** `Next.pick(items: List<Item>, minutes: Int?, energy: Energy?, skipped: Set<String>): Item?`. `status` `next:chips` (detail, time), `next:skipped` (`day|key,key`). **Start** on a step row counts on the project.

## Actions

|Action|What it changes|The line|Undo|
|-|-|-|-|
| `AddTask` | tasks | "Added a task" (by app: ": Send the form") | Yes |
| `EditTask` | fields, `putOff` | "Changed a task", "Moved: X" | Yes |
| `SetTaskState` | state | "Done: X", "Started: X", "Let go: X", "Opened again: X" | Yes |
| `SplitTask` | child tasks | "Added 3 smaller steps" | Yes |
| `StartCountdown` | timer, task | "Started 25 minutes on X" | Yes |
| `StartWork` | timer | "Started timing Photo book" | Yes |
| `SetReminder` | timer | "Reminder set for Friday, 14:00" | Yes |
| `CheckBack` | timer | "Check back on 18 January" | Yes |
| `MoveReminder` | timer | "Reminder moved to Saturday, 10:00" | Yes |
| `PauseTimer` | timer | "Paused" | Yes |
| `ResumeTimer` | timer | "Going again" | Yes |
| `StopTimer` | timer, time | "Stopped. 25 minutes on Photo book", "Stopped" | Yes, unless it ended itself |
| `AddTime` | time | "Added 25 minutes to Photo book" | Yes |
| `EditTime` | time | "Changed time to 40 minutes" | Yes |

Deleted meanwhile: `CantDo` "That task is gone." (project, timer, time likewise). Done twice changes nothing.

## Decided here

|Decision|Why|
|-|-|
|Planned for today or earlier counts as "soon"|Asks less of me|
|Tasks without a project get one next step too|Asks less of me|
|Only typed notes add a task alone|Can be undone|
|A task's time makes no reminder unless I write "remind me"|Asks less of me|
|"5 more minutes" is a new countdown, and counts|Simpler|
|Habit and study reminders make no sound|Asks less of me|

## Packages

`core/…` means `core/src/main/kotlin/dev/oneapp/core/`, likewise `data/…`, `app/…`; tests sit in `src/test`.

### PK-T1 · Reading dates
M · first · covers T1.3
- **Read:** T1.3; digest/Shorten.kt, ShortenTest.kt
- **Write:** core/…/text/DateReader.kt, DateReaderTest.kt
- **Do:** days, times, fixed.
- **Passes when:** the table's dates and times.
- **Check:** `./gradlew :core:test --tests "dev.oneapp.core.text.DateReaderTest"`

### PK-T2 · The typed line
M · after PK-T1 · covers T1.3
- **Read:** T1.3; text/DateReader.kt (`reference/focusanchor/quickCaptureParser.ts` only for odd cases; its rules differ)
- **Write:** core/…/tasks/QuickLine.kt, QuickLineTest.kt
- **Do:** tag, sub-steps, repeat, length (not after "in"), dates, project name.
- **Passes when:** all 25 lines.
- **Check:** `./gradlew :core:test --tests "dev.oneapp.core.tasks.QuickLineTest"`

### PK-T5 · What to do next
M · first · covers T1.1, H4.1, T2.2
- **Read:** T1.1, H4.1; digest/Shorten.kt
- **Write:** core/…/tasks/Next.kt, TimeWords.kt, NextTest.kt
- **Do:** `Next.list`, `Next.pick`, `TimeWords.spent`.
- **Passes when:** T1.1; H4.1, 1 and 2; T2.2, 3.
- **Check:** `./gradlew :core:test --tests "dev.oneapp.core.tasks.NextTest"`

### PK-T6 · Rules for notices
M · first · covers T1.2, T3.2, T3.3
- **Read:** T1.2, T3.2, T3.3; 05-rules.md 13
- **Write:** core/…/tasks/AutoTask.kt, digest/BigNews.kt, digest/Quiet.kt, digest/NoticeRulesTest.kt
- **Do:** the three pure functions.
- **Passes when:** T3.2; T3.3, 1; T1.2's table.
- **Check:** `./gradlew :core:test --tests "dev.oneapp.core.digest.NoticeRulesTest"`

### PK-T7 · Task actions
M · after PK-T2 · covers T1.1, T1.3
- **Read:** T1, Actions; data/action/NoteActions.kt, NoteActionsTest.kt
- **Write:** data/…/action/TaskActions.kt, TaskActionsTest.kt
- **Do:** four task actions.
- **Passes when:** T1.3, 2 and 3; a double add makes one.
- **Check:** `./gradlew :data:testDebugUnitTest --tests "dev.oneapp.data.action.TaskActionsTest"`

### PK-T8 · Timer and time actions
M · after PK-T7 · covers T2.1, T2.2
- **Read:** T2, Actions; data/action/TaskActions.kt; TestClock.kt
- **Write:** data/…/action/TimerWork.kt, TaskActions.kt, TimerWorkTest.kt
- **Do:** nine actions, `endTimer`; a tick stops its countdown in the same write. `StopTimer` `By.APP` on an ended countdown: `RANG`, `Undo.NEVER`.
- **Passes when:** T2.1, 4; T2.2, 1 and 2.
- **Check:** `./gradlew :data:testDebugUnitTest --tests "dev.oneapp.data.action.TimerWorkTest"`

### PK-T9 · Task queries and tasks from notes
M · after PK-T5, PK-T6, PK-T7 · covers T1.1, T1.2
- **Read:** T1.1, T1.2; data/action/TaskActions.kt; data/action/Asks.kt
- **Write:** data/…/query/TaskQueries.kt, action/TaskFromNote.kt, action/TaskFromNoteTest.kt
- **Do:** the flows screens need; `TaskFromNote.run`.
- **Passes when:** T1.2, 1 to 3.
- **Check:** `./gradlew :data:testDebugUnitTest --tests "dev.oneapp.data.action.TaskFromNoteTest"`

### PK-T10 · Tasks screen
M · after PK-T9, PK-AP1, PK-AP2, PK-M3, PK-AP7, PK-D2 · covers T1.1, T1.3
- **Read:** T1.1, T1.3; 07-screens.md; ui/parts/
- **Write:** app/…/ui/tasks/TasksScreen.kt, TaskCard.kt, TasksModel.kt, TasksScreenTest.kt, ui/Screens.kt
- **Do:** steps by `Jobs.splitTask`, else the three. **Let it go** answers the ask yes (action `SetTaskState(DROPPED)`); the others act, then answer no. **More**: `task.shortList`, `timer.countdownMinutes`. In `ui/Screens.kt`: `Tasks`, and the task's line in `OneThing`. Sensitive: the three steps and **Use AI for this**.
- **Passes when:** pictures empty and full; AI off shows the three steps.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "dev.oneapp.app.ui.tasks.TasksScreenTest"`

### PK-T11 · Next card and time section
M · after PK-T8, PK-T10 · covers H4.1, T2.1, T2.2
- **Read:** H4.1, T2; tasks/Next.kt; ui/tasks/TasksModel.kt
- **Write:** app/…/ui/tasks/NextCard.kt, NextModel.kt, TimeSection.kt, NextCardTest.kt
- **Do:** parts Today and the project screen place: card, timers, check backs, Time; two sheets. The note screen's **Check back** opens the second one too.
- **Passes when:** H4.1; pictures.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "dev.oneapp.app.ui.tasks.NextCardTest"`

### PK-T4 · Notifications
M · after PK-T6, PK-AP1, PK-M4 · covers T3.1, T3.3, T3.4
- **Read:** T3.1, T3.3; research/android-platform.md 4; data/query/Sensitivity.kt
- **Write:** app/…/notify/Notifier.kt, Words.kt (pure titles, texts), NotifierTest.kt
- **Do:** as T3.1.
- **Passes when:** T3.1, 2 and 3; T3.3, 3. By hand: tap a deadline notification; the task opens.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "dev.oneapp.app.notify.NotifierTest"`

### PK-T3 · Alarms
L · after PK-T4, PK-T8 · covers T2.1, T3.1
- **Read:** T2.1; 02-architecture.md; research/android-platform.md 2
- **Write:** app/…/work/AlarmPlanner.kt, AlarmReceiver.kt (and boot receiver), AlarmPlannerTest.kt, AndroidManifest.xml, app/…/AppGraph.kt
- **Do:** `times`, `plan`, late, deleted and once-a-day rules; `NightStep("alarm")` and `NightStep("notify")` ("digest ready" if its time has passed). Away: no "digest ready" (T3.1).
- **Passes when:** T2.1, 1 to 3; T3.1, 1. By hand: set a reminder, restart the phone, it still comes.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "dev.oneapp.app.work.AlarmPlannerTest"`

### PK-T12 · Ringing and running timers
L · after PK-T3 · covers T2.1
- **Read:** T2.1; work/AlarmReceiver.kt; notify/Notifier.kt; research/android-platform.md 4
- **Write:** app/…/work/RingService.kt, RingActivity.kt, app/…/notify/RunningNotes.kt, AndroidManifest.xml
- **Do:** ringing, 5-minute stop, both buttons, ongoing notifications. The running timer and the ringing screen ask `Sensitivity.of` and use T3.1's words for sensitive things.
- **Passes when:** by hand, app closed and locked: 1. a 1-minute countdown rings over the lock screen; 2. **Stop** works; 3. left alone, quiet after 5 minutes, notification stays; 4. two timers show two counting notifications, **Pause** freezes one.
- **Check:** `./gradlew :app:assembleDebug`, then those steps.

### PK-T13 · Big news every two hours
M · after PK-T4, PK-T6, PK-R14, PK-M4 · covers T3.2
- **Read:** T3.2; `05-rules.md` 13; `notify/Notifier.kt`
- **Write:** `app/…/work/BigNewsStep.kt`, `BigNewsStepTest.kt`, `app/…/AppGraph.kt`
- **Do:** `FeedsStep("bignews")`: gather `BigCandidate`s, `BigNews.pick`, `Notifier.bigNews`, status `big:<findingId>`.
- **Passes when:** T3.2, 6 through the step; a second run posts nothing.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "dev.oneapp.app.work.BigNewsStepTest"`
