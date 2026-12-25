# Gaps: projects, shared research, tasks and timers, goals/habits/study/Pick for me

Paths under P/app. UI = app/src/main/kotlin/dev/oneapp/app/ui. DATA = data/src/main/kotlin/dev/oneapp/data.

### 1. A project's tasks are plain text: no tick, no open, no edit, no reopen
Kind: broken   Size: S   Sure: shown in the code
Words: "Each project keeps its notes, tasks, decisions, findings and time spent in one place." / "I can keep track of everything I need to do"
Now: UI/projects/ProjectScreen.kt:146-153 draws open and done tasks with `Row2(t.text, t.muted)` and no onTap; Row2 (:172-177) is then static text. So on the project page a task can't be ticked, moved, renamed, given a reminder or deleted. No screen sends SetTaskState(OPEN), so a task ticked or let go by mistake comes back only through Undo (6 s) or the log.
Should: Each row has its box and opens the task's card (Route.OneThing(Kind.TASK, id), as elsewhere); a done one can be unticked.

### 2. "Add a task" inside a project reads nothing from the line
Kind: broken   Size: S   Sure: shown in the code
Words: "A date, a project, a length, a repeat or smaller steps are read from the line I type, or added later."
Now: UI/projects/ProjectScreen.kt:185 -> ProjectModel.kt `is ProjectEvent.AddTask -> run(Action.AddTask(event.text.trim(), projectId = id))`. No QuickLine (the handler DATA/action/TaskActions.kt add() parses nothing). "send the proof by Friday 20 min" is saved word for word: no deadline, no length, no deadline notification; "remind me to ..." sets no reminder. The Tasks screen does read it (UI/tasks/TasksModel.kt:153 addTyped).
Should: The project's sheet uses addTyped with this project, and shows the same chips of what was read.

### 3. A reminder or check back, once set, can't be seen, moved or cancelled
Kind: missing   Size: M   Sure: shown in the code
Words: "There are four kinds: ... a reminder at a set time, a 'check back in two weeks' ... several can run at once."
Now: Waiting REMINDER and CHECK_BACK rows are listed nowhere: UI/today/TodayModel.kt:381 runningTimers takes only countdown and work; :275-287 only rung or due ones; the opened task has no chip or line for its reminder (TasksModel.detailOf). Only today's appear, as a line in the digest's "Your day" (DATA/DigestGather.kt:184-187). After the 6 s Undo, a wrong time (or "remind me to call mum Friday" in the box, which makes no task: core/.../assistant/Commands.kt:97) can only be undone from the log.
Should: The thing shows "Reminder Friday 14:00" / "Check back 8 January" with Change and Cancel; a folded "Reminders · 3" on Tasks holds all of them, including those about nothing.

### 4. An opportunity has no Check back and no Remind me
Kind: missing   Size: S   Sure: shown in the code
Words: "'Check back' works on anything: a task, a project, a topic, an opportunity or a note."
Now: UI/opps/OppCard.kt:55-64 offers under More only Make it a project, Make it a goal, Follow this; nothing in UI/opps sends CheckBack or SetReminder. A finding that is an opportunity opens this card (UI/Screens.kt FindingOne), so the finding's "Remind me" is lost too.
Should: "Check back" under More on the card, with the same sheet as elsewhere.

### 5. "Remind me" means two different things; only a task can ring at a time
Kind: weak   Size: S   Sure: shown in the code
Words: "a reminder at a set time"
Now: On a task, Remind me asks day and time and rings (UI/tasks/Sheets.kt:133). On a finding, Remind me (UI/parts/FindingCard.kt:168) offers only days and makes a CHECK_BACK (FindingEvents.kt:57), which never rings or notifies (work/AlarmPlanner.kt ringable() takes COUNTDOWN and REMINDER). A note, decision or project has no timed reminder at all (only Check back; a decision has not even that: UI/projects/DecisionCard.kt).
Should: "Remind me" on note, project, decision and finding opens the day-and-time sheet and rings, opening that thing; the silent one is called "Check back".

### 6. A reminder that rings can only be put off 5 minutes
Kind: weak   Size: M   Sure: shown in the code
Words: snoozing a reminder; "reminders... several"
Now: work/RingActivity.kt Ringing() and notify/Notifier.kt:85-105 offer "Stop" and "5 more minutes" (notify/NoticeReceiver.kt fiveMore). The card left on Today has only "Done" (UI/today/Waiting.kt:29-34): no later time, and no way to open the task or thing it is about. So "not now" means setting it again from scratch, and only if it was on a task.
Should: The Today card has "Later" ("In an hour", "This evening", "Tomorrow", "Pick a time") and "Open".

### 7. Why a decision was made, and what was turned down, can't be typed or corrected
Kind: broken   Size: S   Sure: shown in the code
Words: "A decision keeps what I chose, what I turned down, and why." / "When I start something similar, the app brings up what I learned before."
Now: UI/projects/ProjectSheets.kt:49 DecisionSheet has one field; ProjectModel.kt:173-175 sends only choice. "matte instead of gloss because it hides marks" typed under "Add a decision" becomes the whole choice: no decisionFrom (only UpdateEffects uses it), reason and rejected stay empty. A wrong reason filled in from a note can't be changed. Lessons take only decisions with a reason, so sheet-made ones are never brought up elsewhere.
Should: Add and Replace run decisionFrom on the line; "Change" shows "Instead of" and "Because" as optional fields (still never asked for when adding).

### 8. A link I approved can't be taken away, and the project forgets why it helps
Kind: missing   Size: S   Sure: shown in the code
Words: "Inside a project, only the part that helps it shows on top." / "changing or taking back everything I can add"
Now: UnlinkFinding is sent only for a waiting suggestion (UI/projects/Suggestions.kt:84, UI/parts/FindingDeck.kt:66, suggestion() reads SUGGESTED links only). After "Yes" or a wrong "Link it" the Findings section shows title and date (ProjectScreen.kt:160), no why, no remove; the link's `why` is never read again.
Should: Each row has its why under the title and "Not for this project".

### 9. Findings older than 7 days are never suggested to a new or woken project
Kind: weak   Size: M   Sure: shown in the code
Words: "Research done for one project can benefit any number of other projects." / "the app checks what it already knows"
Now: DATA/work/LinkStep.kt:44 scores only findings with foundAt in the last NEW_DAYS = 7. A project started, renamed, given a purpose or decisions today gets nothing from last month's research; the only way is a dig or a question in the box.
Should: A project made or woken is scored once against all kept, undismissed findings, the best three suggested.

### 10. "What your other projects taught you" disappears after 14 days, and linking does nothing
Kind: weak   Size: S   Sure: shown in the code
Words: "When I start something similar, the app brings up what I learned before."
Now: UI/projects/Offers.kt:110-111 builds lessons only while ACTIVE and stateSince < 14 days. "Link to Balcony garden" writes TEACHES, which only Offers.kt:128 reads: after 14 days the lessons and "Linked: learns from..." are gone, and nothing can unlink it.
Should: A linked project keeps a folded "Learned from Balcony garden" with its lines and "Unlink".

### 11. There is no way to look back on a week
Kind: missing   Size: M   Sure: shown in the code
Words: "how a week of work can be looked back on" (his FocusAnchor has a weekly review of tasks)
Now: Time is shown per project as this month and in all (UI/tasks/NextModel.kt TimeModel.build), never per week or across projects. Done tasks show only inside each project (ProjectScreen.kt:153); a done task with no project shows nowhere. The log mixes done work with everything the app did.
Should: One folded "Done this week · 9" at the foot of Tasks: finished tasks, milestones and time per project for 7 days, "Last week" below. No scores.

### 12. Opportunities can't be put under a goal, and only a project can be taken out of one
Kind: broken   Size: S   Sure: shown in the code
Words: "Projects, interests and opportunities can all belong to one."
Now: DATA/query/GrowthQueries.kt:117-124 forGoal offers project, topic and habit, not findings; no other screen sends PutUnderGoal for one, so the goal's "Opportunities" group stays empty. Under-rows only open (UI/growth/GoalScreen.kt underGroup); PutUnderGoal(on=false) comes only from a project's settings, so a topic or habit put under the wrong goal stays.
Should: Open opportunities are among the choices, and each row under a goal can be taken out.

### 13. A milestone can't be renamed or removed
Kind: missing   Size: S   Sure: shown in the code
Words: "changing or taking back everything I can add (... a milestone ...)"
Now: UI/growth/GoalScreen.kt MilestoneRow only ticks. There is no EditMilestone action and no screen sends Delete(MILESTONE); a typo stays and counts in "3 of 5 done" after the Undo line has gone.
Should: Opening a milestone's words offers "Change" and "Delete".

### 14. Goal and break dates must be typed as yyyy-mm-dd
Kind: weak   Size: S   Sure: shown in the code
Words: "Goals with milestones" / "Very little input"
Now: UI/growth/GoalScreen.kt ("Target day, yyyy-mm-dd, or empty") and HabitsSheet.kt BreakForm (two such fields). Every other date in the app uses DayPickerDialog.
Should: "Pick a day" in both.

### 15. Time booked on the wrong day can't be moved
Kind: missing   Size: S   Sure: shown in the code
Words: "I can add or fix time afterwards"
Now: EditTime takes a day (core Action.kt:64, TimerWork.kt editTime) but ChangeTimeSheet (UI/tasks/TimeSection.kt) has only Minutes, and NextModel.kt:198 sends only minutes.
Should: The Change sheet has the same "Today / Pick a day" as Add time.

### 16. "2 more" open problems or outside changes is dead text
Kind: hard to find   Size: S   Sure: shown in the code
Words: "what's still open" / "What has changed outside since then"
Now: core/.../projects/Return.kt:95 and :233 add the line "N more"; UI/projects/ProjectTop.kt draws it as plain text. The third and later problems can't be read or marked Solved from the page.
Should: Tapping it shows the rest, each with "Solved".

### 17. A decision doesn't lead back to the note it came from
Kind: idea   Size: S   Sure: shown in the code
Words: "From there I can trace past decisions."
Now: Decision.noteId is kept (ProjectActions.kt addDecision) but UI/projects/DecisionCard.kt never shows or opens it. After months, the context is one search away instead of one tap.
Should: "From your note of 2 June" on the open card, tappable.

### 18. A task's "Project" list holds every project, unordered
Kind: weak   Size: S   Sure: shown in the code
Words: "25 to 50 projects, maybe more" / "Only the few I'm working on sit in front of me."
Now: UI/tasks/Sheets.kt FieldSheet PROJECT draws a button for each of state.projects; DATA/query/TaskQueries.kt:20 is `SELECT * FROM project` with no order, so asleep, finished and dropped ones are mixed in. After bringing in the list that is a long scroll each time.
Should: Working ones first, newest worked on; "Asleep" folded; finished and dropped left out.

### 19. Today counts study questions of all subjects but opens one
Kind: weak   Size: S   Sure: shown in the code
Words: "short questions on what I'm learning"
Now: UI/today/TodayModel.kt `StudyLine(Words.studyTitle(q.size), it.subjectId)` uses every subject's questions and the first's id; StudyScreen keeps only that subject (StudyModel.kt queue filter) and then says "That's all for today." with more waiting.
Should: After one subject the screen goes on to the next, or the line says the subject and its own count.
