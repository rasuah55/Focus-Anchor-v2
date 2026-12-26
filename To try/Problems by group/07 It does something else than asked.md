# It does something else than asked

What belongs here: something happened after a tap or a typed line, but not what was asked for.

## What the review found

Claude read the 278 lines of this group on 26 December 2026 and looked up the main causes in the code, not on a phone. Repeats are now one line each, and false alarms are gone. "Seen" says how many of the testers' lines stand behind an item; the numbers are rough, and one line can stand behind two items. All the original lines are still in `Problems.md`.

- **This group is mixed:** a few clear mistakes in the code, a larger part where the app works as it was built but not as one expects, and many false alarms from the test itself.
- **Most of the real ones are in the box where one types.** When the box doesn't understand a line, or takes it for something else, it doesn't say so. It simply offers another button.
- **What the box does depends on what is open.** The testers often typed "save this" or "dig deeper" with nothing open that "this" could mean.
- **What looks wrong can be right.** "By Friday" became 1 January 2027, and that was the coming Friday.

## Mistakes, confirmed in the code

- [ ] "follow local news" makes a topic called "Follow local news", which looks for "News and reports about follow local". The words "keep up with" and "track" are taken off the start of a line, but "follow" is not (`core/research/PlanByRules.kt:19`). "Following Follow" comes from the same. (Seen about 5 times, *bothers*)
- [ ] "follow small language models" answers "You already follow Making AI models efficient". The words are matched to a ready-made topic, and the answer names only that one, not what was typed or why. The same can happen with other lines that begin with "follow". (Seen 5 times, *stops you*)
- [ ] In a note, a second tap on Bold or Italic doesn't take the marks away but adds more: `**` becomes `****`, and so on (`core/notes/Markdown.kt:150`). Without selected words, the first tap already leaves empty marks behind. Heading, List and Checkbox do switch back. (Seen about 12 times, *stops you*)

## Works as built, but not as expected

### The box takes a command for something else

- [ ] A command is offered as a note when the thing it names isn't found, or when nothing is open that "this" could mean: "done with call Asha", "file this under balcony garden", "dig deeper", "save this", "next step: …". The only sign is that the button says "Save" and not "Go". (Seen about 20 times, *stops you*)
- [ ] "show less" isn't a command and becomes a note. "This is too much" does bring "Shall I show less?". (Seen about 6 times, *stops you*)
- [ ] When a kind is picked for a line, the app keeps it for every later line that begins with the same two words, commands included. Nothing says so, or how to undo it. (From the code; may be behind some of the lines above, *bothers*)
- [ ] An open project or topic decides where a typed line goes. A note written there is filed under it, and that is said only in the grey hint. (Seen 2 times, *bothers*)
- [ ] A short line with a day or a doing word becomes a task: "call the plumber tomorrow", "Buy milk". Only the small chip says so before it is saved. (Seen 3 times, *bothers*)
- [ ] "start work on Tax papers" starts a timer and says "Started timing Tax papers", which isn't what the words suggest. (Seen 2 times, *bothers*)
- [ ] "what did I miss" gives a row "Open the digest" and not the digest. (Seen 2 times, *bothers*)

### The answer leaves out what counts

- [ ] A habit with "4 times a week" is confirmed as "Added a habit: sketch", without how often. (Seen once, *bothers*)

### A tap leads somewhere else

- [ ] "Nothing urgent. 391 things are waiting for a yes. ›" on Today opens the top of Settings. The questions stand far down that page. (Seen 4 times, *bothers*)
- [ ] "Search in digests" opens the empty box, which says nothing about digests. (Seen 2 times, *stops you*)
- [ ] After a task is deleted on its own page, only "That task is gone." is left, with no way on but the bottom bar. (Seen 2 times, *bothers*)
- [ ] The project's name on an open task opens the list to change the project. Only the grey line with the same name, further down, opens the project itself. (Seen 2 times, *bothers*)
- [ ] "Older" on a topic opens a list of all findings, and the ones just seen stand at its top again. (Seen 2 times, *bothers*)
- [ ] The box itself covers the page it was opened from with an empty screen, "Answers you get will be kept here.", though it says "Add to Photo book, or ask anything". (Seen about 6 times, *bothers*)

### Too general

- [ ] "Make it smaller" suggests the same three steps for every task: "Open what you need for it", "Do the first ten minutes", "Write down what's next". (Seen 2 times, *bothers*)
- [ ] "Make it a task" on a note takes its first line. When the whole note is one long line, the whole note becomes the task. (Seen 3 times, *bothers*)

## To be seen on a phone

- [ ] "Download everything" saves an empty file of 0 B. It happened with two files, at 3:19 and 4:09, while a backup made earlier had 2.08 MB. The code writes the file and removes it when that fails, so the cause isn't known; it may only be the emulator. It matters most here, because it is the copy of everything. (Seen 2 times here and about 5 times in other groups, *stops you*)
- [ ] A time that isn't possible is taken all the same: hour 25 became 02:00, minute 75 became 07. (Seen 4 times, *bothers*)
- [ ] "Don't show this again" leaves the finding on its topic. By the code it should go. (Seen 2 times, *bothers*)
- [ ] A short pull on a task ticks or moves it. By the code it takes two fifths of the width. (Seen 3 times, *bothers*)
- [ ] A task that was ticked, moved to tomorrow or let go stays in the list. (Seen 4 times, *bothers*)
- [ ] A note begun with + and "Note" is saved as a task. (Seen 2 times, *bothers*)
- [ ] A half-typed line is gone after the app was closed and opened. By the code it is kept. (Seen 2 times, *bothers*)
- [ ] The box keeps the words of the last command, and new words are added to them: "back up nosend to my desktop". (Seen 3 times, *bothers*)
- [ ] "Add a task" on a project loses the length: "by Friday 20 min" shows only the day. (Seen 2 times, *bothers*)
- [ ] "Dig deeper" and "Dig into this" open the sheet for filing a note. (Seen 2 times, *stops you*)
- [ ] When a feed isn't found, "I couldn't find a feed there." doesn't name the link, and the typed line is gone. (Seen 4 times, *bothers*)
- [ ] The words typed in "Search the log" don't narrow the list. (Seen 3 times, *bothers*)

## What was taken out

- What needs a key or the internet: "I can't think that through right now", feeds that weren't found.
- What is meant to open another app: a page in Chrome, the camera, the calendar, Android's own settings. Their welcome pages came from the fresh emulator.
- What the made-up data caused: days with "0 things", empty picture frames, projects with the same name, empty lists of opportunities.
- What the tester misread: "by Friday", a range shown for a number that was already at its end, "Ask first" on another row than the one named.
- What stands in another group: raw marks while a note is written ("Tapping does nothing"), a filter that doesn't look set ("Can't see what is on or chosen").
