# Start here

This folder is the full PRD for one phone app that holds my notes, keeps projects easy to return to, follows my interests in the background, finds opportunities that fit me, and suggests what to post. A small program on my desktop keeps a copy.

It is written so that small AI models can build the app piece by piece, without asking me anything.

**Two words.** *I, me, my* = the person the app is for. *You* = whoever is building or checking.

## What is in here

| File | What it holds | Read it when |
| --- | --- | --- |
| `01-product.md` | What it's for, the twelve rules, the words, the seven moments, what it may do alone, targets | Once, before your first package |
| `02-architecture.md` | Modules, where code goes, background work, permissions, code rules | Once, before your first package |
| `03-data.md` | What the tables mean, saving, log and undo, bin, photos, search, backup format | Your package touches data |
| `04-actions.md` | Every action: what it changes, its line in the log, who may run it | Your package handles or calls an action |
| `05-rules.md` | The shared calculations: words, same story, scores, rhythm, digest forms, budget | Your package names one of them |
| `06-ai.md` | AI jobs with prompts, providers, privacy, money | Your package calls AI |
| `07-screens.md` | Look, parts, navigation, every screen with its exact words | Your package draws something |
| `08-first-topics.md` | The topics and sources the app starts with | Packages about following |
| `09-tests.md` | How to test, made-up data, moving time, the seven moments as tests | Every package |
| `10-build-plan.md` | The work packages in order. **Your work comes from here** | Always |
| `11-decisions.md` | What was decided without me, with reasons | You are about to decide something |
| `12-coverage.md` | Every point I made, and the requirement that covers it | Checking |
| `areas/*.md` | The requirements, area by area | Your package names a section |
| `drawings/` | Every screen as a picture, and the seven moments step by step on them (`moments.md`) | Your package draws something |
| `starter/` | A project that already builds: contracts, saving with undo, the shared rules, one finished example of each kind of code, all tested | You copy it once, in package 0 |
| `reference/`, `research/` | My points numbered, parts of FocusAnchor, tested facts about services and sources | Only when a package names a file |
| `tools/` | `pack.py PK-T1` prints everything one package needs on one sheet; `check_prd.py` finds gaps between points, requirements and packages; `make_lists.py` rewrites the lists in 04, 10, 11 and 12 | Before each package; after a change to the PRD |

## Which words win

1. My own words: the intent document, in the order its Handover tab gives.
2. The Kotlin contracts in `starter/core` (`model`, `action`, `settings`) for every name, type, default and number in them. The documents explain them and never repeat them.
3. The area file, then the shared documents.
4. `10-build-plan.md` for the order of work only.

If two of these disagree, follow the higher one and add a line to `11-decisions.md`.

## How to work, if you build

1. Take the next package from `10-build-plan.md`. Do one package at a time.
2. Run `python tools/pack.py <package>` in this folder. The sheet it prints has the package, its requirements and the parts of the shared documents they lean on. Look at the example file it names before you write anything.
3. Write only the files it lists under **Write**. If another file has to change, change as little as possible and say so in your report.
4. Write the tests from **Passes when** first. Then the code. Use the exact words, numbers and names given.
5. Run the commands under **Check**. All of them have to pass, including tests from earlier packages.
6. Report in five lines: what you built, which tests cover it, what you changed outside your files, what you decided, what is left.

**Never:**

- change, skip or loosen a test to make it pass. If a test is wrong, stop and report why;
- add a library, a permission, a table, a column, an action or a setting that isn't in the contracts. If you can't do without one, stop and report;
- put a key, a password, an address of mine or anything from my notes into code, tests, logs or a report;
- call a real paid service from a test;
- use `System.currentTimeMillis()`, `Date()` or `LocalDate.now()`. Ask `AppClock`;
- write to a kept table other than through `Store`;
- add anything no requirement asks for.

**When something is unclear:** look in the area file, then `11-decisions.md`. Still unclear? Take the first of these that points one way, and add a line to `11-decisions.md`: my data can't be lost or exposed; it costs less; it asks less of me; it can be undone; it's simpler to build and keep going. Stop and report only if every choice would cost more than ₹2,000 a month, lose or publish something of mine, or go against my words.

**When you are stuck:** after two failed attempts at the same error, stop. Report the command, the first error, what you tried and what you think is wrong. A larger model takes over from there.

## Who does what

| Work | Model |
| --- | --- |
| Packages marked **S** (one function, one handler, one screen from a finished pattern) | Claude Haiku |
| Packages marked **M** (several files that have to fit together) | Claude Haiku, checked by Claude Sonnet before the next one starts |
| Packages marked **L** (background work, sync, restore), and anything handed back twice | Claude Sonnet |
| The audit at the end of each stage | Claude Opus or Sonnet, in a fresh session that didn't build the stage |

## The machine

- JDK 17, Android SDK platform 37.1 and build-tools 36. Put the SDK's path in `local.properties` as `sdk.dir=…`; that file is never committed.
- `./gradlew :core:test` takes seconds. Run it all the time.
- `./gradlew :data:testDebugUnitTest` runs database tests without a phone. `./gradlew :app:testDebugUnitTest` runs screen tests, also without a phone, and leaves pictures in `app/build/shots`.
- `./gradlew :app:assembleDebug :desktop:build` makes the app and the desktop's program.
- On Windows use `gradlew.bat`, or `./gradlew` in Git Bash.

## What I hand over, and when

| Before | What |
| --- | --- |
| Stage 2 | FocusAnchor's backup file, the Google Takeout file, two private repositories (code, sync), and a key that only opens the second |
| Stage 3 | File one: the list of my projects |
| Stage 4 | A new mailbox for newsletters, keys for two search services, and file two: the radars' interests, my profile and opportunities still open |
| Stage 4, if I like | Two weeks with a tiny test app on my phone (PK-Q14) that only records whether the phone wakes on time. Nothing waits for it |
| Stage 5 | An OpenRouter key with a spending limit, automatic top-up off, zero data retention on |
| The end | The app and the desktop's program, each installed once |

The shapes of files one and two are in `areas/app.md`, so the AI that makes them knows what to write. Until they arrive, build and test with the made-up ones of `09-tests.md`.
