# Something promised isn't there

What belongs here: a feature, control, section or piece of information that should exist, but wasn't found.

## What the review found

Claude read the 441 lines of this group on 26 December 2026 and looked up the main claims in the code, not on a phone. Repeats are now one line each, and false alarms are gone. "Seen" says how many of the testers' lines stand behind an item; the numbers are rough, and one line can stand behind two items. All the original lines are still in `Problems.md`.

- **Mostly false alarms.** Nearly everything that was looked up is in the app. "Not found" says that a tester didn't get there, or that there was nothing for it to show.
- **But not being found is worth something too.** The testers had the handbook beside them and still missed these things. Two patterns stand out: important things at the very end of long pages, and parts that disappear without a word while they are empty.
- **What the test couldn't show:** it had no keys, hardly any internet and only made-up data. So nothing was spent, no opportunity was found, and nearly every followed topic was "Not checked yet". Whatever needs those was called missing.
- **"The feature doesn't work" often meant a wrong turn before it:** a command was typed as a note, or another screen was open.
- **Not every claim was looked up.** A line that is only a tester's word stands under "To be seen on a phone" or was taken out as shown at the end.

## Gaps, confirmed in the code

- [ ] The + for something new offers Note, Task, Reminder, Project, Habit and photos, but no goal and no subject to study. A goal is under "More" at the end of Projects or in a project's "Add to it"; a subject is in "Add to it". (Seen about 6 times, *bothers*)
- [ ] A habit added with + has one line to type ("Walk 3 times a week"). The form with days, "Out of" and a reminder is only behind "More" and "Add to it". (Seen about 9 times, *stops you*)
- [ ] While a task is being typed, only its kind, its place and its day are shown back. The length and the repeat aren't, so one can't see whether they were understood. (Seen 2 times, *bothers*)
- [ ] The dots of a habit have no days beside them; only a screen reader is told which day a dot is. (Seen 3 times, *bothers*)
- [ ] Finishing or dropping a project shows no date and doesn't let one be set; it is always today. (Seen 3 times, *bothers*)
- [ ] Dropping a project asks "What came out of it?" and not why it is dropped. (Seen 2 times, *bothers*)
- [ ] "What it thinks I like" is a dead end while it is empty: only "Nothing to show yet. It learns from what you open.", and nothing to set. (Seen 4 times, *bothers*)
- [ ] The Filter sheet shows headings such as "Topic", "Project" and "Source" with nothing under them when there is nothing to choose. (Seen 2 times, *bothers*)
- [ ] "File notes" and "Set how often and how deep to search" have only "Alone" and "Off"; the other rows have "Ask first" too. It is meant so in the code, but nothing says why. (Seen 2 times, *bothers*)

## There, but hard to find

### At the end of a long page

- [ ] Projects: "More", with New goal and New habit, stands below all projects, the ones asleep and the goals. Testers said that there is no such menu. (Seen about 10 times, *bothers*)
- [ ] A project: its goal, habits and subjects to study stand below all other parts, just above "Add a line". After adding one, only the message is seen. (Seen about 9 times, *bothers*)
- [ ] A topic: "Left out", "Where it looks", its sources and "Add a source" stand below all findings. (Seen about 5 times, *bothers*)
- [ ] Following: "Opportunities", "Newsletters", "Ready to follow" and "All findings" stand below all areas. (Seen about 12 times, *bothers*)
- [ ] Older digests: "Clear digests older than …" stands below every day of every month. (Seen about 7 times, *stops you*)
- [ ] Settings: the diary and "Recently deleted" stand at the very end, below all groups. (Seen about 8 times, *stops you*)
- [ ] Tasks: "Started", "Next steps" and "Reminders" stand below a long "Soon" and "More". (Seen about 6 times, *bothers*)
- [ ] The keys: "What leaves this phone" stands below all services. (Seen 2 times, *bothers*)

### Not said, or in an unexpected place

- [ ] "A DeepSeek key goes below", says the text about OpenRouter. The next field is the one for OpenRouter; the one for DeepSeek comes after its own heading, which says "Web search only". Testers held that the field doesn't exist, and one can put the wrong key into the wrong field. The same with Exa and Tavily: their field stands below the link. (Seen about 35 times, *stops you*)
- [ ] The list of topics to filter by has no "All topics". A second tap on the chosen topic takes the filter away, or "Clear filters" outside the sheet; the sheet says neither. (Seen 2 times, *bothers*)
- [ ] "Edit" on a task changes only its words. Day, project, length and the rest are changed by a tap on their chips; "Edit" doesn't say so. (Seen 3 times, *bothers*)
- [ ] "Change time": another day can be picked by a tap on the date that is shown, which looks like a chosen answer and not like a button. (Seen once, *bothers*)
- [ ] A project can be deleted only on its own page under "More", not from the list. (Seen 3 times, *bothers*)
- [ ] Filing a note: the search for a place and "Done" are only there once "Another place, or several" is open. (Seen 2 times, *bothers*)
- [ ] Choosing several notes, and then "Pin", "Archive" or "Delete", isn't hinted at anywhere on the page. (Seen 2 times, *bothers*)
- [ ] The box: "Go" is there only when a line is taken for a command or a question; before that, or with a note open, there is + or "Save". The list of what one can say comes only after typing "help". (Seen about 12 times, *stops you*)
- [ ] "Stop" is only on a source I picked myself. On others there are "Trust it" and "Block it", without a word on why. (Seen 2 times, *bothers*)

### Gone while empty, without a word

- [ ] What was spent "By job", "By service", "By day" and in "Earlier months" shows only after something was spent. (Seen 4 times, *stops you*)
- [ ] Opportunities: "Done and closed" and "You said no" show only when there is something in them. (Seen about 6 times, *stops you*)
- [ ] Projects: "Finished", "Dropped", "Habits" and "Study" show only when there is something in them. (Seen about 5 times, *bothers*)
- [ ] A topic's "Left out", and "Not started yet", "Paused" and "Ended" in Following. (Seen about 5 times, *bothers*)
- [ ] An opportunity or a post idea without a reason for now, or without missing facts, says nothing about it. (Seen 3 times, *bothers*)

## To be seen on a phone

- [ ] "Move under an area" offers only "New area" and "No area", though there were areas. By the code every other area is listed. (Seen 4 times, *bothers*)
- [ ] After a timer is stopped, "Add a line" isn't beside "Undo". By the code it is, when the task belongs to a project. (Seen once, *bothers*)
- [ ] A running timer started from the box can't be seen anywhere afterwards. (Seen once, *bothers*)
- [ ] The time counted on a project disappears from its page while a timer runs. (Seen once, *bothers*)
- [ ] After a note is marked sensitive and opened again, nothing on it says so. By the code there is a mark. (Seen 2 times, *bothers*)
- [ ] A replaced decision doesn't say by what it was replaced. By the code it does. (Seen 2 times, *bothers*)
- [ ] After both milestones were ticked, "You got there" didn't come. By the code it does. (Seen once, *bothers*)
- [ ] A deadline of three days or less doesn't stand out in red. By the code it does. (Seen 2 times, *bothers*)
- [ ] A reminder that rang isn't on Today with "Later" and "Done". (Seen once, *stops you*)
- [ ] The Phone group in Settings is missing, or has no "Set it up" to go back to the first pages. (Seen 4 times, *bothers*)
- [ ] The command "show less" doesn't bring its question and choices, and the "Fewer things" choices aren't found. (Seen about 6 times, *bothers*)

## What was taken out

- What only needs something the test didn't have: money spent, opportunities, findings, saved keys, a mailbox, a sensitive or deleted project, a week without search.
- What shows only at its moment and couldn't be judged: "Which one?", the question about a task that keeps slipping, "Keep it open", a side branch, "Pick up again".
- What was simply further down on the page that the tester looked at: a value, a switch, "Save" or "Test it" under its field. Where nothing shows that a page goes on is in "Cut off or covered".
- "Back to normal" missing under some settings: it shows only after a change.
- "I'll look for" with nothing after it: it stands in "Cut off or covered".
- Parts of Settings that don't open when tapped: "Tapping does nothing" has them.
- What the handbook said and the tester took too literally: other words for the same button, a line that comes only sometimes.
- The emulator: no "Paste", no keyboard.
