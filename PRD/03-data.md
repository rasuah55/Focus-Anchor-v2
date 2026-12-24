# Data: saving, undo, bin, copies

The tables are Kotlin classes in `starter/core/.../model/Rows.kt`, their enums in `Enums.kt`, small parts in `Parts.kt`. **Read those files for names, types and defaults.** This page says what they mean and how they are used.

## Rules for every table

- `id` is random (`Ids.new()`), or made from an outside key (`Ids.from("keep|" + …)`) when the same thing must never be added twice.
- Times are milliseconds (`Long`). Days are `"YYYY-MM-DD"`, times of day `"HH:mm"`, both in the phone's time zone.
- `rev` goes up with every write. The desktop's copy uses it to know what is new.
- `deletedAt` set means it's in the bin. Every query for a screen has `deletedAt IS NULL`.
- **Kept tables** (all in `Tables.all`) are backed up and copied. **Local tables** (`item`, `run`, `status`, `counter`, `search_entry`) stay on the phone and can be rebuilt or lost without harm.

## Writing: `Store`

`Store` is finished and tested in the starter (`data/Store.kt`, `StoreTest.kt`). Read both before writing a handler.

```kotlin
store.write(By.ME, action, why = "Mentions Photo book") {
    did = "Filed under Photo book"            // the log line, in the past, without a full stop
    about = Kind.NOTE to note.id              // what it's about
    put(Tables.note, note.copy(filing = Filing.SURE))
}                                             // returns the log entry's id, or null when nothing changed
store.quiet { put(Tables.source, source.copy(lastCheckedAt = now)) }
```

| Use | For |
| --- | --- |
| `write` with `Undo.CAN` | Everything I do, and every decision the app makes about my things |
| `write` with `undo = Undo.NEVER` | Something that happened and can't be taken back: a search was sent, money was spent, a run finished. One line per run, not per search |
| `quiet` | The app's own bookkeeping: new findings, sources' check times, signals, spend, digests, summaries beside a note, words read from photos. It refuses to touch my words |

One `write` per action. Reads that decide something go inside the block when another write could come in between.

## Undo

`store.undo(logId)` puts back each field the action changed, but only where the value is still the one the action left. What I or the app changed since then stays. A row the action made goes to the bin; a row it binned comes back. The message is "Undone", or "Undone, except what changed since".

Undone twice the same way: when I undo the same kind of action (`log.action` type, by APP) twice within 30 days, that kind switches from "alone" to "ask first", or to "off" where asking isn't a choice (U1.3).

**Earlier wording of a note:** `log_change` rows for that note with a `text` field in `before`, newest first, for 30 days. "Bring this wording back" runs `EditNote` with the old text.

## Bin and clearing out

Runs in the night, step `tidy`:

| What | Kept |
| --- | --- |
| Binned rows | `bin.days` (30). Then erased for good, with links to them, photos of an erased note, tasks and decisions of an erased project |
| What the log knows about erased rows | Their `log_change` rows are erased and the entry's `undo` becomes `NEVER`. The entry's line stays |
| `log_change` in general | 30 days for `text` of notes; 400 days otherwise |
| Log entries, digests, findings, answers | For good |
| `item` rows | 31 days, so a topic can show what was left out |
| `run` rows | 60 days |
| Page text of a finding that is `RESTED` and was never opened, linked or saved | 90 days, then the text goes and the link stays |
| Photo files no row points to | Removed after 7 days |
| Declined and faded links | For good, so nothing is suggested twice |

## What isn't stored, only worked out

| Question | Answer |
| --- | --- |
| Is this sensitive? | A note: its own tag, or a tagged project or topic it is `IN`. A task, decision, time entry: its project. A finding: its topic, or a project it `HELPS`. Everything else: its own tag, if it has one. One function: `Sensitivity.of(kind, id)` |
| Which project is a finding for? | Links with role `HELPS` and state `ACTIVE` |
| What did I say about it? | Notes with `aboutId` |
| When was it last worked on? | `project.lastWorkAt`: set by a new note, a finished task, a decision, time or a note filed there in its first two days. Opening isn't work |
| What is running? | `timer` rows with state `RUNNING` |
| What waits for a yes? | `ask` rows `WAITING`, plus links `SUGGESTED`, grouped so they count as one ask per project |

## Links

One table for every connection: `(from, to, role, state)`. Always written with `link()` and `unlink()` from `data/action/Links.kt`, which reuse the one row two things and a role can have.

| Role | From → to | Who |
| --- | --- | --- |
| `IN` | note → project or topic | The app or me |
| `HELPS` | finding → project | Suggested by the app, active after my yes |
| `CHANGES` | finding → decision | The app; shown inside the decision |
| `UNDER` | project, topic, habit → goal | Me |
| `HAS_PAGE` | note or finding → page | The app |
| `LOOKS_IN` | topic → source | The plan |
| `FOR` | topic → project, goal, note | Me, by starting it from there |
| `MADE_FROM` | anything → the note or idea it was made from | The action |
| `BASED_ON` | post idea → note, project, decision, finding | The app |
| `SPLIT_FROM`, `TEACHES` | project → project | Me; suggested by the app |

## Photos

- A photo is copied into `files/photos/` under the SHA-256 of its bytes before the note is saved. The original is never changed or shrunk.
- `Photo` rows point to it. The same picture in two notes is one file and two rows.
- `AddNote.photoShas` holds `"<sha>.<ext>"`.
- Lists load a scaled copy through Coil's own cache.

## Search

`Store` keeps `search_entry` up to date on every write (`core/search/SearchText.kt` says what each kind adds). `SearchDao.find("cafe* rail*")` matches word beginnings and ignores accents. The box sorts the results in Kotlin: exact title first, then words in the title, then the rest, newer first; at most 50.

Queries from a typed line: split with `Words.plain`, drop anything that isn't a letter, a mark or a digit, add `*` to each word. An empty result tries again with each word alone.

## One format for every copy

The download, the daily backup, the desktop's copy and restoring all use the same format, written and read by `core/sync/Export.kt`.

```
manifest.json                 {"format":1,"app":"0.1.0","schema":1,"madeAt":…,"counts":{"note":812,…},"files":{"data/note.jsonl":"<sha256>",…}}
data/<table>.jsonl            one row per line, RowJson, every kept table, binned rows included
photos/<sha>.<ext>
notes/2027/2027-01-04 Balcony planters.md
projects/Photo book/Photo book.md, decisions.md, findings.md
```

- `data/` and `photos/` bring everything back. The `.md` files are for reading in any other program, and are never read back.
- A note's `.md`: a few lines between `---` (date, projects, topics, tags, sensitive), then the text word for word, then its photos as `![](../../photos/<sha>.jpg)`.
- File names: the day and the first 60 characters of the title or first line, without `\ / : * ? " < > |`, ending dots or spaces; a number is added when a name is taken.
- Keys, `item`, `run`, `status` and `counter` are never in a copy.

**On the phone:** `backup-YYYY-MM-DD.zip` (manifest and `data/`) next to one `photos/` folder that only grows, and `readable/` with the `.md` files (there a photo link starts `../../../photos/`). Written as `.part`, checked by reading it back, then renamed. Seven daily ones and four weekly ones stay (`backup.keepDays`, `backup.keepWeeks`).

**Restoring:** pick a folder or a zip. The app shows the date and the counts, checks every sha256, then writes everything in one transaction. On a phone that already holds something it says "This replaces what's on this phone. A backup is made first." Afterwards the counts are compared, and anything missing is listed by name.

- A newer `schema` than the app knows: "This copy was made by a newer version of the app. Update the app first."
- An older one: missing fields take their defaults, unknown fields are skipped. This is why a field may be added but never renamed or given a new meaning.

## Changing the database later

- Every change raises the version, adds a Room migration (automatic where possible) and a test that opens the schema of every earlier version from `data/schemas`.
- `fallbackToDestructiveMigration` is forbidden; a test looks for the word.
- When a new version starts, it first copies the database to `files/before-update/`, then opens it. If opening fails, it puts that copy back, starts no work, and shows one screen until a fixed version is installed: "The update didn't work, so I've gone back. Nothing was lost." with **Try again** and **Make a report**.

## How it stays quick

- Lists are paged by 50. No screen loads a whole table.
- Pages, bodies and photos are read only when a card is opened.
- The speed test in `09-tests.md` fills the database to the size in `01-product.md` and measures.
