# Rounding out

On 25 December 2026 eight readers went through the app the way I would, and listed what is broken, missing, weak or hard to find: `gaps/<list>.md` beside this file. This file decides what becomes of each entry. "notes 5" means entry 5 of `notes.md`; read the entry itself first, it names files and lines. A ninth reader then went through the whole app as its owner: `whole.md`, the packages RO-N5, F1, O3, D3, C1 and C2.

## For every package here

- The brief `briefs/builder.md` holds, "When you build alone" included. In place of a sheet from `pack.py` you have your section here. `areas/<area>.md` still says how the thing is meant to be; where this file says something else, this file counts.
- An entry was read from the code of 25 December. Look first whether it is still true. If it isn't, say so and go on.
- An entry's "Should" is decided as written, unless **Decided** below says otherwise. Nothing beyond that.
- You may add the actions named here to `Action.kt`, with their handler, their line in the log, Undo, and their place in `ActionList.kt` where the in-app AI may use them. The database may get a new field only where this file says so (version 1 has never been installed, so there is no change to write).
- Many things changed by one tap are one line in the log with one Undo.
- What is sensitive stays as strict as it is. Without AI and without internet everything here works, unless it is about AI or the internet.
- On screen: `Line`, `Section`, `Chip`, `PlainButton`, `MainButton`, `Question`, the sheets that exist. The app says "I" for itself and "you" to me. Short sentences, no jargon, no exclamation marks. Words in quotes or bold here are letter by letter. `checkRules()` on every screen you touch, and two pictures of each changed part (one at 200% or dark), looked at beside the drawing in `PRD/drawings/`.
- **The plan stays true:** in your branch, put what is new or different into the requirement it belongs to in `PRD/areas/<area>.md` (the bold label it fits, plus a numbered check under "It passes when"), in the same plain words; then `python PRD/tools/check_prd.py` in your copy. No new requirement, no new file.
- Others build next to you in the same week. Merge `main` before your last full run. Both sides stay.

## Notes

### RO-N1 · Links and pages in a note
Entries: notes 1, 4, 5, 9, 10, 11, 19.

**Decided**
- 1: a bare `http://` or `https://` address is a link in the reading view, shown as I wrote it. It ends where `Urls.inText` says it ends, so a full stop, comma or bracket after it isn't part of it.
- 11, 9: one fold per saved page, in the order the addresses stand in the text. Its heading is the page's title, else "Saved page"; its muted line the site. Inside, first **Open the page** (offline "Needs a connection"), then the words. What it says by state: `WAITING` "Not read yet. I'll try again."; `PAYWALL` "Only part of this page can be read."; `FAILED` and `GONE` "Couldn't read that page. The link is saved." with **Try again**, which sets it to `WAITING` and starts the page job. The counter in `page.why` is never shown.
- 10: `EditNote` does for new addresses what `AddNote` does, through the same function, and bins the `HAS_PAGE` link of an address that is gone from the text. Undo of the edit puts both back.
- 5: where a note has no title and its first line is only an address, lists show the page's title and put the site into the muted line: Notes, a project's notes, what a search finds, the filing question. The note's text never changes.
- 4: when a page's words arrive for a note that is `UNSURE` or `NOWHERE`, wasn't filed by me and whose filing I didn't undo, it is looked at once more with the page's title and first 100 words. By rules; AI only where a new note would be read by AI anyway, with the page's words marked as outside text (`AiRequest.outside`). The reason reads "The page mentions Photo book".
- 19: in the download and on the desktop a note's file ends with `## Saved page: <title>`, its address and its words, once per page.

**Passes when**
1. "See https://example.com/a. Then call" shows one link, `https://example.com/a`, without the full stop;
2. a note with three addresses shows three folds in the order of the text; one whose `why` is "try:1" says "Not read yet. I'll try again." and nothing else;
3. an address added by editing gets a page, one taken out loses its link, and Undo of either puts it back;
4. a shared link "https://example.com/pots" with the page title "Clay pots that survive frost" reads so in Notes, with "example.com" in the muted line, and the note's text is still the bare address;
5. that note, `NOWHERE` at first, is filed under a topic about clay pots once the page is there; one I filed myself, or whose filing I undid, stays;
6. the note's file in the download holds the page's title, address and words.

### RO-N2 · Photos, and writing in a note
Entries: notes 2, 12, 13, 14, 18. After RO-N1 (same files).

**Decided**
- 2: a tap on a photo opens it over the whole screen: black ground, the whole picture. Two fingers or a double tap make it bigger, a swipe goes to the note's next one, "2 of 5" says where I am. Below: **Share**, **Copy the words** (only when words were read in it), **Remove**, **Close**; Back closes too. TalkBack hears "Photo 2 of 5" and the first words read in it.
- Share hands Android the one file through a `FileProvider` of our own that can only reach `photos/`, readable for this one time. A sensitive note asks first, as its text does (areas/comforts.md, K2.4).
- Remove bins the photo with "Removed a photo" and Undo. If it was all the note had, the note goes to Deleted with it, and Undo brings back both. `Delete` learns `PHOTO`.
- 14: More has **Add a photo**: Android's photo picker, several at once, then `AddPhotos(noteId, shas)`, "Added a photo" / "Added 3 photos". Their words are read as for a new note.
- 12: a tap on the text starts writing with the cursor in the line I tapped, and the text doesn't jump. The five format buttons stand right above the keyboard for as long as I write.
- 13: Enter after a list, number or checkbox line starts the next one ("- ", "4. ", "- [ ] "); Enter on an empty one takes its mark away and ends the list.
- 18: the sheet behind the chip starts with "Open Photo book", one line per place it is filed under.

**Passes when**
1. photo 2 of 3 opens as "2 of 3", a swipe shows "3 of 3", Back leaves the note as it was;
2. the provider hands out a file in `photos/` and refuses any other path, also one with `..`;
3. removing the only photo of a note without words leaves no note in the list; Undo brings both back;
4. "Added 3 photos" keeps their order after the ones that were there, and one Undo takes all three away;
5. a tap on the last line of a 60-line note puts the cursor there, and "Bold" is on screen;
6. Enter after "- [ ] milk" gives "- [ ] "; Enter again leaves an empty line without a mark; Enter in the middle of plain words only breaks the line.

### RO-N3 · What comes from Keep, and the Notes list
Entries: notes 6, 7, 15, 16, 17.

**Decided**
- 6, thrown away: notes in Keep's bin come in straight into Deleted, where I can bring one back for the usual days. They are not filed, not read by AI, not found by search. The import says "41 you had thrown away in Keep are in Deleted." (one: "One you had thrown away in Keep is in Deleted."). Bringing the same file in again changes nothing.
- 6, archived: Notes leaves them out; the chip **Archived** shows them, and is there only when there are any. Search, projects, topics and answers find them as before. More on a note has **Archive** or **Take out of the archive**.
- 16: Keep's pin comes along. More has **Pin** or **Unpin**. Pinned notes stand above the newest, tagged "Pinned".
- Both are kept in `note.tags` as `keep/archived` and `keep/pinned`; a tag that starts with `keep/` is never shown as a label. Action: `MarkNotes(noteIds, pinned, archived, sensitive)`, each null = leave it.
- 7: a note shows its labels in one muted line under the text: "Labels: Recipes, Garden". The filter on Notes gets **Label**, listing the labels there are, most used first; it isn't there while there are none.
- 17: after a Keep import one more line: "Reminders don't come along from Keep. Set the ones you still need with Remind me on the note."
- 15: what the box finds ends with **Show more** when there is more, 50 at a time, and says "50 of 212" above the list. For notes, tasks, projects and findings alike.

**Passes when**
1. a Takeout file with one live, one archived, one pinned and two binned notes gives: two rows in Notes, the pinned one first; "Archived" shows one; "Recently deleted" two; the report says how many;
2. the same file again adds nothing and brings back nothing I deleted meanwhile;
3. a note with the labels Recipes and Garden is found by the filter **Label**, Recipes, together with a date filter; no `keep/` tag is visible anywhere, also not in the download's text;
4. "paper" with 212 matches shows 50, then 100, and "100 of 212".

### RO-N4 · Several notes at once
Entries: notes 8. After RO-N3 (same files).

**Decided**
- A long press on a note chooses it; from then on a tap chooses or lets go. On top "3 chosen", **All** and **Cancel**. **All** takes everything the chip and the filter show, also what isn't loaded yet. Below, in one row: **File under**, **Sensitive**, **More** (**Pin**, **Archive**), **Delete**. Back lets go of all.
- File under opens the filing sheet that exists, for all of them: `FileNotes(noteIds, projectIds, topicIds)`, filing `BY_ME`. Sensitive is `MarkNotes`. Delete is `DeleteNotes(noteIds)`; it doesn't ask, it can be undone.
- One line each: "Filed 30 notes under Balcony garden", "Marked 30 notes as sensitive", "Deleted 12 notes", one Undo. Thousands at once must neither block the screen nor hold everything in memory: in portions, all under one Undo (`LogEvent.UndoLine(ids)` can do that), and stopped halfway it leaves whole notes, never half ones.
- TalkBack: the row has the action "Choose", and says "Chosen".

**Passes when**
1. three of five notes chosen and filed: those three are in the project, `BY_ME`, one line in the log, one Undo puts all three back to where each was before;
2. 3,000 notes with the filter "Not sure where", **All**, **Sensitive**: 3,000 marked, one line, one Undo, under 20 s on the test computer;
3. turning the phone keeps what is chosen; Back lets go without leaving the screen.

### RO-N5 · Dates in my notes
Entries: whole 4, and the fourth of its extensions ("dates still ahead in my old notes"). After RO-N3, RO-A1 and RO-T1.

**Decided**
- 4: as written. The words that make a line with a day a task line: "deadline", "due", "by", "until", "till", "expires", "expiry", "closes", "last day", "last date", "valid till", "valid until", "renew", "exam". A day alone does nothing. "By" counts only right before the day ("by 15 January"), so "a book by Orwell, 4 March" isn't one. A line in a list and one with a checkbox count like any other.
- Dates in old notes: when an import is through, its report has one question, and Today has it until it is answered: "9 of your old notes have a date still ahead." The fold **See them** has the first line and the day of each, opening its note; **Remind me** / **No**. The yes sets a quiet check back a week before each day (on the day itself if that is nearer), in one line of the log with one Undo. A day without a year is read from the note's own day, so "12 June" in a note of 2021 is past. Birthdays and other yearly days aren't meant. By rules, no AI. Sensitive notes are in it, since nothing leaves the phone; the question on Today only says the number.
- Never makes tasks of old notes, never asks about one note alone, never again after **No**.

**Passes when**
1. typed: "Scholarship form, deadline 15 January" is a task for that day; shared: "Your note has a date: 15 January." with the offer; "Met Anna on 15 January" does neither;
2. "Passport expires 4 March 2027" in a Keep note of 2021 is in the question, "call the printer by 12 June" in the same note isn't;
3. the yes to 9 gives 9 check backs, a week before each, one Undo takes back all;
4. a second import asks only about notes that are new.

## Projects, tasks, timers

### RO-P1 · A project's page does what it shows
Entries: projects 1, 2, 7, 8, 10, 16, 17; assistant 4.

**Decided**
- 1: a project's tasks are the rows of the Tasks screen: a box to tick, a tap opens the task's card, a done one can be unticked. The same for the done ones behind their fold.
- 2: **Add a task** goes the way of Tasks (`QuickLine`, reminders included), with this project, and shows the same chips.
- 7: adding a decision stays one field; the line goes through `decisionFrom`, so "matte instead of gloss because it hides marks" fills all three. **Change** shows three fields: "What you chose", "Instead of", "Because"; the last two may stay empty.
- 8: a linked finding has its reason under the title. Holding the row, or **More** on the opened card, has **Not for this project** (`UnlinkFinding`), with Undo.
- 10: a project linked with "Link to Balcony garden" keeps a fold "Learned from Balcony garden" with its lines for as long as it is linked, and **Unlink** in it.
- 16: "2 more" opens the rest, each with what the shown ones have (**Solved** for a problem).
- 17: an opened decision that came from a note has the line "From your note of 2 June", which opens it.
- assistant 4: a task typed in the box on a project's page goes into that project unless the line names another. On a topic's page a task has no place chip.
- whole 16, the project's part: the titles under "Already found" open their cards, and the name of the project a lesson comes from opens that project.
- The fifth of whole's extensions: when a project's timer stops, "Stopped. 45 min on Photo book." has **Add a line** beside **Undo**, on the screen and on the notice. It opens the project's own sheet for where it stands. No question, no reminder, no word about a session without a line.

**Passes when**
1. a tick on the project's page makes the task done and the box can be tapped again to open it anew; the task's card opens from the row;
2. "send the proof by Friday 20 min" under **Add a task** gives a deadline, 20 minutes and the text "send the proof";
3. the decision above has choice "matte", rejected "gloss", reason "it hides marks", and brings itself up in a similar project;
4. **Not for this project** takes the finding off the page, keeps it in the digest, and isn't suggested again; Undo puts it back;
5. 20 days after linking, the lines from the other project are still there, and gone after **Unlink**;
6. "call the printer tomorrow" typed on Photo book is a task in Photo book for tomorrow;
7. a stopped timer on Photo book offers **Add a line**, and what I write there is the first thing on its page; a timer without a project doesn't offer it.

### RO-P2 · What I already have, for a new project
Entries: projects 9, notes 3. After RO-N4 (uses `FileNotes`) and RO-P1.

**Decided**
- When a project or a topic of mine is made, brought in, woken, renamed or given a purpose, the next look (the night's, or right after an import's own filing) goes through all notes that are `UNSURE` or `NOWHERE`, however old, by rules.
- Notes younger than 90 days are filed as now. For older ones there is one question per place: "12 older notes seem to belong to Balcony garden.", the reason in the words they share ("They mention balcony, pots and soil."), a fold **See them** with their first lines, each opening its note, and **File them** / **No**. The yes is `FileNotes`. After an import, places with fewer than three such notes don't ask; their notes are filed as "Not sure".
- At most three of these questions wait at once; the rest come when one is answered.
- Findings: a project that is made, woken or given a purpose is compared once with everything found and kept so far (not dismissed, not reported), however old. The best three are suggested the usual way.
- Nothing here wakes a project or counts as work on it.

**Passes when**
1. 40 notes from 2024 about balconies and a project "Balcony garden" made today: one question with 40, no note moved before the yes, all 40 in it after, one Undo;
2. the No is remembered: the same notes aren't asked about for this place again;
3. a new project about photo printing gets last month's finding on paper suggested, at most three, and none I dismissed;
4. 3,000 old notes and 30 new projects are through in under 20 s on the test computer.

### RO-T1 · Reminders I can see, move and take away
Entries: projects 3, 5, 6, 15, 18; assistant 17; digest 11.

**Decided**
- 3: a thing with a reminder or a check back says so in one line on its card or page: "Reminder on Friday at 14:00", "Check back on 8 January". A tap opens **Move it** (the sheet it was set with) and **Take it away**. Tasks ends with the fold "Reminders · 3": all of them, soonest first, also those about nothing. Action: `MoveReminder(timerId, at)`; taking away is `Delete(TIMER)`; both undo.
- 5: two different things everywhere, both offered under More: **Remind me** asks for day and time, and rings; **Check back** is quiet and shows on Today. Both on: note, project, topic, finding, opportunity (that is projects 4 too); a task has both already; a decision has **Check back**. What rang opens its thing.
- 6: a reminder that rang stands on Today with **Done**, **Later** and, if it is about something, **Open**. Later: "In an hour", "This evening" (18:00, not after 17:00), "Tomorrow morning" (09:00), "Pick a time". While it rings nothing changes.
- 15: changing time I logged has the day too, as adding has.
- 18: choosing a project for a task lists the active ones first, newest worked on; "Asleep" is a fold; finished and dropped ones aren't there. From 15 on it has a field to search in.
- whole 12: "Link to a project" on a finding uses the same list. Linking doesn't wake a project.
- whole 16, the task's part: an open task's card has the muted line "From your note of 2 June" (or the finding, or the opportunity), which opens it, and its project's name opens the project; the chip still changes it.
- whole 24: a goal has **Check back** too. A check back on a finding I dismissed since, or on something that is gone, doesn't stand on Today.
- assistant 17 and digest 11: on Today at most three rung reminders, three check-backs and three habits; the rest behind "2 more". While a catch-up is shown, reminders that rang more than a day ago are one folded line: "Five reminders rang while you were away". An opened group of questions shows five, then "35 more".

**Passes when**
1. "remind me to call mum Friday" is under "Reminders · 1" on Tasks; moved to Saturday 10:00 it rings then and not on Friday; taken away it never rings; Undo sets it again;
2. **Remind me** on a note rings at that minute, and the tap opens the note; deleting the note takes its reminder along, Undo brings both back;
3. "In an hour" at 14:20 gives 15:20; at 17:30 there is no "This evening";
4. ten rung reminders on Today show three and "7 more";
5. with 40 projects, the task's list starts with the ones worked on this week and has no dropped one; on the first day, all projects asleep, a finding can be linked to one of them.

### RO-T2 · Looking back on a week
Entries: projects 11, digest 16. After RO-T1 (Tasks screen).

**Decided**
- One pure function in `:core`, `growth/Week.kt`: from done tasks, ticked milestones, decisions, finished projects, findings I saved and time entries of seven days, one line per project, most done first, then what belongs to none. Nothing is scored, compared or missed; what I didn't do is never said.
- Tasks ends with the fold "Done this week · 9": a line per project ("Photo book: 4 done, 1 decision, 3 h 20 min"), and under it the finished tasks, each opening. Then "The week before · 12", the same.
- On Sundays the digest has the folded section "Your week" after "Your day": the lines per project, "Finished: Photo book", and "Coming up: Exam on Thursday, Rent on 1 February" for the seven days ahead. Part key `week`. If nothing was done in the seven days and nothing is coming up, there is none. No notification for it.

**Passes when**
1. 4 done tasks, 1 decision and 200 minutes in Photo book give exactly "Photo book: 4 done, 1 decision, 3 h 20 min";
2. a digest built for a Sunday has the section, one for a Monday hasn't, an empty week hasn't;
3. a task ticked, undone and ticked again counts once; a task in a deleted project counts under none;
4. sensitive projects are in it, since it stays on the phone, but the notification and the widget never name them.

## Goals, habits, study

### RO-G1 · Goals and habits I can put right
Entries: projects 12, 13, 14, 19; assistant 19.

**Decided**
- 12: "Put something under this goal" offers open opportunities as well (new, interested, on it). Every row under a goal can be taken out by holding it or under **More**: **Take it out**, `PutUnderGoal(on = false)`.
- 13: a tap on a milestone's words opens **Change** and **Delete**; the box still ticks. Action: `EditMilestone(milestoneId, title)`.
- 14: a goal's target day and a habit's break are picked in the calendar that every other day is picked in; "No day" empties it.
- 19: when a subject's questions are through, study goes on with the next subject that has some. "That's all for today." comes only when none is left. The line on Today counts all and opens the first.
- assistant 19: "Habits and study" is a fourth block in "Blocks on Today" and can be moved and hidden. A stored order without it has it at the end.
- whole 10: the page of a goal says "Looking for it: <the search>", which opens its topic, and under it the open finds with their deadline, best fit first, three and then "4 more". The search counts for the goal wherever fit and links are judged, as `FOR` does for projects. A project under a goal says its next step, a topic when something last came. "Put something under it" leaves out what has ended and has a field from 15 lines on.

**Passes when**
1. an opportunity put under a goal stands under "Opportunities", and **Take it out** puts it back, with Undo;
2. a renamed milestone keeps its tick; a deleted one no longer counts in "3 of 5 done";
3. two subjects with 2 and 3 due questions: "5 questions" on Today, five in a row on the screen, then "That's all for today.";
4. hidden, the habits aren't on Today; their reminders still come;
5. "Look for opportunities" on a goal, and a find that night: the goal's page shows both.

## Following and finding

### RO-R1 · Cards say what a thing is
Entries: research 1, 2, 3, 14, 15; upkeep 11.

**Decided**
- 1: `RELEASE` is a new version of software or an AI model, and only in topics about tech or a project's tools. Never in a money topic, never for a number with a decimal point alone. "Nothing in your projects seems to change." is said only on such cards.
- 2: a launch in a topic about phones is a `PHONE` card and ends with `KindLines.phonePrice`. An `APP` card ends with `KindLines.app`: price and platform come from where it was found (F-Droid and IzzyOnDroid: free, Android; Google Play: Android; App Store: iPhone); what isn't known says so.
- 3: a topic that has been looked at and has nothing shows `Judge.newsLine`: "Nothing new since 3 March." or "Nothing yet. Checked this morning." "The first look is tonight." only before the first look.
- upkeep 11: after **Look now** the button gives way to "Looking now. You can leave."; then "Found 3 new things about gold.", "Nothing new about gold." or "Couldn't look just now. I'll try again tonight.", on the topic's page, on Following and on the first day's Today.
- 14: without a key for a paid search, searches of web pages go to the free news search. The plan and the topic's page then say "Web pages need a search key. Until then I look in the news.", and a tap opens Services and keys.
- 15: a topic with dates shows "Next decision: 27 January" ("27 and 28 January" when they stand together). The dates in the ready plans are brought up to what the central banks have published for 2027; when none is left ahead, the topic says "The next dates aren't known yet." and the look goes on in its usual rhythm.

**Passes when**
1. "RBI announces rate decision", "Sensex slips 3.5 per cent" and "Gold at Rs 2.5 lakh" in money topics are `NEWS`; "Ktor 3.4 released" in a tech topic is a `RELEASE`;
2. "Nothing Phone 4 launched at ₹79,999" in the phone topic ends with "About ₹79,999 in India."; an app from F-Droid with "Free · Android";
3. a topic looked at for two weeks without a find never says "The first look is tonight.";
4. without a key the ready plans' web queries reach the news search and nothing else; with one they go where they went;
5. **Look now** offline ends in the third line, and the topic is due tonight.

### RO-R2 · Putting a topic right
Entries: research 4, 5, 11, 13. After RO-R1.

**Decided**
- 4: what I change in "I'll look for" changes the search. A line taken out takes along the queries and words that came from it (the ones that share its rarer words and are in no other line); a new or rewritten one adds a query and its words, by the rules a typed sentence is planned with. The last line can't be taken out. With AI on, `CorrectTopic` may do it better; the rules' result stands at once.
- 5: on a topic's page every sentence `Corrections.read` understands is a correction: "weekly", "only from reuters.com", "no crypto", "until March", "in Japanese". **Change** has the field "Say what to change" that does the same, and shows the line it answers ("I'll look every 7 days.").
- 11: a topic's More has **Dig into this**, with the price asked first where the settings say so. The newest account ("Where things stand") stands on top of the page, folded after I have opened it, with its date.
- 13: "For how long" offers **Until you stop it**, **For a month**, **Until a date**; also under **Change** on a running topic.

**Passes when**
1. taking out "Central banks buying or selling gold" leaves no query with "central bank", and Undo brings it back;
2. each of the five sentences above, typed on a topic's page, changes that topic and shows its line; the same words on Today don't;
3. "For a month" on 25 December ends on 25 January; the topic says so and ends then;
4. three months of cards later the account is still on top.

### RO-R3 · Videos, episodes, and what people say
Entries: research 6, 12, 16; channels 5, 16.

**Decided**
- 6 and channels 5: every video and episode gets its length and its "worth your time" line, not only the best 40. Without a transcript the card says "Going by its description." **Read it for me** is there only where a transcript can be had (a YouTube video, an episode with a transcript file); it shows "Reading it…", then the new words, or "No transcript for this one. Going by its description." and goes; offline "Needs a connection".
- 12: the ready plans on tech, AI, science and money get channels and podcasts that exist and answer today: two to four each, in English, and Hindi where good ones exist; free feeds only (`https://www.youtube.com/feeds/videos.xml?channel_id=…`, podcast RSS), picked for depth, not for reach. A topic whose sentence says video, channel, podcast or episode searches there too (`Place.VIDEOS`, `Place.PODCASTS`).
- 16: a card from a forum we follow (Discourse, Lobsters, Hacker News) gets up to two views for and two against with their links, and "Discussed in 84 replies", by the rules that do it for Hacker News today; Discourse and Lobsters give the replies as JSON for free. Quotes under 25 words, never a name.
- channels 16: a gap's quotes each open where they were said, with the site's name.

**Passes when**
1. an episode without a transcript file has no **Read it for me** and says "Going by its description.";
2. a video whose captions can't be had ends in the line above, and the button doesn't come back;
3. each new feed in the data file was fetched once by hand today and gives at least three entries of the last 90 days (list them in your report, with their addresses);
4. a Discourse topic with six replies (a made-up answer in the tests) gives two quotes, a count and links, and no names.

### RO-S1 · Sources I can judge, place and trust to answer
Entries: research 7, 8, 9; channels 6, 8, 10, 14, 15, 18; upkeep 4, 5. After the branch `fix-follow`.

**Decided**
- 7: a source's name on a card opens its page. If it is a site known only from a search, the row is made then (`SITE`, id from "site|<site>").
- 8, 15, upkeep 4: a source that stays broken says "No answer since 3 December." in its row and on its page. The notice on Today opens a list of just these, each with **Stop** and its page; if I leave it, it doesn't stand there again for 30 days and lets the next notice through. When a spare takes over, the log says "Reading <spare> while <source> doesn't answer."
- 9, channels 6: a topic's page has **Add a source** under "Where it looks"; a source reached from there has **Not for this topic**. A source's page has "Topics" with **Add to a topic**. Action: `SourceInTopic(sourceId, topicId, on)`. What a picked source under a topic brings stands under that topic in the digest.
- channels 8: **Follow this** passes the card's own address where the site is a house of many (YouTube, Medium, GitHub, Substack, Apple Podcasts, Reddit's note stays); a source that keeps turning up is counted by channel or author there, not by site.
- 10: a newsletter's row opens its page, with "Issues", newest first, each opening the whole issue, also one that brought nothing.
- 14: **Look** beside the field, "Looking…" while it looks, and a newly followed source is read for the first time at once.
- 18: a source's page shows what is new with the best fit first, then **All from here**, by date, 50 at a time.

**Passes when**
1. a site from a search can be blocked from its card, and nothing from it comes the next night;
2. a source that failed for eight days is in the list the notice opens, with its date; after **Stop** the notice is gone;
3. a channel added on the topic "Kotlin" brings its videos under Kotlin; **Not for this topic** leaves the channel followed;
4. **Follow this** on a YouTube card follows the channel.

### RO-S2 · Bringing in what I follow elsewhere
Entries: channels 1, 11, 17, 21; research 10. After the branch `fix-follow`, best after RO-S1.

**Decided**
- channels 1: **Add many** in the add sheet and in "Bring things in": paste a list (one address or name a line), or choose a file: OPML from any feed reader, or the `subscriptions.csv` of a Google Takeout for YouTube (also inside its zip). Then "34 found", a fold "2 I couldn't read" with their lines, "5 you follow already", all chosen, each can be let go, one button **Follow all 34**. One log line "Followed 34 sources", one Undo. No request goes out before the yes, except for lines that hold only a name. After it the sources are read a few at a time, each host with a pause. In the download there is a file `following.opml` that any feed reader takes.
- OPML and CSV are untrusted files: size limit 5 MB, no outside entities, at most 500 entries, addresses only `http(s)`.
- research 10: a folded line "Ready to follow · 19" stays on Following for as long as a ready plan isn't followed.
- channels 11: the question about opportunities has the words of `Question.kt`: **Change it**, **Keep it**.
- channels 17: sharing offers **Follow** also for a YouTube video (its channel), a site's home page, a forum (Discourse, Lobsters, Hacker News) and a GitHub repository.
- channels 21: a show that is only on Spotify offers **Follow it as a topic**, as Reddit does.

**Passes when**
1. an OPML file with folders, 40 feeds, 3 twice and 1 broken gives "39 found" style numbers that add up, and after the yes that many sources, one Undo;
2. `subscriptions.csv` with 30 channels gives 30 YouTube sources with their titles, without a single request before the yes;
3. an OPML file with an entity bomb or 10,000 entries is refused with "That file can't be read." and nothing is followed;
4. `following.opml` brought into an empty app follows the same sources.

### RO-F1 · The first evening
Entries: whole 5, 8, 18, and the second of its extensions ("topics from my own labels"). After RO-S2.

**Decided**
- 5: on the empty Following page **Follow something new** is the filled button and opens the box with "follow ". **Add a source** stands beside it. "Follow all of these" is plain, one line in the log, one Undo for all. A line of at most five words typed in the box on Following, with no other sign (no day, no doing word, no question), is taken for Follow; its chip says "Follow" and Note is one tap away.
- 8: "Opportunities", with the ones I'm interested in, stands right under the question. From 15 rows on, each area is one line with its count that folds open, and "Sources you picked" starts folded.
- 18: under the buttons of "Bring in your notes and projects?" stands "Also: your projects, your profile, your interests." The report of an import has **Another file** beside **Done**. Coming back without having picked a file leaves the page open.
- From my own labels: above the ready plans, and later in the fold "Ready to follow", stands "From your notes": up to eight labels with five notes or more, most first, "Photography · 48". A tap opens the plan with the label filled in, **Follow** starts it. Not shown: labels that start with `keep/` or `source/`, that are only on sensitive notes, that name a project or topic I have, or that name no subject ("work", "personal", "ideas", "inspiration", "to do", "todo", "misc", "archive", "important", "later", "notes", "read", "watch", "links"). Nothing starts by itself, and Today never asks.

**Passes when**
1. on an empty app, "solar pumps" typed on Following follows "Solar pumps", with **Note** beside it; the same on Notes is a note;
2. "Follow all of these", then Undo, leaves nothing followed;
3. after an import with "Photography" on 48 notes and "keep/archived" on 900, "From your notes" has the first and not the second; a sensitive label isn't there;
4. with 30 things followed, Opportunities is on the first screen;
5. Back from the file picker without a file: the page is still there and unanswered.

## Opportunities

### RO-O1 · An opportunity to its end
Entries: channels 2, 4, 9, 12, 19, 20.

**Decided**
- 2: what I'm on is never closed by a date. The card then says "Applications closed on 12 March." An event I'm on stays until I say **Done**. "On it" also has **Not for me**. A closed one I was interested in or on offers **Done** beside **Bring it back**.
- 4: **Done** ticks its task with its steps; closing one drops its task if I never touched it, and the log says "Closed: X. Its task is gone."; ticking the last of its tasks asks nothing and sets it to "On it" (from interested) or leaves it; a deadline found or moved later moves the task's, unless I set that one myself.
- 9: when the page of a hackathon, a conference or a listing without words is read, it fills the summary, "For:", "Leads to:", pay and cost from the page, by rules; with AI, `FitDraft.why` stands on the card as "Why it's worth it: …".
- 12: Opportunities has the line "My profile"; while city and skills are both empty it reads "Add your city and skills, so I can tell what fits."
- 19: euros and pounds become rupees too. The rate service gives them in the same request.
- 20: an event has its time where the page gives one: "12 March, 18:30, Mumbai"; online ones in my own time, "19:30 your time". Field: `Opportunity.startsAt: String?` ("HH:mm", local to me).

**Passes when**
1. one I'm on, ten days after its deadline and 50 days old, is still "On it" with the sentence above; **Done** works;
2. **Done** leaves no open "Apply for X"; Undo opens the task again;
3. "€500 a month" and "£300" show about how much in rupees with the original beside it;
4. an event at 14:00 UTC, online, says "19:30 your time" in India.

### RO-O2 · An opportunity looks the same everywhere
Entries: channels 3, 13. After RO-O1.

**Decided**
- 3: in the digest, on Today, on a topic's page and in lists of findings an opportunity opens as its own card, with fit, needs and **Interested** / **Not for me**. Closed it is one line like the rest. "Don't show this again" on it is **Not for me** without the question why.
- 13: **Put it in my calendar** under More on an opportunity, a task with a day, and a milestone's goal with a target day: Android's own "new event" window, filled with title, day or time, place and link (`Intent.ACTION_INSERT`, `CalendarContract.Events`; no permission, nothing is written by us). For a sensitive thing it asks first, as passing on does. Not offered when no app takes it.

**Passes when**
1. the same opportunity in the digest, on its topic and on Today shows "You qualify" and **Interested**, and a tap there changes it everywhere;
2. the calendar gets "Apply for X", all day on the deadline, with the link; an event its start and place.

### RO-O3 · An opportunity keeps its days
Entries: whole 3, 6, 23, and 16 for opportunities. After RO-O2.

**Decided**
- 3: Interested gives each step the day of its need. A need found later, while its task is open, becomes a step once, and not again if I deleted it. The nightly reading of the page compares the deadline by the same rules that found it: a different day behind the same kind of words ("apply by", "deadline", "closes") takes the old one's place, unless I set it myself. A page on which the date is only gone changes nothing. Log: "X now closes on 31 March, not on 12 March.", with Undo; its task follows as RO-O1 has it. If the new day is nearer than the old one, it is among the digest's deadlines the next morning.
- 6: opening its card anywhere runs `OpenFinding`, and every mark counts as read. **Done** and **Not for me** leave new digests and the first line the same day. "You skipped it" is never said of one I marked.
- 23: the list ends with **Look for something else**, and under it "Looking for" with the running searches, each opening its topic.
- 16: the opened card has "Found for Photo book", which opens it, and "Your task: Apply for X", which opens the task.

**Passes when**
1. "Letter of reference · by 3 March" becomes a step for 3 March and stands in Next before the final day does;
2. a page that now says 31 March moves deadline and task, with the line above; Undo brings back both; a page without any date changes nothing;
3. one I opened isn't NEW any more; one I marked Interested never comes back with "You skipped it";
4. after **Not for me** the first line of Today doesn't count its deadline any more;
5. with two opportunities listed, a third search can be started from the page.

## The digest and ideas

### RO-D1 · Everything found, in reach
Entries: digest 1, 2, 5, 6, 12, 13, 14, 15.

**Decided**
- 1: **All findings** under More on the digest and at the end of Following: `Route.Findings("")`, with the filters and orders it has.
- 2: the filters offer the topics, projects and sources that have findings, most first.
- 5: "Six more on gold" opens in place: one line per finding, each opening its card; **All on gold** at its end.
- 6: what belongs to a topic I stopped or deleted isn't in new digests any more, unless I saved it or it is linked to a project. In a digest already built, its section keeps its old name.
- 12: with a filter on, a day in Older digests lists its matching findings right there, each opening its card.
- 13: under "How many on top": "From tomorrow's digest."
- 14: catch-ups are in Older digests: "Catch-up · 27 January".
- 15: **What it thinks I like** is under More on the digest too.

**Passes when**
1. with no opportunity in the app, the topic filter lists the topics that have findings;
2. a topic deleted at noon isn't in the next morning's digest, its saved finding is, and no id is ever shown as a name;
3. "Three more on gold" opens to exactly these three.

### RO-D2 · The day and the first line
Entries: digest 7, 8, 9. After RO-D1.

**Decided**
- 8: "Your day" is live: what's due, what's next and which reminders are set come from `yourDay()` when the screen is shown, on the digest and on Today, unfolded, at most five lines, then "3 more". A finished task leaves it.
- 9: the first line also says how many of the top things are neither urgent nor a deadline: "Nothing urgent. Three things are worth a look." With nothing: "Nothing urgent. A quiet day."
- 7: the ideas for posts open on the best `posts.open`; the rest is "4 more ideas". Each row has the point, and in the muted line its best place and how soon ("X · thread · Soon"). One I kept, used or turned down leaves today's section.

**Passes when**
1. a reminder set at noon is on the digest of that morning; a ticked task is gone from it;
2. five on top, one urgent, one with a deadline tomorrow: "One thing is urgent. One deadline is tomorrow. Three things are worth a look." in the wording `Carry.standing` has for the first two;
3. seven ideas show three and "4 more ideas".

### RO-D3 · Today asks and counts rightly
Entries: whole 2, 9, 11, 17, 20, and the catch-up's part of 24. After RO-D2, RO-U1, RO-T1 and RO-P2.

**Decided**
- 2: links suggested to a sleeping project wait on its own page ("4 things might help"); Today neither asks nor counts them, unless the finding closes within 7 days. Today's question about links shows the best three, then "9 more"; a single one has no "Yes to all". On Today slipping tasks and new tasks are asked about before links. No question stands above the catch-up.
- 9: an opportunity or a finding whose open task has a day counts once, by its task: in both first lines, in "Your day" and on top of the digest.
- 11: the sheets for Finish and Drop say what stops: "2 open tasks and a habit stop with it." (nothing if there is none). From then on they neither count, ring nor ask, and its study and its searches rest. Undo, or opening it again, brings all of it back. The same for a goal I reached or let go and its habits. A sleeping project's dates stay as they are.
- 17: a section's line on Today has its name once and its count once, and opens the digest at that section, unfolded.
- 20: under the catch-up's last line stand **All tasks** and **The digests you missed**.
- 24: in the catch-up a task is "Due on 11 January", an opportunity "closes on Friday".

**Passes when**
1. 30 sleeping projects with 3 links each and one new task: Today asks about the task and says nothing of links; each project's page has its three;
2. Interested in one thing that closes on Friday: "One deadline this week.", not two;
3. after **Finish** its habit doesn't ring and its task isn't in Next; Undo, and both are back;
4. "Markets · 9" on Today opens the digest with Markets on screen and open;
5. on the day after two weeks away, the list of tasks is one tap from Today.

### RO-W1 · Ideas for posts from what I really did
Entries: digest 3, 4, 10.

**Decided**
- 3: asked for in the box, the ideas come as their cards right there, the best three, then "See all". On the list, **Give me ideas** stays under More when there are some, and a project's More has **Ideas for posts**. "What could I post", "what can I post", "post ideas", "ideas for a post", each also with "about X", all ask for them.
- 4: "shipped", "launched", "released", "published", "solved", "fixed", "figured out", "works now", "finally works" make a note progress. Finished projects and ticked milestones of the last 14 days are material like progress notes.
- 10: a finding I only opened says "You read this on Friday."; one I saved or linked "You saved this on Friday."

**Passes when**
1. "what could I post about photo printing?" shows cards in the box, no key needed;
2. "Shipped the invoice tool" gives an idea that night; "I never shipped it" doesn't make it progress;
3. a finished project gives an idea with its name.

## One thing becomes another

### RO-C1 · What something becomes, and where it came from
Entries: whole 1, 7, 21, 22. After RO-N2, RO-P1 and RO-O3.

**Decided**
- 1: a project made from something sensitive (a note, an opportunity of a sensitive topic) gets the tag in the same write: "Started Tax papers. Sensitive, like the note." A goal is sensitive when what it was made from is (`Sensitivity` follows `MADE_FROM`). A topic asks for my own words first, as now.
- 7: the note goes into the new project in the same write, as filed by me. An opportunity is linked to the new project, or put under the new goal, and its deadline shows there. "Started Photo book." has **Open** beside **Undo**, for everything that becomes something. What it came from keeps one muted line, "Became Photo book", which opens it.
- 21: one function in `:core` makes a title of any text: cut at the last whole word that fits, no "…", used wherever something is named after something else. The name can be changed on the page that **Open** leads to.
- 22: under More, title filled in and both linked: a topic and a goal have **Make it a project**, a topic and a project **Make it a goal**, a finding **Follow this subject** and **Ideas for posts** (about it, as RO-W1 does for a project).

**Passes when**
1. a project from a sensitive note: the AI request made for another note that night doesn't hold its name, nor does a goal's search; tested on the request itself;
2. "Make it a project" on a note: the note is in the project at once, **Open** leads there, the note says "Became Photo book", and Undo takes all of it back;
3. a first line of 140 letters becomes a project whose name ends with a whole word;
4. a topic becomes a project and both stay, each naming the other.

### RO-C2 · What I do with a card counts
Entries: whole 13, 14, 15, 19. After RO-W1 and RO-C1.

**Decided**
- 13: a task made from a finding takes its deadline and the project it is linked to (the newest link). One made from a note goes the way of the share window: the note's project, and the day in my words.
- 14: a task made from a finding, **Interested** and **On it** each write `MADE_TASK`, with topic and source, in the same write, so Undo takes it back.
- 15: making a task or a project of an idea for a post keeps the idea. Ticking that task marks it as used, without asking; unticking takes that back.
- 19: a card says "Saved" once its note exists, and a tap on it opens the note; until then it offers **Save**. Saving, linking and making a task all count as used.

**Passes when**
1. **Make it a task** on a finding that closes on 12 March and is linked to Photo book gives a task with both;
2. what I marked Interested raises its topic in "What it thinks I like"; Undo takes that away again;
3. an idea made a task isn't faded ten nights later, and is under Used once the task is done;
4. after **Save** the card says "Saved" and opens the note; after only a link it still offers **Save**.

## The box and the in-app AI

### RO-A1 · The box understands what I type
Entries: assistant 5, 9, 14.

**Decided**
- 5: every line in entry 5 does what its "Should" says. In general: a line that starts with "remind me" always ends in a reminder or the question "When should I remind you?"; the day may stand anywhere, "about" and "to" are both fine. A line with "timer" and a number starts a countdown. "track", "follow up", "keep up" only plan a topic when no doing-word or day follows ("follow up with Asha tomorrow", "track my expenses" are tasks).
- 9: by rules, with and without "please", "can you", "the", "my": "add a task to …", "new task: …", "new project: …", "open X" and "go to X" (also a screen: tasks, notes, projects, following, digest, settings, log), "unfollow X", "stop the timer", "set a timer for 10 minutes", "10 min timer", "pause gold till March", "pause gold for two weeks", "I finished X", "X is done", "snooze X" (a day), "back up now", "send to my desktop", "give me post ideas" (with RO-W1).
- A short line with a day or a time that fits nothing else is a task ("dentist friday 3pm"). Verbs that start a task get: get, pick up, collect, drop off, renew, return, order, post, wash, clean, water, charge, print, scan, sign, submit, apply, register, cancel (unless it names a timer or reminder), check in.
- 14: deleting a project, topic or goal by typing opens the sheet its screen has. Finishing or dropping one says what it did, with Undo, as now. "dig deeper" shows its price where the settings ask for that.
- What isn't sure stays a note, and says "Saved as a note" with the other kinds one tap away, as now.

**Passes when**
1. a table of at least 80 typed lines (all of entries 5 and 9, each phrase above in two wordings, and 25 that must stay notes, such as "Remind me of Goa, that light", "The timer in the oven is broken", "Track 3 is the best on this album") each gives the kind and action expected;
2. nothing that was a note, question or search in the tests that exist changes its kind, except where an entry says so;
3. "delete photo book" deletes nothing before the sheet's yes.

### RO-A2 · The box answers about my day, my decisions and itself
Entries: assistant 6, 7, 15, 16, 20. After RO-A1.

**Decided**
- 6: a question about decisions takes those of the project named, else of the thing on screen, else all, straight from the table: the standing ones first, newest first, each with its reason. "No decisions written yet." only when there are none.
- 7: "what should I do", "what's next", "what's due" (today, tomorrow, this week), "what did I miss", "what's new", "show my tasks", "my reminders" are answered by rules from Next, deadlines, reminders and the newest digest, as rows I can tap. No AI, no cost.
- 15: habits, study subjects and milestones are findable. Names of screens and settings are too: "quiet hours", "money limit", "keys", "back up", "my profile", "fine tuning" give a row on top that opens the place.
- 16: "help", "what can you do", "how do I …" open a short page of examples by what I want to do (keep something, follow something, plan, be reminded, find, undo), each example goes into the box when tapped; "how do I pause a topic" shows the one that fits. "this is too much", "too many things": "Shall I show less?" with **Fewer things in the digest** (top 3), **Only what's next on Today**, **Pause what I haven't read for a month** (naming them), each a tap, each with Undo.
- 20: while an answer is shown, the next line knows it: "and the cover?", "why?", "more" are asked together with the last question and its sources. **New question** starts afresh.

**Passes when**
1. "what did I decide about this?" on Photo book gives its two standing decisions with reasons, with AI off and on;
2. "what's due this week" lists the three things due, by day, and makes no request;
3. "quiet hours" opens the right group of settings;
4. "why?" after an answer about paper asks about paper; after **New question** it doesn't.

### RO-A3 · The in-app AI reaches everything
Entries: assistant 8, 10. After RO-A2.

**Decided**
- 8: the list of things the AI may name is made for the line: what is on screen, then what matches the line's words, then what is due or running, at most 40, of every kind that has an action (habits, study subjects, milestones, sources, decisions, reminders, timers, ideas for posts, places, opportunities, sleeping projects included). Titles of sensitive things go only under the rules there are.
- By rules, without AI: "tick X", "I did X today" for a habit; "tick the first milestone"; "stop following X" and "trust X less" for a source; "move my reminder to 6"; "pause X study"; "keep that idea"; "I applied for X".
- 10: the card that is open on a screen is "this". A note's More has **Ask about this**, which opens the box with the note as "this".
- whole 24: "merge" and "tidy" are no commands (`Router`), since nothing answers to them: such a line is a note or a question like any other.

**Passes when**
1. each line of entry 8 does the right thing with a pretended AI answer, and the listed ones by rules alone;
2. "save this" with a card open on Today saves that card;
3. a sensitive habit's title is in no request made for another line.

## The log, status and settings

### RO-L1 · The log tells what happened
Entries: assistant 1, 2, 3, 12, 13.

**Decided**
- 1: every line names its thing: "Deleted the note “Paper for the photo book”", "Saved a note: Paper for …", "Edited “…”". Long names end in "…" after 40 characters. A sensitive thing is named in the log (it stays on the phone), never in a notification or a report. "Recently deleted" shows the thing's name and kind, "bring back balcony" finds it. When something is erased for good, its words leave the log too: the line falls back to "Deleted a note".
- 2: a waiting link says which finding, which project and why, as on Today, and leaves out projects that are finished or dropped.
- 3: no **Yes to all** for slipping tasks, anywhere.
- 12: Log and status starts with what waits for a yes, then "What was done", then "Is everything running", then the settings, then "Recently deleted". Typing "log", "what did you do" or "recently deleted" in the box opens it there.
- 13: a line in the log opens its thing; a group unfolds into its lines, each with its own Undo.

**Passes when**
1. three deleted notes have three different names, and "bring back" with one word of the second brings back that one;
2. a note erased after its days leaves none of its words in any table;
3. the first line on Today, "Three things are waiting for a yes.", opens the page with these three in view.

### RO-U1 · Status and settings that tell the truth
Entries: upkeep 1, 2, 3, 7, 8, 12; assistant 11, 18.

**Decided**
- 1: AI on without a key: "No AI key yet. Plain rules are doing its work.", opening Services and keys; it doesn't count as a fault. With a key and no answer yet: no line.
- 2: every setting that isn't "Fine tuning" can be changed on a screen: the five of entry 2 where the entry says. A test goes through all settings.
- 3, assistant 11: `feed.minutesPicked`, `feed.minutesMax`, `search.topicDaysMin` and `search.topicDaysMax` do what their labels say; quiet feeds are asked less. "Set how often and how deep to search: Off" leaves every rhythm as it is; otherwise a change that matters (by a third or more) writes one line, "Looking at Gold every 4 days now: little news", with Undo.
- 7: the model page has **Use** and **Keep as spare** for each model, and a spare can be taken off; "Providers never to use" is a list of the known ones to tick.
- 8: Today has **All tasks** as soon as there is a task, also before the first digest and with "Next" hidden.
- 12: the tight-month lines name what is off: at careful "Digs are off until the 1st.", at tight "Digs, paid searches and long reading are off until the 1st." "AI and money" lists it while it is so.
- 18: one more switch, "Write decisions and next steps from my notes": Alone, Ask first, Off (`alone.fromNotes`, default alone); undoing it twice asks, like the others.

**Passes when**
1. on a fresh phone nothing says "AI is answering.";
2. the test over all settings fails when one has no control;
3. a feed without news for a month is read less often than one with news, within the two settings;
4. a provider ticked off is in no request.

### RO-U2 · Keys, the desktop, and what is sensitive
Entries: upkeep 6, 9, 10. After RO-U1.

**Decided**
- 9: Services and keys starts with "Everything works without keys. An AI key makes the cards read better and lets me answer in whole sentences. A search key finds more." Each service has its steps, three or four, numbered, folded under "How to get one", and a link that opens. OpenRouter: buy credit first, set a monthly limit on the key, leave automatic top-up off. GitHub: one private repository, a key for that one alone, "Contents: read and write", no end date or a year. The three fields without words get one line each. On Following's first page and in Log and status one quiet line leads there while there is no AI key: "What a key adds".
- 10: under "Keep a copy on my desktop" one line says what is still needed ("Still needed: the passphrase."), each part opening where it is typed; the steps are folded under "How to set it up" (a private repository with a README, the key, the passphrase, the program on the computer). After the first sending "Sent. No copy on the desktop yet." until it confirms, and after `desktop.lateDays` the notice there is.
- 6: a note, project or topic that counts as sensitive shows the tag "Sensitive"; a tap says "Sent to AI only alone, and kept out of notifications." and, when it comes from elsewhere, "Sensitive, because Tax papers is."

**Passes when**
1. each service on the page has its steps, and every link opens the address shown;
2. with the switch on and only the passphrase missing, exactly that is said;
3. a note in a sensitive project shows the tag and the reason, its own switch still off.

## Weighed, and no

Looked at on 25 December 2026 and left out, so nobody has to think it through again: "Goes with this" under a note (old notes come back in a search, inside their project and in answers; RO-P2 does the second); one old note in the morning's digest (one wrong one each day costs trust; look again once RO-P2 has shown how well the rules match); listening to the digest; "Look again next year" on a closed opportunity (Check back does it by hand); merging two projects; "I'm away until 12 January" (the app notices by itself after three days).
