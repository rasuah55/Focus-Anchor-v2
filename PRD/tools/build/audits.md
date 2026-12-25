# The audits before I see it

They start when every package of `round-out.md` and the big tests are in `main`. Each is one auditor alone, with fresh eyes, following `briefs/audit.md`; each looks at one side of the whole app, not at one area's files. The seven checks of the intent document (W2, "what the audits check before I see it") are marked **W2**.

## For every audit

- The app is finished: nothing is "still being built". What is missing is a fault too.
- `briefs/audit.md` holds, with two changes. Your copy and branch come from the prompt. And everything clear and small you put right yourself, up to about 150 lines in all; what is bigger, or changes how something is meant to work, you write down with place, case and what should happen.
- Your findings go into `PRD/tools/build/found/<name>.md` as you go (place · case · what happens · what should happen · put right or not · how sure), so nothing is lost if you are stopped. Then the short report.
- The most dangerous first. A fault counts when a test or a clear path through the code shows it. "Could be nicer" doesn't.
- One build at a time for everybody: collect several checks into one test run. Three to six runs, then `putin.sh`.
- No keys, no paid service, nothing personal in a request. Free public pages may be fetched only where an audit says so.

## A. Does it keep its promises

| # | Audit | What to do |
| --- | --- | --- |
| A1 **W2** | Notes, projects, small comforts | Every sentence under "What happens", "What I see", "Limits" and "It passes when" of `areas/notes.md`, `projects.md`, `comforts.md`, and of the points N, P, K in `reference/intent-points.md`: does the finished app do it, and can I get there on a screen? A check whose test uses other values than the sheet's, or a handler no screen calls, is a fault |
| A2 **W2** | Tasks, timers, goals, habits, study, digests, learning | The same for `areas/tasks.md`, `growth.md`, `digest.md`, points T, H, D, L, S1 |
| A3 **W2** | Following, channels, opportunities, ideas for posts | The same for `areas/research.md`, `topics.md`, `channels.md`, `opportunities.md`, `posts.md`, points I, R, O, A |
| A4 **W2** | The app itself, AI, money, privacy, upkeep, desktop | The same for `areas/app.md`, `assistant.md`, `money-privacy.md`, `desktop.md` and the shared documents 02 to 09, points U, S, C, B, F, X, W. Plus: every idea of the intent document is in the app, or its change is in `11-decisions.md` with a reason |
| A5 **W2** | A stranger's seven moments (Opus) | Only what a new owner would see: the pictures of every screen (make the missing ones) and the words. Go through the seven moments near the top of the intent document, the first day with an empty app, and the first week. Where would someone stop, guess wrong, not find it, or feel scolded? |

## B. Nothing lost, nothing that can't be taken back

| # | Audit | What to do |
| --- | --- | --- |
| B1 **W2** | Data comes in whole and stays | Every way in (typing, sharing, photos, Keep, FocusAnchor, my files, desktop, answers): stopped before, during and after each write; full storage; the same thing twice; 10,000 notes; a 5 MB text; odd characters, Hindi, emoji, right-to-left. Backup at the same time as writing. Restore onto an empty phone and onto one in use, from every kind of backup file, a cut-off one, one of a later version, a wrong passphrase. A backup made after three years of use (its size worked out from what the nights keep) comes back on a phone with a 256 MB heap: today `ImportFiles.kt` refuses one above a quarter of the heap, and my own backup must never be refused. Counts and words compared row by row |
| B2 **W2** | Undo | Go through every action in `Action.kt`: run it, undo it, compare the database before and after; undo twice; undo after something built on it; undo after the thing was deleted, restored, erased; undo a whole group stopped halfway. What the app did by itself at night too. What can't be undone must say so |
| B3 | The shape of the database | Before version 1 is installed for good: types, defaults, missing or useless indexes, unique keys that could refuse real data, fields nothing reads or writes, JSON fields that can't take a new value later, enums stored by name (what happens to a name an older app doesn't know), the exported schema, and how a version 2 would be written and tested. `EXPLAIN QUERY PLAN` for every query that runs on a screen or over all rows |
| B4 | Two things at once | Screens, night, feeds, alarms, widget, share window, backup, desktop copy all writing: transactions, cancelled coroutines (a swallowed `CancellationException`, work left half done), a model closed while it works, a screen left and entered again, the process killed and brought back, `rememberSaveable` of what I was typing |

## C. Nothing leaves that shouldn't, nobody gets in

| # | Audit | What to do |
| --- | --- | --- |
| C1 | Privacy | Every place that sends anything (all of `Http`, mail, GitHub, share, calendar, clipboard): exactly what is in it, by a test that reads the request. Sensitive things in every one of them, in notifications, on the lock screen, in the widget, in the list of recent apps, in a report, in the log of Android, in backups Android makes by itself. "What leaves this phone" says all of it and nothing else. Keys: never shown, logged, backed up or in an address |
| C2 | Attack from outside | Exported activities, receivers, services, tiles, providers and their extras; links from feeds and mails (`javascript:`, `intent:`, `file:`, `content:`, lookalike addresses); zip, XML, JSON, CSV, mail and pictures made to break readers (bombs, endless redirects, huge headers, wrong lengths, paths with `..`); SQL and FTS from what I type; slow patterns on long input; clear-text traffic; certificates; what a hostile page can make the in-app AI or a card do |
| C3 | The words sent to AI | Every job in `Jobs.kt` and every place that builds a prompt: outside text always fenced, sensitive alone, no more than needed, the schema strict, the answer checked before it changes anything, a made-up number or source caught, an answer in the wrong language, cut off, empty, or saying the opposite; what happens after three bad ones |

## D. Costs, nights and phones

| # | Audit | What to do |
| --- | --- | --- |
| D1 **W2** | Money | Never over the limit, whatever happens at once, fails, times out, is retried, comes back later or costs more than said; month's end, another time zone, a clock set back; prices that are missing or zero; the rate; free allowances; "a normal month" worked out by hand from the jobs, their sizes and today's prices in the plan |
| D2 | Nights and alarms | Android 13 to 17: foreground service types and time limits, exact alarms with and without the permission, restart, update of the app, changed time and time zone, battery saver, app standby, no network until noon, notifications refused, storage nearly full. The night never opened for two weeks; the night stopped by Android after each step. Samsung, Xiaomi, OnePlus: what the app tells me to set |
| D3 **W2** | Without internet, AI or money | Every screen and every night step with each of these missing, and with the wrong key, the mailbox's password changed, a service gone for good (404, 410, 500 for weeks), answers of another shape. No spinner without end, no silent nothing, no blame |
| D4 | Speed and weight | 10,000 notes, 25,000 findings: opening each screen, search, the night, backup; lists that load everything; work on the main thread; needless redrawing; memory for pictures; what runs how often and why; size of the app |
| D5 | Dates, numbers, languages | Every place that reads or shows a day, time, amount or count: midnight, end of month, leap day, first day of the week, summer time while travelling, a phone set to Hindi, Arabic or Japanese (digits, capital letters, sorting), 12 and 24 hours, 0, 1, 2, 100,000 and 1,00,000 |

## E. How it is to live with

| # | Audit | What to do |
| --- | --- | --- |
| E1 | Screens, first half | Today, digest, findings, topic, following, plan, source, opportunities, box, ideas: empty, loading, one, many, very long words, offline, failed, 200%, dark, 320 dp wide, turned; order for TalkBack, names of buttons, 48 dp, contrast, keyboard over a field, Back, the same thing said twice. Make the pictures and look at them |
| E2 | Screens, second half | The same for notes, note, projects, project, tasks, goals, habits, study, log and status, settings, keys, first start, import, restore, share window, widget, notifications, ringing |
| E3 | Every word on screen | All texts in the app, in notifications, in the desktop program and in errors, read as a list: short, true, the same name for the same thing everywhere, "I" and "you" right, plurals, no jargon, no scolding, no promise the app doesn't keep, apostrophes and quotes, "₹" and dates in one form. The words `07-screens.md` bans |
| E4 **W2** | Three months, played | `MonthsTest` and more: a working week with six areas, three weeks away, a flood of 200 finds a day, a topic that never brings anything, a user who never answers, one who undoes everything. Is it calm, is what matters on top, does it learn the right thing, does anything grow without end (rows, files, questions, notifications)? |

## F. The real world

| # | Audit | What to do |
| --- | --- | --- |
| F1 | Sources and services today | May fetch public pages and feeds with general queries, gently, one at a time per site. Every address in `sources.json`, every free search service, the shop pages for apps, the rate service, the opportunity lists: answers today, in the form our readers expect? Save made-smaller examples as made-up test data. A dead source gets its replacement or goes |
| F2 | Files from elsewhere | Google Keep's Takeout in all its forms (lists, labels, colours, pictures, annotations, odd names, several zips), the FocusAnchor export, feed lists, the files for projects and profile: against what their makers document today, not against our own examples |
| F3 | The program and the parcel | Android Lint, unused code, resources, permissions and libraries; the release build: signed, starts, has the same rules as the debug one (serialization, Room, reflection), no made-up data in it; versions; what an update over an installed version keeps; licences of what we use; the desktop program read and tested, never started |

## Afterwards

1. I read all findings, take out doubles, and decide what is put right.
2. Fixes go to builders, grouped by files, worst first.
3. A second, shorter round: B1, B2, C1, D1 and A5 once more on what changed.
4. Every screen looked at once more, by me.
