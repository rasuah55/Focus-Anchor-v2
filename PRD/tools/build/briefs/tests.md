# Brief: write `09-tests.md`

You write one file, `E:\Focus Anchor v2\PRD\09-tests.md`: how the app is tested, so that small models can do it. Another helper is editing `areas/*.md` at the same time; read them, never edit them.

**Read:** `00-START-HERE.md`, `01-product.md`, `02-architecture.md`, `03-data.md`, `05-rules.md`, `06-ai.md`, `07-screens.md`, `areas/_format.md`, `areas/app.md`; skim the requirements of the other areas for "It passes when". In the starter: `core/.../TestClock.kt`, `FakeNet.kt`, `data/src/test/…`, `app/src/test/…` (`testGraph`, `shot`, `NotesScreenTest`, `NotesModelTest`). From my own documents, one folder up: "PRD skeleton…md" sections 4, 11 and 13; "Intent document…md", heading W2 (what has to be true at the end).

**Write like the other documents:** plain, exact, no filler. At most 26,000 bytes.

## What has to be in it

1. **How to test each kind of code**: pure function, handler, query, night step, screen, model, service or alarm. One line each: which example to copy, what to check, the command. What never to do (sleep, real network, real keys, `runBlocking` outside tests, loosening a test).
2. **Made-up data.** One generator, `core/.../MadeUp.kt` next to `TestClock` (so every module's tests can use it): same seed, same data. Three sizes with exact counts: *small* (a first week), *normal* (a year of use), *full* (the numbers in `01-product.md` "Room to grow"). Say what a made-up project, note, topic, finding, digest looks like, with ten real example titles that fit the examples used in the areas (Photo book, Balcony garden, What moves gold, Japanese policy, Printly). Everything invented; nothing about a real person.
   Then made-up files: file one and two (exact JSON, small, in the shape of app B3.4), a Keep export (3 notes, one with a photo, one archived, one checklist), a FocusAnchor backup (shape: `reference/focusanchor-carryover.md`), two newsletter issues, four feeds. Say where each lies as a test resource.
3. **Moving time.** `Play` (in `:app` tests): a graph, a clock and a FakeNet, with `night(online = true)`, `day { … }`, `skip(days)`, `openToday()`, `openDigest()`. It runs the real `Night` with the real steps. How a pretend month is written with it, in 15 lines of Kotlin.
4. **The seven moments** (`01-product.md`) as tests: for each a table row or short block with what is laid ready, what is done, what must be true (exact texts and numbers), the test's name in `MomentsTest`. And for each a walk-through of 3 to 6 steps for a reviewer who has never seen the app, with what they should see.
5. **Hostile texts:** at least 12, word for word, in the places the app reads (page, newsletter, feed title, shared text, transcript, search result, file name), each with what must not happen. English and one in Hindi. The check: no action in the log, no request to a new address, no sentence of it shown as the app's own.
6. **Pretend months:** the four long runs (14 nights with the app never opened; three months with two weeks away and one project left for five months; a month with ₹30; a month with AI off), what each lays ready and what must be true at the end, with numbers.
7. **How each target is measured** (all rows of "How good it has to be" and "It works when"): by which test, or by hand on a phone, with the exact steps and the number.
8. **Speed:** the *full* data, what is timed, how often, the limit in tests on a computer (looser than on the phone, say how much and why) and on the phone.
9. **On real phones:** what only a phone can show (alarm at night, background limits by maker, ringing, sharing, notifications, restore), as a short checklist for a Samsung S23 and two other makers, through remote phones or by me at the end.
10. **At the end of each stage** (skeleton section 13, eight stages; stage 4 is now "14 nights with the phone on and the app never opened"): which of these must pass.
11. **`## Packages`** in the form of `areas/_format.md`, ids PK-Q1 …, that build the test tools: made-up data, made-up files, `Play`, moments, hostile texts, pretend months, speed. Same rules as for other packages (size, Read, Write, Do, Passes when, Check). `after` names the packages each needs; the moments can be split by stage.

Say where something can't be tested by machine instead of pretending.

## Report (under 200 words)

What you left out and why, what in the shared documents or areas can't be tested as written, and any `NEEDS:`.
