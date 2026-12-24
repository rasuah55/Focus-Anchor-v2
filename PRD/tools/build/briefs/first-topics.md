# The topics and sources the app starts with

You make four things in `E:\Focus Anchor v2\PRD`:

1. `starter/core/src/main/resources/first/topics.json`: ready plans
2. `starter/core/src/main/resources/first/sources.json`: sources for them
3. `starter/core/src/main/resources/first/known.json`: trust grades of well-known sites
4. `08-first-topics.md`: a short page explaining them (up to 9 KB)

Read: `01-product.md`, `05-rules.md` (4, 5, 7, 15), the classes `TopicPlan`, `PlanQuery` in `starter/core/src/main/kotlin/dev/oneapp/core/model/Parts.kt`, `Source`, `Topic` in `Rows.kt`, enums `Place`, `Depth`, `SourceKind`, `OppKind` in `Enums.kt`, `starter/core/src/main/kotlin/dev/oneapp/core/research/Fit.kt`, all of `research/sources-finance.md`, `sources-tech.md`, `sources-opportunities.md`, and points I1-01 to I5-06 in `reference/intent-points.md`. Generate the JSON with a Python script (keep it in `<work folder>\first\`) from `research/sources-finance.json`, `sources-tech.json`, `sources-opportunities.json`, so nothing is copied by hand.

## topics.json

```json
[{"key": "gold-drivers", "area": "Finance", "title": "What moves gold", "sentence": "What moves the price of gold",
  "lookFor": ["News and data on what pushes the gold price up or down", "Central banks buying or selling gold"],
  "queries": [{"text": "gold price central bank buying", "place": "NEWS", "language": "en"}],
  "must": ["gold", "bullion"], "may": ["central bank", "real yields", "ETF flows"], "not": ["gold medal"], "languages": ["en"],
  "everyDays": 2, "depth": "AUTO", "words": ["gold", "bullion", "sovereign gold bonds"], "knownDates": []}]
```

- One plan for each thing named in I3-01 (eight), each named in I4-01 (seven), "New open-source projects" (I1), "New apps" (I2), and each of the radar's eleven interests in the intent document that isn't covered by those (see the list in the research file or in "Area by area" of `E:\Focus Anchor v2\Intent document projects, interests and opportunities in one app.md`, tab "What exists today"). Areas: "Finance", "Tech and AI", "Science and society".
- 3 to 5 queries each, 2 to 6 words, no operators, at least one place besides NEWS where it helps; a Japanese query for Japanese policy; Hindi only where it truly helps.
- `must`: 1 to 5 single words or short phrases, wide enough that a good item isn't lost: a result is dropped when it has none of them. `not`: only common wrong meanings. Check the plans against `Fits.of`: for each plan write 3 titles that must fit and 2 that must not into `first/cases.json` (`[{"topic": "gold-drivers", "title": "…", "summary": "…", "fits": true}]`), and test them (below).
- `everyDays` by how fast the thing moves (gold 1, household debt 7, policy 2).
- `knownDates`: dates of policy decisions and data releases in 2027, only if a research file gives them with a source. Otherwise empty, and say so in the page.

## sources.json

```json
[{"address": "https://www.bis.org/doclist/wppubls.rss", "kind": "FEED", "title": "BIS working papers", "home": "https://www.bis.org", "language": "en", "trust": 5, "trustWhy": "Official source",
  "paidBy": null, "stateRun": false, "paywall": "none", "topics": ["economy-global"], "opp": null, "fields": []}]
```

- Every source from the three research lists that worked when it was checked. `trustWhy` in the plain words of `05-rules.md` 4. `kind` mapped to `SourceKind` (html lists are `PAGE_LIST`, JSON services `API`). Topic keys have to exist in topics.json; map the research keys.
- Opportunity sources: `topics: []`, `opp`: `WORK`, `FUNDING`, `GAP` or `EVENT`, `fields` as researched.
- At most 12 sources per topic: the best and most different ones first; the rest stay with `"spare": true` (used when one breaks).

## known.json

`{"rbi.org.in": {"trust": 5, "why": "Official source", "stateRun": false, "paidBy": null, "name": "Reserve Bank of India"}}`. About 200 domains: those of all sources above, and the well-known official, news, research, broker, tech and forum sites that will turn up in searches for these topics (India, US, UK, EU, Japan). `stateRun` for state-run media, `paidBy` where an owner has an interest that matters. Fair and factual: no opinions about politics. For a site you aren't sure about, leave it out (the app then says "Not judged yet").

## The test

Write `starter/core/src/test/kotlin/dev/oneapp/core/research/FirstTest.kt` and `starter/core/src/main/kotlin/dev/oneapp/core/research/First.kt` (classes `ReadyPlan`, `FirstSource`, `Known` with kotlinx.serialization, and `object First { val topics; val sources; val known }` reading the resources lazily with `ignoreUnknownKeys`). The test checks: everything parses; keys and addresses are unique; every topic key in sources exists; every query has 2 to 6 words and passes the lengths above; https only; trust 1 to 5; all cases in cases.json (test resources) agree with `Fits.of`. Follow the style of the other files in `:core`.

Copy the project to your scratch folder to run it, not in the PRD folder: copy `starter/` to `…\scratchpad\first\build`, add `local.properties` with `sdk.dir=<work folder>/sdk`, run `./gradlew :core:test --tests "dev.oneapp.core.research.FirstTest"` there, and copy only your four JSON files and two Kotlin files back into `PRD/starter`.

No web needed. Touch nothing else. Report in 15 lines at most: numbers (topics, sources, spare, known sites), what you left out and why, anything wrong in the shared documents.
