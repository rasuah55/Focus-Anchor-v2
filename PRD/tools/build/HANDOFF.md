# Handoff: where the build stands and how to go on

**24 December 2026.** One repository now holds everything: the two documents of the user, the PRD, the drawings, the app with its whole history (`app/`), and these notes. All of it is on the branch `main`, so pushing `main` backs up everything, also what isn't finished (see "Unfinished").

**143 of 206 packages are in `main`** (24 December, evening; `next.py` has today's number), and all tests pass. The eight branches that were half done in the morning are in. What the teams were building when this was written is under "Unfinished".

## On a new computer

1. Get the repository into a folder with a short path.
2. It needs Git for Windows (with Git Bash), Python 3, a JDK 17 and the Android SDK. Where they lie in `work/tools`, a file `work/env.sh` holds their paths, and `g.sh` and `putin.sh` read it. `python PRD/tools/build/tools/start.py` says what is missing, writes the SDK's path into `app/local.properties`, and shows the first command. The first build needs internet for the libraries.
3. Open the folder in Claude and say: *Read PRD\tools\build\HANDOFF.md and carry on with the build.*

Nothing else has to come along. Working copies, logs and scratch lie in `work/`, which git ignores and which can be deleted whenever no team is running. Nothing goes into the computer's temp folders.

## What the session does then

1. Reads this file, then `PRD/00-START-HERE.md`. `hints.md` beside this file holds what the sheets don't say, by package. `state.md` is the diary of the build and only needed when something is unclear.
2. Finishes the branches under "Unfinished". Then `python PRD/tools/build/tools/next.py` (what can be built now; it counts the unfinished ones as being built) and `path.py` (the longest chains first).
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

One build runs at a time; a second one only while 1.7 GB of memory are free (`ROOM` in `g.py`; `SMALL` holds the limits for a computer with 16 GB, `TINY` for one with 8).

## What the user wants

- Their words of 22 and 23 December: "Use Haiku/Sonnet agents as best as you can, Opus can step in if/where need be." · "Continue, and use as many parallel teams of agents as you can." · "don't worry about usage at all. I'll let you know when to pause, and at that point, you can save the progress and a handoff."
- On 24 December: "wrap up anything that's left in the middle. I'll push this to GitHub myself (you should not do it), and continue on a different desktop. Don't keep anything in temp files/folders." So the build goes on only once they say so, on the other desktop.
- On 24 December, evening, on the second computer: "Please continue working on this. Be careful not to over-engineer. Use multiple teams of sub-agents, delegating tasks to Sonnet or Haiku agents, or Haiku agents led by Sonnet agents, or Opus leading any configurations of teams of agents […]. Don't push anything to Github, you can make changes inside the attached folder as you see fit for working on the project." Separate chats are allowed too. They agreed to downloading the build tools into `work/` and to Google's Android SDK licence.
- Their plan has a limit per five hours. 17 teams at once used half of it in 30 minutes; five or six at a time last for most of the five hours.
- Questions only when essential; everything else follows from the intent document (its order: Three choices, latest answers, first points, "Suggested" points, then the PRD skeleton).
- The two documents at the top are theirs and stay as they are.
- Only they push to GitHub, into a private repository. Nothing is published, no keys are entered, no real paid service is called from a test. They test the app once, at the very end.

## What only the user can bring

Their keys (typed into the app, never here), a private repository for the desktop copy, the export files (Google Takeout, FocusAnchor, file one and file two), a mailbox for newsletters, and trying the app on their phone in stage 8. `PRD/00-START-HERE.md` lists what is needed when.

## Unfinished

What isn't in `main` travels inside it, in the file `unfinished.bundle` beside this one (`keep.py pack` writes it). `bash PRD/tools/build/tools/copy.sh w1 pk-r14` takes such a branch out of it and makes a working copy, on any computer. **Finish these first**: `git merge main`, do what is missing, then `bash putin.sh`. After each: `next.py done …` and `keep.py pack`.

| Lot (one lead each) | Branches begun |
| --- | --- |
| Research: R14 R15 R16 R21 R17 R18 T13 | `pk-r14` |
| Projects: P11 P12, P14 P15 | `pk-p11`, `pk-p14` |
| Topics and test data: TP7 TP10 Q4 | `pk-tp7`, `pk-tp10` |
| Opportunities and posts: O9 O10, PO6 PO7 PO8 PO9 | `pk-o9`, `pk-po6` |
| Goals, money, log: G7 G8 G9 G10, M5 M6 M8 A9 | `pk-g7`, `pk-m5` |
| Desktop copy: DK3 DK4 DK5 DK6 DK8 DK10 | `pk-dk3`, `pk-dk6` |

Also open: the drawings. `PRD/drawings/screens.html` was corrected after its pictures were made. `python PRD/drawings/draw.py` (Edge and Pillow, two minutes) draws them again; then bind the sheets as `To try/The screens, drawn.pdf`. The small faults that the audits found are in `hints.md`.
