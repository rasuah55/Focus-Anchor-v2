# Second round: what two audits found

Same rules as in `lineup.md`. The shared documents and the starter changed again; they win. Some areas changed too (design decisions from the drawings), so look at a passage before you replace it. The limit for a file is now 34,000 bytes. Keep each change as small as it can be. At the end `python tools/check_prd.py` says "All good." and `python tools/make_lists.py` prints no UNKNOWN and no CIRCLE.

## From half A

1. **Photos from inside the app.** PK-A8 comes after PK-N7 and draws the box's **+**: **Take a photo**, **Choose photos** (10 at most, Android's own picker and camera, no permission); small pictures above the field; saved with what I type as one note (`PhotoFiles`, `AddNote`). The camera needs a `FileProvider` entry: notes' manifest section. Say it in N1.1 "What I see" too.
2. **Bringing in and restoring later.** PK-AP18: rows **Bring things in** (`Import`) and **Bring back a copy** (`Restore`) under "Backup and desktop". N3.2: when the app isn't empty, one question first: "This replaces everything here with the copy. What's here now is kept in a file first." **Replace it**, **Leave it**; that file goes to the backup folder, or `files/before-restore/` without one.
3. **First day.** S1.1: "Your first digest will be here tomorrow morning." is Today's first line, with the same arrow to Log and status.
4. **All tasks.** Under Next a muted line **All tasks** opens `Tasks` (S4.1; PK-AP17 draws it; PK-AP6 leaves its place).
5. **AI and sensitive things** (C3.2's table, P2.1, T1.3, PK-P17, PK-T10): `back` and `split_task` on something sensitive don't run by themselves. The rules' answer shows, and beside it **Use AI for this**; that tap is the yes; it goes alone with `sensitive = true`. `answer` and `understand` ask first, as now.
6. **Lock screen.** PK-T12 asks `Sensitivity.of` for the running timer and the ringing screen, and uses T3.1's words for sensitive things. C3.2 quotes exactly those words.
7. PK-G8 and PK-G9 also write `GrowthSection.kt`: folded "Habits" and "Study" with a way to every habit and subject, not only today's. Order them.
8. **First goal, habit, study subject.** Under **More** on Projects: **New goal**, **New habit** (PK-P18). Under **More** on a topic: **Study this** (PK-TP12). In the box by rules (S3.1's list): "new goal: …", "new habit: … 4 times a week", "study …".
9. **X3.1.** PK-R15 and PK-A6 come after PK-P4, call `known()` first and show what it gives under "Already found" (R1.2 and S3.2 say so).
10. **P3.1.** After I put a note right (PK-N9, PK-N10), `applyUpdate` runs for it.
11. **T1.1.** A later `doOn` keeps a task out of the short list; it stays under "more", by date.
12. PK-P18 comes after PK-A9; **Delete** opens its sheet.
13. PK-D1 and PK-O7 show my lines about the thing, newest first (N1.7).
14. **S4.1.** Today's first line is `standing()` worked out from what is there now, not the digest's copy: PK-AP5 gives its numbers, PK-AP6 comes after the package that writes `standing()`. The digest screen shows its own.

## From half B

15. R1.1, "Killed": the starter's `RunBook` now remembers every finished step, so a step left out on a restart hides nothing. Nothing to change but the wording, if it says otherwise.
16. PK-R13, PK-R15 and PK-DK11 also write `app/AppGraph.kt` and register `looks` and `due`, `dig`, `repos`.
17. **The network in the app.** New **PK-R22 · The network in the app** (S, after PK-R1): `data/.../RestStore.kt` (`RestBook` in `status`), and `pacer`, `http` in AppGraph's research section. New **PK-R23 · Searching in the app** (S, after PK-R3, PK-R22, PK-M1): `data/.../SearchStores.kt` (`SearchMeter`, `SearchMemory`, words as in PK-R13 now), `searchDesk` in AppGraph. PK-R13 drops them and comes after PK-R23. Everything that needs `graph.http` or `graph.searchDesk` comes after its package (desktop sending, notes' small jobs, AiDesk, following a source, …).
18. **Lists that aren't feeds.** New **PK-R24 · Lists that aren't feeds** (M, after PK-CH1): `core/.../feeds/ListReader.kt`, `ListReaderTest.kt`: `object ListReader { fun read(bytes: ByteArray, url: String, title: String, today: LocalDate): Feed }`.
    - Starts with `{` or `[`: the first list of objects found level by level. Title: first of `title`, `story_title`, `name`, `full_name`, `im:name.label`, `id` with a "/" in it, else the first sentence of `text` or `content`, 120 characters. Address: first of `html_url`, `url`, `link`, `story_url`, `canonical_url`, `primary_location.landing_page_url`, `doi`; Hugging Face and OpenRouter models: their page from the `id`; an object inside (`paper`, `post`, `story`) counts as the thing itself. Day: first of `created_at`, `createdAt`, `published_at`, `publishedAt`, `publication_date`, `published`, `created`; ISO, seconds or milliseconds. Text: `description`, `summary`, `abstract`, `text`.
    - Two columns of comma-separated values with a day in front (FRED): one item, title "10-year real yield: 2.11", text "2.11 on 4 January, 2.05 a month before.", key with the day.
    - A web page: links of the same site inside its main part whose address is longer than the list's and whose words are 4 or more, 40 at most; a day next to it if there is one.
    - Nothing usable: `NotAFeed`.
    Tests: one small sample per shape. PK-R20 comes after it: `FORUM` that isn't JSON goes to `FeedReader`, `API` and `PAGE_LIST` to `ListReader`; every address goes through `movingDays` (starter `First.kt`). A `spare` source isn't read until another of its topic turns `BROKEN`.
19. PK-A8 comes after PK-TP9: `PlanTopic` opens the plan sheet. PK-TP12: **Follow something new** opens the box with **Follow** chosen. R2.1 says so.
20. PK-D11 works out `importance` again for all `NEW` findings, now with their links and surge (`05-rules.md` 6), before arranging.
21. PK-R14 comes after PK-P5 and runs `LinkGuess` before `cards`, so a card knows the project it helps.
22. PK-D6: a topic's first findings are never held back (`05-rules.md` 10, step 2 now says so).
23. R1.1, "Time limit": a night begun later than 20 minutes before the ready time jumps to `tidy` 10 minutes after its start.
24. PK-R13: each look is a `run` row, `runs.run(RunKind.ONCE, topicId)`; `watched` and `AfterLook` take the topics looked at from those rows.
25. **Away.** While I'm away (05, 12) the digest's notification stops; reminders and deadlines I'm interested in go on. T3.1 and PK-T3.
26. R1.1: no night is due before the first start is done (`status` `first:end`).

## Report (under 200 words)

Which numbers are done, where you did it differently and why, sizes above 33,000 bytes, checker and lists clean or not.
