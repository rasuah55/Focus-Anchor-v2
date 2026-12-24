# Brief for every area writer

You write part of a PRD in `E:\Focus Anchor v2\PRD`. Small AI models (Claude Haiku) will build an Android app from it, one small package at a time, without being able to ask anyone. Your job: turn the user's points and the decisions in your brief into an area file so exact that they can.

## Read first, fully

1. `areas/_format.md`: the form your file must have. Follow it to the letter.
2. `01-product.md`, `02-architecture.md` (the "Shared parts" table above all), `03-data.md`, `05-rules.md`, `06-ai.md`, `07-screens.md`.
3. Contracts in `starter/core/src/main/kotlin/dev/oneapp/core/`: `action/Action.kt`, `model/Rows.kt`, `model/Parts.kt`, `model/Enums.kt`, `settings/Settings.kt`.
4. The example handler `starter/data/src/main/kotlin/dev/oneapp/data/action/NoteActions.kt` and `starter/data/src/main/kotlin/dev/oneapp/data/action/Links.kt`.
5. Your own brief, and every point of your ideas in `reference/intent-points.md`. Those points are the user's own words.

## Which words win

The user's points, then your brief, then the documents, then your own judgement. If a point and the brief clash, follow the point and tell me.

## How to write

- *I, me, my* is the person the app is for. *You* is the builder.
- Plain, short English. No marketing words, no em dashes, no "robust", "seamless", "leverage".
- Depth where a mistake costs something (saving, money, privacy, background work, anything with odd input). Short where it's simple.
- Don't repeat what a shared document or a contract says. Name it: "`05-rules.md`, 11". Say what is particular here.
- Give every word on screen: headings, buttons, empty states, messages, questions. Follow "Words" in `07-screens.md`.
- Give real values in checks: what goes in, what comes out. Made-up names only: projects "Photo book", "Balcony garden", "Tax papers", "Podcast plan"; topics "What moves gold", "Small language models", "Japanese policy".
- Think through what goes wrong: twice the same tap, killed halfway, no connection, empty, huge, other languages (Hindi, Japanese), clock or time zone changed, the thing was deleted meanwhile, the project sleeps, tagged sensitive, AI off, no money.
- Never add a feature no point asks for. When in doubt, leave it out.
- Never invent a table, column, action, setting, permission or library. If something can't be done without one, write the requirement as if it existed, mark the place with `NEEDS:` and tell me in your report. Expect this to be rare.
- Settings by key in backticks, never their number.
- Aim for the size your brief gives. Never above 24 KB per file.

## Packages

- For Claude Haiku: at most 5 files to write, about 300 lines, one kind of work, at most 4 things to read. Name exact files (paths as in `02-architecture.md`), functions with signatures, the example to follow, and the check with its test class: `./gradlew :core:test --tests "dev.oneapp.core.digest.ReturnsTest"`, `./gradlew :data:testDebugUnitTest --tests "…"`, `./gradlew :app:testDebugUnitTest --tests "…"`.
- IDs: `PK-` plus your area's letters and a number, counting up. IDs in the "Shared parts" table are fixed: if one is yours, use it for that part.
- The starter already holds: contracts, `Store`, `NoteActions`, `CommonActions`, the rules listed in `05-rules.md` 1, AI prompts and `AiRequest`, `Envelope`, `Books.kt`, `Asks.kt`, `AppGraph`, `Look`, the basic parts, and as finished examples: a pure function with its test (`digest/Shorten.kt`), a handler with its test (`NoteActions.kt`), screen queries (`data/query/NoteQueries.kt`), a screen with its model and picture test (`app/ui/notes/NotesScreen.kt`, `NotesModel.kt`, `NotesScreenTest.kt`), a night step with its test (`data/work/TidyStep.kt`). Name the matching one under **Read**.
- A package that can't be tested without a phone says what to check by hand on the phone, in numbered steps.

## When you're done

1. Run `python tools/check_prd.py <your area names>` in the PRD folder until it says "All good."
2. Read your file once more as Haiku would, package by package: could you build it without a question? Fix what isn't clear.
3. Touch no other file. Don't build anything. Use the web only where your brief says so.
4. Report in at most 20 lines: clashes between points and brief; `NEEDS:` places; anything another area has to do for yours; anything in the shared documents that is wrong or missing.
