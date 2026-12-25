# Working state (for me, survives compaction)

## Goal
Turn the PRD skeleton + intent doc into a PRD in `E:\Focus Anchor v2\PRD\` detailed enough for Haiku agents to build from.
User: ask only when essential. Delegate to simpler models. Source files stay untouched. All local, nothing published.
Pro plan: watch usage (mcp__ccd_session_mgmt__get_usage). Agents write to files, report < 200 words.
System asked: keep slow commands short, run independent slow parts in parallel / background.

## Output layout (E:\Focus Anchor v2\PRD\)
00-START-HERE.md, 01-product.md, 02-architecture.md, 03-data-model.md, 04-contracts.md, 05-settings.md,
06-rules.md, 07-ai-jobs.md, 08-screens.md, requirements/*.md (one per area), 09-sources.md + starter-topics.json,
10-desktop-and-sync.md, 11-tests.md, 12-build-plan.md, 13-decisions.md, 14-traceability.md,
reference/focusanchor/*, research/*, starter/ (verified empty project)

## Decisions so far
- Native Kotlin + Compose. 4 modules: :core (pure JVM: rules, parsers, network clients, AI prompts, crypto), :data (Room), :app (Android), :desktop (JVM program).
- applicationId dev.oneapp.phone (never changes when the name is chosen); display name = one string, placeholder "One".
- minSdk 33, targetSdk 36, compileSdk 37 (check with android-platform.md). JUnit4 everywhere. Manual DI (AppGraph), no Hilt.
- Room 2.8.5, FTS4 unicode61 on one search_entry table. Robolectric 4.18.1 with @Config(sdk=35) because JDK 17.
- One write path `Store.write{}`: every user-data change makes a log entry + row images (before/after JSON) -> powers undo, note history, desktop sync (rev counter).
- Undo = field-level revert only where current value still equals the action's after value.
- Actions catalogue shared by buttons, in-app AI and log.
- GitHub sync through assets of one release ("mailbox") in a private repo: deletable without git history. AES-256-GCM, PBKDF2-SHA256.
- One export format everywhere: zip/folder with manifest.json, data/<table>.jsonl, photos/<sha>.jpg, readable notes/*.md, projects/*.md.
- AI: OpenRouter, default model deepseek/deepseek-v4.1-flash-1214 (37 ZDR providers on 22 Dec 2026; in $0.02-0.07, out $0.10-0.50 per M).
- Nightly run by exact alarm + foreground service; WorkManager as safety net; boot receiver; catch-up on open.
- Desktop program: Kotlin JVM, jpackage app-image, per-user startup, tray icon.

## Starter project
scratchpad/starter , private SDK in scratchpad/sdk, Gradle 9.7.1, AGP 9.5.3, Kotlin 2.5.0, KSP 2.3.16, BOM 2026.12.00.
Goal: `gradlew :core:test :data:testDebugUnitTest :app:testDebugUnitTest :app:assembleDebug :desktop:run` green -> copy to PRD/starter without build outputs/local.properties.

## Research agents (files in PRD/research)
done: keep-takeout.md, post-platforms.md
running: android-platform, sources-finance, sources-tech, sources-opportunities, search-services, rules-from-projects, channels-and-newsletters, reference/focusanchor-carryover.md, returning-and-look

## Progress log
- contracts/ (scratchpad) holds model/Enums.kt, model/Parts.kt, model/Rows.kt (all tables, room annotations, live in :core via room-common), action/Action.kt (72 actions). Still to write: settings/Settings.kt, then docs.
- Build 1: core/data/desktop OK (Robolectric FTS4 test ran on Windows), app failed: Compose needs compileSdk 37.1 -> `compileSdk { version = release(37) { minorApiLevel = 1 } }`, install platforms;android-37.1.
- ALL docs must treat the Kotlin files in PRD/starter as the single truth for tables, enums, actions, settings.

## Research results (read the files for detail)
- android-platform.md: exact alarm (USE_EXACT_ALARM) -> receiver -> startForegroundService type specialUse + partial wakelock + checkpoints; set next alarm first; WorkManager periodic 6h for feeds (<10 min runs) and as catch-up; user timers = setAlarmClock; re-register at boot; targetSdk 37; Samsung sleeps apps after ~3 days unused, deep sleep 16 days, documented intent opens never-sleeping list; phone-setup checklist; ShareActivity; SAF tree for backup (user re-picks after reinstall); Keystore AES-GCM directly; ML Kit bundled sends usage metrics (decision: strip com.google.android.datatransport components in the manifest, test asserts they are gone; fallback Tesseract); adb install; Auto Blocker may block.
- search-services.md: Exa first ($10 credit/month = ~2,500 lite searches, no card, date filters), Tavily second (1,000/month), Brave fallback; Google CSE closed; Google News RSS, Bing News RSS, HN Algolia, Crossref, arXiv, Wikipedia, OpenAlex free; GDELT/Google News 429 on bursts -> pace per host. OpenRouter fee 5.5% (min $0.80); key limit resets monthly; free models 50/day (<10 credits) else 1000/day.
- returning-and-look.md: tiers <3 days nothing, 3-13 next line, 14-59 + where left off + open counts, 60+ + purpose, outside changes, decisions. Opening a project does not reset the gap. "Maybe next:" for guesses. Noto Sans/Serif + Devanagari (OFL). Tokens with contrast computed.
- sources-finance.md/.json: 123 entries, 121 URLs, 12 topics, 44 institution feeds. Parser needs redirects, gzip, undated items, future dates, Japanese text. Mark stale feeds failed. IMF/OECD/SSRN/PIIE block plain clients.
- sources-opportunities.md/.json: 16 work, 15 funding, 11 gaps, 14 events. FX open.er-api.com, fallback fawazahmed0. HTTP 200 for closed items on some sites. JSON-LD Event / JobPosting validThrough.
- keep-takeout.md, post-platforms.md done (IG carousel 10 vs 20 unsettled, Substack Notes limit unknown).
- reference/focusanchor-carryover.md: backup format, habits math with worked examples, study, pick for me (old one is uniform random; H4 needs new logic), goals, breadcrumbs, tagging prompt. No real backup tested.
- still running: sources-tech, rules-from-projects, channels-and-newsletters.

## More research results (all in; only channels-and-newsletters still running)
- sources-tech.md/.json: 126 entries, 14 topics. Reddit dead -> web search only. GitHub: `/repos/{o}/{r}/stargazers/history` gives star velocity, no token: 60 core/h, 10 searches/min; use a read-only token if given. Bluesky search on api.bsky.app. Google Play has no new-apps feed; IzzyOnDroid. Phone prices: Gadgets360 (feedburner), TelecomTalk, News18. Dated query URLs in JSON must be recomputed each run.
- rules-from-projects.md: same story = title score 0.86 within 6 h (AI News Radar), Jaccard 0.5 (World Monitor), neither blocks differing amounts; source grade A-F kept apart from claim credibility 1-6; Miniflux check-interval formula; Readability4J is dated (2021) -> write own small Jsoup extractor; extractive summary and newsletter splitting are my proposals, untested. World Monitor/TrendRadar copyleft, Taranis EUPL: ideas only. Keep `v=` when cleaning YouTube links.
- INR about 92.5 per USD on 22 Dec 2026. FX: open.er-api.com, fallbacks fawazahmed0, api.frankfurter.dev.

## Contracts written (scratchpad/contracts, to be copied to PRD/starter/core/...)
model/Enums.kt, model/Parts.kt, model/Rows.kt (39 tables), action/Action.kt (72 actions), settings/Settings.kt (70 settings; settles all bracketed numbers).
starter/data has AppDatabase.kt (RowDao<T> generic: put, putAll, erase, one(RawQuery), many(RawQuery)), Converters.kt, test. build2.log = result of the build with full schema.

## Designs still to write into docs
1. Store (data): `Store.write(by, action, did, why, undo){ tx -> tx.put(table,row); tx.remove(table,id) }` = one transaction: read before image, stamp rev (max+1 from a counter setting "sync.rev"), write row, LogEntry + LogChange(before/after JSON), update search_entry. `Store.quiet{}` = same without log, for machine bulk rows (items, findings, sources, spend, signals, digests, runs). Undo: for each change in reverse, per field: revert only if current value == after value; row created by the action -> deletedAt set; row deleted -> deletedAt cleared. Undoing sets undo=DONE + undoneAt and is itself not logged twice. Bin purge after bin.days also blanks that row's log images.
2. Backup/export format, one writer: manifest.json {format:1, app, madeAt, counts, sha256 per file}, data/<table>.jsonl (all KeptRow tables), photos/<sha>.<ext>, readable notes/<year>/<date title>.md with front matter, projects/<title>/project.md + decisions + findings. Phone: daily into SAF folder: dated zip of data (keep 7 daily, 4 weekly) + shared photos folder + readable notes updated in place. Download everything = same as one zip. Desktop keeps unpacked readable folder + `restore/latest.zip`.
3. Desktop sync via GitHub release assets in one private repo, release tag "mailbox": p-<seq 8 digits>-<n>.bin (phone->desktop batches, each <= 20 MB, AES-GCM envelope "ONE1"), d-<uuid>.bin (desktop->phone: inbox notes, acks, full copy for restore), key.json (salt, iterations 600000, check). Phone sends rows with rev > lastSentRev; desktop applies, writes ack d-ack.bin with last seq+rev; then desktop deletes applied p- assets. Phone clears own p- assets older than 30 days and marks needFull. Restore of a phone: file or via mailbox (phone asks, desktop uploads full copy).
   Fine-grained token: one repo, Contents read/write. Release needs one commit first (README via contents API).
4. Night run (WorkEngine): steps, each a checkpoint row in `run`: 1 alarm re-set, 2 feeds, 3 mail, 4 topic quick looks due, 5 judge+merge->findings, 6 one dig at most, 7 opportunities check open, 8 sleep/pause/fade/bin rules, 9 learning, 10 returns+shortening, 11 post ideas, 12 digest build, 13 backup, 14 desktop send, 15 notify at readyAt. Each step idempotent, own time cap, failure never stops the next.
5. Money: day share = left / days left; digestReserve first; levels NORMAL/CAREFUL/TIGHT/NONE; hard stop before each paid call: reserve estimated cost, call, then book the real cost.
6. AI: OpenRouter chat completions with response_format json_schema, provider {zdr:true, data_collection:"deny", only:[one provider], allow_fallbacks:false}; rotation by group of job+topic (hash) for normal, new provider each time for sensitive; sensitive never batched with others; providers list from /api/v1/endpoints/zdr filtered by price cap, uptime, structured output.
7. In-app AI: router by rules first (add/find/ask), then AI returns {say, actions[], sources[]}; actions are Action JSON validated, guarded (delete, >5 changes, >20 rupees, sensitive), never executed from outside text: any call that has outside text in context gets NO action schema.
8. Trust 1-5 per source + confirms count; forum = "discussion" label not marked down.
9. Desktop program: Kotlin JVM, jpackage app-image + install script, tray icon, startup entry, folder watched `Put new notes here`.
10. ML Kit: strip datatransport from manifest.
11. minSdk 33 (fewest branches), targetSdk 37, compileSdk 37.1.

## Doc-writing plan
I write: 00-START-HERE, 02-architecture, 03-data-and-undo, 05 money/AI, 06-rules (core algorithms), 13-decisions. Sonnet agents write requirement files per area (template = skeleton section 7 + data touched, contract functions, words shown, tests), screens doc, sources/starter topics, desktop doc, test plan. Then: Haiku dry-run testers, Sonnet coverage audit, contract compile check. Then build plan of small work packages.
Usage at 21:25 local: 5h window 3%, weekly 57% (resets 00:00 UTC).

## Progress after compaction 1
- starter now has: core/model/Tables.kt (Table registry + RowJson + machine fields), AppClock/TestClock/Ids, search/SearchText.kt, text/{Urls,Words,Facts}.kt, research/{SameStory,Fit,Weigh,Rhythm}.kt, money/Budget.kt, digest/Shorten.kt, settings/Settings.kt; data/Store.kt (write/quiet/undo), data/action/{ActionRunner,Links,NoteActions,CommonActions}.kt + tests (all green). RowDao has add/change/erase (no upsert). New local table counter.
- PRD/reference/intent-points.md: every intent point numbered (N1-01 ...), 375 points; made by scratchpad/tools/points.py. Area files say "Covers: N1-01 ...", a script checks all are covered.
- Doc layout decided: 00-START-HERE, 01-product, 02-architecture, 03-data, 04-actions, 05-rules, 06-ai, 07-screens, 08-first-topics, 09-tests, 10-build-plan, 11-decisions, 12-coverage, areas/{notes,desktop,projects,tasks,research,follow,opportunities,digest,posts,growth,assistant,money-privacy,app}.md, reference/, research/, starter/, tools/.
- I write 00-03, 05, 06, 11 and the brief for each area; Sonnet agents write areas/*, 07, 08, 09 from the briefs; then audit by script + Sonnet; then Haiku pilot; then 10 and 12.
- WRITTEN in PRD/: 00, 01, 02, 03, 05, 06, 07, areas/_format.md, tools/check_prd.py, reference/intent-points.md. AI code in starter core/ai (Schema, Jobs = 15 prompts, AiRequest + tests, green). 33 usable ZDR providers for first model on 22 Dec.
- NEXT: copy clean starter into PRD/starter (exclude build, .gradle, .kotlin, *.log, local.properties), then launch Sonnet area writers with briefs (areas: notes, desktop, projects, tasks, research, follow, opportunities, digest, posts, growth, assistant, money-privacy, app) + 08 first topics (json from research/sources-*.json) + 09 tests. Then 04/10/12 generated by script from area files, 11 from "Decided here" + mine.
- 2026-12-22 ~22:30: briefs written in scratchpad/briefs (common + 9). Launching 9 Sonnet writers: notes-desktop, projects, tasks-growth, research, topics-channels, opportunities-posts, digest, assistant-money, app. 14 area files. Area `follow` split into topics + channels. Then: I write starter examples promised in briefs: Books.kt (SettingsBook, StatusBook, RunBook), action/Asks.kt (ask, signal), query/*Queries.kt, app Look, parts, AppGraph, notes/NotesScreen+Model+Test, work/TidyStep+Test. NoteOrigin got FILE.
FIX LIST from writers (work through after all are in):
- [first-topics] done: knownDates in TopicPlan, stem fix. TODO: spec for ListReader (PAGE_LIST html, API json, CSV e.g. FRED), date placeholders {day-14} in 3 addresses (OpenAlex, 2 GitHub) in sources.json; drop Grants.gov (POST).
- [app] BringIn action added (owner app.md; notes uses it). TODO: digest counts as opened when Digest screen opened OR a card/section of it opened on Today (05-rules 7, 12); "It works when" counts promised in 01-product → give to app B3.3 or drop; 03-data wording on failed update; 02 tree: core/status, core/report; status id `net`; CheckNow ends with BuildDigest(today) if none; log line when provider/service switched.
- app.md is 28.6 KB (accepted unless split of B3.4 is easy).
- [digest] 31.6 KB, 17 reqs, 16 packages. NEEDS: Action.ClearDigests(before); AskKind.TASTE; route Findings(topicId, sectionKey); SetTaste "let the app decide" = weight 2.0 hack → better a nullable weight. 05-rules 10: only weekly rhythm; D5-01 wants alternate days/own date (topic's own rhythm covers it). 05-rules 11: words for "linked to a project" return: "Back because it could help Photo book."; "two more sources than last shown" = sources with publishedAt after lastShownAt. PK-D7 unused. Today owner draws digest block, CatchUpView, DigestOpens when card opened there.
- contract additions done in scratch starter: BringIn, ClearDigests, LinkProjects, SetTaste nullable, AskKind.TASTE, AskKind.SLEEP_PROJECT, TopicPlan.knownDates. roborazzi record on. Example code (Books, Asks, queries, TidyStep, Look, parts, AppGraph, Notes screen/model/tests) done, all green (build9).
- [projects] 28.7 KB, 12 reqs, 17 packages. `ask()` round param covers split phrase. Tasks: Store.Tx.endTimer(t). Research: SearchDesk freeOnly; findingFrom(item) with no topic. P1-09 covered by app (B3.4). Project Download handled by notes N3.1. CHANGES link written by link step.
- [topics 24.5 KB 13 reqs 11 pk; channels 22.7 KB 6 reqs 12 pk] NEEDS: TopicPlan.sitesOnly/sitesNot; Source.confirmUrl; Http.post lets form Content-Type replace. Research must: call Rhythm.next with TopicRules.openedShare + AfterLook.run; look at due PAUSED topics; skip watches of inactive projects; call KindLines (noAdvice, PHONE), NewOnes, ForumReader, LongReader; apply site lists; never fetch transcriptUrl starting "mail:" (05-rules 6 step 6 needs that). Projects calls offerWatch after AddProject. App import calls ProjectWatch.radar. Following screen = PK-TP10 + CH11/12. alone.rhythm=ask has no ask kind → treated like off (should fix: 05/settings: alone.rhythm only YES/OFF?).
- [assistant 24.5 KB 9 reqs 9 pk; money 24.5 KB 9 reqs 8 pk] C3-05: `answer` sends only best sensitive hit alone, lists rest. 7th chip "Command" (07-screens to update). status rows `box:<wording>`, spend rows refId hold:<For>, status money:said. Shell gives box `here`. Log and status places blocks. Research: cap paid searches at half on CAREFUL, use Gate, record free searches hold(0.0). Digest: Gate.notice into Digest.notice; night calls fadeQuestions, AiDesk.dayLine, MoneyBackStep. Link suggestions = SUGGESTED links only, no ask(LINK). Delete-project sheet in U1.2. RulesForEveryJobTest PK-M8. DateReader reads bare month ("until March" = 1 March). Unverified: fts4aux near-word search on Android → VERIFY; Budget month played in Python.
- USAGE 16:52 UTC: 5h window 90% (resets 20:30 UTC), weekly 68% (resets 00:00 UTC 23 Dec). Plan: few own steps until the last 4 writers finish, then pause with a background timer until 20:31 UTC, then audit with fresh window.
- starter copied to PRD (95 files) with all examples; contract additions: sitesOnly, sitesNot, Source.confirmUrl. alone.rhythm/fileNotes = alone|off only (comment in Settings; check areas).
- [research 27.6 KB, 8 reqs, 18 pk R1-R8,R10-R19] both offline-night behaviours. NEEDS: AiDesk.ask param to skip a provider (R3.2 reported card) → 06-ai/02 signature + money PK-M. Handler list needs ResearchActions (02). 05-rules 5: Lobsters search → feed only. Fits.of drops non-English items on English must words → R1.4 skips; put it in 05 properly. AlarmPlanner sends night alarm to NightReceiver and owns digest notification. NightStep/FeedsStep registered in AppGraph by each area with names in R1.1, PK-R4. topics: Following needs "Answers" list; StartTopic turns QUESTION into INTEREST. channels: sourceAfter(). digest FindingCard: Dig deeper + cost question + running line, trust + paywall labels, folds "Written again on…".
- Timer b9tyh5yoe wakes me 20:31 UTC. Still out: notes-desktop, tasks-growth, opportunities-posts.
- [tasks 27.3 KB + growth 14 KB; 13 reqs, 22 pk] T3.4 points to app S4.1 notice(); app.md must add line "There's money again." ; status rows asked:…, big:…, next:chips, next:skipped. Projects screen must place TimeSection + goals/habits/study section with New goal / New habit / New study subject. Today places NextCard, timers, check backs, habit and study lines. SLIPPING_TASK ask needs three buttons (07-screens says two → allow three there). NightReceiver registered for NIGHT with AlarmReceiver PK-T3. UNDER link enum comment: also habit → project. habits = sheet, no route. Choices to check: task planned today counts as "soon"; loose tasks get one next step; only typed notes add tasks alone; FSRS calendar days, no learning steps.
- [notes 27.2 KB 10 reqs PK-N1..N20; desktop 20.8 KB 7 reqs PK-DK1..DK11] N1.3 follows tasks T1.2 (shared/desktop notes only ever OFFER tasks). Import also brings interests paused, past findings, study subjects (B2-06). NEEDS: AddNote.outsideKey; BringIn done (from,count — check notes/app use that signature); Store.replaceAll for restore; Http.send(method, …, body bytes) in PK-R1. app must draw: Download everything, Back up now, folder picker in Log and status, backupNotice (PK-N13) on Today; projects: Download on a project. Line up: app says backup late after 48 h, notes line waits 3 days → choose one; desktop notice silent before first copy. FileJob calls applyUpdate + TaskFromNote. 01-product missing-things table lacks a backup line. Check: 2 MB row limit (CursorWindow) for long notes in log_change → which SQLite driver does the starter use? (BundledSQLiteDriver has no window). GitHub token text: "No expiration"; releases must not be immutable; repo needs README.
- [opportunities 24.5 KB 7 reqs 10 pk; posts 21.3 KB 7 reqs 9 pk] ALL WRITERS DONE. Event searches carry my city: allow only because the plan showing it is seen first → fix 01-product wording. No free keyless app-review source → web only. digest.md l.103 should use posts/Section.of and OpportunityQueries.urgent (no CLOSED/NOT_FOR_ME). notes: "Ideas for posts" chip embedding PostIdeasList missing. assistant: mapping to SuggestPosts and PlanTopic(OPPORTUNITY) missing. topics: must call OppPlan.subject/fitting/make; app never pauses/ends these topics. research: looks+feeds skip OPPORTUNITY topics; CheckNow on one calls OppHunt.look. "Look for opportunities" under More on project, note, topic, goal. No double notification for opportunity + its task. money PK-M1 Rates: rupees per any currency. 05-rules 5: opps step reads jobs/funding/events lists itself. 07-screens: place for open post ideas; empty words for Opportunities.

## USER, 22 Dec 2026 (their words): "You can start building after the PRD finishes post the 5-hour limit reset at 2:00 am. Use Haiku/Sonnet agents as best as you can, Opus can step in if/where need be."
- So: finish PRD (line up areas, audit, Haiku trial, build plan, decisions) → then build in E:\Focus Anchor v2\app (copy of PRD/starter) without a further go-ahead. No commits/pushes in the user's folders (not asked): keep history with a git dir in the scratchpad (git --git-dir=<scratch>/app.git --work-tree=<app>).
- New task list on screen, 10 steps: 1-5 done, 6 line up + check ideas (in progress), 7 trial, 8 build plan + decisions, 9 build stage by stage, 10 test together + final check.
- Usage rates seen: 1M Sonnet sub-agent tokens ≈ 18-20% of a 5-hour window; a full window ≈ 12-13% of the week. Week resets 00:00 UTC 23 Dec. Pause near 90% with a background timer.

## 23 Dec, after the reset (20:31 UTC)
- Starter reshaped for side-by-side work: AppGraph/manifest sections per area, empty handlers for all areas, Steps.kt, FakeNet, testGraph, all libs + permissions in, icon, theme, no_copies.xml, Fits.of handles other languages. Copied to PRD/starter (118 files). All tests + APK green.
- Shared docs 01,02,05,06,07 edited to match. Briefs lineup.md + tests.md; helpers running: line-up fixer af29a4155a0c2e330 (areas/*), tests writer ab2948094110ded56 (09-tests.md).
- NEXT: tools/make_lists.py + heads of 04, 10, 11, 12; drawings (stage 1) by a Sonnet helper; audit by fresh Sonnet; then build in E:\Focus Anchor v2\app as its own local git repo (intent B2-03 asks for "a new app in its own repository"); worktrees in scratch; ONE gradle at a time (16 GB RAM, ~1 GB free).
- Build roles: my turns are expensive (big context) → Sonnet leads per lot of ≤15 packages with Haiku workers; I decide contracts and clashes.

### 20:55 UTC
- 09-tests.md written (PK-Q1..Q13) and read by me: good. Changes I still want: stage table row 2 → `ShareTest` instead of somethingCatchesMyEye (that's stage 3, PK-Q6); AppGraph `open` so tests can override keys/mailbox (`open val keys`), made/** kept out of the release APK; phone checks → end.
- Drawings helper af6cbca8ffff9266f (PRD/drawings/) running. Line-up fixer af29a4155a0c2e330 running.
- Trial: Haiku builds PK-T1, PK-T2 in scratchpad/build/w1 (branch trial-t1), main repo for the trial = scratchpad/build/main (main.path). Scripts: tools/g.sh (one gradle at a time), copy.sh, merge.sh; brief briefs/builder.md; sheet = PRD/tools/pack.py PK-XX; lists = PRD/tools/make_lists.py.
- After line-up: my extra wishes for areas: (a) share sheet + note: chips = where it was filed (filled) + 2 next likely places + "Somewhere else", so putting right is ONE tap (N1-07); (b) a closed FindingCard with a waiting link shows "Might help Photo book" + **Link it** (one tap, moment 1).
- When the PRD is done: git clone scratch main → "E:\Focus Anchor v2\app", change main.path.

### 21:55 UTC (02:25 local)
- Line-up done: 189 area packages + 13 test packages; check_prd "All good."; make_lists: 202 packages, 42 waves, no circles (FilterRow → PK-D2; D11/R18 decoupled through graph.ideasPart / graph.huntNow; N21 has the rest of "More").
- Two Sonnet audits running: half A ab26d7e3030b5841c, half B a9ba06dddf1e68f14 (briefs/audit.md). Then: fix, final lists, then clone main to E:\Focus Anchor v2\app and build by lots (briefs/lead.md, builder.md).

### 20:57 UTC (02:27 local)
- Drawings done (PRD/drawings, 65 screens + 21 sheets + moments.md); my design decisions from them are in 05, 07, app, projects, tasks, posts, digest (box on a project page = "Add to Photo book, or ask anything"; question above Next; 6 topic lines in the catch-up; good health lines folded; chips only after "Something else"; More on a project with folded settings).
  Drawings not yet redrawn for these changes (today-morning/no-money chips, project-*, project-more, status): do at the end of stage 1 before sending pictures.
- Trial 1 (Haiku, PK-T1+T2, w1 branch trial-t1): good code, 2 failed builds. Brief + pack.py improved. Small fix (other names) asked from a1e339761af5ff4dc.
- Trial 2 (Haiku, PK-AP2, AP1, AP3, w2 branch pk-ap1) running.

### 21:03 UTC (02:33 local)
- Audits A+B done: 27 findings, all decided → briefs/lineup2.md, worked off by af29a4155a0c2e330 (areas/*). My part (05, 06, 07, 02, 00, 09 incl. PK-Q14 wake test) done. RunBook fixed (finished steps kept as a list in Run.step), First.movingDays, spare sources.
- Trial repo build/main has T1+T2 merged (83 tests green). w1: Haiku a0ea57ad1406c3c0a builds PK-Q14 (:wake, the wake test the Handover tab promises before stage 4: send the APK to the user). w2: Haiku acc3db76161616181 builds AP2, AP1, AP3.
- NEXT: after lineup2: check_prd, make_lists, commit PRD→ then clone build/main to "E:\Focus Anchor v2\app", set main.path, start lots with Sonnet leads (briefs/lead.md).

## How the build runs (decided 23 Dec, read this first after a break)
1. Tools (Git Bash): `$S/tools/next.py` = what can be built now (done.txt / doing.txt in $S/build); `copy.sh <copy> <branch>`; `merge.sh <branch>…`; `g.sh <gradle args>` (one build at a time; prints only what matters); `syncstarter.sh` ONLY while no package changed starter files. PRD: `python tools/pack.py PK-XX`, `make_lists.py`, `check_prd.py`.
2. Lots of 5–9 packages; a Sonnet lead per lot (briefs/lead.md) that starts Haiku builders (briefs/builder.md); at most 3 lots at once; copies w1…w8. If a lead can't start agents, I start Haiku chains myself and give finished branches to one Sonnet reviewer.
3. Usage: 1M sub-agent tokens ≈ 16% of a 5-hour window; the week resets 00:00 UTC on 23 Dec, windows at 01:30, 06:30 … UTC. No new lot above 75%; at ~88% let running ones finish, then a background timer until the reset: sleep $(( $(date -u -d '<time>' +%s) - $(date +%s) )).
4. After each stage: a fresh Sonnet audit (stage test in 09-tests + "It passes when" of its packages), fix, tell the user in a few lines; end of stage 1: redraw changed screens, send contact sheets with SendUserFile.
5. App folder: when the PRD is finished, `git clone` build/main to "E:\Focus Anchor v2\app", put its path into build/main.path. No remote, no push.
6. Closing: wrap_up, then a message with relative links.

### 21:10 UTC — PRD FINISHED (206 packages, 131 requirements, checks clean)
- App folder "E:\Focus Anchor v2\app" exists: a clone that mirrors scratch build/main (merge.sh ends with mirror.sh). Work happens in build/main + worktrees w1…; the app folder is only updated by mirror.sh. No remote.
- 21:05 UTC: lots running: lot 1 (lead a5e8a2c44f445f138, w3/w4: N16 N17 P1 N3 N2 R2 CH1), lot 2 (lead aff3e0465e9b55598, w5/w6: R1 R22 M1 M2 M4 N4 A2). Still running: Q14 in w1 (a0ea57ad1406c3c0a), AP2 AP1 AP3 in w2 (acc3db76161616181).
- After each lot: `next.py done …`, then pick the next lot from `next.py`. When AP1–AP3 are in: lot 3 = app screens (AP7 AP4 AP5 AP8 AP9 AP10 AP11).
- To do before pictures go to the user: redraw today-*, project-*, status* in PRD/drawings/screens.html (Sonnet drawer af6cbca8ffff9266f knows the page).

### 21:15 UTC
- Q14 in main; APK at "E:\Focus Anchor v2\To try\Wake test.apk" (sent). Drawings redrawn (69 phones, 21 sheets), bound as "To try\The screens, drawn.pdf" (sent; user may comment, nothing waits).
- Catch-up: 6 topic lines, mattered = title only, closing = one line + day (digest S1.2). Project More: folded "Add to it".
- 21:18 UTC: AP1–AP3 in main (I added ui/Nav.kt: Trail, Nav, routeTo, thing, openIntent; documented in 02 "Moving between screens"). Lot 3 started (w1/w2): AP5 AP4 AP9 | D1 D2 AP7 | A1 AP8.
- 21:30 UTC: lot 1 done (13 of 206 in main; 318 tests green). Lot 4 started (w3/w4): T5 T6 T7 | P6 R8 | N1 N7. Usage 62% of the window at 21:28.
- Hints for later briefs: PK-N5 uses `placeWords` (Filing.kt), `noteKind` is in Update.kt. PK-N19 writes "[missing photo: …]"; `_attachments/app/` photos come from the backup, not the zip.
- 21:35 UTC: lot 2 done (20 of 206; 368 tests). I changed Http: POST never repeated unless `neverSent`; FakeNet.silent; AppGraph has searchBook, sensitivity, moneyBook, http, pacer. Lot 5 started (w5/w6): M3 (lead builds it) | P4 N6 R5. Usage 66%. No further lot in this window; reset 01:30 UTC.
- 22:00 UTC: lot 5 done (M3 P4 N6 R5; 24 of 206 in main, 505 tests). Http: a 429 to a request with a key comes back to the caller. Usage 78% at 21:52; lots 3 (w1/w2) and 4 (w3/w4) still running. Then wait for 01:30 UTC.
- For later briefs: PK-N8 passes `graph.connected` to PageJob; PK-A10 calls `aiDesk.dayLine(day)`; check Bing's link format live in stage 8.
- 22:03 UTC: lot 3 done (32 of 206 in main, 561 tests). PlainButton now starts on the text's edge. Usage 82%. Haiku chain without a lead in w1 (branch pk-r12): R12 CH3 CH7 D3 D4 → the first Sonnet lead after the reset REVIEWS it (branch pk-r12) before it goes in. Lot 4 still running (w3/w4).
- For later screens: `standing()` gets `deadlineDays(today)`; `FilterRow` takes `today`, `use`; screen records `filter:<key>` and shows "Nothing matches these filters."; `FindingCard` has `readForMe`, `OpenSource(position)`; `Card` has `urgent`, `below`. Fine tuning shows shares as 0.4 → make it 40% (small, with AP10).
- 22:06 UTC: lot 4 done (39 of 206 in main, 586+ tests). w2, w3, w4, w5, w6 free. Hints: PK-T8: ticking a task with a running countdown must record the time. PK-T10 (task screen): the slipping question's filled button is not a bare "Yes" (yes = "Let it go" drops the task): show its three real words. PK-N7 needs a phone check in stage 8.
- 22:10 UTC: three more Haiku chains without a lead, to be REVIEWED by Sonnet leads after the reset before they go in: w2 pk-tp1 (TP1 TP2 O2), w3 pk-p3 (P3 P2 P8), w4 pk-n18 (N18 Q1), and w1 pk-r12 (R12 CH3 CH7 D3 D4).

### 22:12 UTC (03:42 local): PAUSED until 01:30 UTC (background timer bp24jluno wakes the session)
Four branches wait for review by Sonnet leads, notes in briefs/review-notes.md: w1 pk-r12 (R12 CH3 CH7 D3 D4), w2 pk-tp1 (TP1 TP2 O2), w3 pk-p3 (P3 P2 P8), w4 pk-n18 (N18 Q1). 39 of 206 in main (e2b4e5e), all green. Usage 88% of the window.
AFTER THE RESET, start three leads at once:
 A (w1,w2): review pk-r12 and pk-tp1, merge; then a chain R24, CH8 / TP4, TP5.
 B (w3,w4): review pk-p3 and pk-n18, merge; then T8, T4 / T9, AP14.
 C (w5,w6): R4 (L: lead builds), R6 R7 / DK2 DK1.
Also ready: AP10 AP12(L) AP11 AP13 AP19 A6 D5 D8 D10 M5 N12(L) R10 CH5 CH9 Q3 A3 A4 O1 O3 O5 PO1 PO2 G1 G2 G3.

### 01:35 UTC (07:05 local): window 0%, week 0% (resets 30 Dec). Three leads started (g.sh now logs build times in build/times.log; tools/path.py = longest chains first)
 Lot 6 (w1/w2): review pk-r12, pk-tp1, merge; build CH8 CH9 | TP4 TP5 TP6.
 Lot 7 (w3/w4): review pk-p3, pk-n18, merge; build T8 T4 | T9 P9.
 Lot 8 (w5/w6): R4 (lead) | R6 R7 R3, then R10 R24.
 Fresh Sonnet (read only) walks the seven moments on the drawings = stage test 1 (aec04254dce95ca9d).
 **Plan of the next lots** (start each when a lead reports; free copies in pairs; critical ones first):
 L9 digest: D5 D6 | D8 D9, then D10 D11(L, lead) — later AP6 D13 D15 D17
 L10 sources: CH2 R23 CH4 CH10(L) | CH5 CH6, R11 (needs R10)
 L11 looks: TP3 TP9 | TP8(L) R13 R20 (needs R24, R4)
 L12 notes: N12(L) N13 | N5 N10 N11 — later N14(L) N15 N9(L) N8
 L13 app + bring in: AP12(L) | AP14 AP15(L) AP16, N19(L) N20, AP11 AP13 AP10
 L14 desktop: DK1 DK2 DK3(L) DK4 | DK6(L) DK7 DK8(L) DK9 DK10 DK5
 L15 tasks/projects: T3(L) T10 T11 | P7 P10 P11 P12, P14(L) P5 P15
 L16 AI: A3 A4 A5 | A6 A7 A9 A10, M5 M6 M7 M8
 L17 opportunities: O1 O6 O7 O8 | O3 O4 O5 O9(L) O10(L)
 L18 posts: PO1 PO2 PO3 PO4 PO5 PO6 PO7(L) PO8 PO9
 L19 growth: G1 G4 G2 G5 G3 G6 G7 G8 G9 G10(L)
 Tests: Q4 Q3 Q13 Q2 with whichever lot has room; Q5(L) after D13 AP6.
 Hints per package: section "Hints" in the summary above / this file ("Hints for later briefs").
- 01:50 UTC: stage test 1 done (7 moments: none breaks, 12 findings). PRD changed: share sheet and unsure notes get a last chip "Somewhere else"; filing sheet folds the full list ("Another place, or several"); a running timer shows WHAT I'm doing, comes first on Today, questions and sign-ups wait below it unfilled (07, app S4.1, tasks H4.1, notes N1.4). A Sonnet redraws and adds ~11 phones; then bind the sheets again as "To try\The screens, drawn.pdf".
- 02:16 local+… 01:46 UTC: STAGE 1 DONE (drawings complete: 79 phones, 25 sheets, PDF re-made and sent). Projects list: no group chips, filter row from 15 projects on. Hint PK-D13: the chip row of the digest is ONE row that scrolls sideways. Hint PK-AP6/T11: timer card first, then sign-up/question unfilled, then All tasks.
- 01:48 UTC: 49 in main (R12 CH3 CH7 D3 D4 P3 P2 P8 N18 Q1 reviewed and in). Usage 15% of the window, 3% of the week. Lot 9 started (w7/w8): D5 D6 | D8 D9 D10, then D11 (lead). No non-critical lot above ~65%; the critical chain (R3 CH2 R23 CH4 CH10 R14 …) goes on as long as possible.
- 02:08 UTC: lot 7 done (P3 P2 P8 N18 Q1 T8 T4 T9 P9). a320a0a: .gitattributes (LF everywhere), task log lines "Done: X". Usage 33% at 02:03 (about 1% a minute with 4 leads; week 5%). Lot 12 started (w3/w4): N5 N10 N11 | AP12(L) N8 N12(L).
- PK-N19 has new wishes in its sheet (link previews → page rows; vault notes' type/status/aliases/area/task as a last line; "Archived" folder as tag; breadcrumb linked to its project). pack.py prints the whole Actions table for packages that write action/.
- NEVER type rmdir/rm with ../ paths myself: the safety check blocks it. Commit in main only when build/merge.lock doesn't exist.
- 02:12 UTC: lot 8 done (R6 R7 R3 R4 R10 R24; 59 in main, 905 tests). Lot 10 started (w5/w6): R23 CH2 CH4 CH10(L) | CH5 CH6 R11. For R13/R17: call SearchDesk.newRun(); R17 puts TidyStep before lookAgain and its worker starts a missed night; R14 works out 'Only one source so far.' again after a join. Check live in stage 8: Tavily's request, Brave without date filter.
- 02:24 UTC: lot 6 done (13 packages; 67 in main, 997 tests). Usage 44%. Lot 11 started (w1/w2): TP8(L) TP3 TP9 | R20 P5 R13. Then R14 R15 R16 R17(L) R21. Callers' jobs left: Depth.DIG topics are dug by R14/R15; '5 signals' minimum by whoever calls LikesRules; one pause a week by TP7; quotes labelled with Talk.side by R14/TP8; query speed I5.1.3 in Q12; a by-hand test with a real mailbox needs the user (stage 8).
- 02:39 UTC: lot 9 done (D5 D6 D8–D11; 73 in main). Finding.aiWeight added by me (1432c2e): R11/R14 set it, weighAgain keeps it. Usage 49%. Lot 13 started (w7/w8): AP6 T10 T11 | D12 D17(L). Drawings' 'central banks buying' changed in screens.html, pictures not redrawn yet (do it with the next drawing change).
- 03:40 UTC: lot 10 done (R23 CH2 CH4 CH5 CH6 R11 CH10; 80 in main, 1181 tests, main at 87727dc incl. pk-n8 and pk-d17). PRD corrected (R3.1 signatures, R14: `cards` keeps what LongReader wrote, passes `helps`, owns I7.3 check 2; I8 Check it = status `mail` ok). This morning's decisions are in 11-decisions.md. Usage 84% → NO new lot before 06:30 UTC; w5/w6 free. Lots 11, 12, 13 finish in this window.
  First lots after 06:30: critical R14 (w5) with T3(L), then R15 R16 R21 R17(L) R18 …; hints for briefs: run-twice, after-undo and budget edges are where Haiku's tests are blind.
- about 03:43 UTC (09:13 local): THE USER ASKED FOR A PAUSE ("Pause soon"). Promised: nothing new starts, the three running leads save at a safe point and stop, NO carrying on at noon by itself; only when the user says so. Timer bf43w4ikb stopped. Leads of lots 11, 12, 13 told to commit everything and report.
- about 03:45 UTC: lot 13 paused. In main: D12, D17 (w8 run 1084 tests green before going in). WAITS on branch pk-ap6 (w7, ac28ef7 "Unfinished:"): AP6 T10 T11, second round NOT reviewed: exclusive chips + day-long display, closed state after a restart, rung/still-working/check-back cards, Change/Delete on time entries not confirmed; last Today/Tasks runs had failures. To do: full run, review by a Sonnet lead, pictures against drawings/. AP17 has to place the Next card; Today's digest cards are plain until something builds a FindingCardState.
  PRD points still to settle (from lot 13): L2.1's Models column fades after one More (0.41 0.38 0.36) but the app stores More as my own weight (by = ME) that never changes → settle; S4.1 general question on Today: buttons "Yes"/"Not now" → write in; R1.1: a late night may spend 10 + 3 min before the digest, PK-D17 says 12 → settle.
- about 03:46 UTC: lot 12 done and stopped (N5 N10 N11 AP12 N8 N12; main 74aa490, full run 1218 tests, 0 failed, assembleDebug ok). w3, w4 free.
  PRD still to correct (from lot 12): app.md B3.2 "`-wal`, `-shm`, never over a copy of the same code" → "`-wal`, `-shm`, `-journal`, never over a copy while an update is unfinished" · 03-data.md: in the phone backup's `readable/`, photo links are `../../../photos/` · notes.md PK-N12: `BackupJob` also takes `app` and `index`.
  To look at: "Check back" on a note is one tap for two weeks, its choice sheet isn't built; "Updated to …" is logged under `CheckNow`.
  Hints: N9 calls `graph.smallJobs.held.add(id)`, then `release(id)`; share screen, receivers and workers do nothing when `OneApp.updateFailed`; N13 overrides `AppGraph.backupFolder`, `Folder.file` replaces, `rename` stays in one folder.
- about 03:47 UTC: lot 11 stopped. In main (88ade9c, full run 1235 tests, 0 failed, assembleDebug ok): TP8 TP3 TP9 R20 P5. R13 NOT started (free again; `SearchDesk.newRun()` per run; safe after a kill; writes `run` rows of kind ONCE with topicId, which step `watched` reads; `plan.everyDays == null` = the app sets the rhythm). w1, w2 free.
  PRD still to settle (from lot 11): topics.md PK-TP8 "an empty resume: none" contradicts I6.1 "Nothing new happened while it was paused." (built as the sheet says) · 05-rules 15: after "Mining companies" the sentence matches the ready plan "What moves gold" (not fixed) · 05-rules 15.8: `plan.everyDays` stays empty unless I ask for a rhythm · a pause by the app logs its reason, not "Paused phones" · new wording to check: TopicActions refusals ("That topic is gone." …), "Found for <project>'s plan" · 200% pictures don't enlarge text inside sheets.
  Small: `git rm app/none-1 app/none-2` (empty files in main, from the N10/N11 commit; look at them first).
- PAUSED COMPLETELY from 03:49 UTC (09:19 local) until the user says to continue: 93 of 206 in main; AP6 T10 T11 wait unreviewed on pk-ap6 (w7).
  WHEN IT GOES ON: usage first (window resets 06:30, 11:30, … UTC); then leads: (a) review pk-ap6 = AP6 T10 T11 · (b) R13, R14 (critical), then R15 R16 R21 · (c) T3(L), P7, P10 · (d) AP14, DK1, DK2, Q3, Q13, Q4. Do the PRD points above first (they are small).
- 06:37 UTC (12:07 local): THE USER SAID "Continue, and use as many parallel teams of agents as you can." Pause over. Window fresh (2% at 06:37, resets 11:30 UTC), week 13%.
  New way: g.sh = g.py (fair queue), putin.sh = putin.py (the only way into main: one full run under a lock, then merged and mirrored), merge.sh is gone, nobody works in main (I use w9-style copies too). Copies w1–w24. MoneyBookTest's long months run at once (31 s → 5.5 s). fix-1 in (90a02dc): second meaning of a word gets its own plan, sheets show 200% text, none-1/2 removed. PRD points of lots 11–13 settled (L2.1 table = signals alone; a card's More is my word; asks' buttons = S1.5; D17 within 14 min …).
  12 teams (names = areas) with about 70 packages, all at once; at about 70–75% of the window tell the leads "finish up". Then the rest after 11:30 with fresh leads.
### 06:47 UTC (12:17 local): TWELVE TEAMS STARTED (agent id · copies · lot)
 T1 research a2f4b04e80c2fa57d · w1 w2 · R13 R14 R15 R16 R21 | T3(L) R17(L)   (critical chain)
 T2 Today/Tasks a2e56216eacb9ba6f · w7 w8 · review pk-ap6 (AP6 T10 T11) | AP19 D16 A10 M7
 T3 projects ae233318f892bedf8 · w3 w4 · P7 P11 P12 | P10 P15 P14(L)
 T4 following aae825bf2d4f9bbea · w5 w6 · TP7(L) | CH11 CH12 TP10, then P13 if P11 is in
 T5 bringing in ab0debabbfd0b1eba · w10 w11 · AP14 AP15(L) AP16 | N19(L) Q2 N20
 T6 copies, sharing a50bb38cc05170b45 · w12 w13 · N13 N14(L) N15 | N9(L)
 T7 desktop aada75ec28489c76e · w14 w15 · DK1 DK3(L) DK4 DK5 | DK2 DK6(L) DK7 DK9
 T8 AI, money a495c42fbef50ffc9 · w16 w17 · A3 A4 A5 | A6 A7 M5 M6
 T9 test tools, app af592091e1a58a7ba · w18 w19 · Q3 Q13 Q4 | AP10 AP11 AP13
 T10 opportunities a48458296901e2315 · w20 w21 · O1 O6 O7 O8 | O3 O4 O5
 T11 posts a54ffc510cbc5fba8 · w22 w23 · PO1 PO3 PO4 PO6 | PO2 PO5 PO8
 T12 growth a2c9dea2cd3d7a81f · w24 w9 · G1 G4 G7 | G2 G3 G5 G6
 AFTER THEM: R18 T13 T12(L) P13 P16(L) P17 DK11 | D13 D14 D15 R19 TP11 | A8 A9 M8 | DK8(L) DK10 | O9(L) O10(L) | PO7(L) PO9 N21 | G8 G9 G10(L) | put together: AP17 AP18 P18 TP12 | tests: Q5(L) Q6 Q7 Q8 Q9(L) Q10 Q11(L) Q12.
- 06:51 UTC: the user freed some memory. g.py now lets a second build run beside the first when 1.7 GB are free (else one at a time); Gradle max 2 GB, Kotlin 1.5 GB.
- about 07:00 UTC: THE USER'S WORDS (through the side chat): "I recommend using parallel teams of agents as much as possible, don't worry about usage at all. I'll let you know when to pause, and at that point, you can save the progress and a handoff." → no early finishing up, no stop at 90%; when they say pause: save everything (`keep.py once`), bring HANDOFF.md up to date, stop the teams. keep.py saves all copies every 10 minutes (also uncommitted work) as unfinished/… in the app folder; a timer wakes me at 11:31 UTC when the window has reset: then resume every team that was cut off (SendMessage to its id), or start fresh ones from its branch.
 AUDITORS (Sonnet, 07:02 UTC; report + small fixes through putin.sh): safe a1c9bb36b81f184ff · w25 audit-safe | private+money a8f51aad30f141eb5 · w26 audit-private | digest rules adfea2949ccc51951 · w27 audit-digest | look+words a5c059acee2b472e0 · w28 audit-look.
 Background: keeper b5m2phzed (keep.py 280 min), timer b65ag4407 (11:31 UTC), watcher bx1gp3ydq (25 min).
- 07:35 UTC: 102 of 206 in main (AP14 Q2 PO1 DK1 DK2 G1 G2 G3 G4 + audit-look, main 53c435f, 1399 tests). A hung test in w13 blocked slot 1 for 19 min; builds now stop after 240 s (whole runs 420 s), watch.py notices a stuck queue. Audit "look" done: 9 faults fixed (LookAuditTest); every screen pads its own sides now (teams told); goes on in w28 (audit-look2): notes list opens a note, plan sheet's Where, ic_notify, fine tuning saves on leaving, texts of core/data. PRD: 07 Notes + PK-N21 "a tap opens the note".
- 07:34 UTC (13:04 local): THE USER SAID "Pause soon, save the progress and a handoff". Timer b65ag4407 stopped: no going on by itself at 5 pm. All 12 teams and 4 auditors told to commit, write handoff/<name>.md (copied to PRD/tools/build/handoff) and stop.

### 24 December 2026
- 07:40 UTC (13:10 local): THE USER'S WORDS: "Read PRD\tools\build\HANDOFF.md and wrap up anything that's left in the middle. I'll push this to GitHub myself (you should not do it), and continue on a different desktop. Don't keep anything in temp files/folders." → finish the 22 open branches, begin nothing new, one folder ready to push, nothing in temp.
- The whole project folder is ONE repository now (main): PRD, the two documents, `To try`, notes, and the app under `app/` with all its history (315 commits moved, every tree checked). The old `app/.git` is gone. Working copies are `work/w1` … (git ignores `work/`), and hold everything; the app is in their `app/` folder. The tools find the folder by themselves; in a working copy: `bash g.sh …`, `bash putin.sh`.
- 07:55 UTC: 17 teams (Sonnet, no builders) finish the branches: R13 T3 | AP6 T10 T11 | Q3 AP10 AP11 AP13 | AP19 D16 A10 (M7?) | P7 P10 | CH11 CH12 | AP15 N19 | N9 | DK7 DK9 | A3 A4 A5 | A6 A7 | O1 O6 O7 O8 | O3 O4 O5 | PO2 PO3 PO5 | G5 G6 | audit-private audit-digest fix-open | fix-look fix-safe.
- 08:12 UTC: 119 of 206 in main, 1740 tests, 0 failed. Usage 60% of the window (was 6% at 07:45; resets 10:30 UTC). FINISHED teams: posts (PO2 PO3 PO5), desktop (DK7 DK9), growth (G5 G6), projects (P7 P10), bringing in (AP15 N19), log (A6 A7). Their PRD points, decisions and hints are entered.
  STILL RUNNING (agent id · copy · lot): a8383f3f8eee18e60 w1 w2 T3 (R13 is in) | a3a430950e0a43eab w3 AP6 T10 T11 | ac48308ee3f7e69cb w15 AP10 AP11 AP13 (Q3 is in) | a889c8a14677d1a91 w4 AP19 D16 A10 (M7?) | accbc1d56af0b7efe w7 CH11 CH12 | aa744789c193a4d6c w10 N9 | a8488984e479856cb w12 A5 (A3 A4 are in) | ac0602c32f58de706 w16 O1 O6 O7 O8 | aa08a632e3dd56c72 w17 O3 O4 O5 | a93c74668e2d55d68 w22 audit-private, w21 audit-digest, then fix-open | a4e697089395cbcfc w23 fix-look, then fix-safe | a704b658c8ab42df8 w13 fix-erased.
  THEN, in this order: each report → next.py done, PRD, 11-decisions, hints.md, save.sh · when all are in: remaining decisions (filing off shows "Not filed" and no AI reads it, tasks still picked up; a copy before an update replaces the last one only when the current files open; an undone nightly weight goes back and holds 30 days; "you opened 8 of 10" counts 7 days; only a day's first digest can bring a "later" notice; a card's More is my word and stays; a tap on a note opens it) · redraw PRD/drawings (screens.html changed: "central banks buying"; "New project" belongs at the end of the first group on projects.png) and the PDF in "To try" · gradlew gets the executable bit · whole run incl. :desktop:test and :wake:testDebugUnitTest · a fresh clone builds and tests · HANDOFF.md final (no "Unfinished") · branches that are in main deleted, worktrees and work/ removed, extensions.worktreeConfig unset, my Gradle 9.7.1/Kotlin daemons stopped by process id (never the IDE's) · delete "E:/Temp/kept from C temp/Focus Anchor v2" (only our used-up scratch, looked at) · memory one-app-build.md · wrap_up, then tell the user: GitHub Desktop, Add local repository, E:\Focus Anchor v2, Publish, keep it private.
- 08:13 UTC: THE USER'S WORDS: "the only task is to wrap things up. Don't make more progress. Just enough that it can be picked up later. 60% of usage is spent and won't reset till 4 pm. Please do this quicker. Wrap up, leave nothing in temporary files, so when I push to the repo, everything gets backed up." All teams told to stop, commit and report. What isn't in main goes into PRD/tools/build/unfinished.bundle, so pushing main backs up everything.
- 08:25 UTC: STOPPED. All 17 teams ended, everything committed. Main: 127 of 206, 1901 tests, 0 failed (4874638). In since 08:12: AP19 D16 A10 M7, audit-private, fix-look, A5, audit-digest, O3 O4 O5. Eight branches unfinished, packed into unfinished.bundle: pk-t3 pk-n9 pk-ap6 pk-ap10 pk-ch11 pk-o1 fix-safe fix-erased. An ignore line had hidden three new files of pk-t3 (a source folder named work): committed, the line is now /work/. Yesterday's notes in handoff/ are taken over into hints.md. A fresh clone of main, built from nothing without the cache: 1923 tests, 0 failed (with :wake); all eight branches come out of the bundle whole; no keys anywhere. Working copies, scratch and old temp folders deleted. Next, by the user's word only, and probably on another desktop: HANDOFF.md.

## 24 December, evening: the second computer (8 GB, C:\Users\chinm\Documents\GitHub\Focus-Anchor-v2)
- It had no JDK and no Android SDK. The user allowed the downloads into `work/` and accepting Google's Android SDK licence. All of it lies in `work/tools` (jdk, sdk, gradle, home), `work/env.sh` holds the paths, g.sh and putin.sh read it. Python is the one in `C:\Users\chinm\godot-tools\python-3.13.9` (theirs, left as it is). Deleting `work/` removes everything.
- The Android tool is new: `work/tools/sdk/cmdline-tools/latest/bin/android.exe --no-metrics --sdk=<sdk> sdk install "platforms;android-37.1"`. Gradle fetches platform-tools itself.
- `main` built from nothing: 1901 tests green, 564 s with all downloads (no `:wake`). Two test runs side by side leave 0.1 GB free; it works, slowly.
- The eight unfinished branches were finished by one Sonnet each and joined in `join-8` (work/w9). Settled: `OneThing(graph, route)` takes the whole route.
- Six teams since 10:31 UTC (Sonnet lead, Haiku builders): research R14 R15 R16 R21 R17 R18 T13 (w11 w12) · projects P11 P12, P14 P15 (w13 w14) · topics TP7, Q13 Q4, TP10 (w15 w16) · PO4 PO6-9, O9 O10 (w17 w18) · G7-9, M5 M6 A9, G10 M8 (w19 w20) · DK3-5, DK6 DK8 DK10 (w21 w22). Not given out yet: N13 N14 N15 AP16 N20.
- Usage: six teams beginning at once took 20 % of a five-hour window in 8 minutes.
- 10:54 UTC: `join-8` is in (14 packages), before it PO4 and Q13: 143 of 206, 2215 tests. A source of failures that jumped from test to test is gone: tests with a model closed the database and left the model running. Now `mainInPlace()` and `endModels()` in `TestGraph.kt`.
- A build started in the background dies with the agent that started it, and leaves its ticket in `work/queue-gradle` (the queue skips it after 25 s). Then nobody builds that copy until someone looks.
- 11:14 UTC: 149 of 206 in main (2238 tests): since the last entry R14 P14 P15 P11 P12 O9 and the look at the new pictures (two faults on Tasks put right). Usage 70 %: at 11:09 the teams were told to finish what is written and begin nothing new. After the reset (15:30 UTC): R16 R21 R18 T13, Q4, O10 PO7 PO8 PO9, G10 M8, DK4 DK5 DK8 DK10, then N13 N14 N15 AP16 N20 and D13 D15 P13 P16 Q6 T12.
- 11:22 UTC, THE USER'S WORDS: "Please plan and build quality of life features as well, like how sharing to a notes app opens a small window to create notes. Sharing links/selected text/screenshots/anything relevant to our app can open a small window where those things can be sent to the app for storage and processing. You can do research on how others do it. I'll leave the decision for depth of research required vs planning on our own to you." And: "That's just one quality of life feature, which is definitely a useful one. You can check if there's any others worth including." → research/quick-capture.md, areas/comforts.md, seven packages PK-K1 to K7 (wave 7.9). 213 packages now.
- 12:05 UTC: 167 of 213, 2468 tests, 0 failed. All six teams have handed back, nothing is half done. Usage about 90 %; the next teams start after the reset (15:30 UTC).
- 15:36 UTC: round 2 of the evening. Six Sonnets, each alone ("When you build alone" in briefs/builder.md): w13 K1 K2 K3 · w14 K4 T13 T12 · w15 K7 K6 · w16 D13 D15 D14 · w19 P13 P16 P17 · w20 N13 N14 N15. Then: PO7 PO8 PO9 · DK4 DK5 DK10 · AP16 N20 N21 · R18 G10 M8 Q6 · K5 · Q5 and the rest once D13 is in.
- 17:20 UTC: 184 of 213, 2611 tests, 0 failed. K1 to K7 are all in. Tests that failed at random: cause found and in main (Tasks lost what I opened while its list loaded; `mainInPlace` now does one thing at a time). Usage 95 %; the next builders start after the reset (20:30 UTC), one package each.

## 25 December 2026, morning
207 of 213 in `main`, 2940 tests, every feature built. Since the evening before: the comforts, the box, Today, Following, a project and a topic put together, Settings and the log, bringing things in, the source's page, the notes list, questions at night, the desktop's tray and folder, repositories, the privacy tests (two leaks found and closed). Compared most screens with their drawings and put chips, lines and arrows right. Stopped at 80 % of the week, as promised to the user, to ask how to go on.
