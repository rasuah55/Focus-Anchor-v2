# whole: what falls between the parts

Read in `main` at 64198c38 on 25 December 2026, then held against `round-out.md`. Nothing below is in one of its packages, unless the entry says which part is.
Paths: `app/` = app/app/src/main/kotlin/dev/oneapp/app/, `data/` = app/data/src/main/kotlin/dev/oneapp/data/, `core/` = app/core/src/main/kotlin/dev/oneapp/core/. "channels 4" = that entry in this folder.

### 1. A project or goal made from a sensitive note isn't sensitive, so its words leave the phone
Kind: broken      Size: S      Sure: shown in the code
Words: "A tagged note, topic or project … is never sent along with anything else." / 11-decisions.md:240 "Tasks made from a sensitive note are sensitive"
Now: "Make it a project" and "Make it a goal" take the note's first line as the name (app/ui/note/NoteModel.kt:177-178). `AddProject` carries no tag (core/action/Action.kt:31-32; data/action/ProjectActions.kt:34-39); a project is sensitive only by its own tag, a goal never (data/query/Sensitivity.kt:18, 31). From then on the name stands in the list of places that goes to the AI with every other note it reads (data/work/FileJob.kt:65-66, 158-167), and a goal's name becomes the search of its "Look for opportunities" (app/ui/Screens.kt:294-297). A task from the same note is sensitive (Sensitivity.kt:38-42), so is what is split off a sensitive project (data/action/ProjectState.kt:98-100), and a topic asks for my own words first (NoteModel.kt:179-183). The same hole: a project or goal from an opportunity of a sensitive topic (app/ui/opps/OpportunitiesModel.kt:136-137).
Should: a project made from something sensitive gets the tag in the same write: "Started Tax papers. Sensitive, like the note." A goal counts as sensitive when what it was made from does (`Sensitivity` follows `MADE_FROM`). A test reads the request made for another note: the name isn't in it.

### 2. Links for sleeping projects fill Today and push everything else away
Kind: broken      Size: S      Sure: shown in the code
Words: "Nothing piles up waiting for a yes. Five things show at most … What I don’t answer fades after two weeks, or waits inside its project if that’s asleep." / "When a finding helps a sleeping project, it waits there for my return, unless it can’t wait."
Now: each night up to three findings are suggested to every project, sleeping ones too (data/work/LinkStep.kt:19, 31, 59-62). Those never fade (data/work/ProjectsStep.kt:93), and they don't wait in the project: `suggestions(null)` returns them with the rest (data/query/ProjectQueries.kt:130-137), Today makes one question of all of them (app/ui/today/TodayModel.kt:313-317) above Next (app/ui/today/TodayScreen.kt:87), and "… links are waiting for a yes" counts them for good (data/query/AppQueries.kt:97-100, 109-114; data/DigestGather.kt:131). A link comes before slipping tasks, new tasks, topics and sources (core/asks/Waiting.kt:12-15), so while one link waits, none of those is ever asked on Today. After a week away the question also stands above the catch-up (TodayScreen.kt:87, 91), whose place that is (07-screens.md:108). With 30 sleeping projects the number only grows, and RO-P2 adds up to three for every new one.
Should: a sleeping project's links wait on its own page ("4 things might help" is there already). Today neither asks nor counts them, unless the finding closes within 7 days. Today shows the best three, then "9 more"; a single link has no "Yes to all"; no question stands above the catch-up. (RO-T1 folds a long group after five, RO-L1 drops ended projects; the rest is open.)

### 3. A step of an application loses its own day, and a deadline that moves is never noticed
Kind: broken      Size: S      Sure: shown in the code
Words: "then lists what’s needed and by when"
Now: the card says "Letter of reference · by 3 March" (app/ui/opps/OpportunitiesModel.kt:240), but Interested makes the step from its words alone (data/action/OpportunityActions.kt:62-65). A step without a day takes its task's (core/tasks/Next.kt:114-116), so Next and the notices know only the final deadline. Needs the AI finds on a later night reach the card, never the task (data/work/OppChecks.kt:92-95, 292-293; OpportunityActions.kt:57-60). The page of one I'm interested in is read every night (OppChecks.kt:144-163), but not the date on it: that is set only while there is none (OppChecks.kt:119, 295), and a known one that turns up again is skipped (data/work/OppHunt.kt:256-261). So an extended call is closed on its old day (core/opps/StillOpen.kt:35-37). RO-O1 moves the task when the deadline moves, but nothing ever moves the deadline.
Should: each step gets its need's own day. Needs found while the task is open become steps, once. The nightly reading compares the date by rules; a new one replaces the old, with Undo and a line in the log: "X now closes on 31 March, not on 12 March."

### 4. A deadline in a note is noticed only when the line starts like a task
Kind: broken      Size: S      Sure: shown in the code
Words: "“Something else” means a deadline in a note I added" / "whether it holds a task or a date"
Now: a line counts only if it begins with "need to", "must", "todo" or a doing word such as "call" (core/notes/TaskFinder.kt:10-19; core/notes/Update.kt:27-31, 58-68). "Scholarship form, deadline 15 January" or "Passport expires 4 March 2027" makes no task and no question: data/action/TaskFromNote.kt never sees the line. The AI reads only notes the rules can't place, or of 120 words and more (data/work/FileJob.kt:56). (RO-A1 makes a task of a short line typed into the box. Lines inside a note, and shared text, stay unnoticed.)
Should: a line with a day ahead and a word for an end ("deadline", "due", "by", "until", "expires", "closes", "last day", "valid till", "exam") is a task line with that day, by the table of T1.2: typed, it is added; shared, it is offered ("Your note has a date: 15 January."). A day without such a word does nothing, as now.

### 5. On the first evening I can't name an interest of my own
Kind: hard to find      Size: S      Sure: shown in the code
Words: "My notes come in, I name two or three interests, and the first digest is there the next morning."
Now: the first start and "Add something to follow" both lead to Following (app/ui/firststart/FirstStartScreen.kt:86; app/ui/today/TodayScreen.kt:143). Empty, it says "Tell me what you want to keep up with." over eight ready plans, "19 more" and one filled button, "Follow all of these" (app/ui/following/FollowingScreen.kt:59-61). Nothing there takes an interest of mine: "Follow something new" is drawn only once something is followed (:87, 109), "Add a source" only with the blocks (:65-69; of channels 7 only the mailbox is in). The box below doesn't know that it stands on Following: "solar pumps" becomes a note (core/assistant/Router.kt:46, 78-85). The filled button starts all 27 plans (app/ui/following/FollowingModel.kt:173-178), and Undo takes back only the last.
Should: on the empty page "Follow something new" is the filled button and opens the box with "follow ". "Add a source" stands beside it. "Follow all of these" is plain, one line in the log, one Undo for all. A short line typed on Following with no other sign is taken for Follow, with Note one tap away.

### 6. What I do on an opportunity's own card counts nowhere else
Kind: broken      Size: S      Sure: shown in the code
Words: "Opening a card counts as reading it." / "I can mark one as interested, in progress, done or not for me."
Now: opening it in the list only unfolds it (app/ui/opps/OpportunitiesScreen.kt:51, 75), and each mark changes the opportunity alone (data/action/OpportunityActions.kt:25-33). The finding stays NEW. So the digest shortens it as unread, then brings back one I said Interested to: "Back because it closes on Friday. You skipped it on Monday." (core/digest/Returns.kt:53-75). One marked Done stays in new digests (data/DigestGather.kt:50 leaves out only CLOSED and NOT_FOR_ME). After Not for me or Done its deadline still counts in Today's first line, through the finding (data/query/AppQueries.kt:31), so Today and the digest can disagree.
Should: opening one runs `OpenFinding`, and any mark counts as read. Done and Not for me leave new digests and the first line the same day. "You skipped it" is never said of one I marked. RO-O2 has to do this with it: once the digest shows this card, opening one there stops counting as read too. (RO-O1 and RO-O2 settle its task and its card, not this.)

### 7. An idea that becomes a project, goal or topic stays behind, and nothing leads to the new thing
Kind: broken      Size: M      Sure: shown in the code
Words: "An idea can become an interest, a goal or a project without being entered again."
Now: what is kept is a link (`MADE_FROM`: data/action/ProjectActions.kt:39, data/action/GrowthActions.kt:37; `FOR` for a topic: data/action/TopicActions.kt:72), and no screen shows it; only data/Assistant.kt:252 and, for ideas for posts, data/query/NoteQueries.kt:91 read it. The new project opens with "Nothing here yet. Add a line about where it stands." (app/ui/projects/ProjectScreen.kt:97). Its note gets there at best the next night, by the rules, and not when it is filed elsewhere (data/work/FileJob.kt:106-118; the same after RO-P2). "Started X" stands for six seconds with Undo and no way to X (app/ui/note/NoteModel.kt:256-268). From an opportunity only the title goes along: no deadline, page, needs or link (app/ui/opps/OpportunitiesModel.kt:136-137).
Should: the note goes into the new project in the same write. An opportunity is linked to the new project, or put under the new goal, and its deadline shows there. The line has "Open" beside Undo, and the note or card keeps one line, "Became Photo book", that opens it.

### 8. Opportunities stand under everything I follow
Kind: hard to find      Size: S      Sure: shown in the code
Words: "I can jump straight to an individual section." / "what I follow (opportunities included)"
Now: Following lists every topic, the suggestions, every source I picked, the newsletters, and only then Opportunities with those I'm interested in (app/ui/following/FollowingScreen.kt:60-69; app/ui/following/SourcesBlock.kt:30, 57 starts open). Areas don't fold (FollowingScreen.kt:86-94) and there is no filter. In following-full.png a row is 207 of 2,340 px, so with 80 things followed Opportunities is seven screens down. The other doors open only on some days: the digest's section (app/ui/digest/DigestModel.kt:208) and a deadline notice (app/notify/Notifier.kt:63).
Should: "Opportunities", with the ones I'm interested in, right under the question. From 15 rows on, each area is one line with its count that folds open, and "Sources you picked" starts folded.

### 9. One deadline is counted and shown twice once it has a task
Kind: broken      Size: S      Sure: shown in the code
Words: "One judge of what deserves attention now, so they never compete or repeat each other."
Now: after Interested the opportunity and its task have the same day but two ids (data/action/OpportunityActions.kt:59), and both counts unite by id (data/query/AppQueries.kt:29-34; data/DigestGather.kt:141-147): "Two deadlines this week." for one. On the day itself the digest has its card on top (core/digest/BuildDigest.kt:99-102) and "Apply for X" as due today in Your day (DigestGather.kt:165-191). The catch-up and the notices leave the opportunity out already (DigestGather.kt:215-221; app/work/DueWork.kt:121-133).
Should: an opportunity or finding whose open task has a day counts once, by its task, everywhere.

### 10. What a goal's own search finds never reaches the goal
Kind: missing      Size: M      Sure: shown in the code
Words: "A goal sits above projects. Projects, interests and opportunities can all belong to one."
Now: "Look for opportunities" on a goal makes a topic linked `FOR` it (app/ui/Screens.kt:294-301), but the goal's page reads only `UNDER` (data/query/GrowthQueries.kt:104-114), so neither the search nor a find shows there. `FOR` counts only for projects when fit and links are judged (data/work/OppChecks.kt:226-235; data/work/LinkStep.kt:47-50). What is under a goal is a bare title: no next step, deadline or state (app/ui/growth/GoalScreen.kt:118-122). "Put something under it" lists every project, topic and habit, ended ones too, with no field to search (GrowthQueries.kt:116-124; GoalScreen.kt:85-88): over 120 lines in month 3.
Should: the goal has "Looking for it: …" and under it the open finds with their deadline. A project's line says its next step, a topic's when something last came. The sheet leaves out what has ended and has a field from 15 lines on. (RO-G1 adds opportunities by hand, and taking out.)

### 11. A finished or dropped project goes on asking
Kind: weak      Size: S      Sure: shown in the code
Words: areas/projects.md:95 "Open tasks stay, out of sight." / "Nothing needs me to run it, tidy it or maintain it."
Now: ending a project stops its running timers and its watch, nothing else (data/action/ProjectState.kt:24-33, 58-69). Its dated tasks are still counted in the first line (data/query/AppQueries.kt:30), announced (app/work/DueWork.kt:113-119), in Your day (data/DigestGather.kt:166) and in Next (core/tasks/Next.kt:120-126, as areas/tasks.md:17 has it, against projects.md:95). Its habits go on ringing (app/work/AlarmPlanner.kt:99; DueWork.kt:86-91), also those of a goal I reached or let go. Its study and its search for opportunities run on. The Finish sheet mentions none of this (app/ui/projects/ProjectSheets.kt:64-70).
Should: the sheet says "2 open tasks and a habit stop with it." From then on they neither count, ring nor ask. One Undo, or opening it again, brings them back. A sleeping project's dates stay as they are.

### 12. "Link to a project" offers only projects that are awake
Kind: broken      Size: S      Sure: shown in the code
Words: "Research, or anything else the app tracks, can benefit several projects at once."
Now: the list is `state = 'ACTIVE'` (app/ui/parts/FindingDeck.kt:49-53). My projects come in all asleep, so on the first morning the sheet says "No projects yet." (app/ui/parts/FindingCard.kt:188-196). The app's own suggestions do reach sleeping ones (app/ui/projects/Suggestions.kt:121).
Should: the list RO-T1 makes for a task: awake ones first, the sleeping ones behind "Asleep", a field from 15 on. Linking doesn't wake a project.

### 13. A task made from a finding or a note loses its date and its project
Kind: broken      Size: S      Sure: shown in the code
Words: 11-decisions.md:81 "A task made in a note takes the note's project" / "A date, a project, a length … are read from the line I type"
Now: "Make it a task" passes a finding's title alone (app/ui/parts/FindingEvents.kt:34) and a note's first line alone (app/ui/note/NoteModel.kt:176). The same button in the share window does use the note's project and the day in my words (app/ui/share/ShareModel.kt:344-355).
Should: a finding hands on its deadline and the project it is linked to. A note goes the way of the share window.

### 14. Making a task of a finding, or saying Interested, teaches the app nothing
Kind: broken      Size: S      Sure: shown in the code
Words: "Using something counts most: linking it to a project, saving it, or turning it into a task."
Now: `MADE_TASK` is read in two places (core/digest/Likes.kt:19; data/work/TopicCare.kt:36) and written in none, though areas/digest.md:255 asks it of `AddTask`. Of the marks on an opportunity only Not for me leaves a signal (data/action/OpportunityActions.kt:75), so what I mark can only teach "less".
Should: a task I make from a finding, Interested and I'm on it each write `MADE_TASK`, with topic and source.

### 15. An idea for a post that I turn into a task still fades, and counts against its subject
Kind: broken      Size: S      Sure: shown in the code
Words: "I can keep an idea, mark it as used or turn it down, and the app learns from that. The rest fade away"
Now: "Make it a task" and "Make it a project" only make the task or the project (app/ui/posts/PostIdeasModel.kt:91-92). The idea stays NEW: it stays in the digest's section, fades after `posts.fadeDays` (data/work/PostsStep.kt:34-41), and then weighs against its subject, place and shape like one I let go (core/posts/PostLikes.kt:17-23, −0.4). Ticking "Write: …" doesn't mark it as used, so what it drew on may be offered again (core/posts/Allowed.kt:28-33).
Should: making a task or project of an idea keeps it, in the same write. Ticking that task marks it as used, without asking.

### 16. Things don't lead to what they belong to
Kind: weak      Size: M      Sure: shown in the code
Words: "A card looks and works the same everywhere, whether it’s a finding, an opportunity or a task."
Now: an open task doesn't say what it was made from and doesn't open its project, the chip only changes it (app/ui/tasks/TaskCard.kt:71-99; app/ui/Screens.kt:195-206 gives it no way out). An opportunity names no topic, project or task of its own (app/ui/opps/OppCard.kt:37-57; Screens.kt:334-343, 360-365). "Already found" before a dig is plain titles (app/ui/parts/FindingCard.kt:112-115; app/ui/parts/FindingDeck.kt:93-98). A lesson from another project doesn't open that project (app/ui/projects/Offers.kt:129-134).
Should: one muted line each that opens the thing: on a task "From your note of 2 June" and its project's name; on an opportunity "Found for Photo book" and its task. The titles and the project's name open too. (RO-P1, RO-N2 and RO-L1 do this for decisions, notes and the log.)

### 17. A section's line on Today says its count twice and opens the digest at its top
Kind: broken      Size: S      Sure: shown in the code
Words: "I can jump straight to an individual section." / "then one line per section with a count"
Now: the night writes the title with its count, "Markets · 9" (core/digest/BuildDigest.kt:170). The digest takes it off again (app/ui/digest/DigestModel.kt:89); Today doesn't and adds it at the end (app/ui/today/TodayModel.kt:358-359; app/ui/today/TodayScreen.kt:205): "Markets · 9   9". Each of these lines opens the whole digest at its top (TodayScreen.kt:199; app/ui/Routes.kt:22 has no section). The pictures hide it, since the test's part is called "Markets" without a count (app/app/src/test/kotlin/dev/oneapp/app/ui/today/TodayFullTest.kt:92).
Should: the name once, the count once, and the tap opens the digest at that section, unfolded.

### 18. The first start takes my notes; my list of projects has to find its own way
Kind: hard to find      Size: S      Sure: shown in the code
Words: "The projects I already have come in as a list, all asleep" / "It’s useful on the first day."
Now: the page "Bring in your notes and projects?" counts as answered as soon as I'm back, even when I picked nothing (app/ui/firststart/FirstStartModel.kt:72-77). The import page names FocusAnchor's file and the Takeout zip (app/ui/bringin/ImportScreen.kt:64-69), not that "Choose a file" also takes the projects, my profile and the radars' interests. After the notes the report has only Done, which goes back (:91-100; app/ui/Screens.kt:457-460). Later the way is in Log and status (app/ui/status/BackupRows.kt:74), or on Notes and Projects while they are empty (Screens.kt:185, 215).
Should: one line under the buttons, "Also: your projects, your profile, your interests."; "Another file" beside Done; coming back without a file leaves the page open. (upkeep 13 is in no package: somebody has to make the two real files before the install.)

### 19. "Save" and "Saved" are crossed
Kind: broken      Size: S      Sure: shown in the code
Words: "Used: I linked it, saved it or made something from it."
Now: a card says "Saved" when its finding is USED (app/ui/parts/FindingCards.kt:84). Linking sets that (data/action/ProjectLinks.kt:35-36), saving doesn't (data/action/FindingActions.kt:58-84). After Save the card still offers "Save", and a second tap says "Already saved". After a link it says "Saved", and there is no note.
Should: "Saved" once the note exists, and its tap opens the note. Saving, linking and making a task all count as used.

### 20. On the day I come back I can't get to my tasks, or to the digests I missed
Kind: hard to find      Size: S      Sure: shown in the code
Words: "After weeks away there’s one short catch-up"
Now: the catch-up takes the place of all blocks (app/ui/today/TodayScreen.kt:91-107). "All tasks" belongs to the Next block (:163-171), and older digests open only from a digest's More (app/ui/digest/DigestScreen.kt:128), which isn't there that day.
Should: under the catch-up's last line "All tasks" and "The digests you missed". (RO-U1 brings "All tasks" to the first day and to a hidden Next. It should name this day too.)

### 21. A long first line can't become a project
Kind: broken      Size: S      Sure: shown in the code
Words: "each can become another with one tap" (11-decisions.md:105)
Now: a note hands over up to 140 letters (app/ui/note/NoteModel.kt:335), a project takes 80 (data/action/ProjectActions.kt:149-154, 164): "A project name is at most 80 characters.", with no field to shorten it. The same for a long title of an opportunity (app/ui/opps/OpportunitiesModel.kt:136). Ideas for posts are cut to 60 in the middle of a word (app/ui/posts/PostIdeasModel.kt:92).
Should: cut at the last whole word that fits, everywhere, with "Rename" beside Undo.

### 22. Only a note can turn into the others
Kind: missing      Size: S      Sure: shown in the code
Words: "any of them can turn into another without being entered again"
Now: More on a topic (app/ui/topic/TopicScreen.kt:164-180) and on a goal (app/ui/growth/GoalScreen.kt:69-78) offers nothing to turn them into. A finding becomes a task and nothing else (app/ui/parts/FindingCard.kt:163-183). A project can only start an empty goal (app/ui/projects/ProjectMore.kt:158, 275, 312).
Should: one line each under More, title filled in, both linked: topic and goal "Make it a project"; topic and project "Make it a goal"; finding "Follow this subject" and "Ideas for posts" (`SuggestPosts` about it, as RO-W1 does for a project).

### 23. Where opportunities are listed, a second search can't be started
Kind: hard to find      Size: S      Sure: shown in the code
Words: "I can take an idea, a project, an interest or a goal, and have the app look for opportunities"
Now: "Look for opportunities" belongs to the empty list (app/ui/opps/OpportunitiesScreen.kt:64-74). With one opportunity there, or one search running, it is gone. Nothing on the page says which searches run (app/ui/opps/OpportunitiesModel.kt:118-123 knows only whether there are any).
Should: a last line "Look for something else", and under it the running searches, each opening its topic.

### 24. Small ones at the seams
Kind: weak      Size: S      Sure: shown in the code
Words: "“Check back” works on anything" / "Something I dismiss outright doesn’t return."
Now: a check back on a finding I dismissed, or that is gone, still stands on Today (app/ui/today/TodayModel.kt:215-225 knows no finding). A goal has no Check back (app/ui/growth/GoalScreen.kt:69-78), and RO-T1 names seven kinds without it. In the catch-up a task "closes on Friday" (core/digest/CatchUp.kt:81); its drawing says "Due on 11 January". The box takes "merge" and "tidy" for commands (core/assistant/Router.kt:49-50), and no such action exists.
Should: as the words and the drawing say; "merge" and "tidy" leave the list.

## Extensions, best first

Five of the candidates have been decided since. They stand where I would put them. The three marked **new** are mine and in no package. All eight work by plain rules, cost nothing and add no screen.

1. **Older notes for a new project or topic** (decided: RO-P2, M). First because 3,000 notes come in while every project is still asleep, and a new project is the moment they are worth something. Never moves a note before the yes, never asks twice about the same notes.
2. **New: topics from my own labels** (S)
   What: after an import the empty Following page has "From your notes" above the ready plans: up to eight labels with five notes or more, "Photography · 48", "Gold · 41". A tap opens the plan, filled in; **Follow** starts it. Later they stand in RO-S2's fold of ready plans.
   Where from: `note.tags` holds Keep's labels and FocusAnchor's tags (core/notes/AnchorReader.kt:55; data/work/Importer.kt:174). The app's own offer counts only the last 30 days (data/work/TopicCare.kt:32, 182-187), so the import never leads to one.
   Never: starts anything by itself, counts a sensitive note, shows `keep/…` or `source/…`, asks on Today.
   Why: "I name two or three interests", with "as little input as possible". They are already written on the notes.
   Open: whether the real labels name subjects. If they are only broad areas, the section stays away.
3. **Several notes at once** (decided: RO-N4, M). "Nothing is sensitive until I tag it", and 3,000 notes come in untagged at four taps each. Never shows boxes before I hold a row, never deletes without Undo. 11-decisions.md:256 still says "not now": change it with the package.
4. **New: dates still ahead in my old notes** (S-M, after entry 4)
   What: after an import, one question: "9 of your old notes have a date still ahead." A fold **See them** (the first line and the day, each opens its note), then **Remind me** / **No**. The yes sets a quiet Check back a week before each day; one Undo.
   Where: in the shape of RO-P2's question, on the report of the import, and on Today until it is answered.
   How: entry 4's rule, run once over the notes that came in. A day without a year is read from the note's own day, so "12 June" in a note of 2021 is past.
   Never: makes tasks of old notes (T1.2 keeps them out), asks note by note, asks again after No.
   Why: Keep's reminders don't come along, and RO-N3 can only say so. Nobody goes through 3,000 notes by hand for the passport and the warranty.
5. **New: "Add a line" when a project's timer stops** (S)
   What: "Stopped. 45 min on Photo book" has **Add a line** beside Undo, on the screen and on the notice. It opens the project's own sheet ("Where it stands").
   Where: data/action/TimerWork.kt:129-148 writes that line; the sheet is app/ui/projects/ProjectScreen.kt:182.
   Never: a question, a second reminder, a remark on a session without a line ("It never asks me for an update").
   Why: "The top shows where I left off", but the work happens in other tools. This is the one moment when I have the app in my hand and know it.
6. **What I already follow elsewhere** (decided: RO-S2, M). An offer, never a step of the first start: "I add them in the app, a few at a time". Never follows before the yes.
7. **A date into the phone's calendar** (decided: RO-O2, S). "My mail and calendar stay with the brief", so this puts the deadline where the brief sees it. Never reads the calendar, never keeps in step with it.
8. **"Your week" on Sundays** (decided: RO-T2, M). Last of the eight: the document names it only as a part of FocusAnchor that may be dropped, and the ideas for posts look back on the same week. If something has to go, this. Never scores, compares or says what I didn't do.

Weighed, and no:
- **"Goes with this" under a note:** the document says where old notes come back: "in a search, inside a project they belong to, or in an answer". RO-P2 makes the second true. This would be one more fold on every note.
- **One old note that fits today, in the digest:** not before RO-P2 has shown how often the rules match rightly. One wrong note each morning costs trust, and "What’s off topic, out of date or a repeat isn’t a finding, so it stays out."
- **Listening to the digest:** nobody asked for it, it needs sound with the screen off, and 11-decisions.md:256 says "not now".
- **"Look again next year" on a closed opportunity** (mine): grants and festivals do come round. RO-T1's Check back on an opportunity does it by hand; a button of its own can wait.
- **Merging two projects** (mine): rare, M, and RO-N4 moves the notes. **"I'm away until 12 January"** (mine): the app notices by itself after three days.
