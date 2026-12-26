# Words that don't explain themselves

What belongs here: there are words, but their meaning, purpose, price or consequence isn't clear; technical words; a label that doesn't say what it does.

## What the review found

Claude read the 468 lines of this group on 26 December 2026 and checked the main causes in the code, not on a phone. Repeats are now one line each, and false alarms are gone. "Seen" says how many of the testers' lines stand behind an item; the numbers are rough. All the original lines are still in `Problems.md`.

- **Most of it is real**, unlike "Cut off or covered". But it is a matter of understanding: what a tester didn't grasp, somebody who knows the app may.
- **Three causes come back on many screens:** the box and its +, sheets that don't name what they act on, and "Back to normal". Together they are about 30% of the lines. The rest is spread thin: many small wordings, seen once or twice each.
- **Some are mistakes and not a matter of wording.** They stand first.
- **Many lines ask for an explanation beside a button.** Explaining every one would crowd the pages, which is a complaint of its own in "Crowded, empty or untidy layout".
- **"No heading" doesn't always mean that the sheet has none.** Often it has one ("Move", "Check back", "Replace it") that doesn't say what it is about.

## Mistakes

- [ ] Deleting a project with "Delete the notes too" says "Its 50 notes go too", but notes that also stand in another place stay. In the test 34 of 50 went. The sheet counts all of them (`DeletedSection.kt:48`, `LogModel.kt:127`). (Seen 3 times, *bothers*)
- [ ] A finding says ". Nobody else has reported this yet.", with a full stop in front. It happens when there is no reason for the trust in the source (`FindingCards.kt:88`). (Seen 3 times, *bothers*)
- [ ] The word of the command gets into the name of the topic: "Planned Follow", "Following Follow local news", "News and reports about follow." The cause wasn't traced. (Seen about 7 times, *bothers*)
- [ ] In Fine tuning the two gaps between looks show "1.0" and "30.0"; every other number is whole. (Seen once, *bothers*)
- [ ] "Give it a name and a format." stays when the format is filled and only the name is missing (adding a place for posts). (Seen once, *bothers*)

## The box and its +

- [ ] One field does several jobs: "Add, find or ask anything", "Add to Photo book, or ask anything". Before it is sent, nothing says whether the line becomes a note, a task, a question or a search. (Seen about 15 times, *bothers*)
- [ ] The + has no word. Beside or inside the field it adds something new at one time and sends the line at another. With a task, a reminder or a project there is only the +; with a note there is also "Save". (Seen about 18 times, *bothers*)
- [ ] "New note ×", "New task ×", "New reminder ×": it isn't clear whether × takes away the kind, the text or the whole note. (Seen about 11 times, *bothers*)
- [ ] "Answers you get will be kept here." stands above a note, a task or a project that is being written, where it has nothing to do with it. (Seen about 11 times, *bothers*)
- [ ] The kinds "Command" and "Follow" don't say what they do, and the button is called "Go", "Save" or + depending on the kind. (Seen about 9 times, *bothers*)
- [ ] A command gets an answer that doesn't say what happened: "Which one?" doesn't say that it is about deleting; after "resume …" there is only a rule; tasks are listed without saying that they are my tasks. (Seen about 5 times, *bothers*)
- [ ] "I can't think that through right now, but here's what I found." and "Nothing of yours answers this." don't say why, for example that there is no key for the AI. (Seen about 7 times, *bothers*)
- [ ] "Look on the web · about ₹3" doesn't say that this is what a tap will cost. (Seen 3 times, *bothers*)

## Sheets that don't say what they act on

- [ ] The More menu of a note has no title and doesn't name the note, though "Delete" and "Sensitive" are in it. (Seen about 8 times, *bothers*)
- [ ] The More menu of a topic, a project and a card on Today doesn't name it either, though "Stop", "Drop" and "Delete" are in it. (Seen about 7 times, *bothers*)
- [ ] "Move" names neither the task nor that it is about the day. (Seen 3 times, *bothers*)
- [ ] "Check back" doesn't name the note, decision or project, nor which day "In two weeks" is. Afterwards "Check back on 28 December" doesn't say what will happen on that day. (Seen about 7 times, *bothers*)
- [ ] "Replace it" doesn't name the decision that is replaced. (Seen about 4 times, *bothers*)
- [ ] The sheet for filing doesn't name the note it files. (Seen about 4 times, *bothers*)
- [ ] The sheets to choose a topic or a project say only "Topic", or nothing. (Seen about 6 times, *bothers*)
- [ ] The sheet to follow something has only the name as its title. It doesn't say that this sets up a search, when the first results come, or how to stop it. (Seen about 10 times, *bothers*)
- [ ] "Take a break" and "New habit" don't say that they are about a habit, or which one. The day picker for the break doesn't say whether it is for the start or the end. (Seen about 6 times, *bothers*)
- [ ] "Pause" shows only "Until I say" and "Until a date". (Seen 2 times, *bothers*)
- [ ] Adding a place for posts has no title; a saved place looks like a new one. (Seen 2 times, *bothers*)

## Settings

- [ ] "Back to normal" doesn't say what it resets. It resets only the setting above it, and shows only when that one was changed, but it stands loose between two settings. Beside "Pick a folder" it takes the folder away. (Seen about 35 times, *stops you*)
- [ ] The first rows are statements and not names: "No backup yet.", "₹0 of ₹2,000 this month.", "The phone may stop me at night." They don't say what opens. (Seen about 14 times, *bothers*)
- [ ] "Cost at your pace: unknown" on every model: neither what "your pace" is nor what would make it known. (Seen about 7 times, *bothers*)
- [ ] "In use", "A spare", "Use", "Take off spares": what a spare is for, and what "Use" changes, isn't said. (Seen about 6 times, *bothers*)
- [ ] "Alone", "Ask first" and "Off" don't say what will happen. "Set how often and how deep to search" sounds like a setting for how often, but only says whether the app may do it. (Seen 3 times, *bothers*)
- [ ] Amounts of money stand without ₹: 2000, 20. (Seen 2 times, *small*)
- [ ] Fine tuning speaks in words of its own: "the catch-up", "the night's work", "a skipped item returns", "one area". The numbers have no unit beside them. (Seen about 9 times, *bothers*)
- [ ] After a key is saved or tested, "Saved on this phone", "That key wasn't accepted." and "Save a key first." don't name the service, and the next heading is another one. (Seen 4 times, *bothers*)
- [ ] "DeepSeek" stands once as the maker of a model and once as a heading for web search; what Exa is for isn't said. (Seen 3 times, *bothers*)

## Backup, the desktop copy and bringing things in

- [ ] "Bring things in" offers "Choose a file", "FocusAnchor's file", "Google Takeout zip" and "Add many" without a word on what each brings in. "Google Takeout" doesn't say that it is for notes from Keep. (Seen about 11 times, *bothers*)
- [ ] "Repository the copy passes through (owner/name)" is not plain, gives no example, and can be typed into while the switch above it is off. (Seen about 10 times, *bothers*)
- [ ] "Pick a folder", "Back up now", "Download everything" and "Bring back a copy" don't say what comes first or how they differ. (Seen about 5 times, *bothers*)
- [ ] "Bring back a copy" doesn't say on its first page whether it replaces what is there. (Seen 3 times, *bothers*)
- [ ] When a file is refused, the message doesn't name the file or say what kind would do: "I don't know this kind of file. Nothing was changed.", and the one about a damaged copy. (Seen 3 times, *bothers*)
- [ ] "Add many": "One address or name a line", "Look", "1 found" and "1 I couldn't read" don't say what is looked for, which line was meant, or what was followed. "OPML" and "subscriptions.csv" stand there without plain words. (Seen about 10 times, *bothers*)

## Projects, goals and tasks

- [ ] "Put to sleep", "Finish", "Drop" and "Delete" stand under each other in the same look, without a word on how they differ or what can be taken back. (Seen about 10 times, *stops you*)
- [ ] In a project's settings: "Field", "Repository link" and "Add tasks by itself" aren't plain; "Sensitive" and "Goal" don't say what they do. (Seen about 5 times, *stops you*)
- [ ] "Start" and "Change" on the next step don't say that a timer starts, or what is changed. (Seen about 5 times, *bothers*)
- [ ] "Something else" on Today turns the card into "15 minutes", "Low energy" and so on, without saying what they are for. (Seen 2 times, *bothers*)
- [ ] "Make it smaller" opens "Smaller steps" with steps already filled in; nothing says whether they are suggestions, or are added a second time to steps that are there. (Seen about 6 times, *bothers*)
- [ ] "Add a line" asks only for "Where it stands" and doesn't say what is saved, or where. (Seen 3 times, *bothers*)
- [ ] "You wrote: …" under a project's title doesn't say that it is my last note there. (Seen 3 times, *bothers*)
- [ ] A task's card and its timer pair a task with a project's name ("Photo book 2 · 25 minutes left") without saying which is which. (Seen about 4 times, *bothers*)
- [ ] "Let it go" and "Delete" stand among harmless words in the same look. (Seen 3 times, *bothers*)

## Following, findings and opportunities

- [ ] "Not checked yet" doesn't say what will check it, or when. (Seen about 7 times, *bothers*)
- [ ] "What a key adds" doesn't say which key, or that it leads to the keys. (Seen about 6 times, *bothers*)
- [ ] "Where: News, the web" is taken back by the next line: web pages need a search key. (Seen 3 times, *bothers*)
- [ ] "Change" beside "Look now", "Paused" or "Stopped" doesn't say what is changed. (Seen about 6 times, *bothers*)
- [ ] "Not judged yet" and "Less trusted" don't say who judges, or compared with what. (Seen about 4 times, *bothers*)
- [ ] The three ways to sort say little: "Fits best", "Matters most", "Like what I use". "Opened" among the filters is unclear too. (Seen about 4 times, *bothers*)
- [ ] "Nothing matches these filters." doesn't say which filter is to blame. (Seen 4 times, *bothers*)
- [ ] My profile: "Not filled in 14" doesn't say what opens. The age has chips and an empty field without saying that either will do; "Years of work · 5" has no unit, and other fields have no name in their sheet. (Seen about 8 times, *bothers*)
- [ ] "Closes on 1 February" and "Next decision: 27 January" don't say what closes or is decided. (Seen 2 times, *bothers*)

## Small wordings, seen once or twice each

- [ ] "Look for opportunities", "Check back" and "Earlier wording" in a note's More menu are the app's own words. (*bothers*)
- [ ] "Ideas for posts shown unfolded" and "Days before a used subject may come back" don't read like settings. (*bothers*)
- [ ] "More" stands alone under a finding's buttons, and on Today it doesn't say that the other parts are behind it. "Less" on an open task folds it. (*bothers*)
- [ ] "Going again" after a timer goes on. (*bothers*)
- [ ] "That's all that fits. Rest is fine too." doesn't say what fits into what. (*bothers*)
- [ ] "One thing worth a look" on Today doesn't name the thing. (*bothers*)
- [ ] "17 more", "18 more" and "Asleep · 24" don't say what is counted. (*bothers*)
- [ ] "Not counted yet" under "How it's going". (*bothers*)
- [ ] The report for the maker holds an instruction to an AI ("Find the cause at these places, fix it and add a test."). (*bothers*)
- [ ] "Last worked on" says "7 minutes ago" in one row and "Thursday" in the next. (*small*)
- [ ] "Nothing linked yet." and "Nothing from here yet." don't say what would come there. (*bothers*)

## Not settled

- [ ] A typed number outside its range seems to be taken: 9 where 0 to 5 is allowed. By the code it is marked as wrong and not saved. (Seen once, *bothers*)
- [ ] After "Paused", the page doesn't say until when. (Seen 2 times, *bothers*)

## What was taken out

- The made-up data: "Next step for Photo book", "Made-up standing …", "Photo book 6", headings that repeat.
- "(nothing written)": that is the testing tool's own word for something without a name.
- The emulator: the folder "Alarms", the camera, the phone's own sheet for adding a tile.
- Lines that say "nothing explains it" about plain words such as "Start", "Delete", "Save" or "Following" when nothing else was wrong.
- Lines that say that "Back to normal" stands under settings nobody changed: it only shows after a change.
