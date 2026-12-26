# Tapping does nothing

What belongs here: a button, row, field or gesture that did nothing when a tester used it.

## What the review found

Claude read the 409 lines of this group on 26 December 2026 and looked up the main causes in the code, not on a phone. Repeats are now one line each, and false alarms are gone. "Seen" says how many of the testers' lines stand behind an item; the numbers are rough, and one line can stand behind two items. All the original lines are still in `Problems.md`.

- **One real fault stands behind the biggest cluster:** the list of waiting questions closes itself.
- **Otherwise it is mostly silence, not dead buttons.** The app refuses something, or opens it out of sight, and says nothing. To the person tapping, that is the same as a dead button.
- **A tester's tap wasn't always a real tap.** It went to the middle of a thing. When that was half behind the bottom box, or under a sheet, something else got the tap. Typing, the keyboard and the pickers for files and photos were unreliable in the emulator.
- **One line alone proves little.** For many buttons called dead, the code shows that they do something, and other testers used the same ones. What was seen several times and has no explanation stands under "To be seen on a phone".

## Real, confirmed in the code

### The waiting questions

- [ ] "99 questions are waiting for a yes" in Settings closes itself whenever the number changes, because the app remembers "open" together with the number (`log/WaitingSection.kt:48`). The number changed by itself during the test. By the code, one answered question closes the list too, so it has to be opened anew for each. (Seen about 20 times, *stops you*)

### Refused without a word

- [ ] A sheet with an empty field: "Add it", "Add goal", "Look", "Rename it" or "Save" does nothing and doesn't say that something is missing. The one for a decision does say it. (Seen about 6 times, *bothers*)
- [ ] A number in Settings that is empty or out of range: "Save" does nothing. The field turns to its error look, and only the small "From 0 to 5" gives the reason. (Seen 4 times, *stops you*)
- [ ] "Get a key at …" and other links: when the phone can't open the page, nothing is said. (Seen 5 times, *stops you*; it failed in the emulator, maybe only there)

### Looks as if it can be tapped

- [ ] The headings of the blocks on Today, such as "Today's digest", take a tap and do nothing with it; only holding them down works. The way to the digest is "Open the digest", further down. (Seen 6 times, *bothers*)
- [ ] The lessons under "What your other projects taught you" are plain words. Only the project's name and "Link to …" under them can be tapped. (Seen 3 times, *bothers*)
- [ ] What was spent, "₹0 of ₹1,500 this month", and the names of the models are plain words, though they look like the rows around them. (Seen 3 times, *bothers*)
- [ ] "Your day" on Today is a heading that doesn't fold, though other headings do. (Seen 3 times, *bothers*)

### Works, but one can't see it

- [ ] A folded row at the bottom of the page opens below the visible part: Habits, Goals, "More", "How to set it up", "How to get one", "The rest is running." Only the little arrow turns; the page doesn't move to show what opened. (Seen about 45 times, *stops you*)
- [ ] "1 more" and "3 more" keep the same words once they are open, so it looks as if the rest is still hidden. (Seen once, *bothers*)
- [ ] While a note is being written, Bold, Italic, Heading, List and Checkbox put only marks into the text (`**`, `[ ]`). How it looks shows after leaving the note's text, and nothing says so. (Seen about 10 times, *bothers*)
- [ ] After + and "Reminder" or "Habit", the grey example ("Call the bank tomorrow at 10:00") looks like typed text. Testers then tapped the + beside it to save it; that only opens the menu again. (Seen about 6 times, *stops you*)
- [ ] The + stays beside "Save" while a note is being written. It looks like a way to send the text, but it opens the menu. (Seen about 6 times, *bothers*)

## To be seen on a phone

- [ ] The box: "Go" does nothing for some commands: "delete project Photo book 3", "wake the podcast plan", "follow small language models", a search such as "find printers". The words stay and nothing is said. (Seen about 20 times, *stops you*)
- [ ] Ticking a task, a smaller step or a habit does nothing. (Seen about 14 times, *stops you*)
- [ ] The buttons on an opened task do nothing: "Start", "Move", "Make it smaller", "Edit", "More", "Delete". (Seen about 14 times, *stops you*)
- [ ] The filter chips "Date", "Topic", "Opened" and "Filter" open nothing. By the code each opens a sheet; Topic and Project are empty when there is nothing to choose. (Seen about 9 times, *bothers*)
- [ ] "More" on a project, a topic, a note, an idea for a post and a finding opens nothing. (Seen about 15 times, *stops you*)
- [ ] "Follow something new" on Following does nothing visible. By the code it opens the box with "follow" already typed. (Seen about 8 times, *stops you*)
- [ ] Topics and areas in the list on Following don't open. (Seen about 5 times, *stops you*)
- [ ] "Older" on a topic brings no more findings, and the newest "Where things stand" doesn't fold. (Seen about 6 times, *bothers*)
- [ ] "What a key adds" on Following doesn't open the keys. (Seen about 4 times, *bothers*)
- [ ] "All tasks" on Today doesn't open the tasks. (Seen about 5 times, *bothers*)
- [ ] "Undo" after removing a photo doesn't bring it back. The same was seen for an added task, for smaller steps and for a deleted answer. (Seen about 7 times, *bothers*)
- [ ] "Make it a goal" and "Make it a topic" in a note's More leave the sheet open. By the code it closes. (Seen 3 times, *bothers*)
- [ ] "Earlier wording" shows nothing. By the code a sheet opens, and says so when there is none. (Seen 3 times, *bothers*)
- [ ] "Low energy" on Next can't be switched off again. (Seen once, *bothers*)
- [ ] Pulling a task to the left doesn't move it to tomorrow. (Seen 3 times, *bothers*)
- [ ] The heading of the first example in the help fills nothing in, and an answer about decisions is one block that leads nowhere. (Seen about 5 times, *bothers*)
- [ ] "Back up now" without a folder does nothing; "Pick a backup folder first." stands further down. (Seen 2 times, *bothers*)

## What was taken out

- "Close sheet": probably the dark area behind a sheet, with the tap landing on the sheet itself. Pulling a sheet down closes it.
- What the emulator couldn't do: typing, the keyboard, two fingers, the pickers for a folder or a photo, coming back to the app.
- Groups of Settings that didn't open once, in one run: other testers opened the same ones.
- A tap on what was already open or chosen: the pressed "Off", the topic in view, a digest without anything in it.
- Words that are only a mark, such as "Less trusted" on a source, and what belongs to other groups: messages over a button are in "Cut off or covered".
