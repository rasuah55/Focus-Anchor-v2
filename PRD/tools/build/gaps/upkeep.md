# upkeep: cost, privacy, platform, desktop, tight month, the three choices, settings, first day

Paths under P/app. A = app/src/main/kotlin/dev/oneapp/app, D = data/src/main/kotlin/dev/oneapp/data, C = core/src/main/kotlin/dev/oneapp/core.
Nothing was built or run.

### 1. "AI is answering." when there is no key at all
Kind: broken      Size: S      Sure: shown in the code
Words: "One place shows whether everything is running" (B3); first day with no key
Now: AiDesk.ask returns before writing any status without a key (D/AiDesk.kt:58-64). StatusModel passes aiFailing=false, aiOkAt=null (A/ui/status/StatusModel.kt:159-161). health() then says "AI is answering." and counts it good (C/status/Health.kt:71-75), so the page also says "Everything is running." No screen, first-start page or notice ever says a key is missing.
Should: with AI on and no OpenRouter key, the line reads "No AI key yet. Plain rules are doing its work." and opens "Services and keys". With a key but no answer yet, no AI line.

### 2. Five settings can't be changed on any screen
Kind: missing      Size: S      Sure: shown in the code
Words: "anything else worth tuning, is made in the app's settings and never in its code" (C1); table of areas/app.md S2.1
Now:
- today.top (read A/ui/today/TodayModel.kt:241): the "Blocks on Today" sheet has no count (A/ui/today/TodayScreen.kt:235-255).
- task.shortList, timer.countdownMinutes (read A/ui/tasks/TasksModel.kt:222, NextNow.kt:79): Where.TASKS, but no SettingRows anywhere in ui/tasks; "More" there is a group of tasks (TasksScreen.kt:81).
- catchUp.afterDays, digest.outsideShare (read D/DigestBook.kt:60, D/DigestGather.kt:228): Where.DIGEST, but "Change this digest" has only order, open, ready at, how many on top (A/ui/digest/ChangeSheet.kt).
Only the in-app AI can change them (C/assistant/ActionList.kt:60-66), which needs a key.
Should: SettingRows on Tasks, "Change this digest" and "Blocks on Today" for these; a test that every setting with a Where other than FINE is on a screen.

### 3. Four settings in "Fine tuning" change nothing that they say
Kind: broken      Size: S      Sure: shown in the code
Words: B1 to C1, settings that are tuned in the app
Now:
- feed.minutesPicked, feed.minutesMax: no reader at all. Rhythm.feedMinutes (C/research/Rhythm.kt:16) has no caller, so every source stays at everyMinutes = 360 (C/model/Rows.kt:173, C/research/Planner.kt:48).
- search.topicDaysMin, search.topicDaysMax: read only by D/action/TasteWrites.kt:57-58. The nightly rhythm calls Rhythm.next(cur.everyDays, kept, share) with the fixed 1.0 and 30.0 (D/work/LookStep.kt:132).
Should: pass the four settings to both functions and call feedMinutes after each feed check (which also makes quiet feeds be asked less, as designed).

### 4. "Have a look" about quiet sources leads nowhere
Kind: broken      Size: M      Sure: shown in the code
Words: "Three sources have been quiet for a week. Have a look." (areas/app.md S4.1); "What it can't fix goes into one short report" / "switches to another by itself, and the log says so" (B3)
Now: notice() gives part "sources" (C/status/Notice.kt, the brokenSources rule). StatusScreen maps no such part to a group (A/ui/status/StatusScreen.kt:63-65), so only the top of Log and status opens. health() has no sources line. No screen reads SourceState.BROKEN (no hit for BROKEN in app/src/main), so I can't see which source it is or stop it. The line stays for as long as the source is broken and hides the backup and desktop notices below it.
Should: a tap lists the quiet sources with "Stop" and each opens its source page; the source row says "Quiet since 14 December".

### 5. A source or spare that takes over is never logged
Kind: missing      Size: S      Sure: shown in the code
Words: "A model, an AI provider or a source will stop working at some point. The app switches to another by itself, and the log says so." (B3)
Now: models (D/AiDesk.kt:183) and search services (D/SearchStores.kt:101) log. D/work/FeedStep.kt:47-52 starts reading a spare when a source is BROKEN and writes no log line.
Should: one log line, "Reading <spare> while <source> is quiet."

### 6. The Sensitive tag and its reason are never shown
Kind: missing      Size: S      Sure: shown in the code
Words: areas/money-privacy.md C3.2: a tag "Sensitive" on tagged things, tap "Sent to AI only alone, and kept out of notifications."; "Sensitive, because Tax papers is."
Now: neither sentence exists. "Sensitive" appears only as controls: box chip, share sheet, note FilingSheet.kt:77, project edit sheet (ProjectSheets.kt:117), topic line (TopicScreen.kt:176), and the Notes filter. A note filed in a tagged project shows its switch off and nothing says it counts as sensitive; a tagged project's page shows nothing.
Should: the tag on note, project and topic pages, with the reason when it comes from a project or topic.

### 7. "Providers never to use" can't be filled, and spare models can't be replaced
Kind: broken      Size: S      Sure: shown in the code
Words: "No AI model is fixed" and "That choice ... is made in the app's settings" (C1); C3 providers
Now: a list setting is drawn as chips of the words already in it, a tap moves one later (A/ui/parts/SettingRows.kt, `default is List<*>`). ai.providersOff starts empty, so it is a label with no control. ai.spareModels can only be reordered. Neither is in AI_SETTINGS, so the box can't either.
Should: the model list gives "Use", "Keep as spare"; providers are picked from the list of those known, with a way to remove.

### 8. All tasks can't be reached on the first day, or with the Next block hidden
Kind: hard to find      Size: S      Sure: shown in the code
Words: "it still keeps my notes, projects and tasks, runs timers and reminders" (C2); S1.1 useful on the first day
Now: Route.Tasks is opened only by "All tasks" inside the Next block (and by a notification). NextBlock returns at once while there is no digest (A/ui/today/TodayScreen.kt:163-170), and hiding "Next" in "Blocks on Today" removes the line too. A task typed on day one is then seen nowhere but by searching for it.
Should: "All tasks" stands on Today on the first day once a task exists, and stays when Next is hidden.

### 9. Nothing teaches what a key is for or how to get one
Kind: weak      Size: M      Sure: shown in the code
Words: "The keys for these services are typed into the app once." (C3); day one with no key
Now: keys are three taps deep (Today's first line arrow, "Settings", "Services and keys") and nothing points there. The addresses are plain text, not links (A/ui/money/KeysScreen.kt:53). OpenRouter's words don't say that credit has to be bought first. The GitHub copy key needs "Contents: read and write" on one repository and no expiry (the default is 30 days); none of that is said. "Mail address", "Mail password", "Desktop passphrase" have no words at all (A/ui/money/KeysModel.kt:73-75).
Should: a short "Without keys" block at the top of the page: "Everything works without keys. An AI key gives plainer cards a voice; a search key finds more." Links that open; three or four numbered steps per key as in MailSetupSheet; one line under each of the three bare fields.

### 10. Setting up the desktop copy has no guidance and no feedback
Kind: weak      Size: M      Sure: shown in the code
Words: "The app shows when the desktop last got a copy, and says so when that was too long ago." (N2)
Now: a switch and a repository field (A/ui/status/DesktopRows.kt). "Send now" is just absent until switch, repository, GitHub key and passphrase are all there, with nothing saying which is missing (keys live in another group). Nothing says to make a private repository with a README, or to install the desktop program. If the desktop never confirms a first copy there is no health line and no notice (C/status/Health.kt:63-69, Notice.kt), and the group never shows a last-copy time.
Should: under the switch, "Still needed: the passphrase." and the like; after sending, "No desktop copy yet."; a few steps as in the mailbox sheet.

### 11. "Look now" shows no progress and no result
Kind: missing      Size: S      Sure: shown in the code
Words: areas/research.md: "Looking now. You can leave.", then "Found 3 new things about gold.", "Nothing new about gold.", "Couldn't look just now. I'll try again tonight."
Now: CheckNow only logs "Looking for news about everything I follow" (D/action/ResearchActions.kt:71-78); none of the four sentences exists. On day one the button stays as it was after the 6-second line, so it looks as if nothing happened.
Should: the button gives way to "Looking now. You can leave.", then the result.

### 12. The tight-month line names only digs
Kind: weak      Size: S      Sure: shown in the code
Words: "The app says once that money is running low and what it'll do less of." (A tight month)
Now: CAREFUL and TIGHT share "Money is running low this month. Digs are off until the 1st." (C/status/Notice.kt). At TIGHT, paid searches, long reading, study questions and post ideas also stop and only 5 cards are written by AI (D/SearchStores.kt:76, D/LongReader.kt:86, D/work/CardStep.kt:96, D/work/StudyStep.kt:72).
Should: at TIGHT: "Money is tight. Paid searches and long reading are off until the 1st." and a line on "AI and money" listing what is off now.

### 13. The files for "which projects are there on the first day" aren't in the project folder
Kind: missing      Size: M      Sure: likely (they may be kept elsewhere)
Words: Handover: "The ones listed in Notion and on GitHub, all asleep, without their old task lists."; "File one: the list of my projects... File two: the radars' interests, my profile and the opportunities still open"
Now: the app can bring both in (C/sync/OneFiles.kt, D/action/BringIn.kt). Only invented ones are present (core/src/main/resources/made/). Without the real ones the install starts with no projects and no profile.
Should: whoever can open the owner's Notion makes the two files before the install, outside the repository; the first-start "notes" page takes them.

## The first start, from an empty phone to the first digest (no key, no mailbox)

1. Seven pages (A/ui/firststart): what it is (Start, or "I have a copy"), notifications, background, the maker's page (Samsung), backup folder, bring in a file, "Pick two or three things to follow". All but the first can be skipped. No key is mentioned.
2. Following: "Tell me what you want to keep up with.", 8 ready plans, "19 more", "Follow all of these". My own topic goes through the box ("follow ..."). Sources and newsletters blocks are not there yet (known).
3. Today: "Your first digest will be here tomorrow morning.", "Add something to follow", then "Look now" once a topic is on. No Next, no "All tasks" (item 8). "Look now" gives little sign (item 11).
4. Day one works without keys: notes, tasks, timers, reminders, search, questions answered by passages, free sources.
5. Next morning the digest comes with cards by rules. Nothing ever says what a key would add (items 1, 9).

## The settings

All others in Settings.kt have a reader, a row (its own screen, a Log and status group, or Fine tuning) and take effect; alarms are planned again after a change. Exceptions are items 2, 3 and 7. today.blocks is reached only by holding a heading (as designed).

## Not looked at
Desktop program code (inbox, tray, restore zip) beyond the plan; DesktopSync/Send step by step (clearing after a month); backup and restore contents; B2's four carried parts; KeyTest answers; no screen pictures beyond Following empty.
