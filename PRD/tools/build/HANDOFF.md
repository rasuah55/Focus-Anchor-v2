# Handoff: where the build stands and how to go on

**24 December 2026.** One repository now holds everything: the two documents of the user, the PRD, the drawings, the app with its whole history (`app/`), and these notes. All of it is on the branch `main`, so pushing `main` backs up everything, also what isn't finished (see "Unfinished").

**127 of 206 packages are in `main`**, and all 1923 tests passed on 24 December in a fresh clone, built from nothing (96 seconds here). 14 more are half done on eight branches. 65 haven't been begun.

## On a new computer

1. Get the repository into a folder with a short path.
2. It needs Git for Windows (with Git Bash), Python 3, a JDK 17 and the Android SDK. `python PRD/tools/build/tools/start.py` says what is missing, writes the SDK's path into `app/local.properties`, and shows the first command. The first build needs internet for the libraries.
3. Open the folder in Claude and say: *Read PRD\tools\build\HANDOFF.md and carry on with the build.*

Nothing else has to come along. Working copies, logs and scratch lie in `work/`, which git ignores and which can be deleted whenever no team is running. Nothing goes into the computer's temp folders.

## What the session does then

1. Reads this file, then `PRD/00-START-HERE.md`. `hints.md` beside this file holds what the sheets don't say, by package. `state.md` is the diary of the build and only needed when something is unclear.
2. Finishes the eight branches under "Unfinished". Then `python PRD/tools/build/tools/next.py` (what can be built now; it counts the 14 half done ones as being built) and `path.py` (the longest chains first).
3. Gives each team a lot of 5 to 9 packages: a Sonnet lead (`briefs/lead.md`) with up to two Haiku builders (`briefs/builder.md`), two working copies each. The prompt that worked: *"You lead a lot of packages of an Android app that small models (Haiku) build. The project folder is …; first read PRD\tools\build\briefs\lead.md in it and follow it exactly. Your working copies: w1 and w2. Your lot: … What I know that may help: …"* with the lines of `hints.md` for these packages.
4. After a lot: `next.py done …`, corrections of the PRD that the lead names, decisions into `PRD/11-decisions.md`, new hints into `hints.md`, `python PRD/tools/check_prd.py`, `save.sh "…"`.
5. After each stage: the stage's test in `PRD/09-tests.md` and an audit by fresh eyes (`briefs/audit.md`). The stages are in `PRD/10-build-plan.md`.

| Tool (`PRD/tools/build/tools/`) | What it does |
| --- | --- |
| `copy.sh w1 pk-r14` | a working copy `work/w1` on a branch. In it: `bash g.sh …` builds and tests, `bash putin.sh` is the only way into `main` (every test, once, one branch after the other) |
| `next.py`, `path.py` | what is done, what can be built, what hangs on it |
| `save.sh "What changed"` | saves changes to the PRD and these notes in `main` |
| `keep.py 120` | saves the open work of all copies every five minutes, as branches `unfinished/…` |
| `keep.py pack` | writes `unfinished.bundle` again with every branch that isn't in `main`; without any, the file goes away |
| `watch.py 25` | says when the queue is stuck or memory runs short |

One build runs at a time; a second one only while 1.7 GB of memory are free (`ROOM` in `g.py`; `SMALL` holds the limits for a computer with 16 GB).

## What the user wants

- Their words of 22 and 23 December: "Use Haiku/Sonnet agents as best as you can, Opus can step in if/where need be." · "Continue, and use as many parallel teams of agents as you can." · "don't worry about usage at all. I'll let you know when to pause, and at that point, you can save the progress and a handoff."
- On 24 December: "wrap up anything that's left in the middle. I'll push this to GitHub myself (you should not do it), and continue on a different desktop. Don't keep anything in temp files/folders." So the build goes on only once they say so, on the other desktop.
- Their plan has a limit per five hours. 17 teams at once used half of it in 30 minutes; five or six at a time last for most of the five hours.
- Questions only when essential; everything else follows from the intent document (its order: Three choices, latest answers, first points, "Suggested" points, then the PRD skeleton).
- The two documents at the top are theirs and stay as they are.
- Only they push to GitHub, into a private repository. Nothing is published, no keys are entered, no real paid service is called from a test. They test the app once, at the very end.

## What only the user can bring

Their keys (typed into the app, never here), a private repository for the desktop copy, the export files (Google Takeout, FocusAnchor, file one and file two), a mailbox for newsletters, and trying the app on their phone in stage 8. `PRD/00-START-HERE.md` lists what is needed when.

## Unfinished

The user asked to stop on 24 December before everything was done. What isn't in `main` travels inside it, in the file `unfinished.bundle` beside this one. `bash PRD/tools/build/tools/copy.sh w1 pk-ap6` takes such a branch out of it and makes a working copy, on any computer. **Finish these first** (one Sonnet each, no builders): `git merge main`, do what is missing, then `bash putin.sh`. The last commit of each branch says the same in more detail. After each: `next.py done …` and `keep.py pack`.

| Branch | Holds | Still missing |
| --- | --- | --- |
| `pk-t3` | T3: alarms that ring on time | Built; its own 18 tests are green. 7 tests of `BeforeUpdateTest` are red, so it isn't in: probably because the new `plan()` and `follow()` in `OneApp.start()` open `one.db` in the background while the update test swaps the files (not checked). Every alarm waits for this one, so take it first |
| `pk-n9` | N9: sharing into the app | Reviewed; its 39 tests are green. The whole run went red once in 1775 app tests: `NotifierTest.bigNewsShowsItsTopicOrNothingOfItWhenSensitive`, `UncaughtExceptionsBeforeTest`: an earlier test left a coroutine that failed later, probably one of the share tests (not proven). Find it, then `bash putin.sh` |
| `pk-ap6` | AP6 T10 T11: Today, Tasks, Next card | Reviewed. Run the tests of `ui.today`, `ui.tasks`, `ui.note` (the last run had 104 of 106; both failures are fixed, not run again), look at the pictures, walk the seven moments (`PRD/drawings/moments.md`) |
| `pk-ap10` | AP10 AP11 AP13: Log and status, first start, signing | Reviewed. Merging `main` clashes in `Screens.kt` and `SettingRows.kt`. `StatusModel` has to call `going(graph.db.appQueries().goingFacts(graph.clock), today)`; its sum in `standingCounts` counts deadlines as waiting; one test is doubled; look at the pictures. This branch also brings the ignore lines for signing keys |
| `pk-ch11` | CH11 CH12: sources and newsletters on screen | Reviewed. The last build failed, the cause is fixed, not built again. Run `ui.following.*`, `MailStepTest`, `SourceActionsTest`, look at the pictures. It also repairs a fault that `main` still has: choosing a YouTube channel or forum to follow fails (`SourceFinder`) |
| `pk-o1` | O1 O6 O7 O8: opportunities, my profile | Reviewed. `:app` doesn't compile: `OpportunitiesModel` uses `keysSet`, `daysIn`, `useOf` from the private companion of `ProjectsModel`. Then the opportunity tests and `OpportunityActionsTest`, and the pictures |
| `fix-safe` | Four faults found by an audit | Tests and fixes are written, never compiled: filing cut off halfway, a next step that comes back, two work timers at once, timers of a split project. Run `FileJobTest`, `UpdateEffectsTest`, `TimerWorkTest`, `ProjectStateTest`. `NoteModel.file` has the same gap as `FileJob` and isn't fixed |
| `fix-erased` | What I erase also leaves the log's words | Only the tests are written; `TidyStep` isn't changed yet |

Also open: the drawings. `PRD/drawings/screens.html` was corrected after its pictures were made, and on `projects` "New project" still has to move to the end of the first group (`07-screens.md` is right). Then `python PRD/drawings/draw.py` (Edge and Pillow, two minutes) and bind the sheets again as `To try/The screens, drawn.pdf`. The small faults that the audits found are in `hints.md`.
