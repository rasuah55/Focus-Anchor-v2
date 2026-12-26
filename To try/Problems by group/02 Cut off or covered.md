# Cut off or covered

550 lines, repeats included. What belongs here: text or controls cut short, ending in dots, half off the screen, or hidden behind the bottom bar, the keyboard, a card or a message.

## What the review found

Claude read all the lines on 26 December 2026 and checked the main causes in the code, not on a phone. The lines are now sorted by cause. None was removed or changed, and repeats are still here. Which part a line belongs to was partly decided by script, so a few may stand in the wrong one.

- **Two causes make up most of the group:** messages that lie over the page (a real fault), and lists seen in the middle of scrolling (mostly a false alarm).
- **"Covered", "hidden behind" and "can't be reached" are what a tester saw on one picture**, not what the app does. How bad a line is rated doesn't tell the two apart: false alarms are rated "stops you" too.
- **Many lines doesn't mean many faults.** One cause shows up on nearly every screen, most of all in Settings, where the lists are longest.
- Lines that name both a message and the bar stand under the message.

| Part | Lines | Stops you |
| --- | --- | --- |
| A message lies over the page | 192 | 9 |
| Where the list meets the bottom bar | 234 | 11 |
| Said to be unreachable even by scrolling | 7 | 1 |
| The bottom of a sheet, mostly "Delete" in More | 33 | 0 |
| The keyboard takes the room | 17 | 1 |
| Words shortened | 18 | 1 |
| Cut at the top edge | 20 | 1 |
| Single ones, each with a cause of its own | 21 | 5 |
| Fits another group better | 3 | 1 |
| Not the app | 5 | 0 |

## A message lies over the page (192)

**A real fault.** After a change, a message ("Changed: …", "Undone", "Paused", "Following …") lies over the bottom of the page for 6 seconds. It hides whatever is there: the next setting's name, value and switch, a card's text, sometimes the very switch that was just changed. The message itself is one shared piece (`UndoLine` in `parts/Small.kt`), but each of about 20 screens lays it over its own list. A list leaves 24 dp free at its end, less than the message is high, so its last row can't be moved clear of it. On a project two messages can stand on top of each other.

### settings: all settings, health and the log; start at the top (22)

- [ ] The undo toast sits directly on top of the 'Models to try when that one fails' row and the area below it, so the spares area behind it cannot be seen or reached while the notice shows. *At: Changed: Use AI.* (Hard to see, stops you)
- [ ] The 'Undo' for 'Changed: Show more or less of a topic' is covered right where the next permission row sits, so I can only remove the change by tapping a tiny link in a toast; the toast also hides the 'Pause topics' options and the next row's label. *At: 'Changed: Show more or less of a topic' toast above 'for one'.* (Hard to see, stops you)
- [ ] The 'Changed: Model' notice floats over the model list and covers the name and cost line of the third model, so I cannot read which model it is or what its cost shows. *At: 'Changed: Model' toast over the 'deepseek/…' model row.* (Hard to see, bothers)
- [ ] The 'Changed: Models to try when that one fails' notice floats over the model list and cuts off the third model's name, its cost line and partly its action words, so I cannot read what changed or which model the Undo applies to. *At: notice 'Changed: Models to try when that one fails' with Undo.* (Hard to see, bothers)
- [ ] After using a spare and taking one off, the third model's 'Use' and 'Take off spares' words are half hidden behind the notice and the bottom input bar, so I cannot read or tap them. *At: deepseek/deepseek-v4.1-flash-1017 row, 'Use' / 'Take off spares'.* (Hard to see, bothers)
- [ ] The notice covers the switch's label and the switch itself, leaving only a sliver of the label and the toggle visible; I cannot read what I am switching off or on. *At: 'Changed: Models to try when that one fails' notice over the 'Use AI' switch.* (Hard to see, bothers)
- [ ] The 'Undo' notice after switching Use AI off sits on top of the Use AI row, covering the top of its label and the upper half of the switch, so I cannot read the switch label or see whether the switch is now on or off. *At: 'Changed: Use AI' notice over 'Use AI' switch.* (Hard to see, bothers)
- [ ] The notice 'Changed: Models to try when that one fails' floats over the list under the same heading, hiding the spare model's entry and its action, so after the change I cannot see what is on the list now or tap the empty row to edit it. *At: 'Models to try when that one fails' / 'Changed: Models to try when that one fails'.* (Hard to see, bothers)
- [ ] The toast 'Changed: Use AI' and its Undo float over the 'Models to try when that one fails' heading, cutting the tops off its letters so the next section's title can barely be read. *At: Changed: Use AI / Models to try when that one fails.* (Hard to see, bothers)
- [ ] The 'Changed: How long before that the night's work starts, in minutes' toast covers the value and −/+ controls of the next setting 'Items on the catch-up before the one-line-per-topic list', so I cannot read or change it while the toast is showing. *At: How often one item may return / Items on the catch-up before the one-line-per-topic list.* (Hard to see, bothers)
- [ ] The 'Changed: …' confirmation toast sits over the controls of the settings below and hides the value and −/+ of 'How often one item may return' and most of the label of the catch-up setting, so I cannot read or change them while it shows. *At: toast 'Changed: How far back skipped items can return from, in days' over the 'How often one item may return' block.* (Hard to see, bothers)
- [ ] The 'Undone' toast sits over the controls of the catch-up setting, hiding the 8 and most of its row, so I cannot read or continue adjusting that setting while the message shows. *At: toast 'Undone' over 'Items on the catch-up before the one-line-per-topic list'.* (Hard to see, bothers)
- [ ] The last setting's label is cut off mid-word and its number and −/+ controls are hidden behind the 'Undone' toast and the floating bar, so the setting cannot be read as a whole or changed. *At: 'Items on the catch-up before the one-line-per-topic list' at the bottom.* (Hard to see, bothers)
- [ ] The 'Changed' message covers the 'Things waiting for a yes shown at once' row and most of the next label, so I cannot read or change those settings while it shows. *At: Toast 'Changed: Most of the top items one area may take' over 'Things waiting for a yes shown at once' and 'Days until an unanswered question fades'.* (Hard to see, bothers)
- [ ] The 'Changed' toast covers the whole label and value of the next setting, leaving only its '−', '14' and '+' visible below the toast, so I cannot tell which setting those controls change. *At: toast 'Changed: Most of the top items one area may take' over 'Days until an unanswered question fades'.* (Hard to see, bothers)
- [ ] The 'Days until an unanswered question fades' label is cut off mid-line under the 'Undone' toast and the bottom bar, and its value and controls are not visible, so the last setting cannot be read or changed. *At: Days until an unanswered question fades.* (Hard to see, bothers)
- [ ] A change notification bar sits over the lower part of the settings list and hides the choices for the last rule, so I cannot see or tap which answer is selected for "Write decisions and next steps from my notes". *At: "Changed: Show more or less of a topic" bar over the last Alone / Ask first / Off row.* (Hard to see, bothers)
- [ ] The 'Changed: Set how often and how deep to search' bar covers the choices of the next rule, so I cannot see which answer is selected for 'Write decisions and next steps from my notes' or tap the upper part of its buttons. *At: Changed: Set how often and how deep to search bar over 'Write decisions and next steps from my notes' choices.* (Hard to see, bothers)
- [ ] The change card 'Changed: A skipped item returns this many days before its deadline' with Undo sits over the row for 'Days until an unanswered question fades', hiding its number and −/+ controls, so that setting cannot be read or changed while the card is up. *At: Change card above the ask bar, over 'Days until an unanswered question fades'.* (Hard to see, bothers)
- [ ] The row 'Days between checks on what a sleeping project relies on' has its value 30 and its −/+ buttons covered by the 'Changed: Most of the top items one area may take' card, so this setting cannot be read or changed while the card is up. *At: Changed: Most of the top items one area may take card over the 30 row.* (Hard to see, bothers)
- [ ] The Undone card sits over the row 'Days between checks on what a sleeping project relies on', hiding its value and −/+ controls, so that setting cannot be read or changed while the card is up. *At: Undone card over 'Days between checks on what a sleeping project relies on'.* (Hard to see, bothers)
- [ ] The rules for 'Write decisions and next steps from my notes' and the rows below it are hidden under the change bar, and the list ends at the ask bar with no end or heading for this group; the handbook's fine tuning, profile, what it thinks I like, report, diary, recently deleted and Phone are still unreachable. *At: bottom of 'What it may do alone' group above 'Add, find or ask anything'.* (Hard to see, small)

### settings-alone: what the app may do without asking (19)

- [ ] The notice 'Changed: Pause topics with no news or no interest' floats over the 'Add a task when a deadline or an opportunity calls for one' and 'Write decisions and next steps from my notes' choices, hiding their labels and cutting the 'Alone, Ask first, Off' chips in half. *At: notice 'Changed: Pause topics with no news or no interest' over the rows below it.* (Hard to see, stops you)
- [ ] The last two setting rows use the same outlined chip to mean chosen, but the row 'Add a task when a deadline or an opportunity calls for one' is partly covered by the notice and the row below shows 'Write decisions and next steps from my notes' only as a fragment of its chips, so neither setting can be read or changed fully. *At: rows 'Add a task when a deadline or an opportunity calls for one' and 'Write decisions and next steps from my notes'.* (Hard to see, stops you)
- [ ] The notice 'Changed: Show more or less of a topic' sits over the list and covers the bottom of the 'Backup and desktop' row, so that row's chevron and words are partly hidden and harder to tap or read until the notice goes away. *At: notice 'Changed: Show more or less of a topic' with 'Undo', over 'Backup and desktop'.* (Hard to see, bothers)
- [ ] The notice 'Changed: Model' sits over the falling-back models and hides most of that list; only one chip, 'deepseek/deepseek-v4.1-flash-1017', is partly visible under it, so I cannot see or tap the rest of the fallback models until the notice goes away. *At: 'Changed: Model' notice over 'Models to try when that one fails'.* (Hard to see, bothers)
- [ ] The chip for the model I just toggled under the fallback list is filled with the same pale white as the notice behind it, and the notice sits directly on top of it, so the chip looks like part of the notice and its outline is lost. I cannot tell where the notice ends and the chip begins. *At: 'deepseek/deepseek-v4.1-flash-1017' chip under 'Models to try when that one fails', directly under the 'Changed: Models to try when that one fails' notice.* (Hard to see, bothers)
- [ ] The line 'Ask before one thing costs more than this, in rupees' has its bottom cut off and the notice covers its value and the '−' control, so I cannot read the amount or the choices. *At: 'Ask before one thing costs more than this, in rupees' with '−' under it.* (Hard to see, bothers)
- [ ] After saving the new price limit of 250, no value is shown anywhere under 'Ask before one thing costs more than this, in rupees'; the notice covers that area and the heading itself has its bottom cut off, so I cannot confirm what limit was stored or tap the minus control. *At: 'Ask before one thing costs more than this, in rupees' with the notice 'Changed: Ask before one thing costs more than this, in rupees' over it.* (Hard to see, bothers)
- [ ] The notice sits directly over the price-limit setting and its '−' control, hiding the amount and the control until the notice goes away, and pressing Undo leaves no mark showing whether the value returned. *At: Notice 'Changed: Ask before one thing costs more than this, in rupees' over the 'Ask before one thing…' row.* (Hard to see, bothers)
- [ ] With the price-limit notice covering the row, the words 'Ask before one thing costs more than this, in rupees' run under the notice and their lower part is cut off, so the setting's label is partly unreadable. *At: 'Ask before one thing costs more than this, in rupees'.* (Hard to see, bothers)
- [ ] The 'Changed: How long before that the night's work starts, in minutes' notice sits right over the 'Items on the catch-up before the one-line-per-topic list' setting, hiding its number and both its '−' and '+' controls, so I cannot see or change that value while the notice is up. *At: notice 'Changed: How long before that the night's work starts, in minutes' over 'Items on the catch-up before the one-line-per-topic list'.* (Hard to see, bothers)
- [ ] The 'Changed: Let quiet projects fall asleep' notice lies over the next setting's 'Alone', 'Ask first' and 'Off' buttons, clipping their top edges and hiding the setting's label, so the buttons cannot be confidently read or tapped without scrolling. *At: Notice 'Changed: Let quiet projects fall asleep' above the 'Alone / Ask first / Off' row.* (Hard to see, bothers)
- [ ] The last setting's label 'Pause topics with no news or no interest' is cut off by the 'Changed: File notes' notice and the floating bar, with no Alone/Ask first/Off choices visible at all, so this setting cannot be seen or changed. *At: 'Pause topics with no news or no interest' / 'Changed: File notes' notice.* (Hard to see, bothers)
- [ ] The 'Changed: File notes' notice sits over the bottom of the 'Let quiet projects fall asleep' row and over the next setting label, so what is stored versus what is covered cannot be told apart. *At: 'Changed: File notes' notice.* (Hard to see, bothers)
- [ ] The notice 'Changed: Set how often and how deep to search' covers the setting 'Let quiet projects fall asleep' and the 'Back to normal' link beneath it, so the text is cut off and the link is only partly visible behind the notice. *At: 'Changed: Set how often and how deep to search' notice over 'Let quiet projects fall asleep'.* (Hard to see, bothers)
- [ ] Tapping 'Alone' under 'Pause topics with no news or no interest' adds the notice 'Changed: Pause topics with no news or no interest', but the notice covers the rows beneath it while the chosen chip is outlined only above the notice, so it is hard to confirm which setting the notice refers to and which rows are hidden. *At: 'Alone' chip under 'Pause topics with no news or no interest' and the notice that appears.* (Unclear, bothers)
- [ ] The notice 'Changed: Models to try when that one fails' floats over the expanded list and covers the 'My profile' row, leaving little indication of what lies below it, so the profile row is hard to reach or read. *At: 'My profile' row under the notice 'Changed: Models to try when that one fails'.* (Hard to see, bothers)
- [ ] The notice 'Changed: Models to try when that one fails' covers the 'Phone' row, so its name and chevron cannot be seen and it cannot be tapped. *At: Changed: Models to try when that one fails.* (Hard to see, bothers)
- [ ] The 'Changed: Model' notice sits over the deepseek spare row and hides its 'A spare' line and both its 'Use' and 'Take off spares' actions, so I cannot see that model's state or use it until the notice goes. *At: 'Changed: Model' notice over the deepseek/deepseek-v4.1-flash-1017 row.* (Hard to see, bothers)
- [ ] The 'Changed: Model' notice covers the 'A spare' line and action links of the qwen/qwen4-35b-a3b row, so I cannot read its status or tap its buttons while the notice is shown. *At: qwen/qwen4-35b-a3b row under Changed: Model.* (Hard to see, small)

### topic: one topic I follow (14)

- [ ] The digging message sits in the flow while the 'Started digging into economy' bar floats over the bottom of the third card, hiding its title and text; the bar also stays over the list with no visible dismiss and covers whatever scrolls under it. *At: 'Started digging into economy … Undo' bar over the third finding card.* (Hard to see, bothers)
- [ ] The new 'Moved The world economy under Energy' bar sits on top of the second finding's footer and the third card, hiding the rest of the card and the third finding's headline, so I can't read or open them while the bar is up. *At: 'Moved The world economy under Energy' bar with 'Undo' over the cards.* (Hard to see, bothers)
- [ ] The 'Undone' bar covers the third finding's headline, which shows only a clipped fragment ('...gold'), so that card can't be read while the bar is up. *At: the 'Undone' bar and the third card.* (Hard to see, bothers)
- [ ] The 'Saved as a note' bar sits directly over the 'What it looks for' section and hides the chip under it, leaving only a sliver of the word 'economies', so I cannot read the rest of the section. *At: Saved “India's central bank bought more gold” as a note bar over 'What it looks for'.* (Hard to see, bothers)
- [ ] The 'Started digging into India's central bank bought more gold' bar and its Undo sit over the page and cover a chip below; only the word 'economies' peeks out, so I cannot see or read the rest of that section. *At: 'Started digging into…' bar with 'Undo'.* (Hard to see, bothers)
- [ ] The 'Paused The world economy' confirmation with 'Undo' is drawn over the finding list and covers the third card's headline and text, so that card cannot be read while the message is showing. *At: 'Paused The world economy' / 'Undo' strip over the third finding card.* (Hard to see, bothers)
- [ ] The 'Following The world economy again' confirmation with Undo sits over the third finding card and hides its headline and text, so the card cannot be read while the message is showing. *At: 'Following The world economy again · Undo' over the third card.* (Hard to see, bothers)
- [ ] The confirmation 'Changed The world economy' with 'Undo' is drawn over the third finding card and cuts off its headline ('gold') and text, so the card cannot be read while the message is showing. *At: 'Changed The world economy' toast above the third card.* (Hard to see, bothers)
- [ ] The 'Started digging into India's central bank bought more gold' confirmation sits over the third 'Already found' row, hiding that row and covering the end of the list, so it cannot be read while the message shows. *At: 'Started digging into India's central bank bought more gold' bar over 'Already found'.* (Hard to see, bothers)
- [ ] The 'More' link under the expanded card is cut off and covered by the 'Started digging into…' message and the composer, so its text is barely visible and it cannot be reliably tapped. *At: More (partly visible under 'Open the page').* (Hard to see, bothers)
- [ ] The message 'Started digging into India's central bank bought more gold' repeats the card and sits over the next 'Already found' row and the 'More' link, so the content underneath cannot be read while it shows. *At: Started digging into India's central bank bought more gold.* (Hard to see, bothers)
- [ ] The still-open 'Started digging into India's central bank bought more gold' confirmation and the composer cover the bottom of the expanded card, so the 'Already found' rows and the card's 'More' link only peek out from under them and cannot be reliably read or tapped. *At: bottom of the expanded card, 'Already found' rows 8–9 under 'Add to The world economy, or ask anything'.* (Hard to see, bothers)
- [ ] The 'Undone' bar sits on top of the second card's footer area, covering the space where the card's remaining lines would show. *At: the 'Undone' bar over the second and third cards.* (Hard to see, small)
- [ ] The 'Undone' message sits directly over the third finding card and hides its headline and first lines, so that card cannot be read while the message is showing. The bare word 'Undone' also does not say what was undone or to which topic. *At: 'Undone' overlay over the third card.* (Hard to see, small)

### goal: one goal (12)

- [ ] The 'You got there. Keep it on the list, or put it away?' prompt shows only the top of one blue control under the text; its label and the second choice are covered by the 'Done: Step 2' card, so I cannot read or answer the question. *At: You got there. Keep it on the list, or put it away? (blue control under the text, covered by 'Done: Step 2').* (Hard to see, stops you)
- [ ] The 'Put Balcony garden under Grow the herbs' confirmation covers the milestone list: the second milestone and its box are hidden behind the card, so I cannot see that Step 2 is ticked or tick it. *At: Put Balcony garden under Grow the herbs / Step 2 area.* (Hard to see, bothers)
- [ ] 'Put something under it' is cut to only the tops of its letters by the 'Changed a goal' card, so it cannot be read or trusted to tap. *At: partly hidden 'Put something under it' above the 'Changed a goal' card.* (Hard to see, bothers)
- [ ] The 'Going again' strip lies across the task list, cutting the last visible row ('Choose the book list From Tuesday')'s divider and the row below into the floating 'Add, find or ask anything' bar; the content behind it is unreadable and nothing shows the strip can be closed. *At: 'Going again' strip over the 'Soon' list.* (Hard to see, bothers)
- [ ] The 'Going again' strip covers the bottom of the 'Choose the book list From Tuesday' row and cuts off the next row entirely, with no close control, so the rows behind it cannot be read or tapped. *At: 'Going again' strip / 'Choose the book list From Tuesday' row.* (Hard to see, bothers)
- [ ] The sixth 'Soon' row ('Choose the book list From Thursday', 25 min) is completely covered by the 'Paused' strip with its Undo control, so that task cannot be read or checked off. *At: 'Paused' / 'Undo' strip over the bottom of the Soon list.* (Hard to see, bothers)
- [ ] After tapping Link the confirmation strip sits over the bottom link card's 'Link' and 'Not this' controls and the floating 'Add, find or ask anything' bar below, leaving no clear way to continue to the last item's actions. *At: 'Linked a finding to Photo book 2' strip over the last 'Photo book' card.* (Hard to see, bothers)
- [ ] A 'Linked a finding to Photo book 2' confirmation strip sits over the last link card's section and covers the floating 'Add, find or ask anything' bar's upper edge, leaving the last item's controls unclear and the screen crowded. *At: 'Linked a finding to Photo book 2' strip at the bottom over the 'Balcony garden' card.* (Hard to see, bothers)
- [ ] Tapping Undo on the 'Linked a finding to Balcony garden' strip should tell me what was undone, but the strip is covering the controls of the last 'Balcony garden' item, whose 'Link' and 'Not this' are hidden behind the strip and the 'Add, find or ask anything' bar. *At: 'Linked a finding to Balcony garden' strip over the last 'Balcony garden' item.* (Hard to see, bothers)
- [ ] The last 'Balcony garden' item has no Link or Not this controls visible: its paragraph ends straight at the 'Undone' strip, so I cannot tell whether that item can be accepted or rejected at all or whether its controls are hidden underneath. *At: Last 'Balcony garden' card, 'Central banks bought 58 tonnes of gold…'.* (Hard to see, bothers)
- [ ] The 'Paused' confirmation strip covers the third card just below its headline, hiding its body and any controls, so I cannot see that card's full content or act on it until the strip goes away. *At: 'Paused' strip with 'Undo' over the 'Balcony garden' card.* (Hard to see, bothers)
- [ ] The 'Going again' strip covers the third link card just below its headline, hiding its body and any 'Link' or 'Not this' controls, so that card cannot be read or acted on. *At: 'Going again' strip over the third card 'Balcony garden'.* (Hard to see, bothers)

### settings-money: what the AI cost and its limit (11)

- [ ] The 'Changed: Model' notice appears not after the change but still sits over the third model, so it covers the deepseek name and cuts off its 'Cost at your pace' line; the owner can't read the last spare. *At: 'Changed: Model' notice above deepseek/deepseek-v4.1-flash-1017.* (Hard to see, bothers)
- [ ] The change notice still floats over the spare model qwen/qwen4-35b-a3b and hides its name and 'A spare' line, so the owner can't see the model it belongs to while reading 'Changed: Most the app may cost in a month, in rupees'. *At: notice 'Changed: Most the app may cost in a month, in rupees' over the second model row.* (Hard to see, bothers)
- [ ] The change notice 'Changed: Show more or less of a topic' sits over the list and hides the whole 'Alone / Ask first / Off' row for 'Add a task when a deadline or an opportunity calls for one', leaving only the tail of its text visible, so the owner cannot see or change that setting while the notice is up. *At: 'Changed: Show more or less of a topic' notice over 'Add a task when a deadline or an opportunity calls for one'.* (Hard to see, bothers)
- [ ] The notice 'Changed: File notes' floats over the last row so the label 'Pause topics with no news or no interest' is cut through the middle and its 'Alone / Ask first / Off' choices are hidden behind the notice. *At: 'Changed: File notes' over 'Pause topics with no news or no interest'.* (Hard to see, bothers)
- [ ] The notice 'Changed: Models to try when that one fails' sits over the model list and hides the 'Cost at your pace' line of qwen/qwen4-35b-a3b, so the owner cannot see that model's cost line while the notice is up. *At: 'Changed: Models to try when that one fails' notice over the Model list.* (Hard to see, bothers)
- [ ] The word 'Changed: Models to try when that one fails' floats over the second model and hides its 'A spare' line and 'Take off spares' control, so the owner cannot read or open that model's actions while the notice is up. *At: Changed: Models to try when that one fails over deepseek/deepseek-v4.1-flash-1017.* (Hard to see, bothers)
- [ ] Tapping the 'Use AI' switch did produce the notice 'Changed: Use AI', but the switch's knob appears half-covered by the floating bar and the switch's edge is cut off, so its on/off state cannot be seen. *At: 'Use AI' switch at bottom right.* (Hard to see, bothers)
- [ ] The 'Use AI' switch is almost entirely hidden behind the 'Changed: Use AI' notice; only a sliver of its edge shows, so its on/off state can't be seen. *At: the switch above the 'Changed: Use AI' notice.* (Hard to see, bothers)
- [ ] A notice about a refused question covers the log area below the search field, hiding the filter chips and the results there, so I cannot see or use what is underneath. *At: Said no: Add “Write down what the printer charged” as a task?.* (Hard to see, bothers)
- [ ] A notice 'Added a task: Ask the shop about delivery to the house' sits over the log and hides the 'Touches your choice of Printly' line and the 'Undo all' link behind it, so I cannot read or reach that entry's undo until the notice goes away. *At: The floating notice 'Added a task: Ask the shop about delivery to the house' over 'Linked 49 findings'.* (Hard to see, bothers)
- [ ] The 'Undo' notice 'Changed: Use AI' covers the 'Models to try when that one fails' section, leaving only a clipped blue letter visible, so I cannot see or use the spares list beneath the notice. *At: 'Models to try when that one fails' under the 'Changed: Use AI' notice.* (Hard to see, bothers)

### settings-digest: when the digest is ready, notifications (11)

- [ ] The "Changed: Quiet from" card sits over the "Phone" row below "Backup and desktop", covering most of its label so the row can be neither read nor tapped. *At: "Changed: Quiet from" card over the "Phone" row.* (Hard to see, stops you)
- [ ] The "Quiet from" 22:00 and "Quiet until" 08:00 times sit at the bottom of the open card, but the "Quiet until" row is cut off by the undo message card that covers it, so I cannot see or reach the end time. *At: "Quiet until" and the "Changed: Tell me when the digest is ready" card.* (Hard to see, bothers)
- [ ] The row for the digest time now shows 08:30 in blue while the "Changed: When the digest is ready" card still floats over "Quiet from 22:00", hiding anything under it and leaving the quiet-hours row partly covered by a message about a different setting. *At: "Changed: When the digest is ready" Undo card over "Quiet from 22:00".* (Hard to see, bothers)
- [ ] The undo card at the bottom of the open card sits directly under the "Ring timers and reminders" row and covers the "Quiet from" row, so the quiet-hours time is hidden and cannot be seen or reached. *At: "Ring timers and reminders" / "Changed: Tell me about big news" card over "Quiet from".* (Hard to see, bothers)
- [ ] The undo card for "Changed: Ring timers and reminders" stays in place after the change and sits over the area right under the row, leaving no visible quiet-hours setting at all; it also looks like part of the row above it. *At: "Changed: Ring timers and reminders" card with "Undo".* (Hard to see, bothers)
- [ ] The undo card for "Changed: Tell me about deadlines coming up" sits over the next row, "Ring timers and reminders", hiding its label and leaving only the edge of its switch visible, so that switch cannot be read or used. *At: "Changed: Tell me about deadlines coming up" / Undo card over the "Ring timers and reminders" row.* (Hard to see, bothers)
- [ ] The floating "Changed: File notes" card sits over the next permission row, covering its label and choice pills so that row cannot be read or used. *At: "Changed: File notes" card above the partially visible "Alone / Ask first / Off" pills.* (Hard to see, bothers)
- [ ] The "Changed: Write decisions and next steps from my notes" card appears in place of that row's own controls, covering them, so the row's state and options are hidden and unusable. *At: Changed: Write decisions and next steps from my notes.* (Doesn't work, bothers)
- [ ] After turning on “Ring timers and reminders,” the change notice and its line of text cover the row, so the switch and its label cannot be seen to confirm the new state. *At: The “Changed: Ring timers and reminders” notice over the Ring timers and reminders row.* (Hard to see, bothers)
- [ ] The change notice lands right on top of the ring-timers row and its switch, so I cannot see that the setting was turned on or reach the control that was just changed. *At: “Changed: Ring timers and reminders” notice over “Ring timers and reminders”.* (Hard to see, bothers)
- [ ] The change notice “Changed: When the digest is ready” with its Undo hides the bottom part of the “Tell me about big news” row, covering that row's “Back to normal” link and any switch under it, so the setting there cannot be read or reached. *At: “Changed: When the digest is ready” notice over “Tell me about big news”.* (Hard to see, bothers)

### fine-tuning: the finer settings (11)

- [ ] The “Changed: Things waiting for a yes shown at once” bar sits right across the next setting, cutting off “Times a task is put off before the app offers help” so its controls cannot be seen or used while the bar is shown. *At: Changed: Things waiting for a yes shown at once / Undo bar.* (Hard to see, stops you)
- [ ] The “Undone” bar sits across the “Notes on one side branch before the app offers to split it off” setting, hiding the end of its label and almost all of its value and controls; only “20” peeks out below, so I cannot read or adjust it while the bar is shown. *At: “Undone” bar over “Notes on one side branch before the app offers to split it off”.* (Hard to see, stops you)
- [ ] The Undo line covers the heading for the big-news notifications setting and its value; only “2” is visible, so the setting is unreadable and its controls partly hidden. *At: “Changed: How often one item may return” toast over “Most big-news notifications in a day”.* (Hard to see, bothers)
- [ ] The Undo line sits over the next setting, covering its label and partly hiding the 9 and its minus and plus, so that setting cannot be read or adjusted until the line goes away. *At: “Changed: Items on the catch-up before the one-line-per-topic list” line over the row below “Back to normal”.* (Hard to see, bothers)
- [ ] The label “Items on the catch-up before the one-line-per-topic list” is almost fully covered by the Undo line and the floating bar; only the final word “list” is readable, so the setting cannot be identified or its controls found. *At: Items on the catch-up before the one-line-per-topic list, behind the Changed/Undo line and the Add, find or ask anything bar.* (Hard to see, bothers)
- [ ] The “Undo” line says “Changed: How far back skipped items can return from, in days” but covers the heading “Items on the catch-up before the one-line-per-topic list” so only the last word “list” is visible; that setting cannot be read or changed while the line shows. *At: Changed: How far back skipped items can return from, in days / Undo line over the catch-up heading.* (Hard to see, bothers)
- [ ] The “Undo” line covers the label of the next setting, so only its value “5” and minus and plus are visible. I cannot tell which setting I am adjusting while the line is there. *At: The “Changed: Most of the top items one area may take” line over the row showing “− 5 +”.* (Hard to see, bothers)
- [ ] The “Undone” confirmation covers the label of the next setting, leaving only the top of “Things waiting for a yes shown at once” visible above the floating bar. That setting cannot be read or adjusted while the line is there. *At: Undone line over “Things waiting for a yes shown at once”.* (Hard to see, bothers)
- [ ] The Undo bar now sits over the “Notes on one side branch before the app offers to split it off” setting, covering its label and leaving only the number 20 and a plus sign peeking out below, so I cannot see the name of the setting I am about to change. *At: “Changed: Days until an unanswered question fades” bar over “Notes on one side branch before the app offers to split it off”.* (Hard to see, bothers)
- [ ] The Undo bar covers the value and both minus and plus of “Days between checks on what a sleeping project relies on” (and the start of the next setting), leaving only the label and the tail “split it off” below; I cannot see or adjust the covered setting while the bar is shown. *At: the “Changed: Most big-news notifications in a day” bar over “Days between checks on what a sleeping project relies on”.* (Hard to see, bothers)
- [ ] The undo bar lies over the next setting's label, hiding the setting below it so I cannot read or reach that row while the confirmation is showing. *At: “Changed: Notes on one side branch before the app offers to split it off” bar over “Notes on one side branch before the app offers to split it off”.* (Hard to see, bothers)

### Settings, keys, money and the log (11)

- [ ] The 'Changed: Model' message slides over the model list and covers part of the deepseek model name, so I can't read that entry after switching models. *At: 'Changed: Model' bar above the bottom 'Add, find or ask anything' field, over 'deepseek/deepseek-v4.1-flash-1017'.* (Hard to see, bothers)
- [ ] The new model z-ai/glm-5.3-flash is marked 'In use', but the deepseek entry below the toast is cut off and the only control visible for the first model is 'Take off spares'; it is not clear whether deepseek became a spare or is still in use, since only qwen shows 'A spare'. *At: 'deepseek/deepseek-v4.1-flash-1017' row under the 'Changed: Model' bar.* (Unclear, bothers)
- [ ] The snackbar confirming the spare change sits over the spare model's details and covers the line under deepseek/deepseek-v4.1-flash-1017, so the model's cost text is hidden. *At: snackbar "Changed: Models to try when that one fails" over the "deepseek/deepseek-v4.1-flash-1017" entry.* (Hard to see, bothers)
- [ ] **The feature itself:** The switch flipped and the change was stored, but the confirmation message overlaps and cuts off the "Back to normal" text, so the result is partly hidden.
- [ ] The change message sits over the switch area and covers the line "Back to normal", cutting it off at the bottom. I cannot read the confirmation that the Wi-Fi-only setting is now off. *At: the "Changed: Send photos and copies only over Wi-Fi" message and "Back to normal" below it.* (Hard to see, bothers)
- [ ] **The feature itself:** Quiet from changed to 21:00 and Quiet until to 07:00, both stored and shown on their rows, but a banner covers part of the row after each change and the keypad hid the Save button while typing.
- [ ] The "Changed: Quiet from" banner covers the row under "Quiet from" (only the start of "Back to normal" is visible), so the Until time cannot be seen or reached without waiting or scrolling. *At: "Changed: Quiet from" banner over the "Back to normal" row under Quiet from.* (Hard to see, bothers)
- [ ] The "Changed: Ring timers and reminders" message bar sits across the bottom switch, covering the "Ring timers and reminders" row and its switch, so the last setting and its confirmation cannot be seen together. *At: Changed: Ring timers and reminders / Undo over Ring timers and reminders.* (Hard to see, bothers)
- [ ] The confirmation banner covers the options for "Pause topics with no news or no interest", so its choices (Alone/Ask first/Off) cannot be read or tapped until it goes away. *At: banner "Changed: Show more or less of a topic" over "Pause topics with no news or no interest".* (Hard to see, bothers)
- [ ] The confirmation banner covers the whole row of choices under this heading, so its Alone/Ask first/Off buttons cannot be seen or tapped until the banner goes away. *At: Changed: Set how often and how deep to search banner over "Pause topics with no news or no interest".* (Hard to see, bothers)
- [ ] The 'Changed: How long before that the night's work starts, in minutes' bar and its Undo line sit over the fifth setting, 'Items on the catch-up before the one-line-per-topic list', covering its value and the '−' and '+' buttons so that setting cannot be read or changed while the bar is shown. *At: The 'Changed: How long before that the night's work starts, in minutes' / Undo bar over 'Items on the catch-up before the one-line-per-topic list'.* (Hard to see, bothers)

### following-empty: the same with nothing yet (9)

- [ ] The undoing line "Following Finance and financial stability · Undo" covers the chip "The Indian economy" and partly sits on the row above, so the topic I followed is listed as a chip while still shown as followed and the covered chip cannot be fully seen. *At: The grey line "Following Finance and financial stability" with Undo over the chips.* (Hard to see, bothers)
- [ ] The 'Changed The world economy' confirmation card sits over the source list and covers the second source row, so I cannot read or tap its label; only the chevron peeks out below the card. *At: The 'Changed The world economy' card above the composer, over the 'Atlanta Fed: macroblog' row.* (Hard to see, bothers)
- [ ] The 'Started digging into your question' card sits over the 'Where it looks' list, covering the 'News, papers' words and the second source row so that it reads only as '(nothing written)' and cannot be read or tapped. *At: 'Where it looks' / 'Atlanta Fed: GDPNow' / '(nothing written)' under 'Started digging into your question'.* (Hard to see, bothers)
- [ ] The confirmation card floats over the page and cuts off the next section's heading, so 'Sources you picked' and its count are half covered and unreadable while the card is shown. *At: Planned What moves gold / Undo card over 'Sources you picked'.* (Hard to see, bothers)
- [ ] The Undo confirmation card sits below the folded 'Ready to follow · 21' row and covers the content under it; it never goes away by itself and there is no close control, so it keeps hiding what is below. *At: Planned What moves gold card with Undo.* (Hard to see, bothers)
- [ ] The card 'Started digging into your question' with its 'Undo' floats over the content and hides the 'Where it looks' heading and the start of its first line; only 'News, the web' is half visible beneath it, so what the topic looks at cannot be read while the card is shown. *At: Card 'Started digging into your question' over 'Where it looks'.* (Hard to see, bothers)
- [ ] The 'Changed How foreign investors see India' card sits on top of the 'News, the web' line and cuts it in half, hiding the end of the 'What it looks for' list; I cannot read what the topic looks at while the card is shown. *At: 'Changed How foreign investors see India' card over 'News, the web'.* (Hard to see, bothers)
- [ ] An 'Undone' card sits on top of the second article card and cuts its headline and source line in half, so I cannot read that finding while the card is shown, and it has no close control. *At: 'Undone' card over the second article '4 tourists killed after boulder hits cab on Jammu-Srinagar'.* (Hard to see, bothers)
- [ ] Two faint, cut-off grey bars sit half-hidden behind the Undo toast at the bottom of the list, so there is content there that I cannot see or identify. *At: pale shapes under the "Following The world economy" / "Undo" line, above "Add, find or ask anything".* (Hard to see, small)

### tasks: all tasks (6)

- [ ] The 'Paused … Undo' toast lies across the second task row, covering its 'From Wednesday' line and partly hiding the next row, so the list underneath is blocked until the toast disappears. *At: 'Paused' toast over 'Choose the book list From Wednesday'.* (Hard to see, bothers)
- [ ] The toast 'Added 3 smaller steps' with only 'Undo' covers the bottom task row ('Choose the book list / From Thursday') and its checkbox, so the last row cannot be read or ticked until the toast goes. *At: toast 'Added 3 smaller steps · Undo' above the input bar.* (Hard to see, bothers)
- [ ] The 'Going again' toast with its 'Undo' button lies across the last task row and its checkbox, so that row cannot be read or ticked until the toast disappears. *At: 'Going again' / 'Undo' toast over the row 'Water the herbs Planned for today'.* (Hard to see, bothers)
- [ ] A toast covers the last task row, hiding the words '(From Wednesday)' and the row below the bottom of the list, so that task cannot be read or tapped. *At: Stopped. 2 minutes on Photo book 2 toast over 'Choose the book list / From Wednesday'.* (Hard to see, bothers)
- [ ] The 'Changed: When the digest is ready' notice and its Undo button cover the switch row 'Tell me when the digest is ready', hiding its label and its on/off state, so I cannot read or tap it. *At: 'Tell me when the digest is ready (on)' under the toast.* (Hard to see, bothers)
- [ ] A switch stops partway through its animation and appears to show a white knob on a blue track, but the card covers its position, and the Undo notice sits over a second switch whose whole row cannot be read or tapped. *At: 'Tell me about deadlines coming up' switch and the row under the 'Changed: … Undo' notice.* (Hard to see, bothers)

### project-sheets: settings, finishing, splitting, deleting a project; one decision (6)

- [ ] The confirmation strip for the watch offer sits in the middle of the page over the task list: it covers the Tasks row and hides the Notes heading and its count, so I cannot read or tap those rows while it is shown. *At: Following For Balcony garden 2 / Undo strip over Tasks and Notes.* (Hard to see, bothers)
- [ ] The 'Link to Photo book 5' control sits at the edge of the lessons card and is covered by the stacked timer strips ('Started timing Balcony garden 2' and 'Paused'); when I tapped it nothing happened, so the link promised by the handbook cannot be used. *At: Link to Photo book 5 under 'What your other projects taught you'.* (Doesn't work, bothers)
- [ ] The two timer result strips ('Started timing Balcony garden 2' and 'Paused') are stacked over the lessons list, hiding the third lesson line and the link row, so part of the opened section is unreadable and untappable. *At: Started timing Balcony garden 2 / Paused strips over the lessons card.* (Hard to see, bothers)
- [ ] The 'Put Balcony garden 2 under Print the photo book' confirmation covers the 'Notes 50' row and part of the 'Findings 0' row, so the Notes count and row cannot be read or tapped while it is shown. *At: the 'Put Balcony garden 2 under Print the photo book' strip over 'Notes 50' and 'Findings 0'.* (Hard to see, bothers)
- [ ] A confirmation strip covers the 'Findings 0' row and part of the 'Notes 50' row, so neither the count nor the row under it can be read or tapped while it is shown. *At: 'Put Balcony garden 2 to sleep' strip with 'Undo' over the Findings row.* (Hard to see, bothers)
- [ ] A strip reading 'Started timing Balcony garden 2' with 'Undo' covers the 'Time' section, hiding the time totals and the top of the entry 'Monday, 21 December · 25 min', so I cannot read the section under it while it shows. *At: 'Started timing Balcony garden 2' strip over 'Time'.* (Hard to see, bothers)

### projects-empty: the same with nothing yet (5)

- [ ] The Undo bar sits over the goal page just where the milestone section is, covering the area between “Add a first milestone.” and the bottom input, so the added row (if any) cannot be seen or reached until the bar is dismissed or replaced. *At: Changed a goal / Undo bar over the “Add a first milestone.” area.* (Hard to see, bothers)
- [ ] The “Paused” bar with Undo is laid over the Findings row, cutting its label off so only the first letter and the chevron show; I can neither read nor tap Findings while the bar is present. *At: “Paused” / “Undo” bar over the Findings 0 row.* (Hard to see, bothers)
- [ ] The “Going again” Undo bar sits over the Findings row and cuts its label off so only the first letter and the chevron remain; I cannot read or tap Findings while the bar is there. *At: “Going again” bar above the bottom input, over Findings 0.* (Hard to see, bothers)
- [ ] The "Stopped" Undo bar sits over the Time section and cuts off the top of "Start timing" and "Add time", so the two words are sliced through and hard to read or tap while the bar is there. *At: Stopped bar over Start timing / Add time.* (Hard to see, bothers)
- [ ] The “Undone” bar is laid over the Findings row, cutting its label off so only a letter and the chevron show; I cannot read or tap Findings while the bar is present. *At: Undone bar over the Findings row.* (Hard to see, bothers)

### following: topics, sources, newsletters, opportunities (5)

- [ ] The 'Looking for news about Cognitive science' toast lies over the third card, covering its headline and body, so the card cannot be read while the message is up and the message looks like the card's content. *At: Looking for news about Cognitive science over the third card.* (Hard to see, bothers)
- [ ] The 'Undone' bar sits directly over the third news card, hiding its headline ('One diagnosis, two') and its source line, so I cannot read that item while the bar is showing. *At: 'Undone' bar over the 'One diagnosis, two' card.* (Hard to see, bothers)
- [ ] The status line says a look is now running and 'You can leave', but the bar 'Looking for news about Cognitive science' is laid across the bottom of the second card and covers the top of the third card's headline, so one item cannot be read while the look is on. *At: Looking for news about Cognitive science bar over 'One diagnosis, two'.* (Hard to see, bothers)
- [ ] The 'Following Mint needs' undo line sits over the list and covers the end of the previous row and the top of the next, so that no row name is readable at that spot and only 'Checked 2 minutes ago' peeks out below it. *At: the grey 'Following Mint needs' bar with 'Undo' over the rows after 'Bayesian statistics'.* (Hard to see, bothers)
- [ ] The Undo bar for 'Started digging into app' lies over the Sources row, covering whatever sits below 'news-10939.example · Not judged yet · yesterday', so the rest of the Sources list cannot be seen or tapped until Undo disappears. *At: 'Started digging into app' Undo bar over 'Sources'.* (Hard to see, small)

### profile: what the app knows about me (5)

- [ ] The 'Saved to your profile: Years of work' message sits over the list and covers the rows below 'Age band', so I cannot see the Field of work row or the unlabeled row while it is showing, even though the count says 13 are unfilled. *At: Saved to your profile: Years of work banner over the rows under Age band.* (Hard to see, bothers)
- [ ] The 'Removed from Age band' message sits over the 'Money I could put in' row, cutting off its label and covering the row's right side and chevron, so I cannot read or tap that field. *At: Removed from Age band banner over 'Money I could put in'.* (Hard to see, bothers)
- [ ] The 'Removed from Country' message and its Undo button sit over the list and hide the rows below Age band, so I cannot see Fields of work or the unlabeled row while it is showing. *At: 'Removed from Country' bar over the bottom of the list.* (Hard to see, small)
- [ ] The 'Undone' message sits over the list and hides the rows below Age band, so Field of work and the unlabeled row cannot be seen or tapped while it shows. *At: 'Undone' bar covering rows below Age band.* (Hard to see, small)
- [ ] The confirmation message covers the very rows it should let me check, hiding the lower part of the list while it shows, so I cannot see the rest of the unfilled fields right after saving. *At: 'Saved to your profile: Age band' with 'Undo' over the list below Education.* (Hard to see, small)

### Projects (5)

- [ ] The "Stopped" box sits directly on top of the "Planned today: Choose the book list" line and covers it, and there is still no "Add a line" beside "Undo" on the stopped timer line. *At: Stopped / Undo box on Today, over "Planned today: Choose the book list".* (Hard to see, bothers)
- [ ] The Undo line sits on top of the card and covers the last row of the section, leaving only the tops of its letters visible, so you cannot read what undoing changed or that the link to Photo book 6 was reverted. *At: The 'Undone' line over the bottom edge of the 'What your other projects taught you' card.* (Hard to see, bothers)
- [ ] The "Deleted a decision" message covers the second decision card, leaving only "because Better paper" visible, so I cannot see which decision was deleted or open it again to check for "That decision is gone." *At: "Deleted a decision" notice above the Decision cards.* (Hard to see, bothers)
- [ ] The "Deleted a decision" message covers the second decision card, leaving only "because Better paper" visible, so I cannot see which decision was deleted or open it again to check for "That decision is gone." *At: Deleted a decision message over the decision list.* (Hard to see, bothers)
- [ ] The confirmation "Deleted a decision" covers the remaining decision card underneath it, so I cannot see or read the whole card below the message. *At: "Deleted a decision" with "Undo", over the second "Water with GreenDrop instead of Home printer because Better paper" card.* (Hard to see, small)

### Following: topics, sources and newsletters (4)

- [ ] The check progress shows only as a grey strip across the top of the third article and a line near the bottom, so the third article's text is partly covered and it is not clear whether the row is a status or a tap target. *At: "Looking for news about AI and the open web" strip over the third card.* (Hard to see, bothers)
- [ ] The “Started digging into economy” bar sits over the third news card, covering its headline and part of its text, so I cannot read that card. *At: “Started digging into economy” bar with “Undo” and the “India's central bank bought more gold” card below it.* (Hard to see, bothers)
- [ ] The new "Check back on 29 December" row sits over a separate card that still shows only the heading "gold" with the rest cut off, and the grey "Undo" snackbar covers it, so I can't tell which item it belongs to or what is under it. *At: "Check back on 29 December" row with "Undo" above the partly visible card headed "gold".* (Hard to see, bothers)
- [ ] The “Paused The world economy” confirmation bar covers the third news card's headline, leaving only “gold” visible, so that card cannot be read while the bar is shown. *At: “Paused The world economy” bar over the third news card.* (Hard to see, small)

### today: where things stand, what is next and the digest (3)

- [ ] The second waiting link is cut off by the Undo bar and the bottom controls right after its title; its news sentence and any answer buttons are hidden below with no visible way to scroll to them. *At: the second 'Photo book' / 'Touches your choice of Printly' entry.* (Hard to see, stops you)
- [ ] The undo bar covers the end of the digest's "Your day" list and whatever sits under it, so I cannot see the rest of the list or the sections below. *At: Undo bar showing "Stopped / Undo" over the "Your day" lines.* (Hard to see, bothers)
- [ ] (looks) The floating input bar and gear overlap the lower content; the bar is not full-width and its rounded pill only partly covers the text underneath, leaving a visible strip of clipped words. *At: input bar "Add, find or ask anything +".* (Hard to see, bothers)

### notes: every note (3)

- [ ] The bar saying 'Changed Tax papers 2' with 'Undo' floats on top of the section list and covers the 'Notes 89' row, cutting its count and label in half so I cannot read it or see whether it can be tapped. *At: 'Changed Tax papers 2' bar over the 'Notes 89' row.* (Hard to see, bothers)
- [ ] A status bar floating over the taught-you list cuts the last lesson row 'Book club notes 7' so only its top is visible, obscuring the row and its tappable state. *At: Floating 'Started timing Tax papers 2' bar over the lesson list.* (Hard to see, bothers)
- [ ] The 'Paused' bar with 'Undo' floats over the taught-you list and hides the third lesson line, so I cannot read it or know whether the row carries an action. *At: 'Paused' bar above the 'What your other projects taught you' list.* (Hard to see, bothers)

### likes: what it thinks I like (3)

- [ ] The “Changed: Model” toast floats over the model list and covers the third model's “Use” / “Take off spares” buttons, so that row can't be tapped until the toast goes away. *At: toast “Changed: Model” over the deepseek row.* (Hard to see, bothers)
- [ ] The toast “Changed: Most the app may cost in a month, in rupees” sits across the qwen/qwen4-35b-a3b row and covers its “A spare” line and the “Use” / “Take off spares” controls, so I can't see or tap them while it remains. *At: toast over the qwen/qwen4-35b-a3b row, above deepseek/deepseek-v4.1-flash-1017.* (Hard to see, bothers)
- [ ] The “Models to try when that one fails” chips are now hidden behind the “Changed: Models to try when that one fails” toast with Undo, so the failover list can't be read or changed while it shows. *At: “Models to try when that one fails” list under the toast “Changed: Models to try when that one fails”.* (Hard to see, bothers)

### today-sheets: choosing the blocks of Today, catching up after days away (3)

- [ ] The confirmation bar telling me 'Interested in Fellowship for climate writers opens' sits over the 'Open the digest' row and cuts its words and arrow off, so I cannot read or tap it until the bar goes away. *At: 'Open the digest' row under the digest card, partly covered by 'Interested in Fellowship for climate writers opens Undo'.* (Hard to see, bothers)
- [ ] The change banner sits across the list and covers the row under it, hiding the second switch and its label. *At: Changed: Tell me when the digest is ready / Undo banner, over 'Tell me when...'.* (Hard to see, bothers)
- [ ] The confirmation bar 'Reminder set for Sunday, 09:00' sits inside the digest card over the text, pushing the summary down and covering the top of the description, so the card's content is displaced while the bar is up. *At: Reminder set for Sunday, 09:00.* (Hard to see, small)

### study: learning one subject with questions (3)

- [ ] The 'Changed: Model' confirmation bar floats over the model list and covers the next model's 'Use' and 'Take off spares' buttons, cutting them off at the bottom so I cannot read or tap them while the message is up. *At: Changed: Model bar over the partly visible third model's buttons.* (Hard to see, bothers)
- [ ] The 'Take off spares' button for deepseek/deepseek-v4.1-flash-1017 has no visible label at all — only the screen reader's text names it — because the confirmation bar covers the area where its words would be, so I cannot tell there is a second action on this model. *At: Row deepseek/deepseek-v4.1-flash-1017, under the 'Changed: Models to try when that one fails' bar.* (Hard to see, bothers)
- [ ] The confirmation bar 'Added a task: Write down what the printer charged' covers the bottom of the 'Your day' list, hiding the second planned item and the row below it, so I cannot read or tap what is underneath while the message is up. *At: Added a task: Write down what the printer charged / Undo bar over Your day.* (Hard to see, bothers)

### Notes (3)

- [ ] The “Pinned” bar covers the Balcony garden label and the lower part of the photo note, hiding content; even after the undos it stays on screen as the last action in the list. *At: “Pinned” / “Undo” bar over the photo note.* (Hard to see, bothers)
- [ ] The Undo bar floats over the note list and covers the card underneath, hiding its text until the bar disappears. *At: “Deleted a note” bar over the lower note card.* (Hard to see, bothers)
- [ ] The filing confirmation sits directly over the note list and covers the lower note’s text, making that content unreadable until the bar goes away. *At: “Filed 2 notes under Balcony garden” bar over “the house The balcony gets sun…”.* (Hard to see, small)

### today-quiet: the same with little in it (2)

- [ ] The undo bar covers the “Tell me about deadlines coming up” row, hiding its switch, so while the toast is showing I cannot see or change that setting. *At: “Changed: When the digest is ready” bar over the “Tell me about deadlines coming up” row.* (Hard to see, bothers)
- [ ] The undo bar “Started 25 minutes on Check the roof Undo” covers the lower edge of the task card and sits above the input field, partly hiding the task's actions; there is no way to tell what Undo will revert, since two timers were started. *At: the bar “Started 25 minutes on Check the roof” with “Undo”.* (Unclear, bothers)

### projects: all projects, goals, habits, study (2)

- [ ] The 'Paused' banner lies across the bottom of the lessons card and covers the link row ('Link to Balcony garden 6'), leaving only the tops of its letters visible, so the link cannot be read or tapped. The banner's placement hides content that belongs to the closed section above it. *At: 'Paused' / 'Undo' banner over 'Link to Balcony garden 6'.* (Hard to see, bothers)
- [ ] A 'Following Balcony garden 6' bar sits across the second 'Touches your choice of Printly' card and hides its text, leaving only 'has risen for 7 months in a row.' readable and its Yes/No controls buried underneath. *At: Following Balcony garden 6 / Undo bar over the second Printly card.* (Hard to see, bothers)

### source: one source (2)

- [ ] A snackbar reading "Started digging into private equity" covers the lower part of the second card, cutting off its source line, and the third card is only a sliver behind it, so I cannot read those items until it goes away. *At: Snackbar "Started digging into private equity" over "Fellowship for climate writers opens".* (Hard to see, bothers)
- [ ] The second card is now only a thin blue sliver above the input box, its text cut off by the bottom bar and the snackbar, so its content and any action on it cannot be read *At: blue underlined strip below the card "Printly raises its price".* (Hard to see, bothers)

### newsletters: newsletters and one issue (2)

- [ ] The Undo bar floats over the list and hides the third card's text, so its lines cannot be read while the bar is shown. *At: Started digging into crawler bar over the third card.* (Hard to see, bothers)
- [ ] The 'Looking for news about Cognitive science' status bar sits over the bottom of the article card and covers a blue pill-shaped control, so the control beneath it is unreadable and cannot be used. *At: Looking for news about Cognitive science, over the blue pill at the bottom of the article card.* (Hard to see, bothers)

### box-commands: typed commands: finding, asking, deleting, bringing back, showing less, undoing (2)

- [ ] The 'Changed: Show more or less of a topic' bar floats over the list and hides the rows beneath it, so the 'Add a task when a deadline or an opportunity calls for one' heading and its buttons are covered and the bottom row is cut off behind the search box. *At: 'Changed: Show more or less of a topic' bar and the row 'Add a task when a deadline or an opportunity calls for one'.* (Hard to see, bothers)
- [ ] The 'Changed: Show more or less of a topic' bar floats over the list and covers the buttons under 'Pause topics with no news or no interest', so the chosen state for that row cannot be seen. *At: 'Changed: Show more or less of a topic' bar over the 'Pause topics with no news or no interest' row.* (Hard to see, bothers)

### Goals, habits and study (2)

- [ ] The confirmation "Following For Balcony garden" and its Undo sit in a light card that covers the bottom of the Notes row and cuts into the "Findings" row, so Findings is partly hidden behind it. *At: "Following For Balcony garden" banner over "Notes 50" / "Findings 0".* (Hard to see, bothers)
- [ ] **The feature itself:** I could reach the Change sheet, open Target day, pick No day and save; the app logged "Changed a goal" and the target-day line disappeared. But the screen never reads "No day", and the confirmation covers the goal details, so the result is hard to confirm from the screen.

### today-empty: the same on a new phone (1)

- [ ] The Undo bar announcing the followed topic sits directly over the topic chips and cuts off more chips beneath it, leaving only the tops of two chips visible and unreadable. *At: Following What hedge funds are doing / Undo bar above Add, find or ask anything.* (Hard to see, bothers)

### project: one project: its work, tasks, notes, decisions, time (1)

- [ ] The 'Following For Photo book' message floats over the Tasks list and covers the third task row, so I can only see the top of its checkbox and a fragment of its text. *At: banner 'Following For Photo book' with 'Undo' between 'Compare printer prices' and the Add field.* (Hard to see, bothers)

### opportunities: grants, jobs, calls that fit me (1)

- [ ] The 'Undone' bar floats over the list where the 'Field of work' row sits, hiding that row and making it unclear whether the row is still there or has moved. *At: 'Undone' bar over the row list beneath 'Age band'.* (Hard to see, bothers)

### Today and the digest (1)

- [ ] The digging line "Looking for news about The world economy" is shown as a toast over the third news card and hides its headline and details, so the item underneath can't be read while the check runs. *At: "Looking for news about The world economy" toast over the third card.* (Hard to see, bothers)

### Tasks, timers and reminders (1)

- [ ] The undo bar 'Done: Water the herbs' covers the next task 'Choose the book list' so its text and box are partly hidden and hard to tap. *At: 'Done: Water the herbs' bar at the bottom over the list.* (Hard to see, bothers)

### Outside the app: sharing, widgets, notifications and the night (1)

- [ ] The message "Looking now. You can leave." and the toast "Looking for news about The world economy" cover the headline and summary of the third news card, so that item cannot be read while the search runs. *At: Toast "Looking for news about The world economy" over the third card, and "Looking now. You can leave." above the list.* (Hard to see, bothers)

## Where the list meets the bottom bar (234)

**Mostly not covered, whatever the lines say.** The page ends above the "Add, find or ask anything" box and the four places; nothing lies under them (`Shell.kt`). The testers saw a list in the middle of scrolling. A "missing" value, button, or Link and Not this is further down. What is real: no line, shadow or fade shows where the list stops, so a half row looks broken, or like the end of the page. The testers fell for it again and again.

### settings: all settings, health and the log; start at the top (17)

- [ ] The row heading 'Notes on one side branch before the app offers to split it off' is cut off mid-line by the ask bar, with its value and −/+ controls hidden, so this setting cannot be read or changed at all. *At: bottom row above 'Add, find or ask anything'.* (Hard to see, stops you)
- [ ] The last model row's actions 'Use' and 'Take off spares' are cut off at the bottom by the floating 'Add, find or ask anything' bar, so I cannot read or reliably tap them. *At: 'qwen/qwen4-35b-a3b' row: 'Use' and 'Take off spares' at the bottom above 'Add, find or ask anything'.* (Hard to see, bothers)
- [ ] The bottom action bar 'Add, find or ask anything' sits over the log list, so the second diary entry 'Filed under Tax papers 7' has its 'Reads like other notes in Tax papers 7' line and its 'Undo' link cut off; I cannot read the entry or reliably tap Undo. *At: Diary list, 'Filed under Tax papers 7' behind 'Add, find or ask anything'.* (Hard to see, bothers)
- [ ] The log entry's last line, 'by the app', is half cut off behind the floating 'Add, find or ask anything' bar, so I cannot read who or what did this and can only just see the word. *At: the entry 'Linked 36 findings' — line 'by the app' above the bottom bar.* (Hard to see, bothers)
- [ ] The log's second entry 'Filed under Tax papers 2' is shown only partly: its 'Undo' link sits at the right while the entry's lower lines fall behind the floating 'Add, find or ask anything' bar, so I cannot read the entry fully or tell the two entries apart reliably. *At: log entry 'Filed under Tax papers 2' and the 'Add, find or ask anything' bar.* (Hard to see, bothers)
- [ ] The 'Waiting for a yes' row '103 questions are waiting for a yes' is half hidden behind the floating 'Add, find or ask anything' bar, so its text is cut off and I cannot tap it. *At: '103 questions are waiting for a yes' above the bottom bar.* (Hard to see, bothers)
- [ ] The last permission row, 'Add a task when a deadline or an opportunity calls for one', shows its label but no choice buttons at all; the floating 'Add, find or ask anything' bar sits right under it, so I cannot see or set what the app may do alone for this rule. *At: 'Add a task when a deadline or an opportunity calls for one' row, above the 'Add, find or ask anything' bar.* (Hard to see, bothers)
- [ ] The last row of the open group is cut off by the floating 'Add, find or ask anything' bar, leaving only 'Bring back a copy' partly readable, so I cannot tell what it does or tap it reliably. *At: 'Bring back a copy' at the bottom of the 'Backup and desktop' group.* (Hard to see, bothers)
- [ ] The line 'Waiting for a yes' is cut off horizontally by the bottom area, so I can see only the tops of the letters and cannot read or tap it. *At: Waiting for a yes.* (Hard to see, bothers)
- [ ] The heading 'Waiting for a yes' is cut off by the bottom area so only the tops of the letters show; I cannot read or tap it. *At: 'Waiting for a yes' above the floating 'Add, find or ask anything' bar.* (Hard to see, bothers)
- [ ] The last setting 'Most of the top items one area may take' shows no value and no −/+ controls; the floating 'Add, find or ask anything' bar sits right on top of it, so this control cannot be seen or changed. *At: 'Most of the top items one area may take' at the bottom of Fine tuning.* (Hard to see, bothers)
- [ ] The last setting's label is shown but its value and −/+ controls are not visible; the ask bar and bottom bar cover where they should be, so this setting cannot be read or changed. *At: Most of the top items one area may take.* (Hard to see, bothers)
- [ ] The last setting is cut off: its value and the −/+ buttons are half hidden behind the bar, so the number cannot be read or reliably changed. *At: "Most big-news notifications in a day" value 2 and its −/+.* (Hard to see, bothers)
- [ ] The row 'Notes on one side branch before the app offers to split it off' is cut off by the ask bar: its value and −/+ controls are hidden, so this setting cannot be read or changed. *At: Notes on one side branch before the app offers to split it off.* (Hard to see, bothers)
- [ ] The last setting shows only its heading and the ask bar covers its value and −/+ controls completely, so I cannot read what the maximum is or change it. *At: Most to pay per million word-pieces read, in dollars.* (Hard to see, bothers)
- [ ] The expanded “Backup and desktop” group shows only the word “Backup folder” before the ask bar cuts off the rest, so I cannot see whether backup can be set up or changed. *At: Backup and desktop → Backup folder.* (Hard to see, bothers)
- [ ] The 'Start' and 'Not now' links under 'Follow mint needs?' are partly covered by the floating 'Add, find or ask anything' bar and cut off along their bottoms, so they are hard to read and tap. *At: 'Start' and 'Not now' under 'Follow mint needs?'.* (Hard to see, small)

### settings-keys: typing the keys of AI and search services, and their order (14)

- [ ] The "DeepSeek" block is cut short: after one line about web search the rest of it and all the other blocks the handbook lists (Exa, Tavily, Brave, GitHub copy, GitHub reading, Mail, Desktop passphrase) are not on the screen, and the accordion ends with no "What leaves this phone" section. *At: "DeepSeek / Web search only: the AI uses the OpenRouter key." above the "Add, find or ask anything" bar.* (Hard to see, bothers)
- [ ] The screen is clipped in the middle of a block: the content below the "Test it" link is not visible on screen, and the scroll view appears to stop there, so the DeepSeek block and all further blocks the handbook lists cannot be reached. *At: below "Save" / "Test it" under the OpenRouter key field.* (Hard to see, bothers)
- [ ] The sheet gives no sign of how much more is below or that the visible part is only the top; the "Test it" link is half hidden behind the bottom search bar, which looks like the end of the page. *At: "Test it" partly covered by "Add, find or ask anything" bar.* (Hard to see, bothers)
- [ ] "Test it" is cut off by the bottom bar so its full words and tap area cannot be seen, making it look broken or absent. *At: "Test it" at the bottom of the sheet.* (Hard to see, bothers)
- [ ] The search pill "Add, find or ask anything" and the Today bottom bar float over the upper half of the key list, so key controls can sit under them and the list appears to end at Exa. *At: "Add, find or ask anything" pill and bottom bar over the keys screen.* (Hard to see, bothers)
- [ ] The "Add, find or ask anything" pill covers the Tavily description line mid-sentence and the "+" button overlaps the list, so controls and words underneath cannot be read or tapped. *At: "Add, find or ask anything" pill over the Tavily block.* (Hard to see, bothers)
- [ ] The Exa block's Test it control is almost entirely hidden behind the floating search pill, with only the top of the blue letters visible, so it cannot be read or tapped. *At: below Save in the Exa block, above "Add, find or ask anything".* (Hard to see, bothers)
- [ ] The DeepSeek key link is cut in half by the floating search bar and bottom bar, and no key field, How to get one, Save or Test it appears for DeepSeek, so the whole DeepSeek block cannot be read or used from here. *At: Get a key at platform.deepseek.com/api_keys, above Add, find or ask anything.* (Hard to see, bothers)
- [ ] Both the search pill and the bottom bar sit over the key list, and the list is scrolled so that the OpenRouter block's card ends at the key link with its "How to get one", "Saved on this phone", "Replace", "Remove", "Test it" and status all missing from view, though the reader list shows them. Nothing marks that there is more under the pill, so the block looks unfinished and its controls cannot be reached. *At: "Add, find or ask anything" pill over "Get a key at openrouter.ai/settings/keys".* (Hard to see, bothers)
- [ ] The Exa heading is cut off by the floating search pill and bottom bar, and its purpose line, key link, key field, Save and Test it are hidden underneath, so Exa cannot be read or used from here even though the reader list shows its text is present. *At: Exa (bottom of list, above 'Add, find or ask anything').* (Hard to see, bothers)
- [ ] Brave's third instruction is cut off by the floating search pill, so the step about making and pasting a key is only partly readable and the Brave key field, Save and Test it below it cannot be seen or reached by scrolling. *At: Brave "How to get one" step 3, under the search pill "Add, find or ask anything".* (Hard to see, bothers)
- [ ] The DeepSeek link “Get a key at platform.deepseek.com/api_keys” is cut in half by the floating search pill, so I cannot read it fully and cannot tap it or the DeepSeek key field and controls that lie below it. *At: “Get a key at platform.deepseek.com/api_keys” under DeepSeek, behind “Add, find or ask anything”.* (Hard to see, bothers)
- [ ] (looks) The blue link under DeepSeek is cut off by the bottom composer, so its address and the rest of the block can't be read without scrolling; the screen gives no sign more is hidden below. *At: the blue underlined text 'Get a key at platform.deepseek.com/api_keys' at the bottom edge, behind 'Add, find or ask anything'.* (Hard to see, bothers)
- [ ] (dark) The key link under DeepSeek, 'Get a key at platform.deepseek.com/api_keys', is cut off across the middle of its letters by the bottom edge, so I can see only the tops of the words and cannot read the link to tap it. *At: under DeepSeek, the line beginning 'Get a key at platform.deepseek...' just above the 'Add, find or ask anything' bar.* (Hard to see, bothers)

### goal: one goal (13)

- [ ] The third card ('Balcony garden') is cut off at its headline with no 'Link' or 'Not this' controls, unlike the two cards above it, so I cannot accept or dismiss it or tell whether its buttons are hidden under the strip. *At: 'Balcony garden' card at the bottom of the list.* (Hard to see, stops you)
- [ ] The 'Your day' section depends on a single row 'Planned today: Measure the ledge' and its words are cut off at the bottom by the floating input bar; anything further down cannot be read without scrolling past an unlabeled heading. *At: 'Your day' and the cut-off row 'Planned today: Measure the ledge'.* (Hard to see, bothers)
- [ ] The 'Your day' section heading is followed by 'Planned today: Measure the ledge', but only the top sliver of the text is visible, cut off behind the floating 'Add, find or ask anything' bar, so I cannot read the day's plan. *At: 'Your day' / 'Planned today: Measure the ledge'.* (Hard to see, bothers)
- [ ] The last 'Soon' row is cut off by the floating 'Add, find or ask anything' bar; its sub-line ('Planned for today' or similar) is only half visible and cannot be read. *At: 'Water the herbs' row at the bottom of the Soon list.* (Hard to see, bothers)
- [ ] Three link items all say 'Photo book 2' and 'Touches your choice of Printly', and the third item's 'Link' and 'Not this' controls are cut off by the floating 'Add, find or ask anything' bar. *At: third 'Touches your choice of Printly' item ('50 tonnes of gold').* (Hard to see, bothers) **Doubt: may only be the made-up data.**
- [ ] The 'Add, find or ask anything' bar sits over the lower part of the 90-links card, hiding the end of the third item and its controls; nothing shows there is more content below that can be scrolled to. *At: bottom of the link card behind the input bar.* (Hard to see, bothers)
- [ ] The third card is cut off after its headline, with its body and source hidden behind the 'Add to New apps, or ask anything' bar, and nothing shows more can be scrolled. *At: 'Fellowship for climate writers opens' third card.* (Hard to see, bothers)
- [ ] The third 'Photo book' link card has no visible 'Link' or 'Not this' buttons; the card is cut off at its body text, so the third waiting link cannot be accepted or dismissed from here. *At: Third card under '87 links are waiting for a yes'.* (Hard to see, bothers)
- [ ] The third 'Photo book' link card is cut off at its body text, so its 'Link' and 'Not this' buttons are hidden under the bottom bar and this waiting link cannot be accepted or dismissed. *At: third 'Photo book' card at the bottom of '87 links are waiting for a yes'.* (Hard to see, bothers)
- [ ] The 'Balcony garden' card is cut off before its buttons (the cards above each show 'Link' and 'Not this'), so the last waiting link cannot be accepted or dismissed and I cannot tell whether its buttons are hidden under the bottom bar. *At: third 'Balcony garden' card, 'Touches your choice of Printly'.* (Hard to see, bothers)
- [ ] The third card ('Balcony garden') ends at its body text with no 'Link' or 'Not this', unlike the two cards above it, so the last waiting link cannot be accepted or dismissed and I cannot tell whether its buttons are hidden under the bottom bar. *At: 'Balcony garden' / 'Touches your choice of Printly' / 'Central banks bought 70 tonnes...'.* (Hard to see, bothers)
- [ ] (looks) The third link entry ("Balcony garden") has no "Link" or "Not this" buttons visible; the card ends after its text, so the entry appears cut off or without actions while the two above it have them. *At: "Balcony garden / Touches your choice of Printly / Central banks bought 70 tonnes...".* (Hard to see, bothers)
- [ ] (letters) At 150% text size the second link card is cut off at the bottom: only the line "Photo book" of the next item is visible before the box ends, so its description and Link / Not this buttons are hidden and the card looks incomplete. *At: "86 links are waiting for a yes" card, bottom line "Photo book".* (Hard to see, bothers)

### settings-money: what the AI cost and its limit (13)

- [ ] The second waiting question is cut off after 'Add “Ask the shop about delivery to the house” as a' by the floating 'Add, find or ask anything' bar, so its text and its answer buttons are covered and cannot be read or used. *At: Add “Ask the shop about delivery to the house” as a….* (Hard to see, stops you)
- [ ] The bottom row's buttons are cut off by the floating input bar: 'Use' and 'Take off spares' under qwen/qwen4-35b-a3b are half hidden, so the owner can barely see the controls for the last model. *At: Use / Take off spares under qwen/qwen4-35b-a3b, above 'Add, find or ask anything'.* (Hard to see, bothers)
- [ ] The bottom of the 'Use' and 'Take off spares' links for the spare qwen/qwen4-35b-a3b is cut off by the floating 'Add, find or ask anything' bar, so the owner cannot read or tap them properly. *At: below 'A spare' under qwen/qwen4-35b-a3b.* (Hard to see, bothers)
- [ ] The Model list stops abruptly at the spare qwen/qwen4-35b-a3b with no count of further models and no 'By job'/'By service' sections continuing below, so the owner cannot tell whether the page is complete or the rest is loaded elsewhere. *At: Model section bottom, qwen/qwen4-35b-a3b.* (Unclear, bothers)
- [ ] The 'Use AI' switch sits on the last visible row and its lower edge is cut off by the floating 'Add, find or ask anything' bar, so the owner cannot fully see the switch or tap it reliably. *At: 'Use AI' switch at the bottom.* (Hard to see, bothers)
- [ ] 'Models to try when that one fails' is cut off at its lower edge by the floating 'Add, find or ask anything' bar and nothing beneath it is visible, so the fallback list cannot be checked. *At: Models to try when that one fails.* (Hard to see, bothers)
- [ ] The page cuts off 'Phone' at its lower half with only the top of its chevron visible behind the floating bar, so the owner cannot read or reach the next row without guessing. *At: 'Phone' row at the bottom above 'Add, find or ask anything'.* (Hard to see, bothers)
- [ ] The second waiting question is cut off at its lower edge by the floating 'Add, find or ask anything' bar, hiding its 'Your note reads like something to do.' line and whatever answers it has, so I cannot read or answer it. *At: Add “Ask the shop about delivery to the house” as a task? (second question under 'Waiting for a yes').* (Hard to see, bothers)
- [ ] The heading 'Models to try when that one fails' is cut off at its lower edge by the floating 'Add, find or ask anything' bar, so any fallback list beneath it is hidden. *At: 'Models to try when that one fails'.* (Hard to see, bothers)
- [ ] The question under '299 questions are waiting for a yes' is cut off — its second line 'Your note reads like something to do.' is sliced by the bottom of the list with no way to see the rest or answer it. *At: Under '299 questions are waiting for a yes': 'Add “Ask the shop about delivery to the house” as a task?' ... 'Your note reads like something to do.'.* (Hard to see, bothers)
- [ ] The open waiting-questions list shows only one question, sliced in half, with no 'Yes' or 'No' answer controls visible even though the count says 299 are waiting. *At: Waiting for a yes / 299 questions are waiting for a yes.* (Hard to see, bothers)
- [ ] The bottom composer 'Add, find or ask anything' overlaps the lower part of the AI section, crowding the 'Back to normal' link and leaving it unclear whether more settings lie hidden beneath it. *At: Add, find or ask anything field above the bottom bar.* (Hard to see, bothers)
- [ ] (letters) The fixed "Add, find or ask anything" bar sits over the bottom of the section "Models to try when that one fails", so the list starts hidden behind it and any rows under the bar can't be seen or tapped. *At: "Models to try when that one fails" above "Add, find or ask anything".* (Hard to see, bothers)

### settings-alone: what the app may do without asking (13)

- [ ] A floating bar and the bottom navigation cover the bottom of the 'What it may do alone' panel, cutting off the fourth 'Back to normal' link so its words cannot be read or tapped. *At: 'Back to normal' under 'Let quiet projects fall asleep'.* (Hard to see, stops you)
- [ ] (looks) The last 'Back to normal' is cut off by the bottom bar, with only the tops of the letters showing, so it cannot be read or tapped without scrolling. *At: 'Back to normal' under 'Let quiet projects fall asleep'.* (Hard to see, stops you)
- [ ] The last setting, 'Add a task when a deadline or an opportunity calls for one', is cut off at the bottom: only the tops of its 'Alone', 'Ask first' and 'Off' choices show, so it can't be read or tapped. Scrolling down doesn't reveal it because the 'Add, find or ask anything' field and bottom bar cover it. *At: 'Add a task when a deadline or an opportunity calls for one' choices at the bottom of the list.* (Hard to see, bothers)
- [ ] Under 'Models to try when that one fails' the third chip 'deepseek/deepseek-v4.1-flash-1017' is cut off by the 'Add, find or ask anything' field; its full name cannot be read and the lower part is covered. *At: 'Models to try when that one fails', third chip.* (Hard to see, bothers)
- [ ] The open 'What it may do alone' panel covers the next setting 'Pause topics with no news or no interest', whose text is cut off to fragments just above the floating bar; I cannot read that setting without closing the panel. *At: 'What it may do alone' panel and the line 'Pause topics with no news or no interest'.* (Hard to see, bothers)
- [ ] The last setting's 'Alone, Ask first, Off' chips are cut off by the floating bar, so the 'Write decisions and next steps from my notes' choices are only partly visible and the row below is hidden. *At: Under 'Write decisions and next steps from my notes' above the floating 'Add, find or ask anything' bar.* (Hard to see, bothers)
- [ ] The last project row is cut off by the floating 'Add, find or ask anything' bar; only its title 'Balcony garden 2' and the top of its next line are visible, so I cannot read its step or date. *At: 'Balcony garden 2' at the bottom of the 'Working on' list.* (Hard to see, bothers)
- [ ] The only copy of the link to undo the last setting change is half hidden behind the floating 'Add, find or ask anything' bar, so I cannot tell what it belongs to or reach it. *At: 'Back to normal' under 'Let quiet projects fall asleep'.* (Hard to see, bothers)
- [ ] The 'Write decisions and next steps from my notes' setting's chips are cut off behind the floating 'Add, find or ask anything' bar, so I cannot read or tap its 'Alone/Ask first/Off' choices. *At: 'Write decisions and next steps from my notes' above the floating bar.* (Hard to see, bothers)
- [ ] The row 'Fine tuning' is cut off at the bottom by the floating 'Add, find or ask anything' bar, so only the top of its words shows and it cannot be read or tapped; the list also gives no sign whether more rows follow it. *At: 'Fine tuning' row above the floating bar.* (Hard to see, bothers)
- [ ] (dark) The last row’s “Back to normal” link is cut off and mostly hidden behind the search bar, leaving a sliver of blue letters that is unreadable and hard to tap. *At: “Back to normal” below “Let quiet projects fall asleep”.* (Hard to see, bothers)
- [ ] The last setting has no visible value or −/+ controls at all; only its label appears above the floating 'Add, find or ask anything' bar, so this setting cannot be seen or changed. *At: 'Most of the top items one area may take'.* (Doesn't work, small)
- [ ] The floating 'Add, find or ask anything' bar covers the bottom of the list and hides the partly visible setting, so it is unclear what lies beneath it. *At: 'Add, find or ask anything' bar.* (Hard to see, small)

### following: topics, sources, newsletters, opportunities (12)

- [ ] The third card is cut off at the bottom of the scroll area, showing only its headline with the rest hidden under the input bar, so its body, source and age cannot be seen without scrolling and nothing indicates more content lies below. *At: third news card "Fellowship for climate writers opens".* (Hard to see, bothers)
- [ ] The Sources panel runs off under the bottom input bar, so the sentence 'Nobody else has reported this yet.' is cut in half and the rest of the Sources section cannot be seen. *At: Sources panel, line 'Nobody else has reported this yet.' above 'Add to New apps, or ask anything'.* (Hard to see, bothers)
- [ ] The third card's headline 'One diagnosis, two' is cut off by the composer bar, so its title and its source line cannot be read without my having to scroll past the fixed bar. *At: 'One diagnosis, two' card near the bottom.* (Hard to see, bothers)
- [ ] The fixed composer bar 'Add to Cognitive science, or ask anything' covers the topic page's 'What it looks for' section, so its list cannot be read even after scrolling to the bottom; I cannot see what the topic is set to look for. *At: 'What it looks for' and 'Add to Cognitive science, or ask anything'.* (Hard to see, bothers)
- [ ] The last item's title is cut off by the floating composer bar and the bottom of its text cannot be read without scrolling, yet the list appears to be at its end. *At: 'Autism s Paradoxical Nature: Understanding' above 'Add to Cognitive science, or ask anything'.* (Hard to see, bothers)
- [ ] The first visible item's title is cut by the top edge of the scroll ('...not about this' is clipped) and the last row 'Pilot Finds Teacher-Delivered Occupational Therapy…' is sliced in half by the composer bar, so two of the 25 items cannot be read. *At: top clipped line and 'Pilot Finds Teacher-Delivered Occupational Therapy' above the composer.* (Hard to see, bothers)
- [ ] The composer bar 'Add to Cognitive science, or ask anything' sits over the Left out list and slices the last row's title in half, so the end of the list cannot be read. *At: 'Pilot Finds Teacher-Delivered Occupational Therapy Program Feasible in One School - Bioengineer.org' with the bar 'Add to Cognitive science, or ask anything'.* (Hard to see, bothers)
- [ ] The composer bar covers the bottom of the Left out list, so the last row 'PixRenderer: VAE-Free Streaming Generative…' is cut off mid-title and I cannot read it or see whether anything follows it. *At: 'PixRenderer: VAE-Free Streaming Generative' above the 'Add to Cognitive science, or ask anything' bar.* (Hard to see, bothers)
- [ ] The fifth area row is cut off by the floating 'Add, find or ask anything' composer: its subtitle is sliced to half-height and the list simply stops, so I cannot see whether more areas follow or read that row fully. *At: AI, the economy and its rules / 'Not checked yet' and the composer bar.* (Hard to see, bothers)
- [ ] The last area row 'AI, the economy and its rules' has its 'Not checked yet' subtitle cut off by the composer bar, so its status is unreadable. *At: Bottom area row 'AI, the economy and its rules'.* (Hard to see, bothers)
- [ ] The rows stop at 'Bayesian statistics' and then the bar covers the next row, while the handbook says following shows suggested topics and the 'More' list; nothing on screen says more rows follow the covered one or how to reach them. *At: the row hidden under the 'Following Mint needs' bar.* (Hard to see, bothers)
- [ ] The last row's status line is cut off by the composer bar, leaving only the tops of letters, so I cannot read whether the topic was checked. *At: 'Mint needs' row above 'Add, find or ask anything'.* (Hard to see, bothers)

### projects-more: habits, goals and study: adding, changing, ending them (12)

- [ ] The Habits row is hidden behind the Add, find or ask anything bar, so only the tops of its letters show and its count cannot be read. It cannot be tapped reliably from here. *At: Habits row below Goals 3, cut off by the search bar.* (Hard to see, bothers)
- [ ] The Habits row is cut in half by the bottom search bar and the bottom of the screen, so its title and count are barely visible and it cannot be reliably tapped until the list is scrolled to a position that shows it fully. *At: Habits 3 row just above 'Add, find or ask anything'.* (Hard to see, bothers)
- [ ] The Projects footer rows sit with their titles cut off at the lower edge of the scrolling area, with only the top of the 'Habits 3' text showing, so it looks visually broken rather than like a list that continues. *At: Habits 3 row at the bottom of the Projects list.* (Hard to see, bothers)
- [ ] The last habit's controls are cut off below the visible area; only its dots show at the bottom edge, with no sign that more rows are below. *At: bottom of the Habits sheet under the second 'Water the herbs'.* (Hard to see, bothers)
- [ ] The bottom bar overlaps the sheet's last habit, and the empty tappable items 82–85 with no words and the hidden Home indicator cover the bottom of the sheet, so the end of the habits list cannot be seen or reached. *At: bottom edge of the Habits sheet.* (Hard to see, bothers)
- [ ] The folded sections at the bottom of Projects run underneath the floating 'Add, find or ask anything' bar, which covers the Habits row; only the top sliver of its text is visible, so I cannot read the Habits count or tap the row reliably. *At: Habits 2 row, just above the 'Add, find or ask anything' bar.* (Hard to see, bothers)
- [ ] The open Time section runs under the floating 'Add to Book club notes, or ask anything' bar, cutting off the third time entry so only the tops of its letters are visible and it cannot be read. *At: Time section under 'Thursday, 24 December · 25 min'.* (Hard to see, bothers)
- [ ] The Time section is open, but the middle time entry has vanished: only the first 'Thursday, 24 December · 25 min' row is shown even though the list clearly has more entries continuing below it before 'Change' and 'Delete'. *At: Time section between '7 h 5 min this month' and 'Change Delete'.* (Hard to see, bothers)
- [ ] Only the top of the 'Grow the herbs' goal row is visible; the floating 'Add, find or ask anything' bar covers the rest of it, so I cannot read the goal's details or tap it reliably. *At: 'Grow the herbs 1 of 2 done' under 'Goals 3'.* (Hard to see, bothers)
- [ ] The third goal, 'Read ten books', is cut off by the floating 'Add, find or ask anything' bar so only the tops of its letters show; the row with '1 of 2 done' cannot be read or tapped reliably. *At: Goals list, 'Read ten books 1 of 2 done'.* (Hard to see, bothers)
- [ ] (letters) The Add, find or ask anything bar sits over the list and hides whatever comes after Photo book 2, so anything further down the projects cannot be seen or reached. *At: Add, find or ask anything bar at the bottom.* (Hard to see, bothers)
- [ ] The Habits row is cut off by the input bar at the bottom of the scrolling list, with only the tops of the words 'Habits 3' visible, so the row and its count cannot be read or reliably tapped. *At: Habits row below Goals 3, above 'Add, find or ask anything'.* (Hard to see, small)

### post-ideas: ideas for posts (11)

- [ ] The closed card for "A made-up point 61 about printing" shows only the headline and "Any time" with no point or best fit, so a closed card gives nothing to decide on until it is opened; and the next card is cut off by the bottom of the list. *At: A made-up point 61 about printing card; the card below it.* (Unclear, bothers) **Doubt: may only be the made-up data.**
- [ ] The card for "A made-up point 91 about printing" is cut off at the bottom: only the top edge of its blue button is visible with no words, so the action cannot be read or tapped. *At: "A made-up point 91 about printing" card, blue button edge at the bottom of the list.* (Hard to see, bothers) **Doubt: may only be the made-up data.**
- [ ] The fourth idea card is cut off at the bottom by the composer and shows only the top half of its headline, "A made-up point 21 about", so its title and anything below it cannot be read. *At: A made-up point 21 about (fourth card).* (Hard to see, bothers) **Doubt: may only be the made-up data.**
- [ ] The "Add, find or ask anything" bar covers the lower part of the ideas list, so the end of the list sits under the composer rather than being scrollable into view. *At: Add, find or ask anything.* (Hard to see, bothers)
- [ ] The open card 'A made-up point 32 about printing' shows its 'It fits the photo book.' line and 'Any time' tag, but the card is cut off at the 'Add, find or ask anything' bar, so its buttons and any other details below cannot be seen or tapped. *At: card 'A made-up point 32 about printing It fits the photo book. Any time'.* (Hard to see, bothers) **Doubt: may only be the made-up data.**
- [ ] The 'Add, find or ask anything' bar covers the bottom of the open idea card, hiding the 'Substack essay · 800 to 1,500 words' line and anything below it. *At: Add, find or ask anything over the third idea card.* (Hard to see, bothers)
- [ ] The open idea card runs under the 'Add, find or ask anything' bar, cutting off the 'LinkedIn post · under 3,000 characters' suggestion mid-sentence, so its advice and whatever follows cannot be read. *At: 'LinkedIn post · under 3,000 characters: The' above the 'Add, find or ask anything' bar.* (Hard to see, bothers)
- [ ] (looks) The third idea card is cut off mid-word ('differently' sliced) by the 'Add, find or ask anything' bar, with no gap or fade saying more is below. *At: third card 'You finished Sort the photos...' at bottom.* (Hard to see, bothers)
- [ ] (looks) The 'Add, find or ask anything' field and the gear sit in a floating bar that overlaps the list of cards, so the list's end is hidden behind it and the last card cannot be seen whole. *At: 'Add, find or ask anything' bar over the cards.* (Hard to see, bothers)
- [ ] The card 'A made-up point 91 about printing' shows 'It fits the photo book.' and its 'Any time' tag and part of a blue button, but the button's words are hidden under the composer, so the action cannot be read or used on the list. *At: the blue button cut off below 'Any time' on the 'A made-up point 91' card.* (Hard to see, small) **Doubt: may only be the made-up data.**
- [ ] The third idea card is cut off at the bottom by the 'Add, find or ask anything' bar, with its headline and 'Substack · essay · Any time' line hidden behind it, so its content and line are unreadable. *At: Third card 'You decided Print with Printly instead of Home printer because Better paper. Someone choosin…'.* (Hard to see, small)

### findings: every finding of one topic (10)

- [ ] The third finding's small print is cut off after 'Made-up reason it' and the rest of that line (its sources and closing date) is hidden behind the capture field, so I can't read its details. *At: the 'A small model that fits in 2 GB' card: 'news-10350.example · 2 weeks ago · Made-up reason it'.* (Hard to see, bothers) **Doubt: may only be the made-up data.**
- [ ] The third card repeats the 'Made-up reason it' text and is covered at the bottom by the capture field, so its sources and closing date are unreadable. *At: third card 'A small model that fits in 2 GB', small print under its summary.* (Hard to see, bothers) **Doubt: may only be the made-up data.**
- [ ] The open Findings section shows only the line 'Nothing linked yet.', which is cut off behind the capture bar so its lower half is hidden; the bottom bar and capture field sit over the end of the open section, so I cannot read the whole message or tell where the Findings content ends. *At: Findings 0, line 'Nothing linked yet.' above 'Add to Book club notes, or ask anything'.* (Hard to see, bothers)
- [ ] The only note shown under 'Notes 50' stops at 'Mint needs a clay pot, not' and its end is hidden behind the capture field, so I cannot read the whole note or the next one, and there is no visible sign that the list continues. *At: Notes row, 'Ask the shop about delivery... Mint needs a clay pot, not'.* (Hard to see, bothers)
- [ ] The note row under the open 'Notes' section ends mid-sentence at 'Mint needs a clay pot, not' with no ellipsis or continuing row, and any further notes are hidden behind the capture field, so I cannot read the note or tell the list continues. *At: note row 'Ask the shop about delivery to the house… Mint needs a clay pot, not' under 'Notes 50'.* (Hard to see, bothers)
- [ ] The open Findings section is squeezed so that only the top half of the line 'Nothing linked yet.' is visible, cut off by the capture bar below it; I cannot read the message or see where the open section ends. *At: Findings 0 / Nothing linked yet..* (Hard to see, bothers)
- [ ] The third card 'A small model that fits in 2 GB' is cut off at its meta line ('Made-up reason it') by the capture area, so its source, date and remaining details cannot be read and there is no sign how many more items follow. *At: Third news card, 'A small model that fits in 2 GB'.* (Hard to see, bothers) **Doubt: may only be the made-up data.**
- [ ] The third card is cut off mid-line at 'Made-up reason it' with no ellipsis, so its closing date and source count are hidden and nothing shows the card continues. *At: Third card, meta line 'news-10350.example · 2 weeks ago · Made-up reason it'.* (Hard to see, bothers) **Doubt: may only be the made-up data.**
- [ ] The open Decisions section lists 3 decisions, but only the first card is fully readable; the second card is cut off at 'because Better paper' behind the capture field and the third cannot be reached at all. *At: Decisions 3.* (Hard to see, small)
- [ ] The second decision card is cut in half by the capture field, so its date and the rest of its text are hidden and there is no visible sign that more cards follow. *At: Print with Printly instead of Home printer because Better paper (second card).* (Hard to see, small)

### Settings, keys, money and the log (10)

- [ ] The 'Backup and desktop' section is open (its chevron points up), but only the top of 'Backup folder' peeks out, cut off by the bottom bar; the desktop switch, repository field and Still needed list are below the visible area and there is no clue that more content is hidden there. *At: 'Backup and desktop' expanded section, cut-off 'Backup folder' line above the 'Add, find or ask anything' bar.* (Takes long, bothers)
- [ ] The switch 'Keep a copy on my desktop' is visible, but the repository field and the 'Still needed' list are below it and only the top edge of a box peeks out above the composer, with no indication of what it is or that it is part of this section. *At: 'Keep a copy on my desktop' switch and the cut-off box below it in 'Backup and desktop'.* (Hard to see, bothers)
- [ ] The bottom bar covers the last line of the open 'Backup and desktop' section and the desktop copy switch isn't visible at all, so I can't tell whether the section has more to show or scroll through it from here. *At: 'Backup and desktop' section, below 'Bring things in'.* (Hard to see, bothers)
- [ ] **The feature itself:** The text 'owner/notes-backup' is visible in the repository field and was saved, but no 'Still needed' line is visible on the screen and the field label uses different words, so whether the repository is accepted cannot be seen; the row is also only reached after scrolling and the keyboard covers the bottom.
- [ ] The last setting, “Most of the top items one area may take”, has only its heading visible; the value and its controls are cut off below, behind the bottom bar. *At: “Most of the top items one area may take” at the bottom of Fine tuning.* (Hard to see, bothers)
- [ ] The last setting's controls are covered by the floating "Add, find or ask anything" bar and the bottom navigation, so its −, value and + can't be seen or tapped and the end of the list can't be reached. *At: "Most big-news notifications in a day" at the bottom of Fine tuning, under the "Add, find or ask anything" bar.* (Hard to see, bothers)
- [ ] The open 'How it's going' section is cut off just below its first two lines: the words 'Not counted yet' are sliced in half and anything further down cannot be read, so I cannot see the whole report. *At: 'How it's going' section, line 'Not counted yet' just above the 'Add, find or ask anything' bar.* (Hard to see, bothers)
- [ ] The report text is cut off at the bottom: the line after 'Phone: Google sdk_gphone64_x86_64, Android 15' is sliced so it cannot be read, and the rest of the report is hidden behind the 'Add, find or ask anything' bar, so I cannot see the whole report I made. *At: One app report, the line below 'Phone: Google sdk_gphone64_x86_64, Android 15'.* (Hard to see, bothers)
- [ ] The 'Search the log' field sits at the very bottom and is cut off by the bottom add bar, so only the top half of the words is visible and the field is squeezed against the bar. *At: Search the log field below '87 questions are waiting for a yes'.* (Hard to see, bothers)
- [ ] The log is hidden at the very bottom of Settings, behind the fixed 'Add, find or ask anything' bar. The header 'Today' is cut off by that bar and no older diary days are visible; you have to keep scrolling past controls that look like the end of the page. *At: 'Today' under 'Search the log' and 'All / Mine / By the app / In-app AI'.* (Hard to see, bothers)

### digests: older digests (9)

- [ ] The day list runs down under the always-visible 'Add, find or ask anything' bar, so 'Sunday, 6 December · 0 things' is cut in half and hidden behind it. I cannot read or tap that day. *At: Sunday, 6 December · 0 things, behind 'Add, find or ask anything'.* (Hard to see, bothers)
- [ ] The last card 'India's central bank bought more' is cut off partway down its headline with no sub-line, and the 'Add, find or ask anything' bar covers what follows it, so I cannot read the full headline or see whether more cards exist. *At: 'India's central bank bought more' above the 'Add, find or ask anything' bar.* (Hard to see, bothers)
- [ ] The day row 'Wednesday, 23 December · 0 things' is cut off at the bottom by the fixed 'Add, find or ask anything' bar, showing only the top of its letters, so I cannot read it fully without knowing to scroll. *At: Bottom of the list just above 'Add, find or ask anything'.* (Hard to see, bothers)
- [ ] The day list ends against the fixed 'Add, find or ask anything' bar, which cuts through the row 'Wednesday, 23 December · 0 things' so its text is clipped and cannot be read fully. *At: partially visible 'Wednesday, 23 December · 0 things' row above the bottom bar.* (Hard to see, bothers)
- [ ] The last finding card is cut off behind the composer bar with only a sliver of white showing and no readable text, so I can't tell what it is or reach it. *At: card edge above 'Add, find or ask anything'.* (Hard to see, bothers)
- [ ] The last card is cut off by the composer bar, showing only 'India's central bank bought more' with no source line or date, so I cannot see or reach the rest of it. *At: Cut-off card above 'Add, find or ask anything'.* (Hard to see, bothers)
- [ ] The 'Check this one' button is cut off at the bottom edge of the card and sits half behind the composer bar, so it is barely reachable as a control. *At: 'Check this one' at the foot of the 'India's central bank bought more gold' card.* (Hard to see, bothers)
- [ ] The fifth finding card is cut off at the bottom by the fixed 'Add, find or ask anything' bar, showing only the title 'India's central bank bought more' with its second line sliced, so I cannot read it or tap it cleanly. *At: The partially visible card 'India's central bank bought more' above the bottom input bar.* (Hard to see, small)
- [ ] The last finding card is cut off behind the composer bar so only 'India's central bank bought more' shows; there is no visible way to scroll to the rest of the card or its source line. *At: Bottom card above 'Add, find or ask anything'.* (Hard to see, small)

### projects: all projects, goals, habits, study (8)

- [ ] The last section heading, 'Add to…', is cut off by the input box, and there is no visible explanation of what it is or how to reach it. I cannot tell what was cut off or whether more of the project page is hidden below the input box. *At: Faint blue text cut off under 'Time' at the lower edge of the list, above 'Add to Balcony garden, or ask anything'.* (Hard to see, bothers)
- [ ] The lessons list shows three history entries with a fourth row, 'Balcony garden 6', with a chevron, and another line starting 'Link to…' cut off at the bottom of the card; it is unclear what the fourth row and the cut-off link are for. *At: Lower part of 'What your other projects taught you' card.* (Hard to see, bothers)
- [ ] The decision card is again cut off at its second line and the rest of the text is hidden, with no visible control to expand or scroll the card; the decision cannot be read in full. *At: 'Water with GreenDrop' / 'instead of Home printer' card.* (Hard to see, bothers)
- [ ] The Decisions row shows only the first decision card and cuts it off before any second or third decision; with '3' shown there is no sign of where the other two are, so they cannot be reached. *At: Decisions 3.* (Takes long, bothers)
- [ ] The 'Photo book 2' row is cut off at the bottom by the floating add bar, so its 'Next step' line and 'Last worked on' line are partly hidden and the row cannot be read or reached without scrolling. *At: Photo book 2 row above the 'Add, find or ask anything' bar.* (Hard to see, bothers)
- [ ] The bottom project row 'Photo book 2' is half-hidden behind the floating add bar: its 'Next step' and 'Last worked on' lines are cut off to a sliver, so I cannot read the row or tell whether the list ends there. *At: 'Photo book 2' row at the bottom of Working on.* (Hard to see, bothers)
- [ ] The Habitings row is cut in half by the floating add bar: only the tops of the letters ('Habit...') and part of its number remain visible, so I cannot read it or tell whether it can be tapped. *At: Habits 4 row just above the 'Add, find or ask anything' bar.* (Hard to see, bothers)
- [ ] The 'January 2027' heading has no days beneath it, so the calendar appears cut off and I cannot tell whether later months can be chosen or whether the list ends there. *At: 'January 2027' at the bottom of the calendar, just above 'Save'.* (Hard to see, small)

### fine-tuning: the finer settings (8)

- [ ] The heading “Days until an unanswered question fades” is cut off by the floating “Add, find or ask anything” bar, and its value and controls are hidden below that bar, so I cannot read or adjust this setting. *At: Days until an unanswered question fades.* (Hard to see, stops you)
- [ ] The heading “Most of the top items one area may take” has no number, no minus or plus, and no field under it; only a sliver of a divider shows before the bottom bar, so this setting's control is missing or cut off and cannot be changed. *At: “Most of the top items one area may take” at the bottom of Fine tuning.* (Hard to see, bothers)
- [ ] The value “30” of the last setting is cut off at the bottom by the floating “Add, find or ask anything” bar, so the number is only half visible. *At: “Days between checks on what a sleeping project relies on” — the field showing 30.* (Hard to see, bothers)
- [ ] The last setting is half hidden by the floating 'Add, find or ask anything' bar, and its minus/plus controls are covered or missing. The bar stays over the list while scrolling. *At: Days between checks on what a sleeping project relies on.* (Takes long, bothers)
- [ ] The last setting, “Longest gap between looks at a topic, in days”, has its value 30.0 and its minus and plus cut off behind the floating “Add, find or ask anything” bar and the bottom bar, so its controls cannot be read or used. *At: Longest gap between looks at a topic, in days — 30.0.* (Hard to see, bothers)
- [ ] The label “Days until an unanswered question fades” appears at the bottom, but its value and minus and plus are completely hidden behind the floating “Add, find or ask anything” bar, so I cannot see or adjust this setting. *At: Days until an unanswered question fades.* (Hard to see, bothers)
- [ ] (letters) The last "Back to normal" link is cut off at the bottom by the "Add, find or ask anything" bar; its lower half of the letters is hidden, so the word is hard to read and the link looks squeezed against the bar. *At: "Back to normal" under the 6 setting.* (Hard to see, bothers)
- [ ] The bottom of the list is covered by the floating “Add, find or ask anything” bar, and nothing indicates that the list continues underneath it. *At: Bottom of the list above “Add, find or ask anything”.* (Hard to see, small)

### newsletters: newsletters and one issue (7)

- [ ] The last topic row's status line is cut off by the bar below, so the reader cannot see the full age or the 'No answer since' message. *At: AI, the economy and its rules.* (Hard to see, bothers)
- [ ] The second 'How to get one' part shows a downward arrow and folded, but under it the top edge of an empty outlined box is cut off by the bottom input bar; I cannot see whether that box holds the DeepSeek key field or what its label is. *At: 'How to get one' under DeepSeek / the cut-off box above 'Add, find or ask anything'.* (Hard to see, bothers)
- [ ] The page ends at the Exa section's 'How to get one' with its heading cut off by the bottom input bar, so I cannot see whether an Exa key field, Save or Test it exists below. *At: cut-off line under 'Get a key at dashboard.exa.ai/api-keys'.* (Hard to see, bothers)
- [ ] The Exa 'How to get one' heading at the very bottom is cut off by the 'Add, find or ask anything' bar, showing only the tops of its letters and an arrow, so the reader cannot tell what it says or tap it reliably. *At: bottom of the Exa section, above the input bar.* (Hard to see, bothers)
- [ ] The fifth topic row's 'Not checked yet' line is cut off by the bottom input bar, so its status cannot be read. *At: 'AI, the economy and its rules' row, 'Not checked yet'.* (Hard to see, bothers)
- [ ] (looks) The list row's second line is cut off by the bottom input bar; the text "Not checked yet" is only half shown. *At: Last row "AI, the economy and its rules".* (Hard to see, bothers)
- [ ] (dark) The open row's second line is cut off by the bar above the bottom nav, so I can only see the top halves of the letters and can't read the status. *At: last list row 'AI, the economy and its rules' — the line under it reads only 'Not checked yet' cut in half.* (Hard to see, bothers)

### notes: every note (6)

- [ ] (looks) The fifth note card is cut off at the bottom and its lower half, including its filing and age line, sits behind the "Add, find or ask anything" bar; you cannot read or tap that part of the card. *At: card "Keep the receipts in the blue" under December, just above "Add, find or ask anything".* (Hard to see, stops you)
- [ ] The last card 'A made-up point 91 about printing' is cut off at the bottom edge by the input bar, with the second line half hidden, so the card cannot be read in full. *At: 'A made-up point 91 about printing' card at the bottom.* (Hard to see, bothers) **Doubt: may only be the made-up data.**
- [ ] The last note card is cut off by the bottom area: only 'Keep the receipts in the blue' is visible, the rest of the note is hidden with no hint it continues. *At: Keep the receipts in the blue… card above 'Add, find or ask anything'.* (Hard to see, bothers)
- [ ] (letters) The second note's filing line is cut off behind the bottom bar, and its lower half is covered, so the note shows no full filing, age, thumbnail or tags. *At: Card 'पौधों को शाम को पानी दें।' — 'Photo book 6 · 12 minutes ago' and everything below it.* (Hard to see, bothers)
- [ ] The last card 'A made-up point 91 about printing' is cut off at the bottom by the input bar, hiding its second line and any filing or age. *At: 'A made-up point 91 about printing' card above 'Add, find or ask anything'.* (Hard to see, small) **Doubt: may only be the made-up data.**
- [ ] (letters) The text in the filter row sits crammed against the bottom bar and the note list is squeezed so only one and a half cards are visible at 150% letters. *At: Filter row 'Topic Date Project Filter' down to 'December'.* (Hard to see, small)

### topic: one topic I follow (6)

- [ ] The second 'What it looks for' box is visible only as a thin beige sliver under the first sentence chip, with its text cut off, so I can't read what else the topic looks for. *At: the beige box directly below 'Growth, inflation and interest rate decisions in large economies'.* (Hard to see, bothers)
- [ ] The 'Add to The world economy, or ask anything' bar sits over the bottom of the page and hides the second 'What it looks for' chip as a thin sliver; the rest of the page below it (Left out, Where it looks, sources, Add a source) cannot be seen or scrolled to. *At: 'What it looks for' section under the 'Add to The world economy, or ask anything' bar.* (Hard to see, bothers)
- [ ] A third finding card is started ('India's central bank bought more gold') but its heading is cut in half and the rest of the card is hidden behind the 'Add to The world economy, or ask anything' composer, so that item cannot be read, scrolled to or tapped. *At: The cut-off card under 'A small model that fits in 2 GB' and the 'Add to The world economy, or ask anything' box.* (Hard to see, bothers)
- [ ] The expanded card's action buttons ('Save', 'Dig deeper', maybe others) sit behind the 'Add to The world economy, or ask anything' composer, and only the top edge of the blue button is visible; I cannot read or reliably tap the actions or know whether the card ends above the composer. *At: Buttons under 'Sources' in the expanded 'India's central bank bought more gold' card.* (Hard to see, bothers)
- [ ] The third finding card is again cut off by the 'Add to The world economy, or ask anything' composer, with its title half visible and its text hidden before the Older, What it looks for, Left out and Where it looks sections can be reached. *At: India's central bank bought more gold (third card) above the composer.* (Hard to see, bothers)
- [ ] (letters) The second finding card is cut off after its first line, "Newmont Stock And 2", by the bottom input area, so the rest of its title and any details cannot be read. *At: Card "Newmont Stock And 2" above "Add to The world economy, or ask anything".* (Hard to see, bothers)

### source: one source (6)

- [ ] Between the second source row and the input bar there is a blue underlined sliver of a link that is cut off at the card edge; nothing of its text shows, so any action there is unreadable and unusable. *At: Bottom of the card, below the second news-10925.example row.* (Hard to see, bothers)
- [ ] The second card's body is cut off mid-sentence — "Made-up full text for finding 10896" is sliced through the letters — by the input bar, so the rest of the card and any link beneath it cannot be read or reached without guessing to scroll. *At: bottom of the card "Fellowship for climate writers opens", line "Made-up full text for finding 10896".* (Hard to see, bothers) **Doubt: may only be the made-up data.**
- [ ] The third card's headline, body and meta line are cut off by the bottom input bar; only the heading and the top of the text show, so the card's content and any action on it cannot be read or reached without guessing to scroll behind the bar. *At: Third card 'Printly raises its price' above 'Add to New niches for private equity, or ask anything'.* (Hard to see, bothers)
- [ ] The third card is cut off by the bottom input bar, so its text and date cannot be read without guessing to scroll behind the bar. *At: third card "Printly raises its price" above the input box.* (Hard to see, bothers)
- [ ] The list is cut off at 'New apps' with the last row running under the bottom edge; nothing shows whether more topics are below or that the list scrolls. *At: 'New apps' at the bottom of the sheet.* (Hard to see, bothers)
- [ ] The third card is cut off by the bottom input bar, so its source, date and tag cannot be read without scrolling behind the bar. *At: third card 'Printly raises its price ... 84 tonnes'.* (Hard to see, bothers)

### settings-digest: when the digest is ready, notifications (6)

- [ ] The row "Pause topics with no news or no interest" has its choice pills cut off by the composer bar, so the row's options can be neither read nor tapped. *At: Pause topics with no news or no interest — the partially visible "Alone / Ask first / Off" pills above "Add, find or ask anything".* (Hard to see, bothers)
- [ ] The log's filter pills ("All", "Mine", "By the app", "In-app AI") are cut off after only the top edge of the chosen pill and the pale tops of the others, so their labels cannot be read and the pills cannot be tapped. *At: row of filter pills under "Search the log".* (Hard to see, bothers)
- [ ] The log's filter pills ("All", "Mine", "By the app", "In-app AI") are cut off after only the top edge of the chosen pill and the pale tops of the others, so their labels cannot be read and the pills cannot be tapped. *At: the row of pills just below the composer "Add, find or ask anything".* (Hard to see, bothers)
- [ ] The app report is cut off by the composer bar, so the Phone line and the rest of the report are unreadable and unreachable. *At: One app report text above the 'Add, find or ask anything' field.* (Hard to see, bothers)
- [ ] The "One app report" text in the card is clipped after "Made: 2026-12-26 05:13...", so I cannot read which report this card is, and it covers the "Following" tab on the bottom bar. *At: One app report card at the bottom left, over the bottom bar.* (Hard to see, bothers)
- [ ] The app report text stops mid-line at "Phone: Google sdk_gphone64_x86_64, Android 15" because the composer bar covers the rest, so I cannot read the remaining report. *At: App report below "One app report".* (Hard to see, bothers)

### projects-empty: the same with nothing yet (4)

- [ ] The Notes row is half hidden behind the floating input bar; its count and chevron are clipped, so I cannot read or tap it. *At: Notes 0 at the bottom of the page, behind “Add to Test project, or ask anything”.* (Hard to see, stops you)
- [ ] The Projects heading at the bottom of the goal page is cut in half by the chat box, so I cannot see the linked project row the handbook promises under it. *At: “Projects” just above “Add, find or ask anything”.* (Hard to see, bothers)
- [ ] The Tasks row is open with an up chevron and shows 'No tasks here.' with 'Add a task', yet the Notes row beneath is cut off by the bottom bar so its label, count and chevron are sliced and cannot be read or tapped. *At: Notes 0 row above the input bar.* (Hard to see, bothers)
- [ ] The Notes row is half hidden behind the floating input bar; its count and chevron are clipped, so I cannot read or tap it. *At: Notes 0 row below Add a task.* (Hard to see, bothers)

### tasks: all tasks (4)

- [ ] The opened task is expanded in place inside the list, and the rows under it ('Choose the book list', 'Water the herbs') are cut off and run behind the 'Add, find or ask anything' bar, so I can't see or reach them. *At: The tasks below the opened 'Water the herbs' card, above the 'Add, find or ask anything' bar.* (Hard to see, bothers)
- [ ] The task 'Choose the book list' has its 'From Thursday' line cut off behind the 'Add, find or ask anything' bar, so the row is unreadable and its date cannot be seen. *At: Last Soon row, 'Choose the book list'.* (Hard to see, bothers)
- [ ] (letters) At 150% letters the seventh task's title is cut in half by the floating 'Add, find or ask anything' bar; only the tops of the letters show and the row below it is hidden, so I cannot read or tap that task. *At: the last 'Water the herbs' row, just under the 'From Thursday' row and behind 'Add, find or ask anything'.* (Hard to see, bothers)
- [ ] The last row 'Choose the book list / From Thursday' has its date line clipped by the 'Add, find or ask anything' bar, so the row is unreadable and cannot be reached fully. *At: last Soon row behind 'Add, find or ask anything'.* (Hard to see, small)

### opportunities: grants, jobs, calls that fit me (4)

- [ ] The fourth card, 'Balcony garden', shows its text and 'Touches your choice of Printly' but is cut off at the bottom of the card list above the input bar, with no 'Link' or 'Not this' action visible and no scroll hint, so its controls cannot be reached. *At: 'Balcony garden' card at the bottom of the list.* (Hard to see, stops you)
- [ ] The fourth row 'Balcony garden' is cut off at the bottom of the card: its 'Link' and 'Not this' actions are not visible, so I cannot see or reach its controls without guessing to scroll. *At: 'Balcony garden' row.* (Hard to see, bothers)
- [ ] The fifth card is cut off at the bottom of the list: its name 'Book club notes' and price line show, but its 'Link' and 'Not this' actions are sliced by the input bar, so they cannot be read or tapped. *At: 'Book club notes' card above 'Add, find or ask anything'.* (Hard to see, bothers)
- [ ] The fifth card's name and text are visible, but its 'Link' and 'Not this' actions are cut off at the bottom by the input bar, so they cannot be read or used. *At: fifth card 'Book club notes' / 'Touches your choice of Printly'.* (Hard to see, bothers)

### project-sheets: settings, finishing, splitting, deleting a project; one decision (4)

- [ ] The line 'Your day' is cut through by the composer bar: only the tops of the letters and the task name 'Planned today: Measure the ledge' are visible, so the task row cannot be read and looks half covered. *At: 'Your day' row just above 'Add, find or ask anything'.* (Hard to see, stops you)
- [ ] The link control promised by the handbook is cut off at the bottom of the lessons card, hidden behind the composer bar, so I cannot read or tap 'Link to Photo book 5'. *At: 'Link to Photo book 5' at the bottom of the lessons card, behind 'Add to Balcony garden 2, or ask anything'.* (Doesn't work, bothers)
- [ ] The row 'Phone' is cut off by the composer bar: only the top of the letters 'P…' is visible, so the row and whatever follows it cannot be read or tapped. *At: 'Phone' above 'Add, find or ask anything'.* (Hard to see, bothers)
- [ ] The 'Time' section is listed with a chevron like the other sections, but its header is cut off by the composer bar and no count or what is inside is visible, and the bottom of the section is hidden behind the 'Add to Balcony garden 2, or ask anything' box, so I cannot tell how much time is recorded or whether the section is open or closed. *At: 'Time' row above the composer.* (Hard to see, bothers)

### Projects (4)

- [ ] The decision card's Share and Check back controls are cut off at the bottom edge of the card, so they are barely visible and partly hidden behind the input box. *At: Share and Check back under the Water with GreenDrop decision.* (Hard to see, bothers)
- [ ] The second decision card is cut off by the "Add to Photo book, or ask anything" bar, so its date and any text below "because Better paper" cannot be seen. Scrolling is not possible because the list is already inside the page. *At: Second decision card "Water with GreenDrop instead of Home printer because Better paper" at the bottom of the Decisions section.* (Hard to see, bothers)
- [ ] The open Settings section's content is cut off behind the input bar; only the tops of the words "Backup folder" are visible, so I cannot read or reach the rest of the section without guessing to scroll. *At: Open "Backup and desktop" section, text under the heading, behind "Add, find or ask anything" bar.* (Hard to see, bothers)
- [ ] The Findings section is open but shows only the cut-off line "Nothing linked yet." and no finding to undo a removal on, so the Undo action cannot be tried here. *At: Findings 0 / "Nothing linked yet." on the Photo book screen.* (Takes long, small)

### today: where things stand, what is next and the digest (3)

- [ ] The digest area under the link card is cut off at the bottom left of 'has risen for 4 months in a row.' with no scroll indicator, and the block has no heading saying it is a digest, so the content is visibly clipped. *At: Central banks bought 58 tonnes of gold last month. Buying has risen for 4 months in a row..* (Hard to see, stops you)
- [ ] The news card's summary line 'Central banks bought 58 tonnes of gold last month. Buying has risen for 4 months in a row.' is cut off at the bottom by the next card edge, so only the top half of the second line is readable. *At: 'Central banks bought 58 tonnes of gold last month. Buying…'.* (Hard to see, bothers)
- [ ] (looks) The waiting-question card's text is cut off at the bottom by the floating input bar; the last line is sliced in half and the card's ending, including any answer buttons, is hidden behind the bar. *At: "Central banks bought 58 tonnes of gold last month. Buying has risen for 4 months in a row." under "90 links are waiting for a yes".* (Hard to see, bothers)

### likes: what it thinks I like (3)

- [ ] The third model deepseek/deepseek-v4.1-flash-1017 shows only its name; its cost, status and its Use / Take off spares controls are cut off where the screen ends behind the bottom bar, and there is nothing to scroll to them, so it can't be used or removed. *At: deepseek/deepseek-v4.1-flash-1017 row at the bottom of the AI and money part.* (Doesn't work, bothers)
- [ ] Tapping the folded “Backup folder” heading opened only a thin gap showing the cut-off bottoms of letters, so the section's content cannot be read. *At: “Backup folder” under “Backup and desktop”.* (Hard to see, bothers)
- [ ] The heading “Backup folder” is cut in half by the floating “Add, find or ask anything” bar, so what the open section contains is hidden behind it. *At: “Backup folder” just above the “Add, find or ask anything” bar.* (Hard to see, bothers)

### today-sheets: choosing the blocks of Today, catching up after days away (3)

- [ ] 'Add a line' is cut off at the bottom edge of the card by the floating 'Add, find or ask anything' field, so the control is half-hidden and may be hard to tap. *At: Add a line.* (Hard to see, bothers)
- [ ] The 'Photo book' card is cut off at the bottom by the floating 'Add, find or ask anything' bar with no visible scroll cue, so the project title card appears unfinished and its lower part cannot be seen. *At: Pick up again / Photo book.* (Hard to see, bothers)
- [ ] The card labelled 'Pick up again' shows only the title 'Photo book' cut off by the floating 'Add, find or ask anything' bar, with nothing saying it opens the project. *At: Pick up again — Photo book.* (Hard to see, bothers)

### Goals, habits and study (3)

- [ ] A line at the bottom of the page is cut off by the box that floats over it, so I can only see the tops of the letters and cannot read or tap it. *At: "Add a line" just above the "Add to Photo book, or ask anything" box.* (Hard to see, bothers)
- [ ] The second decision card is covered by the floating “Add to Photo book, or ask anything” box, so its “because Better paper” line is cut off and cannot be read or tapped. *At: Second “Water with GreenDrop” decision card, above the “Add to Photo book, or ask anything” box.* (Hard to see, bothers)
- [ ] The heading above the bottom bar is cut off so only the tops of the letters show, and its text cannot be read. *At: "Today" heading just below the All / Mine / By the app / In-app AI chips, at the top edge of the bottom bar.* (Hard to see, bothers)

### Following: topics, sources and newsletters (3)

- [ ] The third card's source line is cut off mid-word after 'Made-up reason it', so the rest of its reason and source details cannot be read. *At: third card at the bottom of the list: 'A small model that fits in 2 GB'.* (Hard to see, bothers) **Doubt: may only be the made-up data.**
- [ ] The second “What it looks for” item is cut off at the bottom by the floating “Add to The world economy, or ask anything” bar, so its ending cannot be read. *At: “Trade, tariffs and oil, and new forecasts from the IMF,” under “What it looks for”.* (Hard to see, bothers)
- [ ] The second “What it looks for” item is cut off at the bottom by the floating “Add to The world economy, or ask anything” bar, so its ending cannot be read. *At: “What it looks for” list, second item.* (Hard to see, bothers)

### Outside the app: sharing, widgets, notifications and the night (3)

- [ ] Under the open 'Backup and desktop' row the next line is cut off by the bottom search bar, so only the tops of the letters ('Backup folder') are visible and that entry cannot be read or tapped without knowing to scroll. *At: Settings, under 'Backup and desktop', line 'Backup folder' clipped above 'Add, find or ask anything'.* (Hard to see, bothers)
- [ ] The open 'Backup and desktop' group is cut off: only the top of the 'Backup folder' line is visible and the rest of the group is covered by the 'Add, find or ask anything' bar at the bottom. I can see the folder heading but not the folder line or any related controls. *At: 'Backup and desktop' / 'Backup folder' just above the 'Add, find or ask anything' bar.* (Hard to see, bothers)
- [ ] The 'Waiting for a yes' heading is cut off horizontally and partly covered by the 'Add, find or ask anything' bar, so its text cannot be read. *At: bottom of Settings, above the 'Add, find or ask anything' field.* (Hard to see, bothers)

### digest: the news of the day about what I follow (2)

- [ ] The Notes list is cut off at the bottom by the add field and bottom bar, leaving only the tops of letters visible under the 'Notes 50' row, so I cannot read that next row or know what it is. *At: Below the 'Notes 50' row at the bottom of the list.* (Hard to see, bothers)
- [ ] The second 'Keep the old printer…' card is cut off behind the add field, with only the tops of its letters visible, so I cannot read the next decision. *At: Second card under 'Decisions 3', text cut off above 'Add to Photo book 2, or ask anything'.* (Hard to see, bothers)

### Opportunities and post ideas (2)

- [ ] The profile says "Not filled in 14" but only eight fields (City through Field of work) are listed, and the screen cuts off right after "Field of work" with no visible end to the list or way to see the remaining six. I can't tell how many fields there are or reach the rest without guessing that the area below scrolls. *At: "Not filled in 14" and the list ending at "Field of work" above the "Add, find or ask anything" bar.* (Hard to see, bothers)
- [ ] The last part of the card, "Where it could go", is cut off mid-sentence by the bottom of the screen, so I can't read where the idea could go in full. *At: "Where it could go" section: "Substack essay · 800 to 1,500 words: The".* (Hard to see, bothers)

### Lines you can type in the box (2)

- [ ] The 'Photo book' project opens on the Projects tab, but the line 'Add a line' is cut off by the bottom input bar, and the 'Checking what changed outside...' text sits with no indication of what it is waiting for. I can see the top of 'Add a line' only partially, so its lower half and anything after it are hidden behind the input box. *At: 'Add a line' just above the 'Add to Photo book, or ask anything' box.* (Hard to see, bothers)
- [ ] The last setting's choice buttons are cut off above the 'Add, find or ask anything' bar, leaving only the tops of the buttons and no readable labels. *At: 'Pause topics with no news or no interest' buttons.* (Hard to see, small)

### following-empty: the same with nothing yet (1)

- [ ] (letters) The last topic 'US household debt' has no room below it: the floating 'Add, find or ask anything' bar sits right against its title and covers the space where its 'Not checked yet' line and arrow would appear, so it looks different from the other topics and its status can't be seen. *At: 'US household debt' just above the 'Add, find or ask anything' bar.* (Hard to see, bothers)

### project: one project: its work, tasks, notes, decisions, time (1)

- [ ] The Decisions section is open and its count says 3, but only two decision cards are visible and the third is a white card shape cut off at the bottom behind the add bar. There is no scroll, so its words are unreachable here. *At: Decisions 3 section, third card under 'Water with GreenDrop ... 26 November'.* (Hard to see, bothers)

### task: one task (1)

- [ ] The questions card is already expanded, showing questions, but the top row still offers 'Add it No'; the third question is cut off at the bottom of the card with no 'Add it No' buttons visible, so it cannot be answered without scrolling past the card edge. *At: third question 'Add “Write down what the printer charged” as a task?' in the 267 questions card.* (Hard to see, bothers)

### profile: what the app knows about me (1)

- [ ] The 'Not filled in' list says 12 but shows only six rows (City to Field of work) and ends there, so the other six empty fields cannot be seen or reached. *At: 'Not filled in 12' list, ending after 'Field of work'.* (Hard to see, bothers)

### first-start: the first pages after installing (1)

- [ ] The open Phone section runs down behind the floating 'Add, find or ask anything' box and the bottom bar, so the blue 'Set it up' link under 'Bring in your notes and projects?' is cut off mid-letters and cannot be tapped; the notes-import setup cannot be reached from here. *At: 'Set it up' under 'Bring in your notes and projects?' at the bottom of the Phone section.* (Hard to see, bothers)

### study: learning one subject with questions (1)

- [ ] The last model's 'Use' and 'Take off spares' buttons are cut off half-way down by the bottom edge of the content, leaving only the tops of the letters visible, so I cannot read or tap them. *At: deepseek/deepseek-v4.1-flash-1017 row: partially cut 'Use' and 'Take off spares'.* (Hard to see, bothers)

### box-commands: typed commands: finding, asking, deleting, bringing back, showing less, undoing (1)

- [ ] The last row's buttons are cut off behind the search box, so the options under 'Add a task when a deadline or an opportunity calls for one' are hidden and I cannot see or read which are enabled. *At: Add a task when a deadline or an opportunity calls for one — buttons behind the 'Add, find or ask anything' bar.* (Hard to see, bothers)

### Today and the digest (1)

- [ ] The Walk line at the bottom of Today is clipped: the text '2 of the last 7 days. Today keeps it on track' is cut off along its lower edge, so the row cannot be read in full. *At: Walk row, '2 of the last 7 days. Today keeps it on track'.* (Hard to see, bothers)

### Notes (1)

- [ ] The Notes list shows the last note's words cut off by the bottom bar, and there is no saved pages fold visible anywhere on the list or in the notes opened so far, so the feature cannot be found or tried. *At: Notes list, bottom note "Sort the photos by month first. Ask the shop about delivery to".* (Hard to see, bothers)

## Said to be unreachable even by scrolling (7)

**Not settled.** The same place as above, but the tester says that scrolling didn't bring the rest. In the code these pages scroll to their end. Only a phone can tell.

### settings: all settings, health and the log; start at the top (3)

- [ ] The list ends at the 'Search the log' field with the floating bar below; the diary days with their undo, and 'Recently deleted' sit below and cannot be reached, since scrolling here does not reveal them. *At: field 'Search the log'.* (Takes long, stops you)
- [ ] The Phone group the handbook describes now exists as a row, but the list stops after 'How it's going' with only 'Make a report' and a cut-off 'Waiting for a yes' visible; there is no scrolling that reveals the diary, 'Recently deleted', or the rest of the lower half. *At: after 'How it's going' and 'Make a report'.* (Takes long, bothers)
- [ ] The list still ends after the two health lines with the floating 'Add, find or ask anything' bar below; 'Make a report', 'Waiting for a yes', the diary and 'Recently deleted' are not visible and scrolling does not reveal them. *At: bottom of Settings list under 'How it's going'.* (Takes long, bothers)

### settings-keys: typing the keys of AI and search services, and their order (2)

- [ ] The search pill covers the bottom of the Exa block, and the only visible way past it is the pill and bottom bar; the handbook's later blocks (Tavily, Brave, GitHub, Mail, Desktop passphrase, What leaves this phone) are not reachable by scrolling past this point. *At: "Add, find or ask anything" pill over the bottom of the Exa block.* (Hard to see, bothers)
- [ ] The list still stops at the Tavily "Test it" link behind the search pill and bottom bar, with no status, no Brave, GitHub, Mail, Desktop passphrase or "What leaves this phone" section reachable, though the handbook says they follow. *At: "Test it" under "Tavily key" and the "Add, find or ask anything" bar.* (Takes long, bothers)

### following-empty: the same with nothing yet (1)

- [ ] The folded 'Ready to follow · 24' now opens, but the list under it is cut off by the composer after only the first row of chips; the remaining 22 topics are hidden behind the composer and cannot be scrolled to, so I cannot reach them. *At: 'Ready to follow · 24' and the chips 'Japanese policy', 'US household debt' above the composer.* (Takes long, bothers)

### digests: older digests (1)

- [ ] The last card's top edge is cut off behind the fixed 'Add, find or ask anything' bar, and the row 'A small model that fits in 2 GB' (item 9) sits below it with nothing visible describing what it is or where it belongs; scrolling cannot reveal it. *At: bottom of the day digest, below 'Printly raises its price'.* (Hard to see, small)

## The bottom of a sheet, mostly "Delete" in More (33)

**Half a fault.** The sheet scrolls, so by the code the last row can be reached, though two lines say it can't. But the More menu has about 11 rows, more than fit, and "Delete" is the one that is cut in half. The list of topics has the same trouble. Nothing shows that there is more.

### notes-empty: the same with nothing yet (6)

- [ ] The last row, 'Delete', is cut off by the bottom edge and the navigation bar, so the word and the whole row are only half visible and can barely be tapped. *At: Delete row at the bottom of the sheet.* (Hard to see, bothers)
- [ ] The 'More' sheet gives no sign that it can be scrolled, and the bottom navigation bar covers the last row, so I cannot tell if more actions are hidden below 'Delete'. *At: Delete row and bottom edge of the More sheet.* (Hard to see, bothers)
- [ ] The 'Delete' row is cut off at the bottom of the sheet, half-hidden behind the gesture bar, so the destructive action is cramped and hard to read. *At: 'Delete' at the bottom of the More sheet.* (Hard to see, bothers)
- [ ] The 'Delete' row at the very bottom of the menu is cut off by the bottom edge and the gesture bar, with only the top of the word visible, so the destructive action is hard to read and easy to miss. *At: 'Delete' row at the bottom of the sheet.* (Hard to see, bothers)
- [ ] The 'Delete' row is cut off at the bottom by the gesture bar, with only the upper part of the word visible, so the destructive action is easy to overlook. *At: 'Delete' at the bottom of the sheet.* (Hard to see, bothers)
- [ ] The 'Delete' row is cut off at the bottom by the gesture bar, with only the upper part of the word visible, so the destructive action is easy to miss. *At: Delete row at bottom of sheet.* (Hard to see, small)

### notes: every note (5)

- [ ] 'Delete' is cut off by the bottom edge of the sheet, with its lower half hidden under the navigation bar, so the destructive action is only half-visible. *At: 'Delete' row at the bottom of the sheet.* (Hard to see, bothers)
- [ ] 'Delete' is cut off by the bottom edge of the sheet, with its lower half hidden under the navigation bar, so the destructive action is only half-visible. *At: Delete.* (Hard to see, bothers)
- [ ] 'Delete' sits at the very bottom edge, half cut off by the system navigation bar, and it is the only destructive action with no confirmation wording or colour, so it is easy to hit by accident and hard to read. *At: 'Delete' at the bottom of the sheet.* (Hard to see, bothers)
- [ ] The 'Delete' row is cut off by the bottom edge of the sheet, with only the top of the word showing and no way to scroll it fully into view, so a destructive action is half hidden and hard to tap. *At: Delete (bottom of the More sheet).* (Hard to see, bothers)
- [ ] The 'Delete' row is half cut off at the bottom of the sheet with only the top of the word showing, and the sheet cannot be scrolled, so a destructive action is partly hidden and hard to tap. *At: Bottom of the sheet, 'Delete'.* (Hard to see, bothers)

### findings: every finding of one topic (5)

- [ ] The bottom row of topic chips is cut off by the phone's navigation bar so only the top part of 'US household debt 2' and 'What hedge funds are doing' shows, and nothing indicates the sheet scrolls further. *At: Topic sheet, bottom edge above the navigation bar.* (Hard to see, bothers)
- [ ] The Topic sheet opens scrolled all the way to the bottom, with the last chip row pressed against the phone's navigation bar; nothing marks that the list starts higher up, so the first topics are hidden out of sight until I guess to scroll up. *At: Topic sheet, first visible row 'AI and the open web' against 'Drag handle'.* (Hard to see, bothers)
- [ ] The bottom row of topic chips is still sliced by the phone's navigation bar, so 'US household debt 2' and 'What hedge funds are doing' are only half visible and I cannot tell if the list ends there or has more below. *At: bottom row: 'US household debt 2', 'What hedge funds are doing'.* (Hard to see, bothers)
- [ ] The sheet has no way to search or filter the 28 topics and no hint that more exist below; the last row 'US household debt 2' and 'What hedge funds are doing' is cut off at the bottom edge behind the navigation bar, so I may miss topics. *At: bottom rows 'US household debt 2' / 'What hedge funds are doing'.* (Hard to see, small)
- [ ] The last row of topic chips sits against the bottom navigation bar and its lower edges are cut off, so it is not clear whether more topics continue below. *At: 'US household debt 2' and 'What hedge funds are doing'.* (Hard to see, small)

### note: reading and changing one note (5)

- [ ] The More sheet is so long that its last row is cut off at the bottom of the screen, with "Delete" only half visible and no visible way to reach the rest of the sheet. *At: "Delete" at the bottom of the More sheet.* (Hard to see, bothers)
- [ ] The last row, 'Delete', is cut off by the bottom edge of the screen, so the word is half-hidden and it is not clear it is fully tappable. *At: Delete (bottom of the More sheet).* (Hard to see, bothers)
- [ ] The list of places ends at 'Tax papers 2' with no hint of more below, and no 'Done' button has appeared for applying ticked places; I cannot tell whether the list is complete or how to finish filing. *At: 'Another place, or several' list, from 'Photo book' down to 'Tax papers 2'.* (Unclear, bothers)
- [ ] The last row, 'Delete', is cut off by the bottom edge of the sheet, so it is partly hidden and easily missed as the final, most consequential action. *At: Delete (bottom row of More sheet).* (Hard to see, bothers)
- [ ] The 'Delete' row is cut off by the bottom edge of the sheet, so the most destructive action is only half visible and hard to tap deliberately. *At: Delete at the bottom of the More sheet.* (Hard to see, bothers)

### Notes (3)

- [ ] The bottom of the menu is cut off: "Delete" is only half visible above the gesture bar, with no room to see it fully. *At: "Delete" at the bottom of the note sheet.* (Hard to see, bothers)
- [ ] The bottom sheet is cut off by the phone's navigation bar: the “Delete” row is partly covered and cannot be fully reached or read. *At: “Delete” at the bottom of the sheet.* (Hard to see, bothers)
- [ ] The More sheet offers no bin option; the only removal action is "Delete", and it sits half cut off at the very bottom of a very long sheet, so it is easy to miss and I cannot tell whether it bins the note or erases it. *At: "Delete" at the bottom of the More sheet.* (Unclear, small)

### note-photo: a note with photos, and looking at them (2)

- [ ] The sheet's Delete row is cut off by the bottom system bar so only its top half shows, making the destructive action hard to read and easy to hit by accident. *At: Delete at the bottom of the More sheet.* (Hard to see, bothers)
- [ ] Delete is cut off by the bottom edge of the sheet, leaving only the top half of the word visible; on a short screen the destructive row sits against the system bar and may not be tappable. *At: Delete at the bottom of the sheet.* (Hard to see, bothers)

### projects: all projects, goals, habits, study (1)

- [ ] The Filter sheet is half cut off: it starts around the middle of the screen and ends at the bottom edge, so only Topic, Kind, Date and Deadline are partly visible and any further options or buttons are off screen with no way to scroll the sheet. I cannot reach or set anything below Deadline. *At: Filter sheet: Topic, Kind, Date, Deadline and the bottom edge.* (Hard to see, bothers)

### digests: older digests (1)

- [ ] The last row of the sheet runs into the system navigation bar with no bottom margin, so the chips at the very bottom ('US household debt 2', 'What hedge funds are doing') are cramped against the edge and may be cut off. *At: Topic sheet bottom rows.* (Hard to see, bothers)

### topic: one topic I follow (1)

- [ ] The last row of chips is cut off at the bottom by the system bar and 'US household debt 2' is only half visible, so it is unclear whether more chips lie below. *At: Bottom chips 'US household debt' / 'US household debt 2'.* (Hard to see, bothers)

### post-ideas: ideas for posts (1)

- [ ] The sheet's last row, 'Delete', is cut off by the bottom gesture bar so its label is only half shown and it is unclear whether it can be tapped reliably. *At: 'Delete' at the bottom of the open sheet.* (Hard to see, bothers)

### projects-more: habits, goals and study: adding, changing, ending them (1)

- [ ] The third habit's 'Done today', 'Take a break', 'Change' and 'Delete' controls are not visible at all; only its three dot rows show before the bottom edge, so its controls are cut off and it cannot be acted on without guessing to scroll. *At: Second 'Water the herbs' habit at the bottom of the sheet, above the bottom bar.* (Hard to see, bothers)

### box-commands: typed commands: finding, asking, deleting, bringing back, showing less, undoing (1)

- [ ] The last row 'Delete' is cut off by the bottom edge and the gesture bar, so its label is clipped and the row can barely be tapped. *At: 'Delete' at the bottom of the sheet.* (Hard to see, bothers)

### Opportunities and post ideas (1)

- [ ] The 'Don't show this again' option sits at the very bottom of an 11-row sheet even though it is the main action; the finding itself is completely covered so I cannot tell which finding I am hiding. *At: 'More' sheet over the finding 'A small model that fits in 2 GB'.* (Takes long, small)

## The keyboard takes the room (17)

**Probably real; needs a look on a phone.** The clearest: "Save changes" and "Not now" are hidden while typing what a topic should look for; the log's search is squeezed to one line; the number to be typed can't be seen.

### box-plus: adding something new with + (4)

- [ ] The note-writing screen opens with the keyboard up, which covers most of the screen and hides the other ways to add something (Task, Reminder, Project, Habit, photo), leaving only the note fields and the "+" visible; opening + is meant to show the photo ways, but they are not in view. *At: keyboard over the "+ / Add something new" screen.* (Hard to see, bothers)
- [ ] The screen is mostly blank, with 'Answers you get will be kept here.' still showing at the top of the project form, and the keyboard is up covering the bottom with no visible Save, Cancel or other button besides the small '+' inside the field. *At: Answers you get will be kept here. / Name of the project +.* (Hard to see, bothers)
- [ ] After tapping the '+' the add ways appear but the keyboard is still up on the empty focused box, covering the lower part of the screen; nothing says the '+' only scrolled the list or that the photo ways are what opened. *At: 'Add, find or ask anything' field above the keyboard.* (Unclear, small)
- [ ] The add ways list opens over a blank top area with no heading and the keyboard covers the lower part of the screen, so I never see whether the list is titled or whether anything more is below 'Choose photos'. *At: the list above the box ('Note' … 'Choose photos').* (Hard to see, small)

### topic: one topic I follow (3)

- [ ] The keyboard covers the bottom of the plan sheet: 'Save changes' and 'Not now' are not visible, and nothing on the sheet says they are further down. To save the typed change I would have to dismiss the keyboard without knowing that the confirm is hidden below it. *At: 'Say what to change' field with keyboard open.* (Hard to see, bothers)
- [ ] With the keyboard open, the bottom of the plan sheet is completely covered: neither 'Save changes' nor 'Not now' is visible, and nothing hints that they are below. I cannot confirm the typed change without first guessing how to dismiss the keyboard. *At: bottom of the plan sheet under 'Say what to change'.* (Hard to see, bothers)
- [ ] With the keyboard open, 'Save changes' and 'Not now' sit directly on the keyboard's top edge and the sheet's end is hidden behind it; nothing marks where the sheet continues, so it is easy to tap the keyboard area or lose the buttons while typing. *At: 'Save changes' and 'Not now' just above the keyboard.* (Hard to see, bothers)

### likes: what it thinks I like (3)

- [ ] With the search field focused, the keyboard and the floating “Add, find or ask anything” bar leave only the cut-off line “Filed under Balcony garden 5” visible, so the log and any search results cannot be read. *At: Search the log.* (Hard to see, stops you)
- [ ] With the search field focused and the keyboard raised, the log is crushed to a single cut-off line behind the floating "Add, find or ask anything" bar, so I cannot see the results of my search. *At: "Today" line under "Asked whether to add a task: Ask the" and the bottom bar.* (Hard to see, bothers)
- [ ] While the keyboard is open the log is squeezed behind the floating “Add, find or ask anything” bar so that only the half-cut line “Filed 50 notes” is visible and the rest of the results cannot be read. *At: the area between “Today” and the “Add, find or ask anything” bar.* (Hard to see, bothers)

### today-quiet: the same with little in it (1)

- [ ] The field holding “Test note” is cut off by the keyboard: only the top of the text and the blue “+” remain visible, so I cannot read what I typed or see the full control. *At: The composer field under “New note ×” and “Sensitive”, just above the keyboard.* (Hard to see, bothers)

### projects-empty: the same with nothing yet (1)

- [ ] With the keyboard up the screen is almost entirely blank; the only content is 'Answers you get will be kept here.' and the input bar, so the project the question belongs to and anything already stored is not visible. *At: the empty area above 'Add to Test project, or ask anything'.* (Hard to see, bothers)

### following-empty: the same with nothing yet (1)

- [ ] With the keyboard open the add menu is pushed so far up that its top card is cut off by the status bar, showing only a clipped sliver of "Undone" and "follow"; the top of the sheet cannot be seen or reached. *At: the card "Undone / follow" at the very top of the screen, cut off under 3:55.* (Hard to see, bothers)

### findings: every finding of one topic (1)

- [ ] With the choice typed in, the blue 'Replace it' button sits directly on top of the keyboard suggestions with no gap, and its enabled state does not differ from before typing; I cannot tell whether the text was accepted or what will change. *At: 'Replace it' button above the keyboard.* (Hard to see, bothers)

### settings: all settings, health and the log; start at the top (1)

- [ ] While the Settings screen is open in the middle of its groups, the tall empty answer area and the active ask bar with the keyboard cover almost the whole screen; none of the Settings groups or rows are visible, so I cannot read or reach what I was changing without dismissing the keyboard. *At: the empty area above "Answers you get will be kept here." and "Add, find or ask anything" while the keys of "Ring timers and reminders" are open.* (Hard to see, bothers)

### fine-tuning: the finer settings (1)

- [ ] The keypad is open and the field is active, but the bottom of the sheet is covered by the keyboard, and no typed digits or cursor are visible inside the field; I cannot tell whether my number will be entered or what it will replace. *At: The “Now 30” field in the sheet for “How far back skipped items can return from, in days,” above “From 7 to 90”.* (Hard to see, bothers)

### first-start: the first pages after installing (1)

- [ ] The minute box is an active text field showing a blinking cursor, but the keyboard sits at the very bottom with only the collapse arrow, digit-switch and hide icons and is completely covered by the sheet's thick bar, so I cannot see any keys to type a minute. *At: the active '00' minute field and the bottom keyboard strip.* (Hard to see, bothers)

## Words shortened (18)

**Mostly on purpose.** A closed card shows 3 lines and then dots, and all of it once opened. Not on purpose, as far as can be seen: a heading that ends in the middle of a word without dots, and field names cut at the right edge ("Repository the copy passes through …").

### notes: every note (2)

- [ ] The sheet's heading is cut off mid-word ('Write down what the printer charged. Com') with no ellipsis, so it is unclear what subject is being followed. *At: Sheet title 'Write down what the printer charged. Com'.* (Hard to see, bothers)
- [ ] The 'Ask the shop about delivery...' card's title is cut off with 'no...' after only three lines while its filing line shows, and there is no way to see the rest of the title from the list. *At: third card 'Ask the shop about delivery to the house. The balcony gets sun until no…'.* (Hard to see, bothers)

### topic: one topic I follow (2)

- [ ] (looks) The second card's headline is cut off with an ellipsis in its source title "- Sim..." while the full name "Simply Wall St" is repeated below, so the headline is truncated and duplicated. *At: second card "... Gold Buying - Sim...".* (Hard to see, bothers) **Doubt: may only be the made-up data.**
- [ ] The second card's heading is truncated with an ellipsis after 'Simply' instead of wrapping like the first card's heading, so the site name is cut off mid-word while the same title is repeated underneath in full. *At: Newmont Stock And 2 Gold Miners For Investors Watching Central Bank Gold Buying - Sim....* (Hard to see, small) **Doubt: may only be the made-up data.**

### project-sheets: settings, finishing, splitting, deleting a project; one decision (2)

- [ ] The project page's summary sentence is cut off mid-word with '…', so I cannot read the rest of what was written about this project. *At: You wrote: "Keep the receipts in the blue folder. Check the gold price before the meeting. The book club….* (Hard to see, small)
- [ ] (looks) The quoted note is cut off mid-sentence with an ellipsis and cannot be seen in full here, and there is no word or control saying where the rest can be read. *At: You wrote: "Keep the receipts in the blue folder. Check the gold price before the meeting. The book club….* (Hard to see, small)

### projects: all projects, goals, habits, study (1)

- [ ] Text in the rows is cut off mid-word ('Sort the photos by month first. A', 'Ask th') with an ellipsis line, so the full words of these entries cannot be read. *At: All four long text rows above 'Show more'.* (Hard to see, stops you)

### digest: the news of the day about what I follow (1)

- [ ] The quoted note begins 'You wrote:' and is cut off with an ellipsis after 'gold price…' with no link or affordance on it, so there is no way to read the rest of the note from here. *At: You wrote: "Mint needs a clay pot, not plastic. Keep the receipts in the blue folder. Check the gold price….* (Takes long, bothers)

### project: one project: its work, tasks, notes, decisions, time (1)

- [ ] (letters) The breadcrumb path is cut off at the left edge, so the first folder name shows only its end and I cannot read where I am. *At: breadcrumb line above 'Large files', showing 'e64_x86_64 > Documents > readable'.* (Hard to see, small)

### today-sheets: choosing the blocks of Today, catching up after days away (1)

- [ ] (letters) The next-step line is cut off mid-title; the rest of the task name is not visible or readable. *At: "Next: Apply for Fellowship for" under "Your day".* (Hard to see, bothers)

### note-photo: a note with photos, and looking at them (1)

- [ ] The heading is cut off mid-word ('meetin') with no ellipsis, so I cannot tell what the plan is about. *At: Top of the sheet: '- Check the gold price before the meetin'.* (Hard to see, bothers)

### box-commands: typed commands: finding, asking, deleting, bringing back, showing less, undoing (1)

- [ ] The note row's title and preview are strings of asterisks ('show less**********') and the title is cut off at the right, so the content of the note cannot be read. *At: Notes row 'show less********** show less********** 6 minutes ago'.* (Hard to see, bothers) **Doubt: may only be the made-up data.**

### Finding your way: the bottom bar and the box (1)

- [ ] The example text in the help list is cut off mid-sentence, so its full words cannot be read or confirmed before tapping it. *At: Under "what can you say": "Compared two printers, the cheaper one is f" and "Matte paper looks best on the wal".* (Hard to see, bothers)

### Projects (1)

- [ ] The line with my last note is cut off at the end ("Mint needs a clay…") with no way to read the rest; tapping it opens nothing. I cannot see what I wrote. *At: You wrote: "Ask the shop about delivery to the house. The balcony gets sun until noon. Mint needs a clay….* (Unclear, bothers)

### Opportunities and post ideas (1)

- [ ] The idea card title is cut off with an ellipsis before the rest of the sentence, so I cannot read the full idea before opening it. The third card is also visibly cut off by the bottom bar. *At: "You decided Keep the old printer instead of Home printer because Better paper. Someone choosin..." and the partially hidden third card.* (Hard to see, bothers)

### Notes (1)

- [ ] The two long notes are cut off with an ellipsis and the project labels are also truncated, so their full text and names cannot be read from the list. *At: "Keep the receipts in the blue folder…" and "Sort the photos by month first…" cards.* (Hard to see, bothers)

### Outside the app: sharing, widgets, notifications and the night (1)

- [ ] The label in the repository field is cut off at the right edge, so the words after "(owner/" are never shown; I cannot read what I am supposed to type there. *At: field 'Repository the copy passes through (owner/'.* (Hard to see, bothers)

### Lines you can type in the box (1)

- [ ] The field label is cut off at the right edge and reads only 'Repository the copy passes through (owner/', so I can't see what format is asked for. *At: Repository the copy passes through (owner/.* (Hard to see, bothers)

## Cut at the top edge (20)

**Mostly no fault.** Rows that were scrolled past the top. A page or sheet that opens already scrolled down would be one; a few lines say so.

### settings-digest: when the digest is ready, notifications (3)

- [ ] Scrolling to the bottom of the long settings list leaves the page cut off at a scroll position where the composer bar and bottom bar occupy the lower screen, and the list's top line is clipped mid-sentence at the top edge. *At: top edge "overnight?" above "Set it up".* (Hard to see, bothers)
- [ ] The sentence across the top is cut at the upper edge of the screen, so its first line is missing and the question is left unreadable; only the last word and "Set it up" show. *At: "May I work while the phone sleeps, to search overnight?".* (Hard to see, bothers)
- [ ] The question about working while the phone sleeps is cut by the top edge, so only the last word "overnight?" is visible above the blue "Set it up" link; I cannot read what I am being asked to allow. *At: May I work while the phone sleeps, to search overnight? — "Set it up".* (Hard to see, bothers)

### projects-more: habits, goals and study: adding, changing, ending them (3)

- [ ] The first project row is cut off at the top, showing only 'Nothing yet. Last worked on Thursday' with the project's name gone, so I cannot tell which project it is or tap the right row. *At: Nothing yet. Last worked on Thursday.* (Hard to see, stops you)
- [ ] Scrolling down the sheet, at least part of the first habit's days are cut off above the visible area while its Done today, Take a break, Change and Delete remain, with no title visible; I cannot tell which habit those controls belong to. *At: first visible dot rows at the top of the sheet, above 'Done today / Take a break / Change / Delete'.* (Hard to see, bothers)
- [ ] The top project is clipped by the edge of the scrolling area, so its title is only partly visible and it is unclear that the list continues above. *At: Balcony garden / Next step for Balcony garden at the top of the Projects list.* (Hard to see, bothers)

### today-empty: the same on a new phone (2)

- [ ] The DeepSeek section shows step 3 of its instructions ('3. Copy it and paste it here.') with no heading and no steps 1 and 2 anywhere above it on screen, so the instruction cannot be followed. *At: '3. Copy it and paste it here.' above the 'DeepSeek key' field.* (Unclear, bothers)
- [ ] The line '3. Copy it and paste it here.' is cut off from any step 1 or 2 above it, so at this scroll position it refers to instructions that are not on the screen. *At: '3. Copy it and paste it here.'.* (Unclear, small)

### settings: all settings, health and the log; start at the top (2)

- [ ] The question at the top is cut off along its first line by the status bar, so the prompt above 'Set it up' cannot be read in full. *At: 'May I work while the phone sleeps, to search overnight?'.* (Hard to see, bothers)
- [ ] The 'Set it up' link is cut off at the top of the screen under the status bar, and the question it belongs to ('May I work while the phone sleeps, to search overnight?') is also cut off at its top, so I cannot read the prompt or the link fully. *At: 'May I work while the phone sleeps, to search overnight?' and 'Set it up' at the top.* (Hard to see, small)

### Outside the app: sharing, widgets, notifications and the night (2)

- [ ] The first line of the Settings page is cut off at the top: only the top of a heading ("...it up") is visible. The settings page opens scrolled so a heading is half hidden. *At: Settings, the clipped heading at the very top above "Pick a folder for backups".* (Hard to see, small)
- [ ] The top line of the Settings list is cut off, leaving only a fragment of the heading visible, so I cannot read what this first section is. *At: top of Settings, partially hidden heading above 'Pick a folder for backups. They stay if the app goes.'.* (Hard to see, small)

### box-plus: adding something new with + (1)

- [ ] The 'Undone' card has scrolled to the very top edge and its first word is cut off, so I cannot read whether the undo finished or what it referred to. *At: 'Undone' card at the top, above 'Test project'.* (Hard to see, bothers)

### digests: older digests (1)

- [ ] The day row at the very top is clipped at its upper edge under the status bar, so only the lower part of 'Monday, 21 December · 0 things' is visible and I cannot read it cleanly. *At: top row of the list under the status bar: 'Monday, 21 December · 0 things'.* (Hard to see, bothers)

### goal: one goal (1)

- [ ] The goal's completion text is sliced horizontally by the top edge of the sheet so only the tops of the letters show; it is unreadable and looks like stray text. *At: 'You got there. Keep it on the list...' behind the sheet.* (Hard to see, bothers)

### topic: one topic I follow (1)

- [ ] The top of the sheet is cut off after scrolling: it opens with the drag handle and the first 'I'll look for' sentence already clipped at the top edge, with the sheet title and the heading above those sentences gone. I cannot tell what the sheet is or that those boxes belong to 'I'll look for'. *At: Drag handle / 'Growth, inflation and interest rate decisions in large economies'.* (Hard to see, bothers)

### settings-keys: typing the keys of AI and search services, and their order (1)

- [ ] With the Exa block reached, its heading and purpose are gone and the top of the screen begins at an unlabelled "How to get one" row and field that read "Exa key"; the block's name is not visible above its controls. *At: "How to get one" / "Exa key" at top of screen.* (Unclear, bothers)

### settings-money: what the AI cost and its limit (1)

- [ ] The header 'What it may do alone' at the top is cut off against the status bar area with no back control or title bar showing this is a Settings page, so the owner can't tell where this list sits or how to return. *At: Top of screen: 'What it may do alone' beside the status bar.* (Hard to see, small)

### settings-alone: what the app may do without asking (1)

- [ ] The top of the open 'What it may do alone' panel is cut off, leaving only the two unlabeled boxes of a setting's chips and its 'Back to normal' link, so I cannot tell which setting they belong to or what value is chosen. *At: Top edge under the status bar: two partial chip outlines and 'Back to normal'.* (Hard to see, bothers)

### newsletters: newsletters and one issue (1)

- [ ] The top of the screen shows an empty outlined box cut off by the top edge followed by another 'Save' and 'Test it' with no visible heading, so I cannot tell which service this field belongs to or which key it saves. *At: top edge field with 'Save' and 'Test it' above 'DeepSeek'.* (Hard to see, bothers)

## Single ones, each with a cause of its own (21)

Of these the code bears out one: "I'll look for" stands there even when nothing follows it. Not looked into: the help list that fills the screen with no Go to be seen, the headline that shows only "opens", findings cut behind the Follow button. A sheet or menu that covers the page under it is meant to.

### today-empty: the same on a new phone (4)

- [ ] The add menu covers the whole screen above the input bar, so the day-one Today content and the 'Your first digest' line the handbook says sit behind it are completely hidden; after one tap I cannot see or return to the screen I was on. *At: add menu over Today.* (Hard to see, bothers)
- [ ] The Findings row's title is cut off mid-line at 'Severe weather update: Tropical cyclone for far north Queensland', with the rest hidden behind the floating 'Question' control and the add bar, and nothing indicates it continues. *At: Findings: 'Severe weather update: Tropical cyclone for far north Queensland'.* (Hard to see, bothers)
- [ ] The Findings row is cut off after 'Severe weather update: Tropical cyclone for far north Queensland' with the rest hidden under the Follow button, so the headline cannot be read in full and nothing shows it continues. *At: Findings row: 'Severe weather update: Tropical cyclone for far north Queensland' under 'Findings'.* (Hard to see, bothers)
- [ ] The Findings headline is cut off mid-word behind the Follow button, and no part of the card shows that it continues; I cannot read the finding. *At: Findings: 'Severe weather update: Tropical cyclone for far north Queensland' behind the 'Follow' button.* (Hard to see, bothers)

### Finding your way: the bottom bar and the box (3)

- [ ] The help list covers the whole screen and the Go button the instructions mention is not visible; only a plus appears, so I cannot type my goal as instructed. The list stays open after tapping an example instead of putting words in the box. *At: the help list "what can you say" above the field "Add, find or ask anything".* (Doesn't work, stops you)
- [ ] The help list covers the whole screen and the Go button the instructions mention is not visible; only a plus appears, so I cannot type my goal as instructed. The list stays open after tapping an example instead of putting words in the box. *At: what can you say list.* (Takes long, stops you)
- [ ] The help list fills the screen and pushes the input box to the bottom, so after typing I have no visible Go button to send the habit, and the plus offers no words for sending. *At: Add, find or ask anything.* (Takes long, stops you)

### today-quiet: the same with little in it (2)

- [ ] The number entry panel opens over the bottom of the Blocks on Today sheet, cutting off the rest of the block list and its digest switch, so I cannot see or change the other blocks while editing the count and the two overlapping sheets look like one crowded screen. *At: “Digest items shown on Today” panel over “Blocks on Today”.* (Hard to see, bothers)
- [ ] (letters) At 150% the lower line of the bottom bar cuts off the descender of the 'g' in 'Following', so the label looks clipped against the bar's edge. *At: bottom bar label 'Following'.* (Hard to see, bothers)

### following: topics, sources, newsletters, opportunities (2)

- [ ] The result row's description is cut off mid-phrase and its continuation 'in October' is squeezed to the far right on the same line, so the topic description reads as broken text and the date is easy to misread as part of the sentence. *At: Topic row 'New apps tied to what I follow or to a problem a project has' with 'in October' on the right.* (Hard to see, bothers)
- [ ] Tapping "Go" runs the word "follow" as a search; the result is a single topic "New apps" whose description is cut off and continues as "in October" on the right, so the description reads as unfinished. *At: "New apps tied to what I follow or to a problem a project has" with "in October" to the right.* (Hard to see, small)

### digests: older digests (2)

- [ ] The first finding card's headline shows only the word 'opens' — the beginning of the headline is missing, though the full title is present for a screen reader, so I cannot tell what the story is about. *At: First card at the top, 'opens'.* (Hard to see, stops you)
- [ ] The top finding's headline shows only the single word 'opens'; the rest of the title is missing, so I cannot tell what the story is about. *At: First card at the top of the list: 'opens'.* (Hard to see, bothers) **Doubt: may only be the made-up data.**

### Projects (2)

- [ ] **The feature itself:** More did list 'Look for opportunities', and tapping it opened a sheet (stored: log: Planned Photo book), but the sheet's header "I'll look for" is cut off with nothing after it, so what is searched for is unknown; tapping 'Follow this' logged 'Following Photo book' and the project page shows only a 'Following Photo book' bar with Undo and no message about what was set up.
- [ ] The header says "I'll look for" but nothing follows it; the sheet jumps straight to the "Where" label. I cannot see what will actually be looked for. *At: "I'll look for" at the top of the sheet, just under "Photo book".* (Hard to see, bothers)

### projects-empty: the same with nothing yet (1)

- [ ] The habit sheet's Save was tapped with an empty Name and the message "A habit needs a name." now sits as a floating banner at the bottom of the Projects screen, far from any habit field, and it stays there with no visible way to dismiss it or to continue naming the habit. *At: A habit needs a name. (banner above the Add, find or ask anything bar).* (Unclear, small)

### goal: one goal (1)

- [ ] The More menu is open and its rows crowd the top of the goal, almost entirely hiding the goal's own information (why, target day, progress heading) so the goal page itself is not readable until the menu is dismissed. *At: More menu rows over 'Grow the herbs' and above '2 of 2 done'.* (Hard to see, bothers)

### settings-digest: when the digest is ready, notifications (1)

- [ ] The "Add, find or ask anything" field is partly hidden by the report preview card and the share/copy overlay, so its lower portion and the plus button are crowded and hard to use. *At: Add, find or ask anything.* (Hard to see, bothers)

### projects-more: habits, goals and study: adding, changing, ending them (1)

- [ ] The sheet says 'Take a break' but the screen behind it is dimmed and the title and habit name are covered, so I cannot see which habit the break belongs to while setting the dates. *At: Take a break sheet over the 'Read' / 'Water the herbs' rows.* (Unclear, bothers)

### note-photo: a note with photos, and looking at them (1)

- [ ] The plan's heading is not a tap target and cannot be edited or expanded, so if it is wrong or cut off there is no way to see or change it. *At: Sheet heading '- Check the gold price before the meetin'.* (Takes long, stops you)

### Notes (1)

- [ ] Opening a card covers most of it; the sheet takes the lower half of the screen and the card's own text 'पौधों को शाम को पानी दें।' and its Only empty frame cannot be scrolled or seen fully. *At: Sheet over 'Open Photo book' / 'Where does this belong?'.* (Hard to see, bothers)

## Fits another group better (3)

These are about the Habits row that does nothing when tapped: "Tapping does nothing".

### Goals, habits and study (3)

- [ ] **The feature itself:** The Habits section on the Projects screen is partly hidden behind the bottom search bar and tapping it does nothing, so the break sheet and its Until day can never be opened or changed.
- [ ] The Habits row is partly hidden behind the bottom bar, and tapping it never opens the habits list, so All habits and Take a break cannot be reached. *At: Habits 4.* (Doesn't work, bothers)
- [ ] The Habits row is partly hidden behind the bottom bar, and tapping it never opens the habits list, so All habits and Take a break cannot be reached. *At: Habits 4.* (Hard to see, bothers)

## Not the app (5)

The emulator's own home screen and file chooser.

### share: saving something shared from another app (2)

- [ ] (letters) At 150% letters the app name under the YouTube icon is cut off, reading only "YouTu...", so its name cannot be read in full. *At: Home screen, label under the YouTube icon: "YouTu...".* (Hard to see, small) **Doubt: may only be the emulator.**
- [ ] (letters) The app label under the red play button is cut off as 'YouTu...' at 150% text, so the name cannot be read in full. *At: 'YouTu...' under the YouTube icon.* (Hard to see, small)

### project: one project: its work, tasks, notes, decisions, time (1)

- [ ] The file name in the card is cut to 'Everything 2026-...' and 'backup-2026-12-...', so I cannot tell the two files apart from their cards and have to rely on the 0 B size. *At: file cards 'backup-2026-12-...' and 'Everything 2026-...'.* (Hard to see, small)

### settings-backup: backup, bringing in, the copy on the computer (1)

- [ ] The two zip files in Documents are named 'backup-2026-12-...' and 'Everything 2026-...', cut off before the date, so I can't tell which is the backup and which is the export without guessing. *At: backup-2026-12-... / Everything 2026-... in Documents.* (Hard to see, bothers)

### note-photo: a note with photos, and looking at them (1)

- [ ] (letters) With letters at 150% the label under the YouTube icon is cut off as "YouTu..." and the full name cannot be read. *At: YouTu... label under the YouTube icon on the home screen.* (Hard to see, small)
