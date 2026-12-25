# Handoff: where the build stands and how to go on

**25 December 2026.** One repository holds everything: the two documents of the user, the PRD, the drawings, the app with its whole history (`app/`), and these notes. All of it is on the branch `main`, so pushing `main` backs up everything.

**207 of 213 packages are in `main`, and with them every feature** (25 December, morning; `next.py` has today's number). All 2940 tests pass. The small comforts the user asked for on 24 December (`PRD/areas/comforts.md`, PK-K1 to K7) are in too. What is left are six big tests, the audits, a list of small faults, and the first try on a real phone: see "What is left".

## On a new computer

1. Get the repository into a folder with a short path.
2. It needs Git for Windows (with Git Bash), Python 3, a JDK 17 and the Android SDK. Where they lie in `work/tools`, a file `work/env.sh` holds their paths, and `g.sh` and `putin.sh` read it. `python PRD/tools/build/tools/start.py` says what is missing, writes the SDK's path into `app/local.properties`, and shows the first command. The first build needs internet for the libraries.
3. Open the folder in Claude and say: *Read PRD\tools\build\HANDOFF.md and carry on with the build.*

Nothing else has to come along. Working copies, logs and scratch lie in `work/`, which git ignores and which can be deleted whenever no team is running. Nothing goes into the computer's temp folders.

## What the session does then

1. Reads this file, then `PRD/00-START-HERE.md`. `hints.md` beside this file holds what the sheets don't say, by package. `state.md` is the diary of the build and only needed when something is unclear.
2. Goes on with "What is left" below. `python PRD/tools/build/tools/next.py` (what can be built now; it counts the unfinished ones as being built) and `path.py` (the longest chains first).
3. Gives each package (or two small ones) to one Sonnet agent that builds alone, at most five at once. The prompt that worked: *"You build one package of a native Android app (Kotlin, Compose, Room), alone. First read `PRD/tools/build/briefs/builder.md` in … and work by it, above all "Read little, take few steps" and "When you build alone". Your working copy: `w20`, branch `pk-q9`. Your package: … What the sheet doesn't say: … Hand back once, only after `putin.sh` has said "in main" or you are stuck."* with the lines of `hints.md` for that package.
4. After each report: `next.py done …`, corrections of the PRD that the agent names, decisions into `PRD/11-decisions.md`, new hints into `hints.md`, `python PRD/tools/check_prd.py`, `save.sh "…"`.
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

## What is left

Nothing is half done, and no branch waits. In this order:

1. **The big tests:** Q7 (research; Q8 waits for it), Q9 (hostile texts), Q10 (fourteen nights; Q11 waits for it), then Q8 and Q11. Q12 (speed) runs alone: 2 GB for the tests, no other build, no agent at work.
2. **Audits by fresh eyes** (`briefs/audit.md`) of what came in on 24 and 25 December: the screens that were put together (Today, Following, a project, a topic, Settings, the log, the box, the notes list), the small window of sharing and the other comforts, bringing things in, bringing back a copy, and the desktop program.
3. **The small faults** in `hints.md`; first the one that can lose something: what is typed or shared while a copy is being brought back.
4. **Stage 8 with the user:** their phone, their keys, their files, the desktop program on their PC. `hints.md`, "Last fine tuning", lists what only a real phone or a real service can show.

The tests draw every screen (`app/app/build/shots` in the copy that ran them). On 25 December most of them were compared with `PRD/drawings/`: the words, the order and the parts agree; chips, lines and arrows were put right that day. Not compared yet: the first start, study, goals, likes, the restore, the log.

The drawings and `To try/The screens, drawn.pdf` were made again on 24 December (`python PRD/drawings/draw.py`, half a minute with Edge and Pillow; the sheets are bound at 110 dots per inch).

What it costs (measured on 25 December, a Pro plan): one Sonnet agent for a package uses 150,000 to 320,000 tokens, about 1 % of the week's allowance and 4 to 6 % of a five-hour one. Agents that lead other agents cost more than one that builds alone. Builds stand in one queue, first come, first served; an agent runs `g.sh` in the foreground with a time-out of ten minutes and only `putin.sh` in the background, because every time it stops to wait, somebody pays for its whole history again.
