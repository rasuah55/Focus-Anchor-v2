# Handoff: where the build stands and how to go on

**25 December 2026, evening.** One repository holds everything: the two documents of the user, the PRD, the drawings, the app with its whole history (`app/`), and these notes. What is finished is on `main`; three branches with unfinished tests are in `unfinished.bundle` beside this file.

**The app is ready for the user to install.** Every feature of the plan is in it, and the round after it as far as it was built (21 of 31 packages). On 25 December the user found that the build had become more complicated than it needs to be, and agreed to this:

- The packages not begun are **on hold**, not to be built unasked: RO-F1, L1, T2, N5, P2, O3, D3, A3, C1, C2. They stay written down in `round-out.md`. Of C1, item 1 is in (what is made from something sensitive is sensitive).
- The 24 audits became four, done: data and backups, the limit on spending, what leaves the phone, the version to install. What they found and didn't put right is under "Known, and left" below.
- After installing it, the user found Settings and the keys hard to find. In since then: a gear beside the box, keys first, search that finds settings, and DeepSeek's own web search with its key (searches only; the AI stays on OpenRouter). `To try/Guide.md` maps every screen. Blind testers (`PRD/tools/ux/README.md`) show what is hard to find; the user picks from their list what is changed next.
- **What the user runs into on their phone decides what is built next.** One or two agents at a time, small changes, no new rounds of their own.

## Now: the list of problems is made (26 December 2026)

**Begin here.** The user tried version One 0.1.2 on their phone and wants the app tested before more is built. In their words: "For now: only emulation, screen-by-screen testing, and writing in a list. We'll define how to use that list later." and "After the list of problems has been made and emulations are done, we're moving to a new chat." Both are done:

- `To try/Problems.md`: 4,155 confirmed problems (confirmed by a second look of the AI, not by a person), by screen and by feature, repeats kept on purpose ("don't start removing repeats yet"). First the user's own two, then the crash.
- `To try/Problems, not confirmed.md`: 5,091 more, and the controls that no tester got to.
- `To try/Feature results.md`: each feature with its result and reason.
- `PRD/tools/ux/found.jsonl.gz`: the same as data, with what was done just before each fault. Work with this one, by script: the lists are too long to read whole (1.4 and 1.6 MB). `make_list.py` writes the lists from it. The pictures of every step are on the runs' pages on GitHub (UX test, 26 December) for 30 days.
- All 44 screens and 781 features were tried; 284 more can't be tried on an emulator (`left-out.json`). It cost $5.66 of DeepSeek credit in all; $2.63 of the user's $10 budget is left in the account.

**Only the crash (`OppSources.kt:69`) has been put right.** The rest is untouched. The list is sorted into 22 groups in `To try/Problems by group/` (start with `00 Overview.md`); repeats are still in it, except in a cleaned group. `PRD/tools/ux/tag.py` did it: `tags.json` holds DeepSeek's answers, `tags-by-hand.json` the corrections, `clean/` the reviewed lists, written by hand, `python3 tag.py write` writes the files again. "Cut off or covered", "Words that don't explain themselves", "Something promised isn't there", "Tapping does nothing", "Can't see what is on or chosen" and "It does something else than asked" are reviewed and cleaned: repeats and false alarms are out, and what was learned stands at its top (`refined.json`: the cause of each line of the first). Next, with the user, in this order:

1. Refine the groups and bring repeats together ("We'll refine and deal with the repeats later"). Wait for their word. Their own two problems are to be put right later too.
2. Put right what the user picks, small changes at a time.
3. Revise `To try/Guide.md`, and give it to the AI helper inside the app, so it can answer "how do I …".

**Ready on the branch `claude/keen-turing-ikjy9u`, not merged or released yet:** the + offers Note, Task, Reminder, Project, Habit, Photo; a task with a time reminds; the money limit and the digest's time can be typed; clearer key labels; the search services can be put in order. The user merges and starts **Release** when they wish. After these changes the tests that touch them passed; the full run before had 2 failures, both an old expectation, since adapted. The full run was not repeated.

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
- On 25 December, evening: a cloud session pushes to its own branch (`claude/keen-turing-ikjy9u`), and the user merges it into `main` themselves. The repository was public for the work; they make it private. Nothing is published, no keys are entered, no real paid service is called from a test. They test the app once, at the very end.

## What only the user can bring

Their keys (typed into the app, never here), a private repository for the desktop copy, the export files (Google Takeout, FocusAnchor, file one and file two), a mailbox for newsletters, and trying the app on their phone in stage 8. `PRD/00-START-HERE.md` lists what is needed when.

## What is left

1. **The user installs it.** They make a signing key, put it into the repository's secrets, and start the workflow **Release** (`.github/workflows/release.yml`, `app/docs/releasing.md`). The first real run of the workflow is theirs; its steps for the key and the signing were run here with a throwaway key. `To try/Install.md` has the steps.
2. **How it looks.** The user called the look and feel one of their biggest gripes. Seen on the drawn screens, to be decided with them once they have used it: on Notes, nine filters and groups without a heading stand above a few notes; on Today, uneven gaps, the project's name said twice in a row, "All tasks" looks like a stray line, and the first day is nearly empty.
3. **On their phone, with their keys and files:** `hints.md`, "Last fine tuning", lists what only a real phone or service can show. The desktop program has to be built on Windows (`gradlew :desktop:appImage`) and was never started by anyone.

### Known, and left

- "Read it for me" marks a video "No transcript" for good even when YouTube only blocks for a while.
- A followed YouTube channel's card says "Not judged yet", because trust goes by site and not by channel.
- A question typed into the box about my things: leaving the screen before the answer pays for it and loses it.
- A dig that is cut off by the phone starts again from the beginning and is paid again, within the month's limit.
- A project made from a note that is marked sensitive only later isn't marked by it.
- A sensitive goal's search for opportunities asks for a few words, and the goal's page seems to have no place to type them (from reading the code).
- A photo-import zip made to be harmful could crash the import. Very large backups were not tried.
- `FactsFromZero.kt`, its call, its test and the setting `facts.fromZero` can go: no version 1 was ever installed.
- The branches `pk-q7`, `pk-q9` and `pk-q11` (`unfinished.md`) hold tests that don't pass yet; `pk-q9` (hostile texts) is the one worth finishing first. PK-Q8 and PK-Q12 (speed) are not begun.

## What it costs, and how many at once

Measured on 25 December on a Pro plan. One Sonnet agent for two packages uses 200,000 to 300,000 tokens, about 5 % of a five-hour window and 0.7 % of the week. **At most five agents may be testing at once; others may write meanwhile.** An agent's cache lasts five minutes. When it waits longer for the one build line, its whole history is read again at full price: 2 % of the window each time, against 0.2 % for a short wait. Seventeen at once used up a whole window in 40 minutes, mostly by waiting. One package per agent is cheaper than two. Builds: about a minute for a package's own tests, four to five for `putin.sh`.
