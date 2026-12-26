# Rules for every agent that works on a fix plan

You are a builder with little context. Read this file, then **one** plan (`01-…md` to `11-…md`), then do **one task of it at a time**. Everything is decided. Where a plan gives words, names or numbers, copy them letter by letter.

## Where things are

`UI` = `app/app/src/main/kotlin/dev/oneapp/app/ui` · `TEST` = `app/app/src/test/kotlin/dev/oneapp/app` · `CORE` = `app/core/src/main/kotlin/dev/oneapp/core` · `DATA` = `app/data/src/main/kotlin/dev/oneapp/data`.

Line numbers in the plans were taken on 26 December 2026 at commit `9bcc9b7`. Earlier fixes move them. **Always find the place again with `grep -n` on the quoted code; never edit by line number.** If the quoted code is nowhere, stop that task and report "code has changed: <what you searched>".

The numbers such as `C07` name the problem. The first letter is the file in `To try/Problems by group/` (C = 02, W = 03, P = 04, T = 05, S = 06, E = 07); the number is its place in that file, counted from the top. You don't need to open those files: the plan repeats each problem.

## Start (once per group)

```bash
cd "<project folder>"
git branch fix-01 claude/project-thread-zod2yz      # 01 = your group's number; start from the branch your lead names if it is another
bash PRD/tools/build/tools/copy.sh w1 fix-01        # makes work/w1; work only there
cd work/w1
```

The computer needs JDK 17, Python 3 and the Android SDK (platform 37.1). `python PRD/tools/build/tools/start.py` says what is missing. The very first build needs the internet: `ONLINE=1 bash g.sh :core:test`. A computer that can't reach `dl.google.com` can't build the app: stop and say so. Don't download or install anything else; ask first.

## Each task, in this order

1. Read the task. `grep -n` the quoted code. Read 30 lines round it with `sed -n`. Nothing more.
2. Write the test the task names. Copy the frame of the test class it goes into: same annotations, same `@Before` and `@After`.
3. Change the code as the task says. Nothing else: no tidying, no renaming, no "while I'm here".
4. `git diff --stat`. A file the task doesn't name is there? Take it back.
5. Build and test only the classes the task names, from your copy, with a timeout of 600000:
   `bash g.sh :app:testDebugUnitTest --tests "dev.oneapp.app.ui.tasks.TasksScreenTest"`
   Modules: `:core:test`, `:data:testDebugUnitTest`, `:app:testDebugUnitTest`, `:desktop:test`. Never call `gradlew` yourself.
6. Red? Fix all errors of the run at once, then run only the failed classes again. After **two** failed tries at the same error: `git stash`, go on with the next task that doesn't need this one, and report the first error and what you tried.
7. Green? `git add -A && git commit -m "Fix 01-T3: <what it does now> (C07, C08)"`. One commit a task. Don't push and don't run `putin.sh` unless your prompt says so.

At the end of the group: run every test class the plan's last section lists, once. Then report: a table `problem · done / not real / not done · commit or reason`.

## A problem marked `?` ("only seen on the emulator")

Nobody will check these by hand on a phone, and the owner must not be asked to. Settle each one yourself, in this order, and stop at the first step that gives an answer:

1. **Read** the code the plan names. If the code can't do what was seen, that is the answer.
2. **Test.** Write the test the plan gives. It does what the tester did and checks what should have happened.
3. The test **fails**: the problem is real. Do the fix the plan gives; the test must then pass.
4. The test **passes** on the unchanged code: the problem isn't in the app. Keep the test, change no code, and write in your report: `C28 not real: <test name> passes`.

Never "fix" something whose test passed before your change. The emulator run (`.github/workflows/ux.yml`) costs the owner money: never start it, and never change `PRD/tools/ux/start`.

## Tests

- A screen test: `@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi")`, `@get:Rule val compose = createComposeRule()`. Show a screen with `compose.setContent { OneTheme { … } }`, or `compose.shot("name", dark = false, textSize = 1f) { … }`, which also draws a picture into `app/app/build/shots/`. Call one of the two **once** per test.
- A model test: `mainInPlace()` in `@Before`; `endModels(); graph.db.close()` in `@After`; `val graph = testGraph()`. Wait with `runBlocking { withTimeout(30_000) { model.state.first { … } } }`, never with a sleep.
- Two test files hold several classes. `ui/box/BoxScreenTest.kt`: `BoxModelTest` (with a model), `BoxCheckTest`, `BoxInTheAppTest`, `BoxPicturesTest` (pictures). `ui/tasks/NextCardTest.kt`: `NextCardPictureTest`, `NextModelTest` (with a model), `TimeModelTest`. `--tests` needs the class, not the file. Put a new test into the class that already has the same kind.
- New classes and files that a plan makes don't exist until its task is done; grep for the plan's own test names finds nothing before that.
- After a change to how something looks: draw it light, dark and at `textSize = 2f`, open the three pictures with your Read tool, and check: nothing cut, nothing on top of something else, the words as in the plan. If you can't see pictures, say so in the report, and rely on `assertIsDisplayed()` and the test's bounds.
- `compose.checkRules()` checks that a screen has at most one filled button and one question.
- An old test that fails because it looks for words **this plan changes**: put the new words into it. The plan's words "old tests to change" name them where known; find others with `grep -rn "old words" app/*/src/test`. An old test that fails for any other reason is right and your change is wrong. Never delete, skip or loosen a test.

## What you must not do

- No change to the database (no new column, table or migration), to `AndroidManifest.xml`, permissions, libraries, `libs.versions.toml` or Gradle files. A plan never needs one. If you think it does: stop and report.
- No new kind of `Action`, unless the plan gives its exact code.
- Colours, sizes and type only from `Look`. `Look.colors.accent` means "tap here" and nothing else. At most one `MainButton` on a screen or sheet.
- Everything that changes something stored goes through `graph.runner.run(Action…)`, so that it can be undone. Never write to the database from a screen or a model in another way.
- No real keys, no paid service, no real network in a test. Never print or store a key.
- Don't edit anything in `PRD/` or `To try/`. Report instead what should change there. The two documents at the top of the project folder belong to the owner.
- Write words in plain English, short, sentence case. No dash "–" or "—", no exclamation mark, no "please", no "successfully".

## Words all plans share

| Meaning | Word |
| --- | --- |
| the thing at the bottom of every screen | the box |
| a panel that slides up | sheet |
| a message with Undo after a change | message (`UndoLine` in code) |
| a small tappable pill | chip |

## The order of the groups

**Before everything else: 11-T1 (a download of everything that may be empty), 10-T1 (keys) and 09-T1 (the count when a project is deleted). They need nothing from others.** Then 01, 02, 03, 04 first and in this order: they change shared parts the others use. Then 05. Then 06 to 11 in any order, also at the same time, each in its own copy. Every plan lists in its first section what it needs from others. If a part it needs isn't there yet (grep finds nothing), do the tasks that don't need it and report the rest as "waits for 02-T1".
