# How it is built

Native Kotlin and Jetpack Compose, because the app has to search while it's closed, ring when the phone sleeps, take shares and work offline. One language covers the phone, the shared rules and the desktop's program.

## Modules

| Module | Kind | Holds | May use |
| --- | --- | --- | --- |
| `:core` | Plain Kotlin (JVM) | Contracts (rows, actions, settings), every rule and calculation, network clients, readers for feeds and pages, AI prompts, encryption, export format | Coroutines, serialization, OkHttp, jsoup |
| `:data` | Android library | Room database, `Store`, action handlers, queries, the background steps | `:core` |
| `:app` | Android app | Screens, notifications, alarms, services, sharing in, backup folder, keys, text in photos | `:core`, `:data` |
| `:desktop` | Plain Kotlin (JVM) | The desktop's program | `:core` |

**Put code in the lowest module that can hold it.** A calculation goes in `:core` as a pure function: everything it needs comes in as arguments, the time included, and it neither reads nor writes anything. That is what makes it testable in seconds.

## Where things go

```
core/src/main/kotlin/dev/oneapp/core/
  model/ action/ settings/          the contracts; don't change
  text/       Words, Facts, Urls, DateReader, Ages
  notes/      filing, kinds of a line, tasks in a note, Markdown, readers for Keep and FocusAnchor
  projects/   return summary, sleep, side branches, link guesses, similar projects, outside checks
  tasks/      QuickLine (typed line to task), Next (what to do now), AutoTask
  growth/ study/   habits; FSRS, study time, fill the gap
  research/   Fit, Weigh, SameStory, Rhythm, Judge, CardRules, Dig, Trust, Planner, plans, First; search/ = one file per kind of place
  feeds/      FeedReader, SourceFinder, forums, videos, PageText, repositories
  mail/       the mailbox, splitting an issue, confirm and unsubscribe links
  digest/     Shorten, arranging a digest, returns, catch-up, likes, filters, big news
  opps/ posts/     conditions, fit, rupees, readers; ideas for posts by rules
  assistant/ asks/ log/ search/     the box's rules; what waits for a yes; the diary; search text and lines
  status/ report/  notices, health, how it's going; the report for Claude Code
  money/ ai/ net/ sync/             budget and rates; jobs and requests; Http, Pacer, Keys, Outgoing; export, encryption, release files
data/src/main/kotlin/dev/oneapp/data/
  AppDatabase, Converters, Store, Books, and one book per shared part (MoneyBook, AiDesk, DigestBook, …)
  action/     ActionRunner and one handler file per area
  query/      what screens watch: one file per area, returning Flow
  work/       Night, Feeds, Dig, and one file per step
app/src/main/kotlin/dev/oneapp/app/
  AppGraph, OneApp, MainActivity, ShareActivity
  ui/theme, ui/parts, ui/<screen>/  screens; ui/Routes.kt, ui/Shell.kt, ui/Screens.kt = which screen a route shows
  work/       alarms, services, workers, receivers
  notify/     the four kinds of notification
  phone/      KeyVault, PhotoFiles, BackupFolder, PhotoWords, PhoneSetup
desktop/src/main/kotlin/dev/oneapp/desktop/        Tray, Poll, Folder, Inbox, Settings
```

## One tap, from finger to log

1. A composable calls `on(Event)`. It holds no logic and starts nothing itself.
2. The screen's `ViewModel` turns the event into an `Action` and calls `runner.run(action)`.
3. `ActionRunner` finds the area's handler. The handler reads what it needs, then writes once through `Store.write`.
4. `Store` saves the rows, the log entry and what undo needs in one transaction, then says which tables changed.
5. Queries are `Flow`s, so the screen shows the new state by itself. The ViewModel shows `Outcome.line` with **Undo**, which runs `Action.UndoEntry(logId)`.
6. Whatever lives outside the database (alarms, the home of a photo file, the running-timer notification) is worked out again from the database whenever its table changes. It is never set by the handler. That way undo, restore and a restart all put it right by themselves.

The in-app AI and the background steps use the same door: `runner.run(action, By.AI or By.APP, why)`.

`CantDo` carries a sentence for me and is shown as it is. Any other exception is a fault: it goes into `status` and the report for Claude Code (`areas/app.md`, B3.1), and the screen says "That didn't work. Nothing was lost."

## Putting it together

`AppGraph` (starter) makes every shared object once, by hand. There is no dependency-injection library.

- It has **one section per area**. A package puts its lines into its own area's section and touches nothing else, so packages built side by side don't collide. Everything is `lazy`, so the order doesn't matter.
- Every area's handler is already listed, as an empty class. A handler that needs more than the store gets it as a constructor argument, given in its section: `val topicActions by lazy { TopicActions(desk) }`.
- Steps of the night go into the area's list: `val projectNight by lazy { listOf(NightStep("projects") { ProjectsStep(store).run(it) }) }`; two-hourly ones into its `…Feeds` list.
- What a test has to pretend (`keys`, the mailbox, ringing) is an `open val`, so a test can override it.
- `AndroidManifest.xml` has every permission already, and a section per area for its services and receivers.
- `ui/Screens.kt` (PK-AP1) has one paragraph per route. A package that makes a screen puts it there.
- **Moving between screens** (`ui/Nav.kt`): a screen gets `go: (Route) -> Unit`, and `back` if it can delete what it shows. `routeTo(kind, id)` is the screen of any thing, `Route.thing()` the thing a screen shows. A notification or the share sheet opens `openIntent(context, route)`. Back goes one step up, from a place to Today; a screen with an open card closes that first, with its own `BackHandler`. A screen that shows one thing keys its model: `viewModel(key = "project:$id") { … }`.

**In tests:** `testGraph(clock, net)` in `:app`, `memoryStore(clock)` in `:data`, `TestClock` and `FakeNet` everywhere. `FakeNet().on("api.exa.ai", answer)` lays an answer ready; nothing in a test ever reaches the internet.

`SettingsBook.get(Settings.x)` gives the current value, `flow(Settings.x)` follows it.

## Shared parts

More than one area leans on these. They are made once, in the package named, with exactly these signatures. Use them; never write a second one.

| Part | Module, file | Made in |
| --- | --- | --- |
| `Store`, `ActionRunner`, `link`, `unlink`, `workedOn`, `inWords` | `:data` `Store.kt`, `action/` | Starter |
| `graph.http`, `graph.searchDesk` | `AppGraph`, research | PK-R22, PK-R23 |
| `SettingsBook`, `StatusBook`, `RunBook`, `ask`, `signal`; `NightStep`, `FeedsStep`, `StepContext` | `:data` `Books.kt`, `action/Asks.kt`; `work/Steps.kt` | Starter |
| `TestClock`, `FakeNet`; `memoryStore`; `testGraph`, `shot` | `:core`; tests of `:data`; tests of `:app` | Starter |
| `AppGraph`, `Look`, parts `Card`, `Line`, `Section`, `Empty`, `UndoLine`, `Age`, `Tag`, the Notes list as an example screen | `:app` | Starter |
| Routes, `Places`, the place for `Box`, `OneThing`, which screen a route shows | `:app` `ui/Routes.kt`, `ui/Shell.kt`, `ui/Screens.kt` | PK-AP1 |
| Parts `Chip`, `Sheet`, `Question`, `Notice` | `:app` `ui/parts/` | PK-AP2 |
| `Http`, `Got`, `Blocked`, `Pacer`, `RestBook` | `:core` `net/` | PK-R1 |
| `PageText` | `:core` `feeds/PageText.kt` | PK-R2 |
| `SearchDesk` | `:core` `research/Search.kt` | PK-R3 |
| `Night`, `Feeds`, their steps | `:data` `work/` | PK-R4 |
| `FeedReader` | `:core` `feeds/FeedReader.kt` | PK-CH1 |
| `MoneyBook`, `Rates` | `:data` `MoneyBook.kt`, `:core` `money/Rates.kt` | PK-M1 |
| `Keys`, `KeyName`; `KeyVault` | `:core` `net/Keys.kt`; `:app` `phone/KeyVault.kt` | PK-M2 |
| `AiDesk` | `:data` `AiDesk.kt` | PK-M3 |
| `Sensitivity`, `Outgoing` | `:data` `query/Sensitivity.kt`, `:core` `net/Outgoing.kt` | PK-M4 |
| `DateReader` | `:core` `text/DateReader.kt` | PK-T1 |
| `QuickLine` | `:core` `tasks/QuickLine.kt` | PK-T2 |
| `AlarmPlanner` | `:app` `work/AlarmPlanner.kt` | PK-T3 |
| `Notifier` | `:app` `notify/Notifier.kt` | PK-T4 |
| `AnswerAsk`, the list of questions | `:data` `action/AppActions.kt`, `:app` | PK-A1 |
| `SearchBook` | `:data` `query/SearchBook.kt` | PK-A2 |
| `Export` | `:core` `sync/Export.kt` | PK-N1 |
| `FindingCard`, `Filters` | `:app` `ui/parts/FindingCard.kt`, `:core` `digest/Filters.kt` | PK-D1, PK-D2 |

```kotlin
// :core
class Http(client: OkHttpClient, pacer: Pacer) {                      // every request in the app goes through this one
    suspend fun get(url: String, headers: Map<String, String> = emptyMap(), maxBytes: Long = 5_000_000): Got
    suspend fun post(url: String, json: String, headers: Map<String, String> = emptyMap(), seconds: Long = 30): Got
    suspend fun send(method: String, url: String, body: ByteArray?, type: String?, headers: Map<String, String> = emptyMap(), seconds: Long = 30, maxBytes: Long = 5_000_000): Got   // PUT, DELETE, uploads, forms
}
class Got(val code: Int, val bytes: ByteArray, val headers: Map<String, String>, val url: String) { val ok: Boolean; val text: String }     // url = after redirects
class Blocked(val host: String, val why: String) : IOException()     // a check for people, a login page, "too many requests": the host rests for 24 hours
interface RestBook { suspend fun until(host: String): Long?; suspend fun rest(host: String, until: Long) }        // kept in `status` as "rest:<host>"
enum class KeyName { OPENROUTER, EXA, TAVILY, BRAVE, GITHUB, GITHUB_READ, MAIL_ADDRESS, MAIL_PASSWORD, DESKTOP_PASSPHRASE }
interface Keys { fun get(name: KeyName): String? }
object PageText { fun of(html: String, url: String, clock: AppClock = SystemClock): PageRead }
class PageRead(val title: String?, val author: String?, val publishedAt: Long?, val text: String, val paywall: Boolean, val language: String?, val jsonLd: List<JsonObject>)
object FeedReader { fun read(bytes: ByteArray, url: String, clock: AppClock = SystemClock): Feed }                                               // RSS, Atom, JSON Feed; throws NotAFeed
class Feed(val title: String, val home: String?, val language: String?, val items: List<FeedItem>)
class FeedItem(val key: String, val url: String, val title: String, val summary: String?, val author: String?, val publishedAt: Long?, val seconds: Int? = null, val transcriptUrl: String? = null, val site: String? = null)
object DateReader { fun find(text: String, now: LocalDateTime): List<DateHit> }                                   // "tomorrow at 5", "by Friday", "in two weeks"
class DateHit(val day: LocalDate, val time: LocalTime?, val range: IntRange, val fixed: Boolean)                  // fixed = "by", "before", "deadline", "due"
object Outgoing { fun check(query: String): String? }                                                            // null = must not leave the phone

// :data
class SettingsBook(store: Store) { suspend fun <T> get(s: Setting<T>): T; fun <T> flow(s: Setting<T>): Flow<T> }
class StatusBook(db: AppDatabase, clock: AppClock) { suspend fun ok(id: String, detail: String? = null); suspend fun bad(id: String, detail: String); suspend fun get(id: String): Status?; fun all(): Flow<List<Status>> }
class RunBook(db: AppDatabase, clock: AppClock, status: StatusBook) {
    suspend fun run(kind: RunKind, topicId: String? = null, block: suspend OneRun.() -> Unit): Run                // writes the row, its end, its fault
}   // inside: step("feeds", minutes = 15) { … }   skipped when a run that was cut off today finished it already; a fault is noted and never passed on
suspend fun Store.Tx.ask(kind: AskKind, title: String, why: String, action: Action, about: Pair<Kind, String>? = null, projectId: String? = null, round: String = ""): Boolean    // false = asked before; HELD when that project sleeps; round = a word that makes it a new question, such as the month
suspend fun Store.Tx.signal(kind: SignalKind, item: Pair<Kind, String>, topicId: String? = null, sourceId: String? = null, digestId: String? = null)
class MoneyBook(store: Store, settings: SettingsBook, rates: Rates) {
    suspend fun now(): Budget
    suspend fun hold(usd: Double, service: String, job: String, what: For): Held?                                 // null = not now
    suspend fun book(held: Held, usd: Double, units: Int); suspend fun release(held: Held)
}
class Sensitivity(db: AppDatabase) { suspend fun of(kind: Kind, id: String): Boolean }
```

**Queries for screens** are Room DAOs, one interface per area in `data/query/`, already registered in `AppDatabase`: `NoteQueries`, `ProjectQueries`, `TaskQueries`, `TopicQueries`, `ChannelQueries`, `FindingQueries`, `OpportunityQueries`, `PostQueries`, `GrowthQueries`, `AppQueries`. Each returns `Flow`s of small row classes made for the screen. `NoteQueries` is the finished example; the others start empty.

**Handlers** are one class per area in `data/action/`, all in the starter: `NoteActions` and `CommonActions` finished; `ProjectActions`, `TaskActions`, `TopicActions`, `SourceActions` (channels), `FindingActions` (digest), `ResearchActions`, `OpportunityActions`, `PostActions`, `GrowthActions`, `AppActions` (assistant, settings), `BackupActions` (notes), `DesktopActions` empty.

## Background work

| Work | Started by | Runs as | Length |
| --- | --- | --- | --- |
| **Night** (looks, digest, backup, copy for the desktop) | Exact alarm at the digest's time minus `night.leadMinutes`; catch-up when the app opens, the phone starts, or `Feeds` finds that the night was missed | Foreground service, type `specialUse`, with a wake lock | 5 to 60 minutes |
| **Feeds** (sources I picked, mailbox, topics due during the day, big news) | WorkManager, every 2 hours, connection needed | Worker, stops itself after 8 minutes and goes on next time | Under 8 minutes |
| **Small jobs** (page text, words in photos, filing a note) | Right after something is added | Worker, one per kind, one at a time | Seconds |
| **Dig** | Me, or the night (one a day at most) | Foreground service when I started it, otherwise part of the night | Up to 10 minutes |
| **Timers and reminders** | `setAlarmClock` for the next one | Receiver; ringing is a foreground service, type `systemExempted` | Until stopped, 5 minutes at most |

Rules for all of them:

- **The next alarm is set first,** before any work. `AlarmPlanner.plan()` works out all alarms from the database and the settings. It runs at start, after a change to timers or settings, after `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `TIME_SET` and `TIMEZONE_CHANGED`.
- **Steps, not one long job.** Each step does its part, saves, and writes its name into `run.step`. A run that was killed goes on after its last finished step. A step can run twice without harm.
- **One step's failure never stops the next.** It is noted, and the digest is built from what is there.
- **Each step has a time limit** (in `areas/research.md`). At the limit it saves what it has and hands over.
- **The digest is built 20 minutes before its time at the latest,** even if searching isn't finished. What comes later goes into the next one.
- Android wants a notification while the night's service runs. It is silent, on its own channel "Work in the background", says "Getting today's digest ready", and disappears at the end. It isn't one of the four kinds.

## What Android has to allow

| Permission | For | Asked |
| --- | --- | --- |
| `INTERNET`, `ACCESS_NETWORK_STATE`, `RECEIVE_BOOT_COMPLETED`, `WAKE_LOCK`, `VIBRATE` | The basics | Never |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `FOREGROUND_SERVICE_SYSTEM_EXEMPTED` | Night, digs, ringing | Never |
| `USE_EXACT_ALARM` | The night's alarm, timers | Never |
| `POST_NOTIFICATIONS` | The four kinds | First start |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Working while the phone sleeps | First start |
| `USE_FULL_SCREEN_INTENT`, `POST_PROMOTED_NOTIFICATIONS` | A ringing timer; a running one | Never |

Nothing else. No storage permission (the backup folder is picked through Android's own picker), no camera permission (photos come from the photo picker or the camera app), no microphone, contacts or location.

`allowBackup="false"`, and `dataExtractionRules` exclude everything, because the copies are made by the app itself.

## Files on the phone

| Where | What |
| --- | --- |
| `databases/one.db` | All rows |
| `files/photos/<sha256>.<ext>` | Each photo once, as it came in |
| `no_backup/keys/<name>` | One encrypted file per key |
| `files/outbox/` | Encrypted batches waiting for GitHub |
| `files/before-update/one-<versionCode>.db` | The database as it was before an update; the last two are kept |
| The backup folder I picked | The backup (`03-data.md`) |

## Network

- One `Http` object: 15 s to connect, 30 s to read, follows up to 5 redirects, at most 5 MB of a page, 20 MB of a feed.
- `User-Agent: OneApp/1.0 (personal reader)`. No name, address or other contact in any request. A service that insists on one isn't used.
- `Pacer` keeps a gap per host: 1 s normally, 3 s for `export.arxiv.org`, 7 s for GitHub's search. It obeys `Retry-After`.
- A check for people (captcha), a login page or a "too many requests" page is never worked around. That host rests for 24 hours and the next source takes over.
- Only `https`. A feed that only exists as `http` is asked for with `https`, and skipped if that fails.

## Code rules

- Kotlin official style, 4 spaces, lines up to 160 characters, no wildcard imports apart from `dev.oneapp.core.model.*`.
- Names say what a thing is in the words of `01-product.md`: `Finding`, not `NewsItemEntity`. No `Manager`, `Helper`, `Util`, `Impl`.
- A comment says why, not what. One short KDoc line on anything public that isn't obvious.
- Files up to about 300 lines, functions up to about 40. One screen per file, its parts below it.
- `suspend` for anything that reads or writes. Never `runBlocking` outside tests and `main`.
- All text on screen is written in the code, exactly as the PRD gives it. There is one language, and `strings.xml` holds only `app_name` and the labels Android needs as resources (the entry over selected text, the tile, the shortcuts).
- Nulls are answers ("not known"), never faults. Show a gap as a gap.
- Never log the content of notes, questions, pages or keys. Log ids and counts.

## Libraries

Exactly the ones in `starter/gradle/libs.versions.toml`, at those versions (checked on Maven on 22 December 2026). Every module already lists all it may use, so no package adds one. No dependency injection, no analytics, no crash reporting, no Firebase, no Play services.

ML Kit reads the words in photos on the phone, but also sends usage figures to Google. That part is taken out of the merged manifest (starter `AndroidManifest.xml`), and a test makes sure it stays out. If reading then fails, photos simply aren't read; nothing is ever sent.

## Installing and updating

- The signing key is made once, kept outside the repository and copied to the desktop's folder. `applicationId` is `dev.oneapp.phone`; it never changes.
- I install it once from the desktop by cable (`adb install -r`). Later updates are the same command, or opening the file on the phone.
- The app has no name yet. `app_name` is "One" until I say otherwise, and is the only place the name is written.
