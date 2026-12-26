# Can't see what is on or chosen

What belongs here: something is on, off, chosen, running or done, and the screen doesn't show it, or shows it too weakly.

## What the review found

Claude read the 373 lines of this group on 26 December 2026 and looked up the main causes in the code, not on a phone. Repeats are now one line each, and false alarms are gone. "Seen" says how many of the testers' lines stand behind an item; the numbers are rough, and one line can stand behind two items. All the original lines are still in `Problems.md`.

- **This group is mostly real,** unlike "Something promised isn't there" and "Tapping does nothing". The app nearly always knows what is chosen; it shows it too weakly or not at all.
- **A few shared pieces cause most of it.** The chip (`parts/Chip.kt`) is used on nearly every screen and stands behind about a third of the lines.
- **Nothing marked isn't always wrong.** Many testers opened a filter while none was set, or looked at a switch that was simply off.
- **A screen reader is often told more than the eye.** Chips and switches say "selected", "on" or "off" there, while the picture hardly shows it.

## Real, confirmed in the code

### The chip

- [ ] A chosen chip differs from the others only by a thin line around it and bolder letters; the fill is the same. Seen on filters, sort orders, the kinds in the box, "Alone", "Ask first" and "Off", and what a topic is followed for. In dark colours it is harder still. (Seen about 80 times, *bothers*)
- [ ] The same look is used for four things: a choice, a switch, a button that opens a sheet, and a plain label. So a chip doesn't say whether it can be on at all: "Filter" beside "Topic", "Best first" under them, "New note ×" beside "Sensitive". (Counted above, *bothers*)
- [ ] "Sensitive" beside the box is a switch drawn as such a chip. It doesn't show whether it is on, or that it is a switch. (Seen about 35 times, *stops you*)
- [ ] The suggested topics on Following are chips too, and a tap opens a plan. Nothing says whether a topic is already followed. (Seen about 7 times, *bothers*)

### Timers

- [ ] A paused timer doesn't say so on its card. "25 minutes left" stays, and only "Pause" turns into "Resume"; the message "Paused" is gone after 6 seconds. (Seen about 25 times, *bothers*)
- [ ] A running timer has no sign that it runs: no word, no seconds, no end time. "0 minutes so far" stays for a whole minute. (Counted above, *bothers*)
- [ ] After "Start" on a task, that task's own card shows nothing of its timer. (Seen about 6 times, *bothers*)

### What is set now isn't marked

- [ ] A task's Project, Day, Move, Deadline, Energy and Repeat open without a mark on what is set now. Length opens empty. (Seen about 18 times, *bothers*)
- [ ] "Move under an area" doesn't mark the area a topic is in. (Seen once, *bothers*)
- [ ] "Let the app decide the order" for the digest is a plain word; it doesn't show whether the app decides now. (Seen 2 times, *bothers*)
- [ ] A calendar opened from a task starts without the day that is set. (Seen 2 times, *bothers*)
- [ ] Bold, Italic, Heading, List and Checkbox look the same whether they are on for the words under the cursor or not. (Seen about 15 times, *bothers*)
- [ ] An open note doesn't say that it is pinned or in the archive. Only the words in its More menu change, to "Unpin" and "Take out of the archive". (Seen about 6 times, *bothers*)
- [ ] In the list of notes a card can say "Pinned" or "Not sure", but not that the note is sensitive, so the filter "Sensitive" seems to do nothing. (Seen 4 times, *bothers*)

### Done, but it doesn't look done

- [ ] On Tasks and on a task's own page, the box in front stays empty after the task is ticked, while the message says "Done: …". On a project's page it does show the tick. (Seen about 6 times, *bothers*)
- [ ] A ticked habit disappears from Today. It can be unticked only by "Undo" in the first seconds, or on Projects under "All habits". (Seen 3 times, *bothers*)
- [ ] For a screen reader every task's box is called "Done: …", also when the task isn't done. (Seen 2 times, *bothers*)

### Looks chosen or ready, but isn't

- [ ] "In two weeks" under Check back is filled blue like a choice already made. It is only the suggested one. (Seen 4 times, *bothers*)
- [ ] When filing a note, the first guess is filled blue, also when the note is filed somewhere else. (Seen 3 times, *bothers*)
- [ ] "Save" and "Replace it" stay bright blue while the field is empty or wrong. (Seen 5 times, *bothers*)

### Small and easy to miss

- [ ] Which model is in use is said only in small grey letters under its name, "In use" or "A spare". (Seen about 7 times, *bothers*)
- [ ] The dots of a habit have two sizes and three colours. Nothing says that the small ones can't be tapped, or what a pale one means. (Seen 2 times, *bothers*)
- [ ] Switches have no word for on and off, and the grey one that is off is easily taken for one that can't be used. "Sensitive" on a topic is a word at the end of the row instead, "On" or "Off", and doesn't look like a switch. (Seen about 15 times, *bothers*)

## To be seen on a phone

- [ ] The "Sensitive" switch in a note's More menu looks off right after it was turned on. By the code it follows the note. (Seen about 7 times, *stops you*)
- [ ] The calendar says "Selected date" and shows no date. (Seen 5 times, *bothers*)
- [ ] While filing a note in several places, the ticks are gone after scrolling. (Seen 3 times, *stops you*)
- [ ] A chip under Next ("An hour", "Low energy") doesn't light up, and the card stays the same. (Seen 4 times, *bothers*)
- [ ] The row "Tell me about deadlines coming up" shows no switch. (Seen 3 times, *stops you*)
- [ ] After "Show less", the choice that was used isn't marked. (Seen 2 times, *bothers*)

## What was taken out

- Filter sheets with nothing marked while no filter was set. A filter that is set puts its value on the chip, such as "Last 7 days", and "Clear filters" appears.
- Switches that were only off, and fields for keys that were only empty. A saved key says "Saved on this phone".
- Marks that are there but were scrolled out of sight.
- What the test left behind: names that come twice, empty picture frames, `(nothing written)`.
- What stands in another group: a typed task that doesn't show its length or repeat ("Something promised isn't there"), and "Back to normal" and other words that don't explain themselves.
