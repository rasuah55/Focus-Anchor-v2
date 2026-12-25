# Desktop

My computer keeps a readable copy of everything, which can bring back a lost phone. One folder there feeds new notes to the app. GitHub only passes encrypted files between the two.

**How it fits together.** `:core`: `sync/GitHubBox` (release files), `sync/Mail` (what is in them), `feeds/RepoReader`; `Envelope` and `Export` exist. `:data`: `work/DesktopSync`, `work/ReposStep`, `DesktopActions`. `:app`: the rows under "Backup and desktop". `:desktop`: `Folder`, `Inbox`, `Poll`, `Settings`, `Desk`, `Tray`.

## Requirements

### N2.1 · Syncs to my desktop through a private repository that holds only encrypted data, and only until the desktop has it
Must · covers N2-01, N2-02, N2-03

**What happens.** The phone uploads files to one release, "mailbox". Nothing enters git's history, so clearing is real. `p-<seq, 8 digits>-<n>.bin` go to the desktop: rows changed since the last send and photos not sent yet. `d-<uuid>.bin` come back. It runs in the night step `desktop`, every 2 hours if something changed, and on **Send now** (`SendToDesktop`). A file is deleted only by the side that got it, or by N2.5.

**What I see.** **Send now**: "Sent. Your desktop takes it from here.", "Nothing new to send.", "Waiting for Wi-Fi.", "Your desktop hasn't taken the last copy yet.", "GitHub won't accept the key any more. Make a new one.", "I can't find that repository with this key.", "The passphrase doesn't match the one your desktop uses.", "That repository is public. Make it private.", "That repository is empty. Add a README to it on GitHub, then try again.", "Turn off immutable releases for that repository.", "GitHub asked me to wait. I'll try again later.", "I can't reach GitHub right now. I'll try again later.", "GitHub answered with an error (500).", "GitHub sent an answer I can't read."

**Limits.** 20 MB a file, 10 `p-` files waiting at most. Sending waits for Wi-Fi with `sync.wifiOnly`, **Send now** too; receiving doesn't.

**Without AI.** Same.

**Without internet or money.** Waits. Costs no money.

**Log and undo.** Not logged: a log row would itself need sending. Nothing to undo.

**Costs.** Nothing.

**It passes when**
1. 3 new notes and a photo give `p-00000001-1.bin`, which opens with the passphrase and holds them; no note text is readable in its bytes;
2. after the desktop's acknowledgement the file is deleted and `desktop.confirmed` is the batch's last rev;
3. a second run with nothing new uploads nothing.

**For the builder.** Token: fine-grained, this repository only, Contents read and write, expiry "No expiration" (the default is 30 days). Headers `Authorization: Bearer`, `Accept: application/vnd.github+json`, `X-GitHub-Api-Version: 2026-03-10`. Under `https://api.github.com/repos/{owner}/{repo}`:

| For | Call |
| --- | --- |
| Is it private | `GET` (the repository), field `private` |
| Find, make the release | `GET /releases/tags/mailbox`; on 404 `POST /releases` `{"tag_name":"mailbox","name":"mailbox"}` |
| List | `GET /releases/{id}/assets?per_page=100&page=n` |
| Upload | `POST` to the release's `upload_url` without `{?name,label}`, plus `?name=…`, `application/octet-stream`, raw bytes; 201 |
| Download | `GET /releases/assets/{id}` with `Accept: application/octet-stream`; 200 or 302 |
| Delete | `DELETE /releases/assets/{id}`; 204, and 404 is fine |

Found on docs.github.com (December 2026): a release has at most 1,000 assets, each under 2 GiB ([about releases](https://docs.github.com/en/repositories/releasing-projects-on-github/about-releases)). The same asset name gives 422 (delete, upload again); a 502 can leave an asset whose `state` isn't `uploaded` (delete it once it is an hour old) ([assets](https://docs.github.com/en/rest/releases/assets)). A release rests on a tag, a point in history ([releases](https://docs.github.com/en/rest/releases/releases)); the docs don't say outright what an empty repository answers, so it is made with a README, and 422 on creating a release that still isn't there means "empty". With immutable releases on, assets can't be added or removed. 5,000 requests an hour; 80 writes a minute, 500 an hour; keep 1 s between writes, obey `retry-after` ([rate limits](https://docs.github.com/en/rest/using-the-rest-api/rate-limits-for-the-rest-api)). Contents covers releases and assets ([permissions](https://docs.github.com/en/rest/authentication/permissions-required-for-fine-grained-personal-access-tokens)).

`key.json`: `{"v":1,"salt":"<16 bytes, base64>","iterations":600000,"check":"<Envelope of \"oneapp\", base64>"}`, made by whichever side comes first. Passphrase in NFC before `Envelope.deriveKey`. Names say only direction and order.

Each file is an `Envelope` of a zip. In `p-`: `batch.json` (`phone, seq, part, parts, from, upTo, at, notes, schema`), `data/<table>.jsonl` (every kept table, binned rows too), `photos/`. In `d-`: `desk.json` (`hello`, `ack{phone, seq, upTo, at}`, `note{sha, text, photo}`) and `photos/`.

The phone does nothing without `desktop.on`, `desktop.repo` and both keys. Then, in order:
1. Read every `d-` file, apply it (N2.4), delete it. An `ack` with my `phone`: `desktop.confirmed` = `upTo`, counter `deskAcked` = `seq`, delete `p-` files up to that `seq`.
2. N2.5's clearing.
3. No `p-` file left but `desktop.sent` above `desktop.confirmed`: set `sent` back to it, and forget photos sent after `deskAcked`.
4. Stop if 10 `p-` files wait. Else rows with `rev` above `desktop.sent`, up to counter `rev` now, and unsent photos up to 40 MB. Take `deskSeq` + 1, seal parts into `files/outbox/`, upload, then set `desktop.sent`.

`deskPhone` is a random number made once. Sent photos are lines "name seq" in `files/outbox/sent-photos.txt`.

### N2.2 · Reads what changed last in the repositories tied to my projects, without ever changing them
Bonus · covers N2-07

**What happens.** Once a day for each active project with `repoUrl`: the last commit on the default branch and the last release. A newer commit moves `project.lastWorkAt`.

**What I see.** On the project: "Last change in the repository: Fix export, on Friday", "Last release: v2.0, in July". Or "Couldn't read the repository. A private one needs the reading key."

**Limits.** Without `GITHUB_READ`: public ones only, 20 a run.

**Without AI.** Same.

**Without internet or money.** The last reading stays.

**Log and undo.** Not logged.

**Costs.** Nothing.

**It passes when**
1. a fake server sees only `GET` requests;
2. a commit newer than `lastWorkAt` moves it; an older one doesn't;
3. a 404 keeps the earlier reading and shows the sentence.

**For the builder.** `GET /repos/{o}/{r}/commits?per_page=1` (first item: `commit.message` first line, `commit.committer.date`; 409 = empty) and `GET /repos/{o}/{r}/releases/latest` (`tag_name`, `published_at`; 404 = none). Key `GITHUB_READ` only, never `GITHUB`. Status rows `repo:<projectId>`, `release:<projectId>`, written by the status DAO: `detail`, `at` = its time, `lastOkAt` = when checked.

### N2.3 · A small program on my desktop, installed once, that runs by itself
Must · covers N2-05

**What happens.** A tray program. The first start shows one window, checks all four answers and makes `key.json` if the phone hasn't. It starts at sign-in and looks every 5 minutes, or every 30 after a day with nothing.

**What I see.** Window: "Repository (owner/name)", "Key from GitHub", "Passphrase", "Folder", switch "Start when I sign in", **Save**; faults in N2.1's words, "Type the passphrase.", "I can't save the settings.", or "I can't write to that folder." Tray: "Last copy: today at 08:12" or "No copy yet", **Open the folder**, **Check now**, **Settings**, **Make a file for a new phone**, "I can't use 2 files" (opens the list), **Quit**.

**Limits.** One copy running. Built for Windows.

**Without AI.** Same.

**Without internet or money.** Tries again at the next look; the tray says "No connection."

**Log and undo.** No log.

**Costs.** Nothing.

**It passes when**
1. the settings file contains neither the token nor the passphrase;
2. a fake clock shows 5-minute looks, 30-minute after 24 idle hours.

**For the builder.** `%APPDATA%\One\desktop.json`. `interface Desk { fun protect(s: String): String; fun reveal(blob: String): String; fun startAtSignIn(on: Boolean); fun open(dir: File) }`. `WindowsDesk` runs PowerShell, the secret as base64 on stdin, never on the command line: `ConvertTo-SecureString … -AsPlainText -Force | ConvertFrom-SecureString` (DPAPI), and back with `ConvertTo-SecureString`. The sign-in shortcut: `WScript.Shell` `CreateShortcut` in `[Environment]::GetFolderPath('Startup')`, target the system property `jpackage.app-path`.

### N2.4 · One folder on the desktop feeds the app
Must · covers N2-04

**What happens.** What I put in "Put new notes here" becomes a note. `.txt` and `.md`: word for word, the file's name as first line unless the text starts with it. Pictures (jpg, jpeg, png, gif, webp, heic): a note with the photo. The phone looks every 2 hours and when opened. Then the file moves to "Put new notes here\Sent".

**What I see.** Other files stay, listed as "I can't use these".

**Limits.** Taken once size and time stood still for 10 s. 19 MB a file.

**Without AI.** Same.

**Without internet or money.** The file waits.

**Log and undo.** On the phone "Saved a note"; undo bins it.

**Costs.** Nothing.

**It passes when**
1. `Seeds.txt` holding "buy basil" gives the note "Seeds\n\nbuy basil", origin `DESKTOP`;
2. the same file twice gives one note;
3. a `.pdf` stays and is listed.

**For the builder.** UTF-8 (drop a BOM) or UTF-16 with one, else unusable, like an empty picture; skip hidden and `~$` files. One `d-` file per note. The sha is of the note's text, or of the picture. Phone: copy the photo, then `AddNote(id = Ids.from("desk|$sha"), origin = DESKTOP, outsideKey = "desk:$sha")`, why "From your desktop" (areas/notes.md PK-N4). Desktop: confirmed when its `data/note.jsonl` has that id. Upload again only if the phone changed and it isn't confirmed. Sent name taken: add " (2)".

### N2.5 · Clears GitHub, and copes with a computer that's off for weeks
Must · covers N2-05

**What happens.** When a `p-` file is older than `desktop.clearDays`, the phone deletes all `p-` files and stops sending until the desktop shows up, then sends everything. It never deletes `d-` files it hasn't read.

**What I see.** Only N2.7's lines.

**Limits.** As above.

**Without AI.** Same.

**Without internet or money.** Clearing happens at the next connection.

**Log and undo.** Not logged.

**Costs.** Nothing.

**It passes when**
1. 31 days with no desktop: no `p-` file is left, and 3 more runs upload nothing;
2. then a `hello` arrives: the next batch has `from` 0 and every row;
3. a 40-day-old unread `d-` note is still saved.

**For the builder.** Age by the asset's `created_at`. Clearing: `desktop.sent`, `desktop.confirmed`, `deskAcked` = 0, counter `deskWaiting` = 1, empty the sent-photos list. A `d-` file read while `deskWaiting` is already 1 sets it to 0 (step 1 precedes step 2). The desktop uploads a `hello` at start and once a day, unless one is still there.

### N2.6 · The desktop's folder brings back a lost phone
Must · covers N2-03, N3-05

**What happens.** The folder is a full copy in `Export`'s format: `manifest.json`, `data/`, `photos/`, `notes/`, `projects/`. **Make a file for a new phone** writes one zip, which the phone restores (areas/notes.md N3.2). A new phone's full copy replaces the data; the old is kept aside.

**What I see.** "This has everything up to 4 January, 08:12. What you added on the old phone after that isn't in it. The file isn't encrypted." No copy yet: "No copy has arrived yet." If another phone sends under half as many notes: "A different phone is sending, with 3 notes. Your folder has 812." **Use the new phone**, **Not yet**. `Read me.txt`: "Changes you make to these files are written over: notes are only changed on the phone. To add a note, use the folder Put new notes here. These files aren't encrypted."

**Limits.** Keys aren't in the copy. A renamed note loses its old file; a binned one sits in `notes/Deleted/` until erased; files I edited are written over.

**Without AI.** Same.

**Without internet or money.** The zip needs neither.

**Log and undo.** No log.

**Costs.** Nothing.

**It passes when**
1. 20 rows sent in two batches, made into a zip and restored, equal the phone's;
2. a title change leaves one `.md`;
3. a batch applied twice, or after a kill halfway, gives the same folder;
4. another phone's first batch with 3 notes of 812 changes nothing until **Use the new phone**.

**For the builder.** Apply a `seq` only when all `parts` are there, in order, and `from` is 0 or at most the held `upTo`. `from` 0 builds `data.new/` and swaps it in (old one to `old/<date>/` when the phone is new); else a row replaces one with the same id and lower or equal `rev`. Drop rows binned over `bin.days` ago and photos no `photo` row names. Write `.part` files, rename, `manifest.json` (`madeAt` = batch `at`), `.md` files (id to path in `.one/index.json`), `.one/state.json`, and only then upload the `ack`. An applied `seq` of the same phone: just `ack` again. Another phone is followed only from a `from` 0 batch.

### N2.7 · Shows when the desktop last got a copy, and says so when that was too long ago
Must · covers N2-06

**What happens.** Each acknowledgement stamps status `desktop` with the copy's time.

**What I see.** The lines of areas/app.md: in Log and status "Desktop copy from yesterday.", and on Today (`notice()`, S4.1) after `desktop.lateDays` "No copy on your desktop for 4 days." With the switch on, one line says what is missing, such as "Still needed: the passphrase.", each part opening where it is typed; the steps are folded under "How to set it up". After the first sending, "Sent. No copy on the desktop yet." until it confirms, and after `desktop.lateDays` Today says so.

**Limits.** Nothing before the first copy, nothing when `desktop.on` is off.

**Without AI.** Same.

**Without internet or money.** The age grows.

**Log and undo.** Nothing.

**Costs.** Nothing.

**It passes when**
1. an `ack` with `at` 2 January 09:00 gives `lastOkAt` of that time, not of reading it;
2. with no `ack` ever, or `desktop.on` off, there is no line;
3. with only the passphrase missing, exactly that is said.

**For the builder.** Write `lastOkAt` by the status DAO (`StatusBook.ok` would use now). Faults go in status `deskSend`.

## Actions

| Action | What it changes | The line | Undo |
| --- | --- | --- | --- |
| `SendToDesktop` | files on GitHub, counters | "Sent. Your desktop takes it from here." Not logged | None |

## Decided here

| Decision | Why |
| --- | --- |
| New batches hold rows after `desktop.sent`; after a loss, after `desktop.confirmed` | Costs less: an off computer doesn't get the same rows every 2 hours |
| After clearing, nothing is sent until the desktop shows up | Costs less |
| Old desktop data is kept aside, and a much smaller new phone is asked about | My data is safe |
| A public repository is refused | My data is safe |

## Packages

`core/…` is `core/src/main/kotlin/dev/oneapp/core/`; `data/…`, `app/…`, `desktop/…` alike. **Check** `core x`: `./gradlew :core:test --tests "dev.oneapp.core.x"`; `data x`, `app x`: `./gradlew :data:testDebugUnitTest --tests "dev.oneapp.data.x"` (or `app`); `desktop x`: `./gradlew :desktop:test --tests "dev.oneapp.desktop.x"`.

### PK-DK1 · Release files
M · after PK-R1 · covers N2.1
- **Read:** N2.1; `02-architecture.md` "Shared parts"
- **Write:** `core/sync/GitHubBox.kt`, `GitHubBoxTest.kt`
- **Do:** `class GitHubBox(http: Http, repo: String, token: String, api: String = "https://api.github.com")`: `suspend fun open()` (private check, release), `list(): List<BoxFile>` (`id, name, size, createdAt, state`), `get(f): ByteArray`, `put(name: String, bytes: ByteArray)`, `remove(f)`. Faults throw `BoxFault(sentence)`. Uploads and deletes go through `Http.send` with `seconds = 120`, `maxBytes = 25_000_000`.
- **Passes when:** against `FakeNet`, the calls of N2.1; 422 on upload deletes and retries.
- **Check:** core `*.GitHubBoxTest`

### PK-DK2 · What is in the files
S · after PK-N1 · covers N2.1, N2.4
- **Read:** N2.1; starter `sync/Envelope.kt`; `areas/notes.md` PK-N1
- **Write:** `core/sync/Mail.kt`, `MailTest.kt`
- **Do:** `BatchHead`, `DeskMail`, `Ack`, `KeyFile` (serializable, as N2.1); `fun makeKey(pass: String): KeyFile`, `fun keyOf(file: KeyFile, pass: String): ByteArray?`; `fun parts(head: BatchHead, rows: Map<String, List<String>>, photos: List<Pair<String, ByteArray>>, max: Int = 20_000_000): List<ByteArray>` (zips; splits tables between lines).
- **Passes when:** parts read back equal; a wrong passphrase gives null; NFC and NFD Hindi passphrases give one key.
- **Check:** core `*.MailTest`

### PK-DK3 · The phone sends
L · after PK-DK1, PK-DK2, PK-M2 · covers N2.1, N2.5, N2.7
- **Read:** N2.1, N2.5, N2.7
- **Write:** `data/work/DesktopSync.kt`, `DesktopSend.kt`, `DesktopSendTest.kt`
- **Do:** `class DesktopSync(db, store, settings, keys, box: (String, String) -> GitHubBox, clock, files: File, wifi: () -> Boolean) { suspend fun run(): String }`, returning N2.1's sentence; steps 2 to 4 and `ack` handling.
- **Passes when:** N2.1, 1 to 3; N2.5, 1 and 2; N2.7, 1.
- **Check:** data `work.DesktopSendTest`

### PK-DK4 · The phone receives, and when it runs
M · after PK-DK3, PK-N4, PK-R4, PK-R22 · covers N2.1, N2.4, N2.5
- **Read:** N2.4; `areas/research.md` PK-R4
- **Write:** `data/work/DesktopSync.kt`, `data/action/DesktopActions.kt`, `app/AppGraph.kt` (desktop's section), `DesktopReceiveTest.kt`
- **Do:** step 1. `DesktopActions` for `SendToDesktop`, with its arguments. `NightStep("desktop")`; `FeedsStep("desktop")`, which also runs on app start and sends only when counter `rev` is above `desktop.sent` or photos are unsent.
- **Passes when:** N2.4, 1, 2; N2.5, 3.
- **Check:** data `work.DesktopReceiveTest`

### PK-DK5 · Phone rows for the desktop
S · after PK-DK4, PK-AP7 · covers N2.1, N2.7
- **Read:** N2.1; `areas/app.md` PK-AP7
- **Write:** `app/ui/status/DesktopRows.kt`, `DesktopRowsTest.kt`
- **Do:** for "Backup and desktop" (PK-AP18 places them): switch `desktop.on`, field `desktop.repo`, **Send now** ("Sending…", then the sentence).
- **Passes when:** a picture with each sentence's longest case. By hand: **Send now** on mobile data says "Waiting for Wi-Fi."
- **Check:** app `ui.status.DesktopRowsTest`

### PK-DK6 · The desktop writes the folder
L · after PK-DK2, PK-N1 · covers N2.6
- **Read:** N2.6; `areas/notes.md` PK-N1
- **Write:** `desktop/Folder.kt`, `FolderFiles.kt`, `FolderTest.kt`
- **Do:** `class Folder(dir: File, clock) { fun apply(head: List<BatchHead>, parts: List<CopyIn>): Applied; fun zip(to: File); fun has(noteId: String): Boolean }`; `Applied` is `Done(ack)`, `Ask(newNotes, oldNotes)` or `Wait`.
- **Passes when:** N2.6, 1 to 4.
- **Check:** desktop `FolderTest`

### PK-DK7 · The inbox folder
S · after PK-DK2 · covers N2.4
- **Read:** N2.4
- **Write:** `desktop/Inbox.kt`, `InboxTest.kt`
- **Do:** `class Inbox(dir: File, clock) { fun ready(): List<New>; fun unusable(): List<String>; fun sent(sha: String) }`.
- **Passes when:** a file still growing isn't taken; N2.4, 1 (the text) and 3.
- **Check:** desktop `InboxTest`

### PK-DK8 · The desktop's loop
L · after PK-DK1, PK-DK6, PK-DK7 · covers N2.3, N2.4, N2.5
- **Read:** N2.3, N2.4, N2.5; N2.1
- **Write:** `desktop/Poll.kt`, `PollTest.kt`
- **Do:** `suspend fun once()`: list, apply `p-` by `seq`, upload `ack`, `hello`, new notes; move confirmed files. `next()` gives the delay. Never delete an asset.
- **Passes when:** N2.3, 2; with a fake box, a phone batch and an inbox file make the round.
- **Check:** desktop `PollTest`

### PK-DK9 · Settings on the desktop
M · after PK-DK1, PK-DK2 · covers N2.3
- **Read:** N2.3
- **Write:** `desktop/Desk.kt`, `Settings.kt`, `SettingsWindow.kt`, `SettingsTest.kt`
- **Do:** Swing window; `Desk` and `WindowsDesk`.
- **Passes when:** N2.3, 1, with a fake `Desk`. By hand: save, sign out and in, the program is in the tray.
- **Check:** desktop `SettingsTest`

### PK-DK10 · Tray and packaging
M · after PK-DK8, PK-DK9 · covers N2.3, N2.6
- **Read:** N2.3, N2.6
- **Write:** `desktop/Tray.kt`, `Main.kt`, `desktop/build.gradle.kts`, `TrayTest.kt`
- **Do:** `java.awt.SystemTray`; lock file; the new-phone zip by save dialog, "For a new phone 2027-01-04.zip"; `Read me.txt`; a task `appImage` running `jpackage --type app-image --name One`.
- **Passes when:** the menu's words come from a pure function that is tested. By hand: build, copy the folder, run `One.exe` on a PC without Java, do one round with the phone.
- **Check:** desktop `TrayTest`

### PK-DK11 · What changed in my repositories
M · after PK-R1, PK-R4, PK-P11, PK-P17, PK-R22 · covers N2.2
- **Read:** N2.2; `areas/projects.md` PK-P11
- **Write:** `core/feeds/RepoReader.kt`, `data/work/ReposStep.kt`, `app/ui/projects/ProjectTop.kt`, `ReposStepTest.kt`, `app/AppGraph.kt`
- **Do:** `class RepoReader(http: Http) { suspend fun commit(url: String, key: String?): Change?; suspend fun release(url: String, key: String?): Change? }`, `Change(text, at)`; only `Http.get`. `FeedsStep("repos")`, oldest check first. Ages by `ageWords`. Register `repos` in `AppGraph`.
- **Passes when:** N2.2, 1 to 3.
- **Check:** data `work.ReposStepTest`
