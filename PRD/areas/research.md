# Research

Every night, app closed, it looks things up and says what is new, why it matters and where it's from.

**How it fits together.** `:core`: `net/`, `feeds/PageText`, `research/`. `:data`: `work/`, `ResearchActions`. `:app`: `work/`, `ui/source/`.

## Requirements

### R1.1 · Searches on every active topic by itself, while the app is closed
Must · covers R1-01, R1-03, R1-06, R3-06

**What happens.** An alarm `night.leadMinutes` before `digest.readyAt` reaches `AlarmReceiver` (PK-T3): next alarm first, then `NightService`. **Tonight's night** is the latest digest day D whose start is past; done when `status` `night` says D. None is due before the first start is done (`status` `first:end`). The night's steps, in order (S = searches). This table is the only one.

| Step | Min | Does | Package |
| --- | --- | --- | --- |
| `alarm` | 1 | sets the next alarms | PK-T3 |
| `moneyback` | 2 | cards rewritten when money is back | PK-M7 |
| `feeds` | 15 S | sources I picked | PK-R20 |
| `mail` | 3 S | newsletters | PK-CH10 |
| `looks` | 25 S | quick looks at topics | PK-R13 |
| `opps` | 8 S | opportunities | PK-O9, PK-O10 |
| `judge` | 5 | items into findings | PK-R14 |
| `read` | 10 S | pages, long ones | PK-R14 |
| `cards` | 10 | cards | PK-R14 |
| `watched` | 4 S | repositories I rely on, shifts, accounts | PK-TP8 |
| `dig` | 10 S | one dig | PK-R15 |
| `outside` | 5 S | what projects rely on | PK-P16 |
| `projects` | 3 | sleep, fade, split | PK-P14 |
| `links` | 3 | suggested links | PK-P15 |
| `topics` | 3 | care of topics | PK-TP7 |
| `sources` | 1 | trust learning, a source to suggest | PK-R14 |
| `likes` | 1 | what I like | PK-D17 |
| `study` | 4 | study questions | PK-G10 |
| `posts` | 3 | ideas for posts | PK-PO7 |
| `waiting` | 1 | questions that fade, the day's AI line | PK-A10 |
| `tidy` | 3 | starter `TidyStep`, then notes' `lookAgain` | starter, PK-N5 |
| `digest` | 2 | `BuildDigest(D)` | PK-D17 |
| `backup` | 10 | the backup | PK-N13 |
| `desktop` | 10 S | the desktop's copy | PK-DK4 |
| `notify` | 1 | "digest ready" if the ready time passed, else its alarm does it | PK-T3 |

Every two hours: `picked` (PK-R20), `mail` (PK-CH10), `due` (PK-R13), `bignews` (PK-T13), `desktop` (PK-DK4), `repos` (PK-DK11).

- **Killed:** finished steps are skipped on restart. After 5 starts for one D: only `digest`, `backup`, `notify`.
- **Missed:** `startIfDue()` at app open, phone start, each `Feeds`; latest D only.
- **No searching** (offline, or battery under 15% and not charging): no S steps or searches, digest from what is there, D stays due. One such run per D.
- **Time limit:** steps save item by item, stop at `over()`. A night begun 20+ minutes before the ready time jumps to `tidy` at that mark, one begun later 10 minutes after its start; the rest goes first next night.
- **Every 2 hours** `Feeds` (under 8 minutes): the two-hourly steps; it skips while the night works. A missed night is started by its worker (PK-R17). `feeds` and `picked` read sources with channels' `NewOnes` and `ForumReader`, and set each one's state with `sourceAfter`.
- **Twice is harmless:** ids from `"item|<topicId>|<canonicalUrl>"`, `"finding|<canonicalUrl>"`; searches shared 20 hours; one `Mutex` for night, feeds, looks.

**What I see.** Silent notification "Getting today's digest ready". Topics and sources: "Checked this morning" or "Not checked yet", also after finding nothing.

**Limits.** `lastCheckedAt` moves only when a search answered.

**Without AI.** Cards by rules.

**Without internet or money.** "No searching"; free places need no money.

**Log and undo.** "Checked 14 topics, found 23 things". No undo.

**Costs.** R1.2, R3.1.

**It passes when**
1. ready 08:00, lead 180: 5 January 04:59 is D 2027-01-04, 05:00 is 2027-01-05;
2. stopped after `looks`, rerun: no second `looks`;
3. battery 12, unplugged: `digest` runs, `looks` doesn't, D due;
4. a throwing step doesn't stop the next;
5. begun 05:00, at 07:40 it goes to `tidy`.

**For the builder.** `data/.../work/Night.kt`, with `NightStep`, `FeedsStep` and `StepContext` from the starter's `work/Steps.kt` (`online` = may search):
`class Conditions(val online: Boolean, val batteryPct: Int, val charging: Boolean)`
`class Night(store, runs, status, settings, clock, steps: List<NightStep>) { suspend fun due(): String?; suspend fun run(c: Conditions) }`
It sorts `steps` into the table's order; each is `step(name, minutes)` in `runs.run(RunKind.NIGHT)`. A clock set back reruns nothing.

### R1.2 · Chooses a quick look or a proper dig, and digs when I ask
Must · covers R1-02, R1-04, R1-07, R1-09

**What happens.** **Quick look:** `search.quickQueries` of the plan's queries in turn (position: `status` `looked:<topicId>`). Due: `nextCheckAt` within 12 hours (night) or past (day). Never `AREA`, `QUESTION`, `OPPORTUNITY` (step `opps` looks at those, and **Look now** on one runs `OppHunt.look`) or the watch of a project that isn't `ACTIVE`. A `PAUSED` topic with no news has its `nextCheckAt` a month on, and gets that look. A look sets the next with `Rhythm.next` and topics' `TopicRules.openedShare`; once its items are judged and carded, `AfterLook.run(topicId)` (topics). **Dig:** `05-rules.md`, 8; by itself only as there, never `Depth.QUICK`. From a finding: longer `body` (`NEW`, `shown` 0); a topic: `ACCOUNT`; a chat turn: `ANSWER`. **Once:** `LookUpOnce` makes a `QUESTION` topic (`PlanByRules`), looks or digs now, gives `ANSWER`, goes `ENDED`; listed in Following under "Answers"; **Follow this** (`StartTopic`) makes it `INTEREST`. Recent findings come first. **Look now** (`CheckNow`) ends with `BuildDigest(today)` when there is no digest yet.

**What I see.** Before a dig or one-off question, what `known()` gives (projects X3.1) shows under "Already found"; a title there opens its card. **Dig deeper**; above `money.askAboveInr` first "Digging deeper will cost about ₹17." **Dig** / **Not now**. "Digging into gold. This takes a few minutes; you can leave." (first `must` word, else title; "your question"). Result: a card in the topic and next digest, no notification; or "I looked, and found nothing more." Offline: "Needs a connection"; a typed question: "Saved. I'll look it up when you're connected." A topic's **More** has **Dig into this**, with the price asked first as for **Dig deeper**. The newest account ("Where things stand") stands on top of the topic's page with its date, folded to one line once I have opened it.

**Limits.** `search.digRounds`, 10 minutes, the agreed cost.

**Without AI.** Rules.

**Without internet or money.** `Level.NONE`: free places, rules.

**Log and undo.** As in Actions.

**Costs.** Under ₹3 within free allowances.

**It passes when**
1. 5 queries, 2 a look: positions 0 1, 2 3, 4 0;
2. a `QUESTION` topic isn't due 30 days later;
3. importance 0.7 with `unclear` is dug if the topic's last dig was 8 days ago, not 6;
4. `Dig.roughInr(0, 5, 95.0, 5.5, 18.0)` is 16.56.
5. three months of cards later the account is still on top.

**For the builder.** `Planner.kt`: `night(now: Long, readyAt: LocalTime, lead: Int, zone: ZoneId): LocalDate`, `due(topics: List<Topic>, likes: Map<String, Double>, until: Long, idleWatches: Set<String>): List<Topic>`, `turn(queries: List<PlanQuery>, from: Int, n: Int): List<PlanQuery>`. `Dig.kt`: `roundOne(subject: String, heavy: List<String>, question: Boolean): List<String>`, `nextQueries(pages: List<String>, asked: List<String>): List<String>`, `worthAnotherRound(seen: Set<String>, round: Set<String>): Boolean`, `roughInr(freeLeft: Int, rounds: Int, rate: Double, fee: Double, tax: Double): Double` = `inrOf(max(0, 3 × rounds − freeLeft) × 0.008 + 0.02, …)`.

### R1.3 · Tries again when a search fails, and tells me only what stays broken
Should · covers R1-05

**What happens.**

| Failed | Then |
| --- | --- |
| Request: no answer, 500-504 | Again after 2 s, 8 s. A POST only if it never reached the host (`IOException.neverSent`): it may have been carried out, and paid for |
| Host: 429, captcha, login | Wait `Retry-After` up to 60 s once; else rest 24 hours+. A 429 to a request with a key comes back to the caller |
| Search service: 401-403, 429, fault | Skip this run, `status` `search:<name>`, next one |
| Source | `everyMinutes` × 2^min(fails, 5), 7 days at most. No success 7 days, `fails` 3+: `BROKEN`, weekly |
| All a topic's queries | `lastCheckedAt` stays, retry in 3 hours |

Success resets. Offline counts nothing; 304 is success. `CheckNow`: one topic or all.

**What I see.** After 7 days only, Today's line (`notice()`, areas/app.md S4.1): "Three sources have been quiet for a week. Have a look." or "Searching hasn't worked for a week. Have a look." **Look now**: "Looking now. You can leave.", then "Found 3 new things about gold.", "Nothing new about gold." or "Couldn't look just now. I'll try again tonight." Offline, the button reads "Needs a connection"; a typed "look now": "I'll look when you're connected." The line stands on the topic's page, on Following and on the first day's Today, in place of the button while it looks. Without a key for a paid search, searches of web pages go to the free news search, and the plan and the topic's page say "Web pages need a search key. Until then I look in the news."; a tap opens Keys for AI and search.

**Limits.** No notification. In Services: "Exa didn't accept the key."

**Without AI.** Same.

**Without internet or money.** Nothing marked broken.

**Log and undo.** As in Actions. A switch of search service writes one line: "Searching with Tavily: Exa didn't answer."

**Costs.** As a quick look.

**It passes when**
1. 500, 500, 200 gives `ok` after 2 s and 8 s;
2. hourly failures: `ACTIVE` on day 6, `BROKEN` on day 8;
3. Exa 429: Tavily asked, Exa not again that run.
4. **Look now** with no network ends in "Couldn't look just now. I'll try again tonight.", and the topic is due tonight.
5. without a key a `WEB` query reaches the news search and nothing else.

**For the builder.** `Planner.kt`: `sourceAfter(s: Source, ok: Boolean, now: Long): Source`. Today's line gets its facts from the `BROKEN` sources and the `search:<name>` rows.

### R1.4 · Reads sources in other languages, and reports in English
Should · covers R1-08

**What happens.** Queries run in their language. `Fits.of` measures an item that isn't in English by the words of the plan's queries in its language; 5 per query at most. AI cards are English; quotes stay original.

**What I see.** With AI, **Original (Japanese)**. Without, original title and sentence, tag "In Japanese" (or Hindi, Chinese, Korean, German, French, Spanish, "In another language").

**Limits.** No translation by rules.

**Without AI.** As above.

**Without internet or money.** Kept cards stay.

**Log and undo.** Nothing.

**Costs.** As any card.

**It passes when**
1. a Japanese title from a `ja` query is a finding, `language` "ja";
2. with `ai.on` off its `title` equals the item's.

**For the builder.** Google News: `hl=en-IN&gl=IN&ceid=IN:en`; `hl=hi&gl=IN&ceid=IN:hi`; `hl=ja&gl=JP&ceid=JP:ja`; other `xx`: `hl=xx&gl=IN&ceid=IN:xx`. Language: page, feed, script (kana "ja", Devanagari "hi", else "en").

### R3.1 · Reports what's new, why it matters to me and what's still unclear
Must · covers R3-01, R3-02, R3-03, R3-04, R3-05, R3-07, R3-08, R3-09

**What happens.** `05-rules.md`, 6. **Since last time:** an item only joins a finding of 30 days (a source, no card) when 3+ title words match and its numbers, dates, names (at least one) are all in those findings' `keep`. Else it is new and `what` leads with the first untold fact. Rules' card, then `write_card`, adding "Already told:" and up to 10 facts to `TOPIC`. A new topic (`startAccount`) gets one `ACCOUNT` of its best 8 findings, by `AfterLook` (areas/topics.md). `sitesOnly` and `sitesNot` of the plan are applied when judging; a `mail:` item is never fetched. Cards end `what` with `KindLines`' line by kind, and money topics go through `noAdvice`.

**What I see.** What happened; why ("Fits What moves gold: central bank, gold price."); what's unclear ("Only one source so far."). "Where things stand: What moves gold". Else "Nothing new since Thursday." or "Nothing yet. Checked this morning." No filler. A topic's page shows the "Nothing …" line; "The first look is tonight." only before the first look.

**Limits.** 1,500 words a source. Sensitive: one per request, no `PROJECTS`. AI cards: best 15 at `CAREFUL`; 5 plus deadlines at `TIGHT`.

**Without AI.** Rules' card.

**Without internet or money.** Rules' card from the feed's summary.

**Log and undo.** In the night's line.

**Costs.** About ₹35 a month.

**It passes when**
1. told "3.2%", an item adding "3.5%" is new, `what` has "3.5%";
2. with only "3.2%", 6 days later, it joins;
3. found Thursday, checked Friday: "Nothing new since Thursday.";
4. an AI number in no source keeps the rules' `what`.
5. a topic looked at for two weeks without a find never says "The first look is tonight.".

**For the builder.** `Judge.kt`, pure:
`Candidate(item: Item, source: Source?, topics: List<Topic>, ownSearch: Set<String>)` (ids of topics that searched it)
`Told(finding: Finding, sources: List<FindingSource>)`
`sealed interface Judged`: `New(finding, source: FindingSource)`, `Joins(findingId, source, confirms, trust)`, `Drop(itemId, reason: DropReason)`
`judge(items: List<Candidate>, told: List<Told>, trust: (String, SourceKind?) -> Trust, now: Long): List<Judged>`, oldest first.
`newsLine(lastFoundAt: Long?, lastCheckedAt: Long?, now: Long, zone: ZoneId): String?`
An existing finding id, even binned, isn't remade. `CardRules.kt`: `card(f, texts, topic, hits, today, followed, lead, helps)`, `checked(draft, rules, texts, today, topic, helps)`, both to a `Finding` (`06-ai.md` checks).

### R3.2 · Ties every fact to its source, marks guesses, and redoes a card I report
Must · covers R3-10

**What happens.** `Fact.source` = source `position`, from 1. A quote not in it drops the fact. `ReportFinding` sets `reportedAt`, signal `REPORTED`, rereads pages, rewrites by another provider or rules. Second report: quotes only, for good.

**What I see.** A source number on each fact; tap: quote, **Open the page**. "a guess" on guesses. **More**: **Something's wrong with this**, "What's wrong? (you can leave this empty)", **Write it again**, "I'll write this again." Then "Written again on 5 January. Before: …", folded. No fact left: "I couldn't find this on the page any more."

**Limits.** My words go only to the log.

**Without AI.** Quotes alone.

**Without internet or money.** Waits; rules at `Level.NONE`.

**Log and undo.** As in Actions.

**Costs.** Under ₹1.

**It passes when**
1. a made-up quote's fact isn't shown;
2. after one report `body` ends "Written again on 5 January. Before: " and the old `what`;
3. after two, no AI call.

**For the builder.** `data/.../work/Redo.kt`: `redo(findingId: String)`. "Before" is `body`'s last paragraph, folded by `FindingCard` (digest.md). Page fails: stored text. `AiDesk.ask(…, group = "redo:<id>", notProvider = AiDesk.providerFor(topicId, foundAt))`.

### R4.1 · Puts trusted sources first and highlights the rest
Must · covers R4-01, R4-02, R4-04, R4-06

**What happens.** `05-rules.md`, 4: source level and, apart, claim `confirms`. Highest listed first. Paywalled: free text only.

**What I see.** Tag "Less trusted", source line on `surfaceAlt`, never red; tap: the `why`, "Nobody else has reported this yet." "Behind a paywall. I only used what's free to read." Tags "State-run" (tap "Run or paid for by a government."), "Sponsored" ("Paid content. It doesn't count as a second source."), "Paid for by Printly". Following switch: **Highlight less trusted sources** (`trust.highlight`).

**Limits.** The switch hides only the highlight.

**Without AI.** Same; AI never sets trust.

**Without internet or money.** Same.

**Log and undo.** "Trusting Printly blog a level more: usually confirmed" or "a level less: two cards reported". Undo: yes.

**Costs.** Nothing.

**It passes when**
1. `rbi.org.in` 5, `asha.wordpress.com` 2, `example.com` 1;
2. level 2 is highlighted at `confirms` 1, not 2;
3. 20 findings, 12 confirmed: level 2 becomes 3;
4. a video from a YouTube channel I trust says "You trust it", not "Not judged yet": one channel or author in a house of many goes by its own source.

**For the builder.** `Trust.kt`: `of`; `First.kt`'s `Known(trust, why, stateRun, paidBy, name, rule)`; `highlighted(best: Int, confirms: Int, on: Boolean): Boolean`; `learned(s: Source, findings: Int, confirmed: Int, reported: Int): Source`. `known`: starter list, my sources. A site without a `Source` gets kind `SITE`, id from `"site|<site>"`.

### R4.2 · Judges trust topic by topic, and lets me trust or block a source
Should · covers R4-03, R4-05

**What happens.** `JudgeSource` sets `myRule`, `trustBy` `ME`. `BLOCK` also makes unread findings from that site alone `DISMISSED`. A forum is never marked down: "Discussion", confirms nothing. In topics searching forums, repositories or apps, a project's own page is level 4.

**What I see.** Tap a source's name (`SourceOf`): name; "Trusted" (4, 5), "Fairly trusted" (3), "Less trusted" (2), "Not judged yet", "Discussion" or "Blocked"; reason; "Checked 2 days ago" once it has been checked; "What it brought": "12 cards, 9 confirmed elsewhere", the latest 20 as rows (those I dismissed count, but aren't listed); **Trust it**, **Block it**, **Stop trusting it**, **Unblock it** as fits. Empty: "Nothing from here yet."

**Limits.** My rule beats learning.

**Without AI.** Same.

**Without internet or money.** Works.

**Log and undo.** "Trusting Printly blog", "Blocked Printly blog", "Printly blog is judged as usual again". Undo: yes.

**Costs.** Nothing.

**It passes when**
1. after **Block it** its next item is `DROPPED`, `BLOCKED`;
2. Undo restores rule and findings;
3. a forum thread: "Discussion", `confirms` unchanged.

**For the builder.** Source gone: `CantDo("That source is gone.")`.

## Actions

| Action | What it changes | The line | Undo |
| --- | --- | --- | --- |
| `DigDeeper` | A dig, `lastDigAt` | "Started digging into gold" | No |
| `LookUpOnce` | `QUESTION` topic, id from its words | "Looking up: Are clay pots frost safe" | No |
| `CheckNow` | A look | "Looking for news about gold" | No |
| `ReportFinding` | `reportedAt`, rewrite | "You reported a card" | No |
| `JudgeSource` | `myRule`, unread findings | "Blocked Printly blog" | Yes |

## Decided here

| Decision | Why |
| --- | --- |
| Without searching, still build a digest; search in full later | Asks less of me |
| "Look now" doesn't repeat a search of the last 20 hours | Costs less |
| No Lobsters search: none is documented | Simpler |

## Packages

Paths: `core/.../x` = `core/src/main/kotlin/dev/oneapp/core/x`; same for `data`, `app`. A test named alone: same folder under `src/test`. **Check** `core x`: `./gradlew :core:test --tests "dev.oneapp.core.x"`; `data x`, `app x`: `./gradlew :data:testDebugUnitTest --tests "dev.oneapp.data.x"` (or `app`). Arch = `02-architecture.md`.

### PK-R1 · Out to the network
M · first · covers R1.3
- **Read:** Arch "Network"; R1.3
- **Write:** `core/.../net/Http.kt`, `net/Pacer.kt`, `HttpTest.kt`
- **Do:** shared signatures, `send` too (PUT, DELETE, uploads, forms; other packages add nothing to `Http`). `Pacer(rest: RestBook, clock: AppClock, sleep: suspend (Long) -> Unit)`, `wait(host)` throws `Blocked` while resting. `http` becomes `https`. R1.3 rows 1, 2. Blocked: 429; 403 `cf-mitigated: challenge`; 403/503 saying "captcha" or "challenge-platform"; redirect to `/login`, `/signin`.
- **Passes when:** R1.3, 1; after a 429 nothing is sent; `export.arxiv.org` calls are 3 s apart.
- **Check:** core `net.HttpTest`

### PK-R2 · Main text of a page
M · first · covers R1.4, R4.1
- **Read:** Arch "Shared parts"; R1.4
- **Write:** `core/.../feeds/PageText.kt`, `PageTextTest.kt`
- **Do:** jsoup, never throws, first present wins.
  - jsonLd: `ld+json`, arrays and `@graph` flattened, broken skipped.
  - title: `og:title`, `headline`, `<title>` minus last " | X" or " - X", `h1`.
  - date: `datePublished`; meta `article:published_time`, `date`, `pubdate`, `publish-date`, `dc.date`; `time[datetime]`. Plain date = midnight UTC; over a day ahead = null.
  - author: `author.name`, meta `author`, `[rel=author]`. language: `html[lang]`, `og:locale`, script.
  - paywall: `isAccessibleForFree` false; class or id with "paywall"; or "subscribe to continue/read", "to continue reading" with under 1,500 characters of text.
  - text (after paywall): remove `script, style, noscript, nav, aside, footer, header, form, iframe, svg, button, [hidden], [aria-hidden=true]`, and elements (not `body, article, main`) whose class or id has comment, sidebar, share, related, promo, advert, cookie, newsletter, breadcrumb, footer, menu, paywall. Each `p, pre, blockquote, li` of 25+ characters scores 1 + commas (`, ， 、`) + min(length/100, 3), all to parent, half to grandparent; times 1 − link share. Join the best element's `p, h2-h4, li, pre, blockquote` by blank lines, skipping mostly-link ones. Under 200 characters: `article`, then `og:description`. Max 200,000.
- **Passes when:** (`p` = 100-character sentence)
  1. link `<nav>` + `<article>` of 3 `p`: those 3;
  2. `headline` "Gold up", `datePublished` "2027-01-04", `<title>Gold up | Daily</title>`: both read;
  3. `isAccessibleForFree:false`, one `p`: paywall true;
  4. `div.comments` of 10 `p` beside a `div` of 3: the 3;
  5. `lang="hi-IN"` Hindi: "hi", text kept;
  6. empty `div`, `og:description` "Short", broken JSON-LD: "Short".
- **Check:** core `feeds.PageTextTest`

### PK-R5 · News and paper searches
M · after PK-R1 · covers R1.1, R1.4
- **Read:** `research/search-services.md` 3; `05-rules.md` 5; R1.4
- **Write:** `core/.../research/search/News.kt`, `search/Papers.kt`, `NewsPapersTest.kt`
- **Do:** `Hit(url, title, summary?, site, publishedAt: Long?, language, points: Int?, comments: Int?)`. `suspend fun x(http: Http, q: PlanQuery, since: Long): List<Hit>`: `googleNews` (`site` from `<source url>`), `bingNews`, `arxiv`, `crossref`, `openAlex`; 10 newest since `since`.
- **Passes when:** saved answers map url, title, date; broken body: empty.
- **Check:** core `research.search.NewsPapersTest`

### PK-R6 · Code, forum, app, podcast searches
M · after PK-R5 · covers R3.1
- **Read:** `05-rules.md` 5; `research/sources-tech.md` (Bluesky, IzzyOnDroid, iTunes); PK-R5
- **Write:** `core/.../research/search/Repos.kt`, `search/Talk.kt`, `search/Apps.kt`, `OtherSearchTest.kt`
- **Do:** GitHub `/search/repositories` (new in 60 days by stars; and by update; optional `GITHUB_READ`), Hacker News `search_by_date` (`show_hn` for apps), Bluesky `searchPosts`, iTunes `search?country=IN`. `izzy(json: String, q: String, since: Long): List<Hit>` on IzzyOnDroid's `index-v2.json` (all words in name or summary; fetched weekly, 20 MB).
- **Passes when:** each maps a saved answer; HN with no url gets its item page.
- **Check:** core `research.search.OtherSearchTest`

### PK-R7 · Paid searches
M · after PK-R5 · covers R1.3
- **Read:** `research/search-services.md` 2; PK-R5
- **Write:** `core/.../research/search/Paid.kt`, `PaidTest.kt`
- **Do:** `Paid(name: String, usd: Double, key: KeyName, search: suspend (Http, String, PlanQuery, Long) -> List<Hit>)` (String = key): exa lite 0.004, tavily basic 0.008, brave 0.005, India. Not 2xx: `ServiceDown(name, code)`.
- **Passes when:** requests and mapping match; 401 throws.
- **Check:** core `research.search.PaidTest`

### PK-R3 · SearchDesk
M · after PK-R6, PK-R7 · covers R1.2, R1.3
- **Read:** `05-rules.md` 5; R1.3; PK-R5
- **Write:** `core/.../research/Search.kt`, `SearchTest.kt`
- **Do:** `SearchDesk(http, keys: Keys, meter: SearchMeter, memory: SearchMemory, clock: AppClock)`; `look(query, since, freeOnly = false)` as in the rules; `freeOnly` asks no paid service; `newRun()` forgets who is down. `interface SearchMeter`, all suspend: `freeLeftToday(name): Int`, `order(): List<String>`, `mayPay(usd): Boolean`, `used(name, usd): Double` (rupees), `down(name, why: String?)`. `interface SearchMemory`: suspend `get(key): Pair<Long, List<Hit>>?`, `put(key, hits)`. Key: place, language, `Words.plain(query)`; reuse under 20 h. `Outgoing.check` first. A hit fits if its title shares a query word or isn't English.
- **Passes when:** same query in 19 h: one request; 21 h: two; 3 fitting free news hits: nothing paid; R1.3, 3.
- **Check:** core `research.SearchTest`

### PK-R8 · What is due, and trust
M · first · covers R1.1, R1.2, R1.3, R4.1, R4.2
- **Read:** R1.1 to R1.3; R4.1; `05-rules.md` 4, 7
- **Write:** `core/.../research/Planner.kt`, `PlannerTest.kt`, `core/.../research/Trust.kt`, `TrustTest.kt`
- **Do:** their builder parts. Unknown wordpress, blogspot, substack, medium: 2 "A personal blog"; prnewswire, businesswire, globenewswire: 2 "A press-release site"; forum: 3 "Discussion".
- **Passes when:** R1.1, 1; R1.2, 1; R1.3, 2; R4.1, 1 to 3.
- **Check:** core `research.PlannerTest`, `research.TrustTest`

### PK-R10 · Items into findings
M · after PK-R8 · covers R3.1, R1.4
- **Read:** `05-rules.md` 6; R3.1; R1.4; starter `.../research/Fit.kt`
- **Write:** `core/.../research/Judge.kt`, `JudgeItemsTest.kt`
- **Do:** as R3.1.
- **Passes when:** R3.1, 1 to 3; R1.4, 1; R4.2, 1 and 3.
- **Check:** core `research.JudgeItemsTest`

### PK-R11 · The card
M · after PK-R10, PK-TP4 · covers R3.1, R3.2, R1.4
- **Read:** R3.1; `05-rules.md` 6; `06-ai.md` "Checking every answer"; starter `ai/Jobs.kt`
- **Write:** `core/.../research/CardRules.kt`, `CardRulesTest.kt`
- **Do:** `card`, `checked` (`KindLines` for the last sentence of `what`, `noAdvice` for money topics); `quotesOnly(f: Finding, texts: List<String>): Finding`.
- **Passes when:** R3.1, 4; R3.2, 1; R1.4, 2.
- **Check:** core `research.CardRulesTest`

### PK-R12 · Dig rules
S · first · covers R1.2
- **Read:** `05-rules.md` 8; R1.2; starter `text/Facts.kt`
- **Write:** `core/.../research/Dig.kt`, `DigTest.kt`
- **Do:** R1.2's `Dig.kt`; `byItself(findings: List<Finding>, topics: List<Topic>, now: Long): Finding?`, `account(subject: String, texts: List<String>): String`.
- **Passes when:** R1.2, 3 and 4; a round with 1 new fact stops.
- **Check:** core `research.DigTest`

### PK-R4 · Running night and feeds
L · after PK-R8 · covers R1.1
- **Read:** R1.1; Arch "Background work"; starter `data/.../work/TidyStep.kt`
- **Write:** `data/.../work/Night.kt`, `work/Feeds.kt`, `NightTest.kt`
- **Do:** `Night` and `Feeds(runs, clock, night: Night, steps: List<FeedsStep>)`, the step types from the starter's `work/Steps.kt`; names and order as in R1.1; 8 minutes, going on next time. Shared `Mutex`. `status.ok("night", day)`, `status.ok("feeds")`, `status` `net` ok when connected and bad when not; short run `"night:short"`.
- **Passes when:** R1.1, 2 to 5, with `TestClock`.
- **Check:** data `work.NightTest`

### PK-R20 · Sources I picked
M · after PK-R4, PK-R8, PK-CH1, PK-CH3, PK-R24, PK-R22 · covers R1.1, R1.3
- **Read:** R1.1; R1.3; `areas/channels.md` I7.1
- **Write:** `data/.../work/FeedStep.kt`, `FeedStepTest.kt`, `app/AppGraph.kt`
- **Do:** steps `feeds` (night) and `picked` (two-hourly): every due source that isn't a newsletter; `FORUM` by `ForumReader` (not JSON: `FeedReader`), `API` and `PAGE_LIST` by `ListReader`, the rest by `FeedReader`; every address through `movingDays` (starter `First.kt`); a `spare` source waits until another of its topic is `BROKEN`; `NewOnes`, `item` rows with `quiet`, `sourceAfter`.
- **Passes when:** with `FakeNet`, a second run adds no item; a source failing all week is `BROKEN`.
- **Check:** data `work.FeedStepTest`

### PK-R13 · Looking
M · after PK-R3, PK-R4, PK-R23, PK-TP6, PK-M1 · covers R1.1, R1.3
- **Read:** R1.2; R1.3; `03-data.md` "Writing"; starter `data/.../Store.kt`
- **Write:** `data/.../work/LookStep.kt`, `LookStepTest.kt`, `app/AppGraph.kt`
- **Do:** `look(topic: Topic)`: queries, `item` rows, check times (`Rhythm.next` with `openedShare`); steps `looks`, `due`; `OPPORTUNITY` topics and idle watches are skipped. Each look is a `run` row, `runs.run(RunKind.ONCE, topicId)`. Register `looks` and `due` in `AppGraph`.
- **Passes when:** two runs add items once; all failing: retry in 3 hours.
- **Check:** data `work.LookStepTest`

### PK-R14 · Judge, read, cards
M · after PK-R2, PK-R11, PK-R13, PK-R20, PK-TP4, PK-TP8, PK-CH6, PK-CH10, PK-P5 · covers R3.1, R4.1
- **Read:** R3.1; R4.1; `06-ai.md` "Asking"; starter `data/.../Store.kt`
- **Write:** `data/.../work/JudgeStep.kt`, `work/ReadStep.kt`, `work/CardStep.kt`, `CardStepTest.kt`, `app/AppGraph.kt`
- **Do:** steps `judge`, `read` (best 40; no paywalled or `mail:` item; repository facts by `RepoFacts`; `LongReader` for new videos and episodes), `LinkGuess` (its project goes to both card functions as `helps`), `cards` (a finding with `status` `long:<id>` "read" keeps its body, facts and `worthTime`), and in `CardStep.kt` `sources` (`Trust.learned` by `store.write(By.APP, …)`, then `SourceSuggest.pick` asks: I7.3, 2). An item whose `transcriptUrl` starts `mail:` gets its `HAS_PAGE` link. `quiet` saves, `over()`. AI: 5 findings a request, only `by` `RULES`, not reported. `suspend fun findingFrom(item: Item): String?` (no topic). `due` and `picked` end by judging and carding what they brought, then `AfterLook.run` for each topic looked at.
- **Passes when:** AI off, every fitting item has a card; rerun changes nothing.
- **Check:** data `work.CardStepTest`

### PK-R15 · Running a dig
M · after PK-R12, PK-R14, PK-P4 · covers R1.2
- **Read:** R1.2; `05-rules.md` 8; `06-ai.md` "Asking"
- **Write:** `data/.../work/Dig.kt`, `DigRunTest.kt`, `app/AppGraph.kt`
- **Do:** `Dig.run(kind: Kind, id: String, mine: Boolean)` in `runs.run(RunKind.DIG, topicId)`; step `dig`. New id from `"dig|<id>|<day>"`. Target gone: end quietly. Call `known()` first; show what it gives under "Already found". Register `dig` in `AppGraph`.
- **Passes when:** one `ACCOUNT`, facts sourced, once a day; R1.2, 2.
- **Check:** data `work.DigRunTest`

### PK-R16 · The five actions
M · after PK-R15 · covers R1.2, R1.3, R3.2, R4.2
- **Read:** "Actions"; R3.2; R4.2; starter `data/.../action/NoteActions.kt`
- **Write:** `data/.../action/ResearchActions.kt`, `work/Redo.kt`, `ResearchActionsTest.kt`
- **Do:** `interface ResearchStarter { fun dig(kind: Kind, id: String); fun check(topicId: String?); fun once(topicId: String, dig: Boolean); fun redo(findingId: String); fun running(): Flow<Set<String>> }`, the handler's constructor argument; PK-R18 gives it in `AppGraph`'s research section. `Undo.NEVER` except `JudgeSource`. No query passes `Outgoing.check`: `CantDo("I can't send that to a search. Try fewer words, without names or numbers.")`. Gone: `CantDo("That's gone.")`.
- **Passes when:** R3.2, 2 and 3; R4.2, 2; `LookUpOnce` twice: one topic.
- **Check:** data `action.ResearchActionsTest`

### PK-R22 · The network in the app
S · after PK-R1 · covers R1.3
- **Read:** PK-R1; `app/AppGraph.kt`; starter `data/.../Books.kt`
- **Write:** `data/.../RestStore.kt`, `RestStoreTest.kt`, `app/AppGraph.kt`
- **Do:** `RestBook` kept in `status`; `pacer` and `http` in `AppGraph`'s research section.
- **Passes when:** a host's rest is still there after a new `RestBook` is made.
- **Check:** data `RestStoreTest`

### PK-R23 · Searching in the app
S · after PK-R3, PK-R22, PK-M1 · covers R1.3
- **Read:** PK-R3; R1.3; `app/AppGraph.kt`
- **Write:** `data/.../SearchStores.kt`, `SearchStoresTest.kt`, `app/AppGraph.kt`
- **Do:** `SearchMeter` (`spend` rows: free searches are recorded at 0, paid ones go via `MoneyBook`, at half pace at `CAREFUL`; `down` writes the log line of a switch), `SearchMemory` (`status` `q:<hash>`, 10 hits); `searchDesk` in `AppGraph`.
- **Passes when:** a free search leaves a `spend` row of 0; the same query is remembered.
- **Check:** data `SearchStoresTest`

### PK-R21 · What a card's taps do
S · after PK-D1, PK-R16, PK-CH6, PK-T8 · covers R2.1
- **Read:** `ui/parts/FindingCard.kt`; `model/.../action/Action.kt`
- **Write:** `app/.../ui/parts/FindingEvents.kt`, `FindingEventsTest.kt`
- **Do:** one function every screen with cards uses. **Add a line** = `AddNote` about it; **Make it a task** = `AddTask` (title, from it); **Remind me** (day and time, it rings) = `SetReminder`; **Check back** ("Tomorrow", "In a week", "Pick a day") = `CheckBack`; **Follow this** = `FollowSource` (main site); **Dig deeper** = `DigDeeper` (price by `Dig.roughInr`); report = `ReportFinding`; **Read it for me** = `LongReader.read`. **Link to a project** is in the card itself (PK-P13).
- **Passes when:** each tap sends its action.
- **Check:** app `ui.parts.FindingEventsTest`

### PK-R17 · The night on the phone
L · after PK-R4, PK-T3, PK-R14 · covers R1.1
- **Read:** R1.1; Arch "Background work"; `research/android-platform.md` 2
- **Write:** `app/.../work/NightService.kt`, `work/FeedsWorker.kt`, `NightStartTest.kt`, manifest (research's section)
- **Do:** `specialUse` service, `START_STICKY`, wake lock 150 minutes, silent channel "Work in the background", one at a time, starts per D counted by `Night`. `NightStarter.startIfDue()` from `MainActivity`, boot receiver, `FeedsWorker` (2-hourly, network); refused start: `status` `night` bad.
- **Passes when:** done D starts nothing, due D once. On the phone:
  1. ready 2 hours ahead, lead 118, app closed, unplugged: notification within 5 minutes;
  2. restart then: it returns;
  3. flight mode overnight: a digest, then new finds on reconnecting.
- **Check:** app `work.NightStartTest`

### PK-R18 · Digs and looks I start
M · after PK-R16, PK-R17, PK-TP8, PK-D11 · covers R1.2, R1.3, R3.2
- **Read:** R1.2; R1.3; PK-R17
- **Write:** `app/.../work/DigService.kt`, `work/CheckWorker.kt`, `work/Starter.kt`, `StarterTest.kt`, manifest; the research section of `AppGraph`
- **Do:** `ResearchStarter`: digs in `DigService` (`START_REDELIVER_INTENT`, silent "Digging"); looks, rewrites and offline digs as unique network-bound work. A check of an `OPPORTUNITY` topic runs `graph.huntNow(topicId)` (empty until PK-O9); any check ends with `BuildDigest(today)` when there is no digest yet.
- **Passes when:** `check` twice queues once; `running()` has the id.
- **Check:** app `work.StarterTest`

### PK-R19 · A source's page
M · after PK-R16, PK-AP2, PK-D10, PK-D13, PK-CH4 · covers R4.2
- **Read:** R4.2; `07-screens.md` "For every screen"; starter `app/.../ui/notes/NotesScreen.kt`
- **Write:** `app/.../ui/source/SourceScreen.kt`, `source/SourceModel.kt`, `SourceScreenTest.kt`, `data/.../query/FindingQueries.kt` (add its queries), `ui/Screens.kt`
- **Do:** R4.2's page at route `SourceOf(id)`, with **Stop** (`StopSource`) for a source I picked; put it in `ui/Screens.kt`.
- **Passes when:** trusted, blocked, empty show R4.2's words.
- **Check:** app `ui.source.SourceScreenTest`
