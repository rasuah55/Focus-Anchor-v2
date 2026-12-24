# Hints for the packages that are still open

What earlier teams learned and the sheets don't say. Put the lines of a package into the prompt of the team that builds it, and delete them here once it is in `main`.

## For every package

- Haiku's tests are blind in four places: it runs twice, it is undone and done again, it stops halfway, money at exactly the limit.
- `:data` tests need `@Config(sdk = [35])`. The database in memory makes reads wait for writes; to force a race when leaving a screen, hold `store.quiet` open.
- Every screen pads its own sides with `Look.space.side`; the shell adds none. Look at the picture at 200% too.
- Nothing runs while `OneApp.updateFailed`: no share screen, receiver or worker.
- A sensitive note, topic or project never travels with others. Whoever calls `ProjectWatch` or `LongReader` checks `Sensitivity` first.

## Research and the night

- **R15** digs for topics with `Depth.DIG`.
- **R16** brings the handler of `LookUpOnce`: then the small window of sharing gets its chip **Look into it** (K1.2 in `areas/comforts.md`), if K2 is in and left it out.
- **R17** registers the night with T3's alarms: `graph.alarmCalls.on(Moment.NIGHT) { }` and `afterRestart("night") { }`.
- **R17** calls `SearchDesk.newRun()` at the start of every run (nobody does yet, so a service that failed once stays off until the app restarts), puts `TidyStep` before `lookAgain`, and starts a missed night. The night's alarm is registered through `AlarmCalls` of PK-T3.
- `Feeds` already shares `Night.lock`; no second lock. `plan.everyDays` stays empty unless I asked for a rhythm.

## Topics

- **TP7**: at most one pause a week by the app; it logs its reason. The five-signal minimum is checked by whoever calls `LikesRules`.
- **TP11**: "Nothing new happened while it was paused." stands only on the topic's page.
- **TP10, TP12**: the list of sources and the newsletter blocks of PK-CH11 and CH12 are parts without a place yet. `Open(id)` goes to `Route.SourceOf`, **Add** opens the sheet.

## Digest and Today

- **D13**: the chip row is one row that scrolls sideways. Today's digest cards stay plain until D13 builds a `FindingCardState`.
- **T12** replaces `notifier.ringing` in `work/DueWork.kt` (T3).
- **AP17** words several questions about sleep as one ("3 projects have been quiet. Put them to sleep?").
- **AP17** places the Next card (Today has only its empty slot) and the timers on Today, groups its questions, and shows suggested links. With **TP12** it also places `Sources()`, `Newsletters()` and `SignUp()` of CH11 and CH12; "Whole issue" opens `Route.OneThing(PAGE, id)` with `id = Ids.from("page|mail|<id>")` for the item `mail:<id>`; the button isn't wired yet.

## Notes, copies and bringing in

- **N13** overrides `AppGraph.backupFolder`; `Folder.file` replaces a file, `rename` stays in one folder.
- **AP16** handles `Unknown` and `Newer` before it calls `bringIn`; `Brought.line` is null when nothing was new.
- **N20**: `Importer(store, status, keepPhoto)`; `keepPhoto` wraps `PhotoFiles.keep` and turns `CantDo` into null. First `run(withProjects = false)`; ask about projects only if `Report.projects + tasks > 0`, and only after my yes run it again with `true`.
- The same feed written in two ways can still make two sources.

## Projects

- **P17** (writes `ProjectTop.kt`): a line cut at 110 characters should open on a tap; it doesn't yet. **P18** places `NextCard` with its timer and `TimeSection`; until then a project's time is plain lines with **Add time**.
- The use of a filter is the status row `filter:<key>` (lowercase) with the days in `detail`, as in `Filters.kt`.

## The box, the log, and what the app does alone

- **A8** puts the box into the empty `box` slot of `MainActivity`, with `trail.here.thing()`, and shows the fields of `Shown` (`findMore`, `known`, `alsoYours` came with A6).
- What the app does alone at night (**P14** sleep, **TP7** pause) reads `alone.sleepProjects` and `alone.pauseTopics`, doesn't repeat what I undid, and asks first after I undid the same kind twice (A7). An `EditTopic` by the app counts too.
- **A8** adds `Assistant` (A5) to `AppGraph`. **Save as a note** runs `AddNote` directly: `submit(chosenKind = NOTE)` would remember the wording as a correction.
- Read the action of a log entry with `actionOrNull()`: it is gone once the thing was erased for good.
- The price of digging deeper (S3.2) isn't shown anywhere yet; it comes with the dig (**R15**, **D14**).

- Left open by the team of **M6** and **A9** (both are in): "Type it again" for a key that can't be read; `KeyTest.freeUsedUp` has no caller; in the log, entries of `AI_CHECK` have no **Delete**, "Pick a day" and "Show less" on `TASTE` are missing, and the diary stops at 50 lines; U1.1 (1 and 3) and U1.2 (2) have no test. **AP18** places the parts for money, keys and the log.

## Desktop

- **DK3**: the functions in `Mail.kt` are top-level (`parts`, `MailIn`, `deskMail`, `keyOf`). `StatusBook.ok` can't set `lastOkAt`: use `db.status()`. Lines of the rows as in `BackupJob.lines()`. The graph has a section "desktop".
- **DK3 to DK6** use what DK7 and DK9 brought: `Inbox(dir, AppClock)` with `ready()`, then `sent(sha)` once the phone's `data/note.jsonl` has `Ids.from("desk|$sha")`; a first look never takes anything, so **Check now** looks twice, 10 seconds apart; `unusable()` feeds the tray. `WindowsDesk()`, `SettingsFile(File(APPDATA, "One/desktop.json"), desk)`, `Saver(file, desk) { repo, token -> GitHubBox(http, repo, token) }`, `SettingsWindow(saver, loaded).show()`. `load()`: null means the first start, an `IOException` means show the window with `null`. After saving, read the settings again. `desk.open(folder)`. Not yet seen by anyone: the window on a screen, the real sign-in shortcut, signing out and in.
- Tests use `FakeNet`, not a second web server. GitHub's "immutable" releases are known by that word in its answer, which is a guess until tried for real. The pause of one second counts per host.

## Opportunities

- Still missing on screen, for **O10**'s team: **More** on the open card (`OppCard.kt`) with **Make it a project**, **Make it a goal** and **Follow this** (O1.2), and **Look for opportunities** on the empty list, with the plan sheet for it (`huntNow` in `AppGraph` was an empty stub before O9; `CheckNow` needs its handler).
- O9 is in: gaps through `OppSources` and `OppReaders.complaints`; the look-up in the App Store isn't written. `Deadline.words` is the line on screen. Closing something undated after 45 days isn't built yet.
- **O10** judges the conditions again when my profile changes, and makes the suggestions for the profile. `ProfileHints` (O1) has no caller yet; `SetProfile` finds its row by the key. A free opportunity has `cost = null` and leaves "cost" out of `unknown`; O9 keeps pay and cost in their own currency, the rupees come here.

## Posts

- **PO4** is in: opportunities are left out of the material for posts, and a sensitive opportunity topic sends none of its words.
- **PO6** plugs `maker(about, by)` into `PostActions` in `AppGraph`; the maker writes the rows and the log. The handler returns no log id for suggestions yet, so its answer has no Undo: let the maker return one. Until then asking for ideas answers "Nothing new worth posting about this week." `Likes` here is `posts.Likes(subjects, places, shapes)`, not the digest's.
- **PO7** brings `PostGuard` and the fading (A1.3, check 2). `SuggestPosts` seeds the usual places through `seedPlaces(store)`; the night's step calls the maker directly, so it has to seed them too.

## Goals, habits and study

- `GrowthQueries.today(now, zone)` is fixed at `now`: collect it again when time moves on. `habits(since)` wants today minus 34 days. Each question carries its source (`fromKind`, `fromId`, `fromTitle`, `fromAt`) for "From your note of …".
- **G8** sorts the due habits by strength itself.
- **G9** needs a flow that lists the study subjects. There is none yet, so it may add one to `GrowthQueries`, though its sheet doesn't name that file.

## Small comforts

- The area is `areas/comforts.md` (K1 to K7), asked for on 24 December. K1, K2, K3 write the same files: one builder, in this order. **K4** touches `Notifier.kt`, like **T12** and **T13**: merge `main` first. The habit's notice has no caller before **G8** or **AP17**.
- **A8** (the box): the shortcut **Find** (K3) opens it with the keyboard; until then it opens Notes with its search.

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
- Not looked at by any audit: whether `DigestBook` pays twice when a digest is built again; the screens of Filters; `TasteWrites`; `RepoStep`; changes of the database's shape.

## Last fine tuning, and checks with the real thing

- **AP18** shows shares in fine tuning as 40%, not 0.4. "How it's going" in Log and status is worked out again only when a status or a setting changes.
- Try live in stage 8: Tavily's request, Brave without a date filter, the form of Bing's links, a real mailbox, files from a real Google Takeout and FocusAnchor, the notification's icon, **Take a photo** on the phone, `aapt2` and signing with a real key.
