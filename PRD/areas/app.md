# The app itself

The frame around everything, from first start to upkeep.

**How it fits together.** `:app`: `ui/Routes.kt`, `Shell.kt`, `Screens.kt`, `ui/{today,status,finetuning,firststart,bringin}`, `phone/`. `:core`: `status/` (`notice`, `shownParts`, `health`, `going`), `report/`, `sync/OneFiles.kt`. `:data`: `query/AppQueries.kt`, `Faults.kt`, `action/BringIn.kt`.

## Requirements

### S1.1 · Is useful on the first day
Must · covers S1-04
**What happens.** Install, B1.2 (notes, a few interests). First digest next morning at `digest.readyAt`; **Look now** gives a small one within 30 minutes.
**What I see.** Today: "Your first digest will be here tomorrow morning.", **Add something to follow**, and **Look now** once a topic is active. That sentence is Today's first line, with the arrow to Log and status. **All tasks** stands under it as soon as there is a task.
**Limits.** No keys asked in first start.
**Without AI.** Cards by rules.
**Without internet or money.** **Look now** reads "Needs a connection" offline.
**Log and undo.** Each topic started is logged.
**Costs.** Free sources are enough.
**It passes when**
1. empty database: the sentence and one button, **Add something to follow**;
2. one active topic, no digest: **Look now** runs `CheckNow()` once;
3. a task and no digest: **All tasks** shows.

**For the builder.** `CheckNow` (research area) ends with `BuildDigest(today)` when no digest exists.

### S1.3 · Keeps parts I don't use out of sight
Should · covers S1-01
**What happens.** A part shows only after something of mine makes it: a goal, habit, study subject, post idea (from my notes or work), or opportunity (or opportunity topic).
**What I see.** No heading, chip or setting for a hidden part.
**Limits.** Deleting the last hides it. The box can make the first.
**Without AI.** Same.
**Without internet or money.** Same.
**Log and undo.** Nothing.
**Costs.** Nothing.
**It passes when**
1. all counts 0: empty set;
2. only goals 1: `{GOALS}`.

**For the builder.** `status/Parts.kt`: `enum class Part { GOALS, HABITS, STUDY, POSTS, OPPORTUNITIES }`, `fun shownParts(goals: Int, habits: Int, subjects: Int, ideas: Int, opportunities: Int): Set<Part>`, counting rows not binned.

### S1.4 · Needs no upkeep, asks one thing at a time
Must · covers S1-01, S1-02, S1-03, S1-05, S1-07, S1-08
**What happens.** A test holds screens to: 1 filled button at most with cards closed; 1 `Question` at most; fixed sentences of 15 words or fewer, without the words `07-screens.md` bans; routes 3 layers deep at most; nothing asks me to run, tidy or update.
**What I see.** One minute's worth on top; the rest folded.
**Limits.** `ask.shown` questions wait at once; they fade after `ask.fadeDays`, held ones don't. A `Question` has three buttons only for `SLIPPING_TASK`.
**Without AI.** Same.
**Without internet or money.** Same.
**Log and undo.** Nothing.
**Costs.** Nothing.
**It passes when**
1. two `Question`s on a screen fail;
2. every `Route.layer` is 1, 2 or 3.

**For the builder.** Test file `ScreenRules.kt`: `fun ComposeContentTestRule.checkRules()`; test tags `filled` and `question`. Every screen test calls it.

### S2.1 · Three layers, settings on the thing itself
Must · covers S2-01, S2-02, S2-03, S2-04, S2-06
**What happens.** Map: `07-screens.md`. A leading dot repeats the prefix before it.

| Screen | Settings |
| --- | --- |
| hold a Today block | `today.blocks`, `today.top` |
| Digest, **More** | `digest.readyAt`, `.sectionOrder`, `.sectionsOpen`, `.top`, `.outsideShare`, `catchUp.afterDays` |
| Projects, **More** | `project.sleepDays` |
| Tasks, **More** | `task.shortList`, `timer.countdownMinutes` |
| Following, **More** | `search.digsPerDay`, `trust.highlight` |
| Post ideas, **More** | `posts.open`, `posts.subjectDays` |
| Study, **More** | `study.retention` |

Log and status groups: "Digest and notifications" (`notify.deadlines`, `.digest`, `.bigNews`, `.timers`, `quiet.from`, `.until`); "What it may do alone" (`alone.*`); "AI and money" (`money.monthLimitInr`, `.askAboveInr`, `ai.on`, `.model`, `.spareModels`, `.providersOff`); "Backup and desktop" (`backup.folder`, `desktop.on`, `.repo`, `sync.wifiOnly`); "Keys for AI and search" (`search.services`, keys); "Phone" (B1.2). "Fine tuning": every `Where.FINE` one, in `Settings.all` order.

**What I see.** A row: `label`, value, **Back to normal** if changed. A switch, minus and plus, time picker, text field or movable chips, by type; `alone.*` chips "Alone", "Ask first", "Off" (`alone`, `ask`, `off`); `alone.rhythm` and `alone.fileNotes` have only "Alone" and "Off". Back goes one layer up, closing a card first. Every setting that isn't "Fine tuning" can be changed on a screen. A list of known things is ticked, such as "Providers never to use".
**Limits.** Never outside `range`.
**Without AI.** Same.
**Without internet or money.** All work.
**Log and undo.** "Changed: When the digest is ready".
**Costs.** Nothing.
**It passes when**
1. saving 07:30 for `digest.readyAt` stores `"07:30"` with quotes;
2. **Back to normal** on `digest.top` at 8 gives 5;
3. a test goes through all settings and fails when one has no control.

**For the builder.** `ui/parts/SettingRows.kt`: `fun SettingRows(items: List<SettingItem>, on: (Action.ChangeSetting) -> Unit)`, `class SettingItem(val setting: Setting<*>, val value: Any)`. The stored value is always `setting.write(v)`, never `toString()`. Area screens reuse it.

### S4.1 · Opens on where things stand
Must · covers S4-01, S4-02, S4-03, S4-04, S4-05, S1-06
**What happens.** Database only. First line: `standing()` (`05-rules.md`, 10) from what is there now, not the digest's copy; then `notice()`. Blocks, ordered and hidden by `today.blocks`:
- `next`: a running or paused COUNTDOWN or WORK timer, else the task of `areas/tasks.md`; above it a newsletter to confirm (below a timer).
- Under Next, muted, **All tasks** (opens `Tasks`).
- `digest`: newest `DAILY`: first `today.top` entries of part `top`, a `Line` per other part (entries plus `groupIds`), "Open the digest".
- `resume`: the `ACTIVE` or `ASLEEP` project with highest `lastWorkAt`, not the Next one's.
- `habits`, "Habits and study": habits due and "3 study questions", once used. A stored order without it has it at the end; hidden, it is kept as `-habits`.

The box stays below (`areas/assistant.md`).

A digest or catch-up is opened when its screen was open, a card or section of it was tapped on Today, or Today showed it for 5 seconds; each calls `DigestOpens.opened(id)`. Away: none opened for `catchUp.afterDays`.

First day: S1.1. Normal or busy: all blocks. Digest older than today: keep it, add "Today's will be ready in a few minutes." No entries: "A quiet day. Nothing new worth your time.", other blocks stay. Newest is `CATCH_UP`: instead of blocks, "Welcome back. Here's what mattered.", its parts, "That's all. Today's digest will be here tomorrow morning."

**What I see.** The first line with a muted arrow at its end (it opens Log and status). A question, if one waits, stands above Next (buttons: S1.5), and then **Start** isn't filled; under a running timer, without a filled button. **Start**, **Something else**, **Pause**, **Stop**; the timer as in tasks H4.1; "Pick up again", name, "Left off: …" (newest note's first line), "Next: …" (`nextStep`); empty lines left out. Sheet "Blocks on Today": **Up**, **Down**. **All tasks** stays when "Next" is hidden.
`notice()` is the only maker of Today's line. The first that holds:
- money `NONE`: "This month's money is used up. The digest keeps coming, in plainer words."
- money `CAREFUL`: "Money is running low this month. Digs are off until the 1st." At `TIGHT`: "Money is running low this month. Digs, paid searches and long reading are off until the 1st."
- the first day a month starts after money was used up or low, level `NORMAL` again: "There's money again."
- offline 12 hours: "No internet. New results will come once you're connected."
- AI on and failing 24 hours: "AI isn't answering. Plain rules are doing its work."
- sources `BROKEN`: "Three sources have been quiet for a week. Have a look." ("One source has been…"; digits over ten); else no search for 7 days: "Searching hasn't worked for a week. Have a look."
- a folder picked once, no backup for 48 hours: "No backup since Monday."
- desktop on, a first copy made, none for `desktop.lateDays`: "No copy on your desktop for 4 days."

**Limits.** One notice; a money line on one day per month and level.
**Without AI.** Same.
**Without internet or money.** Same.
**Log and undo.** Block changes are `ChangeSetting`.
**Costs.** Nothing.
**It passes when**
1. 5 entries in `top`, `today.top` 3: 3 cards;
2. money `NONE` and offline 20 hours: only the money line;
3. backup 49 hours old with a folder picked: "No backup since …"; never picked: no line;
4. `NONE` in December, `NORMAL` on 1 January: "There's money again.";
5. "Next" hidden and one task: **All tasks** shows;
6. **Blocks on Today** has "Habits and study" as a fourth block, to move and hide.

**For the builder.** `Notice.kt`: `fun notice(f: NoticeFacts, now: Long): Notice?`, `class Notice(val text: String, val part: String, val said: String?)`; facts: what the lines above need. `said` goes to status `money:said`: month, level, the day shown (`2026-12:NONE:2026-12-22`).

### S5.1 · Calm, readable, one-handed
Must · covers S5-01, S5-02, S5-03, S5-04, S5-05, S5-06, S5-07, S2-05
**What happens.** "Look" and "Words" of `07-screens.md`, through `Look` only.
**What I see.** One card everywhere, opening in place.
**Limits.** No points or streaks, ever. Red only for a deadline within 3 days.
**Without AI.** Same.
**Without internet or money.** Same.
**Log and undo.** Nothing.
**Costs.** Nothing.
**It passes when**
1. both themes: `ink`, `inkMuted`, `accent`, `deadline` reach 4.5 contrast on `bg`, `surface`, `surfaceAlt`; `outline` 3;
2. clickable nodes are 48 × 48 dp or more, with words;
3. at 200% text and 360 dp nothing is wider than the screen;
4. `Places` and `Box` sit in the lowest quarter.

**For the builder.** `LookTest.kt`. No motion at animator scale 0. TalkBack: title, line, why; "open" or "closed".

### B1.1 · Any recent phone, works closed and offline, takes shares
Must · covers B1-01, B1-02, B1-03, B1-04, B1-05
**What happens.** Android 13 up (`minSdk = 33`), any maker. Areas build alarms, sharing and backups.
**What I see.** Offline, same content; only **Look now**, **Dig deeper** and questions read "Needs a connection".
**Limits.** Permissions: the table in `02-architecture.md`.
**Without AI.** Same.
**Without internet or money.** As above.
**Log and undo.** Nothing.
**Costs.** Nothing.
**It passes when**
1. the manifest asks nothing outside that table, bar libraries' for the same work;
2. with a network that always fails, the four places and Log and status draw content.

**For the builder.** `ManifestTest` reads `getPackageInfo(…, GET_PERMISSIONS)`.

### B1.2 · First start asks one thing at a time
Must · covers B1-06
**What happens.** Seven pages; **Skip** from page 2.
**What I see.** "Without it" sits small under the words.

| Page: words | Button | Without it |
| --- | --- | --- |
| `what`: "One place for your notes, projects and interests." | **Start**, **I have a copy** (`Restore`) | |
| `notify`: "May I send notifications, for digests, deadlines and timers?" | **Allow** | "Timers can't ring and nothing alerts you." |
| `battery`: "May I work while the phone sleeps, to search overnight?" | **Allow** | "The digest may be late." |
| `maker`: below | **Open settings**, **I've done it** | "The phone may stop me after some days." |
| `folder`: "Pick a folder for backups. They stay if the app goes." | **Pick a folder** | "There's no backup." |
| `notes`: "Bring in your notes and projects?" | **Choose a file** (`Import`) | "You can do this later." |
| `follow`: "Pick two or three things to follow." | **Choose** (`Following`) | "You can do this later." |

`maker`, by `Build.MANUFACTURER` in lower case:
- samsung: "Add this app to Never sleeping apps: Device care, Battery, Background usage limits." Opens the intent in `research/android-platform.md` 3, `activity_type` 2.
- xiaomi, redmi, poco: "Turn on Autostart and set battery to No restrictions." App details.
- oneplus, oppo, realme, vivo: "Allow auto-launch and turn battery optimisation off." App details.
- others: page skipped.

**Limits.** No nagging. Skipped steps sit under "Phone" with **Set it up**.
**Without AI.** Same.
**Without internet or money.** All pages work.
**Log and undo.** Only the folder (`ChangeSetting`).
**Costs.** Nothing.
**It passes when**
1. closed on `folder` and reopened: `folder`;
2. maker "google": `folder` follows `battery`.

**For the builder.** `phone/PhoneSetup.kt`: `enum class Step`, `fun nextStep(done: Set<Step>, maker: String): Step?`, `fun makerIntents(maker: String, pkg: String): List<Intent>` (try in order, catching `ActivityNotFoundException`, `SecurityException`; last is app details). Save `status.ok("first:<page>", "done" or "skipped")`; `first:end` when through. Battery: `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`. Folder: `OpenDocumentTree` plus `takePersistableUriPermission`. Refused means skipped. Returning from `Import` or `Following` means done.

### B2.1 · New repository, FocusAnchor's best parts
Should · covers B2-01, B2-02, B2-03, B2-04, B2-05, B2-06
**What happens.** `starter/`, copied, is the repository, rebuilt from `reference/focusanchor/`: `quickCaptureParser.ts` to `text/DateReader.kt` (any sentence); `scoring.ts` to `tasks/` (no scores shown); `usagePatterns.ts` to `study/` (study times only); `openRouterProviderRouter.ts` to `ai/`, `AiDesk` (only providers that keep nothing). Old `.test.ts` cases are fixtures; area files win. Saved data comes by backup file (notes area).
**What I see.** Nothing.
**Limits.** No Notion link, no old screens.
**Without AI.** Same.
**Without internet or money.** Same.
**Log and undo.** Nothing.
**Costs.** Nothing.
**It passes when**
1. `./gradlew :app:assembleRelease` with `ONEAPP_KEY` set writes a signed `app-release.apk`;
2. `git ls-files` lists no `.jks`, `.keystore`, `keystore.properties`.

**For the builder.** `ONEAPP_KEY`: path of a properties file outside the repository (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`); unset, unsigned. I run `keytool` once and type the passwords. Each release: `versionCode` +1.

### B3.1 · Switches by itself, reports what it can't fix
Must · covers B3-01, B3-02
**What happens.** `AiDesk`, `SearchDesk` and feeds switch and log. A report exists only after **Make a report**.
**What I see.** The button, then **Copy**, **Share** and:

```
One app report
Made: 2026-12-22 09:14
App: 0.1.0 (1), data version 1
Phone: samsung SM-S911B, Android 16
Model: deepseek/deepseek-v4.1-flash-1214
Not working:
- search:exa, last worked 2026-12-20 07:10, 5 times, HTTP 401
Last faults:
- 2026-12-22 08:01, 3 times, IllegalStateException at Night.kt:88
Find the cause at these places, fix it and add a test.
```

Empty list: "- nothing". No last success: "never worked".
**Limits.** 20 faults. Never notes, keys, addresses, titles.
**Without AI.** Same.
**Without internet or money.** Made on the phone.
**Log and undo.** Not logged.
**Costs.** Nothing.
**It passes when**
1. `sk-test-SECRET`, `someone@example.com`, `https://example.com/x`, "Balcony garden" put in exceptions, status details, settings and titles: none in the report;
2. 25 faults give the newest 20.

**For the builder.** Build only from allowed values. `report/Report.kt`: `fun report(f: ReportFacts, zone: ZoneId): String`. Allowed ids: `net`, `night`, `feeds`, `backup`, `desktop`, `ai`, `mail`, `search:` plus letters. Print a detail only if shaped `HTTP 401` or an exception's simple name; the model only if it matches `[a-z0-9./-]+`. `Faults.kt`: `suspend fun fault(status: StatusBook, e: Throwable)`: id `fault:File.kt:88` (first `dev.oneapp` frame), detail the class name, never the message. Callers of `ActionRunner` use it for all but `CantDo`. A crash handler writes class and place to `noBackupFilesDir/crash`; next start records it.

### B3.2 · Updates keep my notes safe
Must · covers B3-03
**What happens.** I take the new file from the desktop's folder: `adb install -r`, or open it and tap **Update**. A new version copies the database before opening it.
**What I see.** If opening fails: "The update didn't work, so I've gone back. Nothing was lost.", **Try again**, **Make a report**.
**Limits.** Two copies. No update check in the app.
**Without AI.** Same.
**Without internet or money.** Same.
**Log and undo.** "Updated to 0.2.0", `Undo.NEVER`.
**Costs.** Nothing.
**It passes when**
1. version 1 to 2 leaves `files/before-update/one-1.db` with the old rows;
2. an opener that throws leaves `one.db` byte for byte.

**For the builder.** `phone/BeforeUpdate.kt`: `fun <T> openSafely(context: Context, versionCode: Int, open: () -> T): T?`, before anything touches the database. Last code in `SharedPreferences("update")`. Copy `one.db`, `-wal`, `-shm`, `-journal`, never while an update is unfinished; save the code after a good open (`openHelper.writableDatabase`). null: restore the files, start no work.

### B3.3 · Shows whether everything is running
Must · covers B3-04
**What happens.** Log and status starts with `health()`; all good adds "Everything is running." Folded below: "How it's going", the four counts of `01-product.md`.
**What I see.** Late lines and the money line stand open; the good ones are folded under "Everything is running." (or "The rest is running."). Line (status id): good / late. Late when. Group a tap opens. With AI on and no key, the `ai` line reads "No AI key yet. Plain rules are doing its work.", opens Keys for AI and search and is no fault; with a key and no answer yet there is no line. While there is no AI key, one quiet line **What a key adds** leads there, here and on Following.
- search (`search:<name>`): "Searched this morning." / "No search has worked since Monday." 24 h and one failing. Keys for AI and search
- digest (newest row): "Digest ready this morning." / "No new digest since Monday." 36 h. Phone
- `backup`: "Backed up this morning." / "No backup since Monday." 48 h or no folder. Backup and desktop
- `desktop`, if on: "Desktop copy from yesterday." / "No desktop copy since Monday." `desktop.lateDays`. Backup and desktop
- `ai`, if on: "AI is answering." / "AI isn't answering." failing 24 h. AI and money
- money: "₹148 of ₹2,000 this month." / "This month's money is used up." level `NONE`. AI and money
- `mail`, if set up: "Newsletters checked this morning." / "No newsletters checked since Monday." 48 h. Keys for AI and search
- phone, read live: "The phone lets me work in the background." / "The phone may stop me at night." not exempt or restricted. Phone

Never yet counts as good: "No backup yet." A backup without a folder is late; other parts that never ran have no line.

"How it's going": "Opened on 24 of the last 30 days"; "Digests read on 22 of the last 30 days. Important deadlines missed: 0"; "Back into a project in 3 minutes"; "Waiting for your yes now: 3". Nothing to count yet: "Not counted yet".
**Limits.** No red, no fault counts.
**Without AI.** Same.
**Without internet or money.** Ages grow.
**Log and undo.** Nothing.
**Costs.** Nothing.
**It passes when**
1. backup 3 hours old at 09:00: "Backed up this morning.", good;
2. 3 days old on a Thursday: "No backup since Monday.";
3. on a fresh phone nothing says "AI is answering.".

**For the builder.** `status/Health.kt`: `fun health(f: HealthFacts, now: Long, zone: ZoneId): List<HealthLine>`; ages by `Shorten.dayWords`. `Going.kt`: `fun going(f: GoingFacts, today: LocalDate): List<String>`. Status `opened`: the days of the last 60 it was opened. Time back: log, a project woken by opening to the next thing done in it, middle of the last ten. Missed: importance 0.6 up, deadline passed unshown.

All status ids: `net`, `night`, `feeds`, `opened`, `step:<name>`, `search:<name>`, `opps:<name>`, `q:<hash>`, `rest:<host>`, `rest:ai:<slug>`, `ai`, `ai:list`, `ai:sensitive:<slug>`, `rate`, `money:said`, `moneyback`, `mail`, `backup`, `desktop`, `deskSend`, `import`, `first:<page>`, `fault:<place>`, `asked:…`, `big:…`, `next:…`, `box:…`, `filter:<key>`, `looked:<topicId>`, `back:<projectId>`, `outside:<projectId>`, `repo:<projectId>`, `release:<projectId>`.

### B3.4 · Brings my lists in from files
Must · covers P1-09, I5-06, O2-03
**What happens.** "Bring things in" takes any file and knows it: the two below, FocusAnchor or Keep (notes area), a backup zip (to `Restore`). One file, one transaction, logged as `BringIn(from, count)` with `from` "projects" or "interests".
**What I see.** **Choose a file**; "Brought in 12 projects.", "Already here: 2.", "Couldn't read 1: project 3 has no title.", **Done**, **Undo**, and for new topics **Follow all of these**. Else: "I don't know this kind of file. Nothing was changed." or "This file was made for a newer version of the app."

```json
{"format": "one-projects", "version": 1, "projects": [
 {"key": "notion:p1", "title": "Photo book", "purpose": "A printed book of the trip", "names": ["album"], "field": "design",
  "repo": "https://github.com/example/photo-book", "createdOn": "2026-03-01", "lastWorkedOn": "2026-11-02",
  "leftOff": "Chose the layout, photos not sorted", "nextStep": "Sort the photos",
  "decisions": [{"choice": "Print with Printly", "rejected": ["Home printer"], "reason": "Better paper", "on": "2026-08-01", "leansOn": ["Printly"]}]}]}
```

Dates `YYYY-MM-DD`. Required: `key` (lasting id at its origin, unique), `title`, a decision's `choice`. `purpose` what it's for; `names` other names; `field` subject; `repo` code address; `createdOn`, `lastWorkedOn`; `leftOff` where it stands; `nextStep` one action, only one I wrote; `rejected` other choices, `reason`, `on` date decided, `leansOn` tools relied on. No tasks.

```json
{"format": "one-interests", "version": 1,
 "topics": [{"key": "t1", "sentence": "What moves the price of gold", "title": "What moves gold", "area": "Finance",
   "lookFor": ["Central bank buying"], "queries": [{"text": "gold price central bank", "place": "NEWS", "language": "en"}],
   "must": ["gold"], "may": ["central bank"], "not": ["jewellery"], "everyDays": 2}],
 "sources": [{"address": "https://example.org/feed.xml", "kind": "FEED", "title": "Gold notes", "trust": 4, "topic": "t1"}],
 "profile": [{"key": "education", "label": "Education", "value": "BA Economics", "words": ["economics"]}],
 "opportunities": [{"key": "o1", "title": "Data writing fellowship", "url": "https://example.org/apply", "kind": "FUNDING",
   "deadline": "2027-02-01", "state": "INTERESTED", "note": "Ask for a reference first"}]}
```

Topic: `key`, `sentence` (what to follow) required; `title` short name; `area` bigger topic; `lookFor` plain sentences; `queries` (`text` 12 words at most, `place` a `Place` in `Enums.kt`, two-letter `language`); `must` one needed; `may` rank higher; `not` drop; `everyDays` between looks. Source: `address` (https, required), `kind` a `SourceKind`, `title`, `trust` 1 to 5, `topic` a topic's key. Profile: `key`, `label`, `value` required; `words` to match. Opportunity: `key`, `title`, `kind` (`WORK`, `FUNDING`, `GAP`, `EVENT`) required; `url`; `deadline`; `state` `INTERESTED` or `IN_PROGRESS`; `note`.

**Limits.** 10 MB. Unknown fields skipped; a bad entry is listed, the rest comes in.
**Without AI.** Same.
**Without internet or money.** Works.
**Log and undo.** "Brought in 12 projects"; Undo takes all back.
**Costs.** Nothing.
**It passes when**
1. the first example gives an `ASLEEP` project, a decision, and a `FILE` note "Chose the layout, photos not sorted" dated 2026-11-02;
2. the same file again adds 0 rows.

**For the builder.** `sync/OneFiles.kt`: `fun readOneFile(text: String): OneFile` (projects, interests, `bad: List<String>`; or `Unknown`, `Newer`), parsed one entry at a time. `BringIn.kt`: `suspend fun bringIn(store: Store, file: OneFile): Brought`, one `store.write(By.ME, BringIn(…))` with rows put directly. Ids: `Ids.from("one|<table>|<key>")`, sources by canonical address. A live row: already here. A binned one: put again. Project: `outsideKey` = key; `lastWorkAt` = `lastWorkedOn`, else `createdOn`, else now; note `IN` it. Topic `PLANNED`, `preset` "import:<title>" so it is never binned by age; `area` makes or reuses an `AREA` topic by title. Source `LOOKS_IN` from its topic, `picked` only without one, `trustBy` ME. Opportunity: a `Finding` (`OPPORTUNITY`, `READ`, `what` = title) and an `Opportunity`, same id; `note` a note about it.

## Actions

| Action | What it changes | The line | Undo |
| --- | --- | --- | --- |
| `ChangeSetting` | a `setting` row (`CommonActions`) | "Changed: When the digest is ready" | Yes |
| `BringIn` | a file's rows (B3.4; notes N4.1 uses it too) | "Brought in 12 projects" | Yes |

## Decided here

| Decision | Why |
| --- | --- |
| Faults are `status` rows, one per code place | simpler |
| The report holds only allowed values, not scrubbed text | my data is safe |
| No update check in the app | simpler |
| A failed update waits on one screen for a fixed file | my data is safe |
| First start never returns once finished | asks less of me |
| A file's source with a topic isn't "picked" | asks less of me |

## Packages

File names are under the paths in `02-architecture.md`, tests under `src/test`; examples are in the starter.

### PK-AP1 · Shell and routes
M · first · covers S2.1, B1.1
- **Read:** `07-screens.md`; `MainActivity.kt`
- **Write:** `ui/Routes.kt`, `Nav.kt`, `Shell.kt`, `Screens.kt`, `MainActivity.kt`, `ShellTest.kt`, `NavTest.kt` (and `ManifestTest.kt`)
- **Do:** `@Serializable sealed interface Route { val layer: Int }`; `Shell(route, go, box, content)` with `Places`; `FirstStart(step: String? = null)`. `ui/Screens.kt`: one paragraph per route, blank lines between; Notes shows the starter's screen, unbuilt ones `Empty("This comes later.")`; `OneThing` is a `when` over the kind, one line each, to which later packages add theirs.
- **Passes when:** S1.4, 2; B1.1, 1.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "dev.oneapp.app.ShellTest" --tests "dev.oneapp.app.ManifestTest"`

### PK-AP2 · Four parts
S · first · covers S5.1
- **Read:** `07-screens.md`; `ui/parts/`
- **Write:** `ui/parts/Chip.kt`, `Sheet.kt`, `Question.kt`, `Notice.kt`, `PartsTest.kt`
- **Do:** `Question(text, why, yes, no, onYes, onNo, third: String? = null, onThird: () -> Unit = {})`; `third` only for `SLIPPING_TASK`.
- **Passes when:** S5.1, 2 and 3.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "dev.oneapp.app.PartsTest"`

### PK-AP3 · Screen and look checks
S · after PK-AP1, PK-AP2 · covers S1.4, S5.1
- **Read:** S1.4, S5.1
- **Write:** `ScreenRules.kt`, `LookTest.kt`
- **Do:** `checkRules()`, contrast.
- **Passes when:** S1.4, 1; S5.1, 1 and 4.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "dev.oneapp.app.LookTest"`

### PK-AP4 · Notice, hidden parts, health
M · first · covers S1.3, S4.1, B3.3
- **Read:** S1.3, S4.1, B3.3; `digest/Shorten.kt`
- **Write:** `status/Notice.kt`, `Parts.kt`, `Health.kt`, `StatusRulesTest.kt`
- **Do:** the three pure functions.
- **Passes when:** S1.3, 1, 2; S4.1, 2 to 4; B3.3, 1, 2.
- **Check:** `./gradlew :core:test --tests "dev.oneapp.core.status.StatusRulesTest"`

### PK-AP5 · Today's queries
M · first · covers S4.1, S1.3
- **Read:** S4.1; `query/NoteQueries.kt`
- **Write:** `query/AppQueries.kt`, `AppQueriesTest.kt`
- **Do:** Flows: newest digest, timer, resume project, part counts. Also the numbers `standing()` takes.
- **Passes when:** the later-worked project returns; binned never.
- **Check:** `./gradlew :data:testDebugUnitTest --tests "dev.oneapp.data.query.AppQueriesTest"`

### PK-AP6 · Today
M · after PK-AP1, PK-AP2, PK-AP4, PK-AP5, PK-D1, PK-D5 · covers S4.1, S1.1
- **Read:** S4.1, S1.1; `NotesScreen.kt`, `NotesScreenTest.kt`
- **Write:** `ui/today/TodayScreen.kt`, `TodayModel.kt`, `TodayScreenTest.kt`, `ui/Screens.kt`
- **Do:** blocks, the line from `notice()`, situations, sheet; leave places for what PK-AP17 puts in. Put `TodayScreen` in `ui/Screens.kt`. First line by `standing()`; a place for **All tasks**.
- **Passes when:** S4.1, 1; S1.1, 1, 2.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "dev.oneapp.app.ui.today.TodayScreenTest"`

### PK-AP7 · Setting rows, Fine tuning
M · after PK-AP2, PK-AP1 · covers S2.1
- **Read:** S2.1; `Settings.kt`; `CommonActions.kt`
- **Write:** `ui/parts/SettingRows.kt`, `ui/finetuning/FineTuningScreen.kt`, `FineTuningModel.kt`, `SettingRowsTest.kt`, `ui/Screens.kt`
- **Do:** S2.1's rows; put Fine tuning in `ui/Screens.kt`.
- **Passes when:** S2.1, 1, 2; each FINE setting has a row.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "dev.oneapp.app.SettingRowsTest"`

### PK-AP8 · Report
S · first · covers B3.1
- **Read:** B3.1; `digest/Shorten.kt`
- **Write:** `report/Report.kt`, `ReportTest.kt`
- **Do:** template and allowed values.
- **Passes when:** B3.1, 1, 2.
- **Check:** `./gradlew :core:test --tests "dev.oneapp.core.report.ReportTest"`

### PK-AP9 · Noting faults
M · first · covers B3.1
- **Read:** B3.1; `Books.kt`
- **Write:** `Faults.kt`, `FaultsTest.kt`, `OneApp.kt`
- **Do:** `fault()`, crash file, reading it at start.
- **Passes when:** a fault saying "Balcony garden" is kept without it.
- **Check:** `./gradlew :data:testDebugUnitTest --tests "dev.oneapp.data.FaultsTest"`

### PK-AP10 · Log and status, top
M · after PK-AP4, PK-AP7, PK-AP8, PK-AP9, PK-M1, PK-AP1 · covers B3.3, S2.1, B3.1
- **Read:** B3.3, S2.1; `NotesModel.kt`
- **Write:** `ui/status/StatusScreen.kt`, `StatusModel.kt`, `StatusScreenTest.kt`, `ui/Screens.kt`
- **Do:** health lines, groups, **Make a report**, skipped first-start steps with **Set it up**. Put `LogStatus(part)` in `ui/Screens.kt`.
- **Passes when:** all good shows "Everything is running."; the backup line opens its group.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "dev.oneapp.app.ui.status.StatusScreenTest"`

### PK-AP11 · First start
M · after PK-AP1 · covers B1.2, S1.1
- **Read:** B1.2; `research/android-platform.md` 3
- **Write:** `phone/PhoneSetup.kt`, `ui/firststart/FirstStartScreen.kt`, `FirstStartModel.kt`, `FirstStartTest.kt`, `ui/Screens.kt`
- **Do:** B1.2; show until `first:end`; put `FirstStart` in `ui/Screens.kt`; `FirstStart(step)` for **Set it up**.
- **Passes when:** B1.2, 1, 2. By hand: 1. install; 2. go through; 3. each button opens its setting.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "dev.oneapp.app.ui.firststart.FirstStartTest"`

### PK-AP12 · Safe updating
L · after PK-AP9 · covers B3.2
- **Read:** B3.2; `03-data.md`
- **Write:** `phone/BeforeUpdate.kt`, `BeforeUpdateTest.kt`, `ui/status/UpdateFailed.kt`, `OneApp.kt`
- **Do:** `openSafely`, failed screen, log line.
- **Passes when:** B3.2, 1, 2.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "dev.oneapp.app.phone.BeforeUpdateTest"`

### PK-AP13 · Signing and releasing
S · first · covers B2.1, B3.2
- **Read:** B2.1; `02-architecture.md`
- **Write:** `app/build.gradle.kts`, `.gitignore`, `docs/releasing.md`
- **Do:** signing from `ONEAPP_KEY`; my release steps.
- **Passes when:** B2.1, 1, 2.
- **Check:** `./gradlew :app:assembleRelease`

### PK-AP14 · Reading the two files
M · first · covers B3.4
- **Read:** B3.4; `Enums.kt`; `Parts.kt`
- **Write:** `sync/OneFiles.kt`, `OneFilesTest.kt`, `docs/bring-in-files.md` (from B3.4)
- **Do:** `readOneFile`.
- **Passes when:** both examples parse; a project without `title` is listed, the rest kept.
- **Check:** `./gradlew :core:test --tests "dev.oneapp.core.sync.OneFilesTest"`

### PK-AP15 · Bringing rows in
L · after PK-AP14 · covers B3.4, I5.3
- **Read:** B3.4; `NoteActions.kt`, `Links.kt`, `Store.kt`
- **Write:** `action/BringIn.kt`, `BringInTest.kt`
- **Do:** `bringIn`; also `areas/topics.md` I5.3.
- **Passes when:** B3.4, 1, 2; Undo leaves no live row from the file; I5.3, 1 and 2.
- **Check:** `./gradlew :data:testDebugUnitTest --tests "dev.oneapp.data.action.BringInTest"`

### PK-AP16 · Bring things in screen
M · after PK-AP1, PK-AP15 · covers B3.4
- **Read:** B3.4; `NotesScreen.kt`
- **Write:** `ui/bringin/ImportScreen.kt`, `ImportModel.kt`, `ImportScreenTest.kt`, `ui/Screens.kt`
- **Do:** pick, tell the kind, show the result; **Follow all of these** runs `StartTopic` per new topic. Put `Import` in `ui/Screens.kt`.
- **Passes when:** a file "hello" shows the unknown sentence.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "dev.oneapp.app.ui.bringin.ImportScreenTest"`

### PK-AP17 · Today, put together
M · after PK-AP6, PK-AP19, PK-T11, PK-CH12, PK-G8, PK-P13, PK-D12, PK-D14, PK-A1 · covers S4.1, S1.4
- **Read:** S4.1; `ui/today/TodayScreen.kt`
- **Write:** `ui/today/TodayScreen.kt`, `TodayModel.kt`, `TodayFullTest.kt`
- **Do:** place the Next card with timers and check backs (tasks), the confirm card (channels), habit and study lines (growth), "Two links are waiting for a yes" (projects), one `Question` at most and `CatchUpView`. Call `DigestOpens.opened` on a tap in the digest or catch-up, and after it showed for 5 seconds. Draw **All tasks** under Next.
- **Passes when:** `openedAt` is empty after 4 seconds, set after 5.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "dev.oneapp.app.ui.today.TodayFullTest"`

### PK-AP18 · Log and status, put together
M · after PK-AP10, PK-AP19, PK-A9, PK-M5, PK-M6, PK-N13, PK-DK5, PK-O8, PK-D16 · covers B3.3, S2.1
- **Read:** `07-screens.md` "Log and status"; `ui/status/StatusScreen.kt`; `areas/notes.md` N3.1, N3.2
- **Write:** `ui/status/StatusScreen.kt`, `StatusModel.kt`, `BackupRows.kt`, `StatusFullTest.kt`
- **Do:** place log, deleted and waiting (assistant), money's two groups, rows **Download everything**, **Back up now** and the backup folder, the desktop rows, **My profile**, **What it thinks I like** and folded "How it's going". Under "Backup and desktop" also **Bring things in** (`Import`) and **Bring back a copy** (`Restore`).
- **Passes when:** a picture shows the blocks in `07-screens.md`'s order; **Back up now** runs `BackUp`.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "dev.oneapp.app.ui.status.StatusFullTest"`

### PK-AP19 · How it's going
S · after PK-AP5, PK-AP1 · covers B3.3
- **Read:** B3.3; `01-product.md` "It works when"; `query/AppQueries.kt`
- **Write:** `core/.../status/Going.kt`, `GoingTest.kt`, `data/.../query/AppQueries.kt`, `app/.../MainActivity.kt`
- **Do:** `going()` and its queries; status `opened`.
- **Passes when:** 24 days of 30 give "Opened on 24 of the last 30 days"; the same day twice counts once.
- **Check:** `./gradlew :core:test --tests "dev.oneapp.core.status.GoingTest"`
