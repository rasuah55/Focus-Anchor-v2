# Hints for the packages that are still open

What earlier teams learned and the sheets don't say. Put the lines of a package into the prompt of the team that builds it, and delete them here once it is in `main`.

## For every package

- Haiku's tests are blind in four places: it runs twice, it is undone and done again, it stops halfway, money at exactly the limit.
- `:data` tests need `@Config(sdk = [35])`. The database in memory makes reads wait for writes; to force a race when leaving a screen, hold `store.quiet` open.
- Every screen pads its own sides with `Look.space.side`; the shell adds none. Look at the picture at 200% too.
- Nothing runs while `OneApp.updateFailed`: no share screen, receiver or worker.
- A sensitive note, topic or project never travels with others. Whoever calls `ProjectWatch` or `LongReader` checks `Sensitivity` first.

## Research and the night

- R14, R15, R16, R17 and R21 are in. `ResearchStarter` does nothing until **R18**, so what I ask to be dug or looked up again waits for it too. No screen calls `cardTap` yet, and "Already found" isn't shown before a dig (**D14**, **AP17**). A dig's account counts as the AI's only when one of its quotes checks out.
- `Feeds` shares `Night.lock`; no second lock. The night uses the `AlarmReceiver` of T3. `plan.everyDays` stays empty unless I asked for a rhythm.
- `LookUpOnce` has its handler (R16): the small window of sharing can have its chip **Look into it** (K1.2).

## Topics

- TP7, TP10 and Q4 are in. **TP12**: Following shows topics as cards, the drawing has lines; "Follow something new" and the sources are missing there. The projects should call `graph.topicCare.offerWatch` (**P13**). Whether the questions about pausing have their buttons on Today, nobody has checked (**AP17**).
- **TP11**: "Nothing new happened while it was paused." stands only on the topic's page.
- **TP10, TP12**: the list of sources and the newsletter blocks of PK-CH11 and CH12 are parts without a place yet. `Open(id)` goes to `Route.SourceOf`, **Add** opens the sheet.

## Digest and Today

- D13 and D15 are in. **D14**: `findingCard(graph, f, online)` in `ui/parts/FindingCards.kt`; `FindingDeck` and `DeckCard` in `ui/parts/FindingDeck.kt`; `DigestModel(graph, day)` draws older days already; `Route.Digests` is still `Later()`; `FindingsModel.setFilter` shows how the use of a filter is counted; Today has a `CatchUp` of its own, which **AP17** replaces with D14's `CatchUpView`. In tests `store.quiet` can't change projects or links, and `connected` has to be overridden. "Search in digests" waits for the box (**A8**). Nothing stores "Sponsored" yet.
- **T12** has a draft in `work/tmp/t12/` (files and `apply.py`, run from a copy's root); its ringing tests passed, `assembleDebug` never ran. K4's `notify/NoticeReceiver.kt` has `Press`, `Tap`, `noticeButton` and `tapped()`; a tap's tag must not be empty. Keep `Notifier.ringing` (`NotifierTest` calls it). `DueWork.ring` runs `StopTimer` by the app right after ringing (`RANG`); only `DONE` means I stopped it.
- **AP17** words several questions about sleep as one ("3 projects have been quiet. Put them to sleep?").
- **AP17** places the Next card (Today has only its empty slot) and the timers on Today, groups its questions, and shows suggested links. With **TP12** it also places `Sources()`, `Newsletters()` and `SignUp()` of CH11 and CH12; "Whole issue" opens `Route.OneThing(PAGE, id)` with `id = Ids.from("page|mail|<id>")` for the item `mail:<id>`; the button isn't wired yet.

## Notes, copies and bringing in

- N13 and N14 are in. **N15**: `graph.restore.look(copy, null)` gives `Restore.Found` (`madeAt`, `notes`, `photos`), then `holdsSomething()` (ask only if true) and `apply(found)`, which returns what is missing, as text; a refusal is `CantDo` with the sentence to show. A folder: `BackupFolder(context, uri)`. A zip: copy it to the cache, then `ZipIn(file)`, which throws `IOException` on a broken one ("damaged"), and keep it open until `apply` ends. `apply` runs inside `graph.night.lock.withLock`, and empties `status`, so the first start shows again. A draft that was never compiled: `work/tmp/n14/` (`RestoreModel.kt`, `RestoreScreen.kt`, `RestoreScreenTest.kt`, `apply15.py`; `Found` is now `Restore.Found`).
- **N15** also closes two gaps of N14: small jobs (page text, filing) that run during a restore could write an old row into the new data: stop them first. And after a kill in the middle everything is old or everything is new, but nothing says which: say it.
- **AP16** handles `Unknown` and `Newer` before it calls `bringIn`; `Brought.line` is null when nothing was new.
- **N20**: `Importer(store, status, keepPhoto)`; `keepPhoto` wraps `PhotoFiles.keep` and turns `CantDo` into null. First `run(withProjects = false)`; ask about projects only if `Report.projects + tasks > 0`, and only after my yes run it again with `true`.
- The same feed written in two ways can still make two sources.

## Projects

- P13 and P16 are in. **P17** has a draft on the branch `pk-p17-draft` (`BackSummary` with its test, `Summary.whole` in `Return.kt`, `ProjectModel`, `ProjectTop`, `AppGraph.backSummary`; 106 of its tests passed, nobody has read it): start the copy on that branch, merge `main` first (its P16 parts are there already), read it against the sheet, put it in. Traps: waking a project changes `updatedAt`; `Facts.numbers` misses "450 rupees"; a sensitive note also reaches `nextStep` and the decisions; the last lambda of `ProjectScreen` is `on`. A line cut at 110 characters should open on a tap.
- **P18** places `NextCard` with its timer and `TimeSection`; until then a project's time is plain lines with **Add time**. **AP17** places `SuggestionGroups` on Today; `LinkSheet` is in `FindingCard.kt`.
- **DK11**: the outside check (P2.2) also asks for my repository as "owner/name", but a result there has only that as its title, so none of the words that make it count ever appears. DK11 reads the repository itself: take that question out of `OutsideRun` when DK11 answers it.
- The use of a filter is the status row `filter:<key>` (lowercase) with the days in `detail`, as in `Filters.kt`.

## The box, the log, and what the app does alone

- **A8** puts the box into the empty `box` slot of `MainActivity`, with `trail.here.thing()`, and shows the fields of `Shown` (`findMore`, `known`, `alsoYours` came with A6).
- What the app does alone at night (**P14** sleep, **TP7** pause) reads `alone.sleepProjects` and `alone.pauseTopics`, doesn't repeat what I undid, and asks first after I undid the same kind twice (A7). An `EditTopic` by the app counts too.
- **A8** adds `Assistant` (A5) to `AppGraph`. **Save as a note** runs `AddNote` directly: `submit(chosenKind = NOTE)` would remember the wording as a correction.
- Read the action of a log entry with `actionOrNull()`: it is gone once the thing was erased for good.
- The price of digging deeper (S3.2) isn't shown anywhere yet; it comes with the dig (**R15**, **D14**).

- Left open by the team of **M6** and **A9** (both are in): "Type it again" for a key that can't be read; `KeyTest.freeUsedUp` has no caller; in the log, entries of `AI_CHECK` have no **Delete**, "Pick a day" and "Show less" on `TASTE` are missing, and the diary stops at 50 lines; U1.1 (1 and 3) and U1.2 (2) have no test. **AP18** places the parts for money, keys and the log.

## Desktop

- DK3, DK6 and DK8 are in. Nothing calls `DesktopSync` before **DK4**. **DK10** shows "Use the new phone" (`Poll.once(useNewPhone = true)`). To check in DK4 or DK10: `GitHubBox.list()` deletes half-uploaded files, which could be the other side's upload that is still running. `Mail.kt` has top-level functions; `StatusBook.ok` can't set `lastOkAt`: use `db.status()`.
- **DK4, DK5, DK10** use what DK7 and DK9 brought: `Inbox(dir, AppClock)` with `ready()`, then `sent(sha)` once the phone's `data/note.jsonl` has `Ids.from("desk|$sha")`; a first look never takes anything, so **Check now** looks twice, 10 seconds apart; `unusable()` feeds the tray. `WindowsDesk()`, `SettingsFile(File(APPDATA, "One/desktop.json"), desk)`, `Saver(file, desk) { repo, token -> GitHubBox(http, repo, token) }`, `SettingsWindow(saver, loaded).show()`. `load()`: null means the first start, an `IOException` means show the window with `null`. After saving, read the settings again. `desk.open(folder)`. Not yet seen by anyone: the window on a screen, the real sign-in shortcut, signing out and in.
- Tests use `FakeNet`, not a second web server. GitHub's "immutable" releases are known by that word in its answer, which is a guess until tried for real. The pause of one second counts per host.

## Opportunities

- Still missing on screen, for the next team that opens these files: **More** on the open card (`OppCard.kt`) with **Make it a project**, **Make it a goal** and **Follow this** (O1.2), and **Look for opportunities** on the empty list, with the plan sheet for it (`huntNow` in `AppGraph` was an empty stub before O9; `CheckNow` needs its handler).
- O9 is in: gaps through `OppSources` and `OppReaders.complaints`; the look-up in the App Store isn't written. `Deadline.words` is the line on screen.
- O10 is in: it judges again when my profile changes (`OneApp`), and closes what has no date after 45 days.

## Posts

- PO8 and PO9 are in. **N21** places `PostIdeasList(state, on)` with `PostIdeasModel(graph)`; it has no scrolling and no side padding of its own, shows its own line with Undo, and lists only open ideas; `PostEvent.Open` goes on with `routeTo`. "Used it" on an idea I kept (A1.3) is on its card at `OneThing(POST_IDEA)`: nobody has checked that the kept note leads there (**N21**).
- **PO4** is in: opportunities are left out of the material for posts, and a sensitive opportunity topic sends none of its words.
- **PO7** brings `PostGuard` and the fading (A1.3, check 2), `ideasPart`, and what starts PO6's maker on the morning after a project or something I shipped is finished. `SuggestPosts` seeds the usual places through `seedPlaces(store)`; the night's step calls the maker directly, so it has to seed them too.

## Goals, habits and study

- G7, G8 and G9 are in. `GrowthQueries.today(now, zone)` is fixed at `now`: collect it again when time moves on. **AP17** places today's habits and study on Today, **P18** the **New goal** and **New habit** under **More**. Putting something under a goal doesn't offer opportunities yet.

## Small comforts

- All of `areas/comforts.md` (K1 to K7) is in `main` since the evening of 24 December, and nobody has tried it on a real phone yet: the entry over selected text, the tile, **Add it**, the shortcuts, the widget on a home screen.
- The widget's "Add a note" looks like a heading: give it the rounded bar that the app's own box has, and set its tick boxes flush with the text (`res/layout/day_widget.xml`).
- A screen that opens again after Android closed the app stands at its old place only if its list doesn't draw empty first (K7 put that right on Projects, Notes, Today, Tasks and a note; nobody has looked at the others).
- **A8** (the box): the shortcut **Find** (K3) opens it with the keyboard; until then it opens Notes with its search field ("Find a note"), through the `BoxScreen` line in `Screens.kt`, which A8 replaces.

## Small faults that are known and still open

Found by the audits. Each belongs to the next team that touches the file; nobody has begun them.

- `Books.kt` (`inShort`) keeps the message of a failure in `run` and `status`, which go into the backup: keep only the kind of the failure (`BooksTest` line 51 expects the message).
- `TopicActions`: after 8 seconds the app goes on without the AI, but the call itself runs on. Stopping it in `Http` also needs `AiDesk` to book what it cost.
- `AppQueries`, `DUE` on Today counts findings that I reported as wrong.
- "Showing more: you opened 0 of 5" can appear (`LikesStep`), and "You skipped it on …" for a digest I never opened.
- `Fact.source` counts from 1 in `CardRules` and `LongReader`, from 0 in `AfterLook` and in the contract.
- `Judge` drops items of feeds that belong to no topic. The starter lists have none, so nothing is lost yet.
- A page that was rested can keep its words in its search entry after I erase it.
- `FeedReader` leaves `FeedItem.site` empty for the `<source>` of an RSS item.
- A text of more than about 2 MB in one row can't be read back on Android (`SQLiteBlobTooBigException`), so such a note would break its screen and the backup. Nothing stops one from being saved or brought in: cut it into several notes when it is saved, with nothing lost.
- `ShareModel.kt` has grown well past 300 lines with K1 to K3.
- Not looked at by any audit: whether `DigestBook` pays twice when a digest is built again; the screens of Filters; `TasteWrites`; `RepoStep`; changes of the database's shape.

## Last fine tuning, and checks with the real thing

- **AP18** shows shares in fine tuning as 40%, not 0.4. "How it's going" in Log and status is worked out again only when a status or a setting changes.
- Try live in stage 8: Tavily's request, Brave without a date filter, the form of Bing's links, a real mailbox, files from a real Google Takeout and FocusAnchor, the notification's icon, **Take a photo** on the phone, `aapt2` and signing with a real key.
