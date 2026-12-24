# Brief: line up the 14 area files

You edit `areas/*.md` in `E:\Focus Anchor v2\PRD`. They were written side by side by different people, who then reported where they lean on each other. Your job: make them agree, with the decisions below. You don't redesign anything and you don't polish wording that works.

**Read first, whole:** `areas/_format.md`, `01-product.md`, `02-architecture.md`, `05-rules.md`, `07-screens.md`, then all 14 area files. Look into `03-data.md`, `06-ai.md` and `starter/core/.../model`, `action/Action.kt`, `settings/Settings.kt`, `starter/app/.../AppGraph.kt`, `starter/data/.../work/Steps.kt` when a name is in question. The shared documents and the starter were changed an hour ago and win over the areas. Don't edit them; if one is wrong, report it.

**Write like the files are written:** plain words, short, exact; "I" is the person the app is for. Never repeat a contract. No file above 33,000 bytes. After every few files run `python tools/check_prd.py` from the PRD folder; at the end it may only list the points of E1 to E3 and W1 to W3.

## New since the areas were written

- Contracts: `Action.BringIn(from: String, count: Int)`, `ClearDigests(before: String)`, `LinkProjects(fromId, toId, on)`, `AddNote.outsideKey`, `SetTaste.weight` null = "let the app decide again"; `AskKind.TASTE`, `AskKind.SLEEP_PROJECT`; `TopicPlan.sitesOnly`, `sitesNot`, `knownDates`; `Source.confirmUrl`; `Source.trialUntil` is gone. Remove every `NEEDS:` that this settles.
- `ask(… , round = "")`: a different word makes it a new question (a split phrase, a month).
- `Http.send(method, url, body, type, headers, …)` for PUT, DELETE, uploads and forms; made in PK-R1 with the rest of `Http`. PK-DK1 no longer writes `Http.kt`.
- `AiDesk.ask(…, notProvider = null)` for a reported card.
- All handlers exist as empty classes and are listed in `AppGraph`; each area has a section there and in the manifest. All permissions and libraries are in. So: packages no longer "add it in AppGraph's list" but "give it its section's arguments"; PK-N7, PK-CH9 don't touch a gradle file; no package writes a permission. `OneApp.kt` is a file of its own. `NightStep`, `FeedsStep`, `StepContext` are in the starter (`work/Steps.kt`).
- `testGraph()`, `memoryStore()`, `FakeNet` exist for tests. Use them in "Passes when" where a fake network or graph is meant.
- `Fits.of` handles other languages itself (R1.4 no longer skips it).

## Decisions

1. **Opened.** A digest or catch-up counts as opened when its screen was open, a card or section of it was tapped on Today, or Today showed it for 5 seconds. One function: `DigestOpens.opened(id)` (PK-D12). Away = no digest or catch-up opened for `catchUp.afterDays`. Same words in app S4.1, digest D1.1, S1.2, L1.2 and wherever else it matters.
2. **One table of the night's steps**, in research R1.1, and nowhere else. Every other area uses these names. In this order, minutes, S = needs searching: `alarm` 1, `moneyback` 2, `feeds` 15 S, `mail` 3 S, `looks` 25 S, `opps` 8 S, `judge` 5, `read` 10 S, `cards` 10, `watched` 4 S (repositories I rely on, shifts, accounts: topics PK-TP8), `dig` 10 S, `outside` 5 S (PK-P16), `projects` 3 (sleep, fade, split: PK-P14), `links` 3 (PK-P15), `topics` 3 (PK-TP7), `sources` 1 (trust learning, sources to suggest), `likes` 1, `study` 4, `posts` 3, `waiting` 1 (questions that fade, the day's AI line), `tidy` 3, `digest` 2, `backup` 10, `desktop` 10 S, `notify` 1. Two-hourly: `picked`, `mail`, `due`, `bignews`, `desktop`, `repos`. Make the table show which package brings each step. If a step above has no package that writes it, add it to the package that fits best.
3. **One function for the line on Today:** app S4.1 `notice()`. Order: money used up; money low; "There's money again." (on the first day a month starts after money was used up or low); no internet 12 h; AI 24 h; sources 7 days; backup: "No backup since Monday." after 48 h, silent while no folder was ever picked; desktop: "No copy on your desktop for 4 days." from `desktop.lateDays`, silent before the first copy. Remove `backupNotice` from notes, `Planner.trouble` and `Gate.notice` as makers of sentences (they may give facts). A backup is late after 48 h everywhere.
4. **Wiring packages.** Screens are drawn piece by piece by several areas, and somebody has to put the pieces in. Add, in the usual form:
   - PK-AP17 · Today, put together (M): next card, timers and check backs (tasks), confirm card (channels), habit and study lines (growth), links waiting (projects), catch-up view, `DigestOpens`. After all of those.
   - PK-AP18 · Log and status, put together (M): log, deleted things and what waits (assistant), AI and money, services and keys (money), backup rows with **Download everything**, **Back up now** and the folder (notes), desktop rows, My profile, What it thinks I like, How it's going.
   - PK-AP19 · How it's going (S): `core/status/Going.kt`, pure, and its queries: the four counts of `01-product.md`. Days opened: `status` row `opened`, detail = the last 60 days it was opened. Time back into a project: from the log, waking by opening to the next thing done in it. Part of B3.3.
   - PK-P18 · One project, put together (M): time (tasks), goals, habits and study with **New goal**, **New habit**, **New study subject** (growth), **Download** (notes), **Look for opportunities**.
   - PK-TP12 · Following, put together (S): sources and newsletters (channels), Opportunities, "Answers". Take these out of PK-TP10 if they are there.
   - PK-N21 · The notes list (M): chips, filter, small pictures, **Bring in my Keep notes**; chip "Ideas for posts" shows posts' `PostIdeasList` above the kept ones. Extends the starter's `NotesScreen`, `NotesModel`, `NoteQueries`.
   Put each screen's hook into `ui/Screens.kt` in the package that makes the screen, and say so in its **Do**. PK-AP1 writes `ui/Screens.kt`: one paragraph per route, blank lines between, unbuilt ones show `Empty("This comes later.")`.
5. **assistant S3.1** also covers S3-04. Its wordings must reach: `SuggestPosts` ("ideas for posts", "what could I post"), `PlanTopic` with kind OPPORTUNITY ("find me a grant for this"), `CorrectTopic` ("less about mining companies", on a topic), `FollowSource` (a link to a channel or feed), `PauseTopic` with a date, `DigDeeper` on what is on screen, "what did I decide about this?".
6. **Opportunities.** topics calls `OppPlan.subject/fitting/make` for kind OPPORTUNITY; the app never pauses or ends such a topic by itself. research: `looks`, `feeds` and the two-hourly work skip topics of kind OPPORTUNITY; step `opps` does their look; `CheckNow` on one calls `OppHunt.look`. digest takes `OpportunityQueries.urgent` (never CLOSED or NOT_FOR_ME) and posts' `Section.of`. **Look for opportunities** sits under More on a project, note, topic and goal; the package that draws that More has it. tasks T3.1: an opportunity and the task it made are announced once, by the task.
7. **research** also: the look calls `Rhythm.next` with topics' `openedShare` and `AfterLook.run`; a `PAUSED` topic with no news gets its monthly look; watches of a project that isn't active are skipped; cards use `KindLines`; feeds use channels' `NewOnes`, `ForumReader`, `sourceAfter`; `sitesOnly`/`sitesNot` are applied; `mail:` items are never fetched; free searches are recorded; paid ones at half pace on `CAREFUL`; a switch of search service or AI provider writes one log line; `CheckNow` ends with `BuildDigest(today)` when there is no digest yet. PK-R19 comes after PK-D10. Route `SourceOf(id)`.
8. **`FindingCard`** (PK-D1) has everything others expect: **Dig deeper** with its cost question and running line, trust and paywall labels with why, "Written by AI", "Back again", "Written again on 5 January" folded, link suggestions from projects PK-P13.
9. `alone.rhythm` and `alone.fileNotes` have two choices, "alone" and "off"; the other `alone.*` have three.
10. A note holds at most 200,000 characters (Android can't read more than 2 MB of a row back, and the log keeps before and after). A longer text becomes several notes, split between paragraphs, "1 of 3".
11. `Question` has three buttons only for `SLIPPING_TASK`.
12. `BringIn` belongs to app B3.4 (its actions table), used by notes N4.1 too. `ClearDigests` to digest D4.1. `LinkProjects` to projects X2.1.
13. app B3.3 lists every `status` id in use: also `opened`, `asked:…`, `big:…`, `next:…`, `box:…`, `money:said`, `looked:<topicId>`, `step:<name>`.
14. `03-data.md`'s last section is loose about a failed update. app B3.2 decides; report the sentence that should stand in 03.
15. The money page (C1.2) shows model, spare models and providers never to use (`ai.model`, `ai.spareModels`, `ai.providersOff`), the limit and "ask above".
16. projects: an opened decision can be withdrawn or replaced (`DecisionState`); check that P2.2 says how.
17. Orders between packages: every `after` names what it really needs, also across areas, without circles. PK-AP12 after PK-AP9 (both touch `OneApp.kt`). A package that extends a file another package makes comes after it.

## Also look for

Anything else where one area expects what no other gives: a function called that no package writes, a screen part nobody draws, a sentence written two ways, a step, status id or route with two names. Fix it if one fix is clearly right; report it if not.

## Report (under 350 words)

What you changed per file in a few words; new package ids; what you decided yourself, one line each with the reason; what you couldn't settle; whether the checker is clean; sizes above 30,000 bytes.
