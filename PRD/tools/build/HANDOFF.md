# Handoff: where the build stands and how to go on

**25 December 2026, 10:00 IST.** One repository holds everything: the two documents of the user, the PRD, the drawings, the app with its whole history (`app/`), and these notes. What is finished is on the branch `main`; the twelve branches that aren't are in `unfinished.bundle` beside this file. So pushing `main` backs up everything.

**Every feature of the plan is in `main`, and all 3083 tests pass** (cddf049a). On 25 December the user asked for one more round before they install: go over the plan again, round out all features, add some of my own, then audits of many kinds, then their fixes. Of that round:

- The reading is done: nine readers, 148 entries in `gaps/`, turned into 31 packages in `round-out.md`.
- In `main`: RO-R3, the known faults (restoring, paid calls, following, eight screens to their drawings) and PK-Q10.
- Written but not through their tests: 17 packages on nine branches, and the tests PK-Q7, Q9 and Q11 on three. `unfinished.md` says how far each is.
- Not begun: 13 packages, PK-Q8, PK-Q12, the 24 audits (`audits.md`), the version to install.

## On a new computer

1. Get the repository into a folder with a short path.
2. It needs Git for Windows (with Git Bash), Python 3, a JDK 17 and the Android SDK. Where they lie in `work/tools`, a file `work/env.sh` holds their paths, and `g.sh` and `putin.sh` read it. `python PRD/tools/build/tools/start.py` says what is missing, writes the SDK's path into `app/local.properties`, and shows the first command. The first build needs internet for the libraries.
3. Open the folder in Claude and say: *Read PRD\tools\build\HANDOFF.md and carry on with the build.*

Nothing else has to come along. Working copies, logs and scratch lie in `work/`, which git ignores and which can be deleted whenever no team is running. Nothing goes into the computer's temp folders.

## What the session does then

1. Reads this file, then `PRD/00-START-HERE.md`. `hints.md` beside this file holds what the sheets don't say, by package. `state.md` is the diary of the build and only needed when something is unclear.
2. Goes on with "What is left" below; packages called RO-… have no sheet, their section in `round-out.md` is the sheet. `python PRD/tools/build/tools/next.py` (what can be built now; it counts the unfinished ones as being built) and `path.py` (the longest chains first).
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
- On 25 December, morning: "I have a weekly reset to use within the next couple of hours. Don't worry about usage. Launch teams of agents, across as many chats as you see fit, but go over the plan once again, round out all the features, expand some one your own based on your analysis as you see fit, after truly everything that the app needs has been done, plan audits of various kinds and run those, then do the fixes they reveal. I will only install the app at the very end."
- On 25 December, 09:50: "Start wrapping this up soon, please. If important things are pending, another account will have to take over so plan a handoff accordingly. Don't keep things in temporary files or folders as the project will be shifted elsewhere." So nothing goes on until they start it again, with the other account.
- Allowed so far: Java 17, Android's command-line tools, platform 37.1, build-tools 36, platform-tools, Gradle 9.7.1 and the app's libraries, downloaded into `work/`, and Google's standard Android SDK licence. Anything else to download, install or accept needs a question first.
- Their plan has a limit per five hours. 17 teams at once used half of it in 30 minutes; five or six at a time last for most of the five hours.
- Questions only when essential; everything else follows from the intent document (its order: Three choices, latest answers, first points, "Suggested" points, then the PRD skeleton).
- The two documents at the top are theirs and stay as they are.
- Only they push to GitHub, into a private repository. Nothing is published, no keys are entered, no real paid service is called from a test. They test the app once, at the very end.

## What only the user can bring

Their keys (typed into the app, never here), a private repository for the desktop copy, the export files (Google Takeout, FocusAnchor, file one and file two), a mailbox for newsletters, and trying the app on their phone in stage 8. `PRD/00-START-HERE.md` lists what is needed when.

## What is left

In this order. Nothing of it changes the plan; it rounds it out.

1. **The twelve branches** (`unfinished.md`). For each: `copy.sh w13 ro-notes-one` takes it out of the bundle, then `git merge main`, then one Sonnet agent with the package's section reads the changes, runs the tests, puts right what fails, looks at its screens, and brings it in with `putin.sh`. All code was written before the first build; most failures are small.
2. **The 13 packages not begun** (`round-out.md`), one per agent. What they wait for: RO-T1, T2, G1, L1, P1 for nothing any more; P2 for N4 and P1; A3 for A2; N5 for N3, A1 and T1; F1 for S2; O3 for O2; D3 for D2, U1, T1 and P2; C1 for N2, P1 and O3; C2 for W1 and C1.
3. **The big tests:** Q8 after Q7; Q12 (speed) last and alone: 2 GB for the tests, no other build, no agent at work.
4. **Three small things** nobody has yet:
   - "Read it for me" marks a video "No transcript" for good even when YouTube only blocks for a while. A block should rest the host for 24 hours, say so, and allow another try.
   - `FactsFromZero.kt`, its call in `AppGraph.open`, its test and the setting `facts.fromZero` can go: version 1 was never installed, so there are no stored rows to renumber.
   - A followed YouTube channel's card says "Not judged yet", because trust goes by site. It should go by the channel's own source.
5. **The 24 audits** (`audits.md`), agent type `auditor`, findings into `found/<name>.md` beside this file; then their fixes, then the short second round named there.
6. **Every screen once more:** the tests draw them (`app/app/build/shots`), `tools/sheet.py` puts them on contact sheets, `PRD/drawings/` shows how they are meant to be.
7. **The version to install:** a signed APK in `To try/` with simple steps (installing, first start, keys, mailbox, files, desktop program). `app/app/build.gradle.kts` reads `ONEAPP_KEY`, the path of a properties file with storeFile, storePassword, keyAlias and keyPassword; `docs/releasing.md` has the rest. The key must never be in git, and the user has to keep it: without it no later version installs over the first one. Also a ready prompt for the two files with their projects and profile (`gaps/upkeep.md`, entry 13), which only they can make.
8. **Stage 8 with the user:** their phone, their keys, their files, the desktop program on their PC. `hints.md`, "Last fine tuning", lists what only a real phone or a real service can show.

## What it costs, and how many at once

Measured on 25 December on a Pro plan. One Sonnet agent for two packages uses 200,000 to 300,000 tokens, about 5 % of a five-hour window and 0.7 % of the week. **At most five agents may be testing at once; others may write meanwhile.** An agent's cache lasts five minutes. When it waits longer for the one build line, its whole history is read again at full price: 2 % of the window each time, against 0.2 % for a short wait. Seventeen at once used up a whole window in 40 minutes, mostly by waiting. One package per agent is cheaper than two. Builds: about a minute for a package's own tests, four to five for `putin.sh`.
