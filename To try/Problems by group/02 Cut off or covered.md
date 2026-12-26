# Cut off or covered

What belongs here: text or controls cut short, half off the screen, or hidden behind a message, the keyboard or a sheet.

## What the review found

Claude read the 550 lines of this group on 26 December 2026 and checked the main causes in the code, not on a phone. Repeats are now one line each, and false alarms are gone. "Seen" says how many of the testers' lines stand behind an item, roughly for the large ones. All the original lines are still in `Problems.md`.

- **One cause made up a third of the lines:** a message that lies over the page.
- **"Covered" and "can't be reached" were often wrong.** They are what a tester saw on one picture. About 240 lines said that the bottom bar hides something, but nothing lies under it: the list was in the middle of scrolling.
- **How bad a line was rated didn't tell real from false.** False alarms were rated "stops you" too.
- **Many lines didn't mean many faults:** one cause showed up on nearly every screen, most of all in Settings.

## Real

### Messages over the page

The message ("Changed: …", "Undone", "Paused", "Following …") stands over the bottom of the page for 6 seconds. It is one shared piece (`UndoLine` in `parts/Small.kt`), but each of about 20 screens lays it over its own list.

- [ ] In Settings and Fine tuning, the message after a change hides the next setting: its name, its value and its switch or − and +. (Seen about 90 times, *stops you*)
- [ ] On the other screens it hides the last card or row: a finding's headline, a task and its box, a project's Notes and Findings rows, Link and Not this. (Seen about 100 times, *stops you*)
- [ ] Sometimes it hides the very thing that was just changed, so the new state can't be seen: "Use AI", "Ring timers and reminders", the price limit. (Counted above, *bothers*)
- [ ] The last row of a list can't be moved clear of it: the free room at the end of a list is lower than the message. (From the code, *bothers*)
- [ ] On a project, two messages can stand on top of each other ("Started timing …" and "Paused") and hide the lessons and their link. (Seen 2 times, *bothers*)

### Where the page ends

- [ ] Nothing shows where the list stops and the "Add, find or ask anything" box begins: no line, shadow or fade. A half row looks broken, or like the end of the page. On nearly every screen. (Seen about 240 times, *bothers*)

### Sheets

- [ ] The More menu of a note is longer than the screen, about 11 rows. "Delete" is cut in half at the bottom, and nothing shows that the menu scrolls. Also on an idea for a post and on a habit or finding. (Seen about 23 times, *bothers*)
- [ ] The list of topics to choose from (28) is cut in the middle of its last row, and nothing shows that there is more. (Seen 7 times, *bothers*)
- [ ] "Another place, or several": nothing shows whether the list of places goes on, and no Done is in sight. (Seen once, *bothers*)

### Words cut short

- [ ] What is to be followed is cut in the middle of a word, without dots: "Write down what the printer charged. Com", "Check the gold price before the meetin". The code cuts such names after 40 letters (`PlanByRules.kt:135`). It can't be opened or changed there. (Seen 3 times, *stops you*)
- [ ] The field for the desktop copy cuts its own name: "Repository the copy passes through (owner/". The part that says what to type is missing. (Seen 2 times, *bothers*)
- [ ] The examples under "what can you say" are cut in the middle of a word: "Compared two printers, the cheaper one is f". (Seen once, *bothers*)
- [ ] "You wrote: …" on a project and in the digest ends in dots, and nothing there leads to the whole note. (Seen 4 times, *bothers*)
- [ ] The description of the topic "New apps" is cut, and "in October" stands at the far right of the same line, so the two read as one broken sentence. (Seen 2 times, *bothers*)
- [ ] "I'll look for" stands at the top of the sheet with nothing after it when there is nothing to list (`PlanSheet.kt:75`). (Seen 2 times, *bothers*)

## Likely real, to be seen on a phone

### The keyboard

- [ ] While typing under "Say what to change" for a topic, "Save changes" and "Not now" are hidden behind the keyboard. (Seen 3 times, *bothers*)
- [ ] While typing in "Search the log", only half a line of the log is left, so the results can't be read. (Seen 3 times, *stops you*)
- [ ] When typing a number in Fine tuning, the lower part of the sheet is covered and the typed number can't be seen. (Seen once, *bothers*)
- [ ] When typing the minutes of a time in the first start, no number keys can be seen. (Seen once, *bothers*)
- [ ] While typing in the box, the page behind it is gone and nearly all is blank: "Answers you get will be kept here." In Settings, on a project and when adding something. (Seen 3 times, *bothers*)
- [ ] After +, the keyboard stays up and leaves little room: the ways to add are pushed up or out of sight, and a note's own field is cut in half. (Seen 5 times, *bothers*)

### Other

- [ ] The help list "what can you say" fills the screen, no Go can be seen, and a tapped example isn't put into the box. (Seen 3 times, *stops you*)
- [ ] On Today of a new phone, the headline of a finding runs behind "Follow" or "Question" and can't be read to its end. (Seen 3 times, *bothers*)
- [ ] With letters at 150%, only one and a half notes fit between the filters and the box. (Seen once, *small*)
- [ ] With letters at 150%, the next step under "Your day" is cut: "Next: Apply for Fellowship for". (Seen once, *bothers*)
- [ ] "A habit needs a name." appears at the bottom of Projects, far from the field it is about. (Seen once, *small*)
- [ ] "Take a break" doesn't say which habit it is for; the name is behind the sheet. (Seen once, *bothers*)

## Not settled

The testers say this; the code doesn't bear it out. Only a phone can tell.

- [ ] Settings can't be scrolled to its end: the diary and "Recently deleted" stay out of reach. (Seen 3 times, *stops you*)
- [ ] The keys can't be scrolled past Exa or Tavily to Brave, GitHub, Mail and the desktop passphrase. (Seen 2 times, *bothers*)
- [ ] "Ready to follow" opens, but only its first row can be reached. (Seen once, *bothers*)
- [ ] The More menu, the Filter sheet and the last card of an older digest can't be scrolled to their end. (Seen 4 times, *bothers*)
- [ ] The first finding of an older digest shows only the last word of its headline, "opens". It may only have been scrolled. (Seen 2 times, *stops you*)

## What was taken out

- About 240 lines about things "behind" the bottom bar, now the one item under "Where the page ends".
- About 20 lines about rows cut at the top edge: the page was scrolled.
- About 10 lines about closed cards that end in dots after 3 lines, which is meant: a tap opens them.
- A few about a sheet or menu that covers the page under it, which is meant too.
- 5 about the emulator's own screens, and one about its folder path.
- 3 about the Habits row that does nothing when tapped: now under "Tapping does nothing".
