# The topics and sources the app starts with

On the first day I shouldn't have to write a search or look for a feed. The app ships with filled-in plans for the things I've already named, and sources for them. I approve them, or some of them.

## The files

All in `starter/core/src/main/resources/first/`, read by `core/research/First.kt` (`First.topics`, `First.sources`, `First.known`).

| File | What it holds |
| --- | --- |
| `topics.json` | 27 ready plans (`ReadyPlan`; `.plan` gives the `TopicPlan`) |
| `sources.json` | 317 sources (`FirstSource`): 262 for topics, 55 for opportunities |
| `known.json` | 368 sites with a trust grade (`Known`), keyed by bare domain |

`FirstTest` checks them. It also runs 135 made-up titles (`src/test/resources/first/cases.json`, 3 that must fit and 2 that must not for each plan) through `Fits.of`. **When you change `must`, `may` or `not`, run it.**

## The plans

| Area | Plan `key` (days between looks) |
| --- | --- |
| Finance | `economy-global` (2), `japan-policy` (2), `us-household-debt` (7), `gold-drivers` (1), `india-foreign-investors` (1), `private-equity-niches` (2), `hedge-funds` (2), `bank-broker-releases` (1), `economy-india` (1), `financial-stability` (7), `quant-finance` (2) |
| Tech and AI | `ai-efficiency` (2), `ai-discussions` (2), `ai-releases` (1), `ai-techniques` (7), `ai-opinions` (7), `cool-projects` (2), `new-phones` (2), `new-repos` (2), `new-apps` (7), `ai-papers` (1), `tech-infrastructure` (7) |
| Science and society | `ai-economy-governance` (7), `ai-open-web` (7), `employment` (2), `cognitive-science` (7), `bayesian-statistics` (7) |

- Where they come from: the eight things named for finance, the seven for AI and phones, new repositories, new apps, and the ten interests of my old radar that those don't cover (global economics is `economy-global`).
- Every plan sets `everyDays`, so `05-rules.md` 7 keeps that rhythm and doesn't work out its own.
- Japanese policy searches in Japanese too. No plan searches in Hindi: none would clearly find more.
- "New open-source projects" and "New apps" start general. What ties them to a project comes from the project, not from these files.

### Known dates

`knownDates` holds the day a decision comes out (the last day of a meeting), only where a research file gave it with a source. Everything else is empty: no dates for data releases, filings, the Union Budget or RBI meetings after February 2027.

| Plans | Dates in 2027 | Source in `research/sources-finance.md` |
| --- | --- | --- |
| `economy-global`, `gold-drivers` | US Federal Reserve: 27 Jan, 17 Mar, 28 Apr, 9 Jun, 28 Jul, 15 Sep, 27 Oct, 17 Nov | FOMC calendar |
| `japan-policy` | Bank of Japan: 22 Jan, 18 Mar, 28 Apr (the research lists no later ones) | BoJ meeting table |
| `economy-india` | Reserve Bank of India: 5 Feb | RBI schedule for 2026-27 |

They are in `TopicPlan.knownDates` once the plan is started.

## The sources

- A source belongs to the plans in `topics`. A source of opportunities has `topics: []` and an `opp`, with the `fields` it can give.
- `spare: true` (16 of them) means: don't check it, keep it to take the place of a broken one. A plan has at most 12 sources that aren't spare.
- `trust` follows the table in `05-rules.md` 4, so it is sometimes lower than the research file's: preprints are 3, a maker's own news is 4, forums are 2 and say "Discussion". A forum is still never marked down.
- Some sites fit no line of that table. They say "Established research institute", "A known expert's blog", "An aggregator or small site", "Anyone can publish here", "A press-release site", "State-run media" or "Argues for a position".
- `paidBy` names an owner or funder whose interest matters for what is written. `stateRun` marks media run by a state. Public broadcasters with their own editors aren't marked.
- A site that isn't in `known.json` says "Not judged yet".
- Checked once, on 22 December 2026, from a PC. Some may behave differently on a phone.

### Left out

| What | Why |
| --- | --- |
| New York Fed household debt workbook | A spreadsheet file whose name changes every quarter. Its web page is in the list |
| Managed Funds Association feed | Only works without https |
| Product Hunt under gaps | The same address is already under `new-apps` |
| "A followed repository" in the research | Only an example, with the address of PyMC releases |
| Eight bank and fund research pages with no feed | Listed in the finance research without a checked record |

### Sources that need more than a plain fetch

- `API` and `PAGE_LIST` sources, FRED's comma-separated numbers among them, are read by `ListReader` (PK-R24).
- Three addresses search "since": they hold `{day-14}` or `{day-21}`, filled in by `movingDays` (starter `First.kt`) before each request.
- Sources marked `spare` have no general reader (positions tables, one search that wants POST, a very large index) or are backups. They aren't read until another source of their topic breaks.
- Other limits of single services are in the research files, under "Call notes" and "Notes for the builder".

## Matching words: one catch

`Words.stem` doesn't join every plural or verb form: "FPIs" is not "FPI", and "launches" is not "launch". Where this matters, the plan lists both forms. Do the same in a new plan.
