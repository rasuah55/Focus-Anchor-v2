# Topics

What I follow. Searching and judging are the research area's.

**How it fits together:** pure functions in `:core` `research/`; `TopicActions`, `TopicQueries`, `TopicCare`, `AfterLook` in `:data`; `ui/following/`, `ui/topic/` in `:app`.

## Requirements

### R2.1 · Turns one sentence into a filled-in plan that one tap approves
Must · covers R2-01, R2-02, R2-04, R2-05, R2-08

**What happens.** `PlanTopic` saves a `PLANNED` topic from `PlanByRules` (`05-rules.md`, 15) within a second. AI's plan replaces it if within 8 s, nothing touched. **Follow this** runs `StartTopic`. The first look ends in an account. `PLANNED` topics are binned after 14 days, imported ones apart. For kind `OPPORTUNITY` the plan is made with `OppPlan.subject`, `fitting` and `make` (areas/opportunities.md O1.1).

**What I see.** **Follow something new** (Following) opens the box with "follow " typed. The plan: a title and five chip lines.
- **I'll look for**: the `lookFor` sentences, editable.
- **Where**: "News, papers, discussions", one per `Place`.
- **How often**: "Every 2 days, and I'll adjust"; **Let the app decide**, **Daily**, **Weekly**, **Monthly**.
- **How deep**: "Quick looks, digging when something is unclear", **Quick looks only**, **Proper digs**.
- **For how long**: "Until you stop it", "Until 1 March" or "Until the budget is passed".

Buttons **Follow this**, **Not now** (waits under "Not started yet"). At most one question with two buttons: "Gold prices, or gold mining companies?" (**Gold prices**, **Mining companies**). Likewise "The company, or the fruit?" (apple), "…the rainforest?" (amazon), "The language, or the snake?" (python), "…island?" (java), "The car, or the animal?" (jaguar), "The planet, or the metal?" (mercury). Skipped means the first. The answer joins the sentence; the plan is made again.

**Limits.** 5 queries, `Outgoing.check` passed. Title 40 letters.

**Without AI.** Rules' plan. No rule word (Hindi, Japanese): one news query of the first 6 words.
**Without internet or money.** The look waits.
**Log and undo.** See Actions. Undo bins it, or makes it `PLANNED` again.
**Costs.** One `plan_topic`.

**It passes when**
1. "I want to follow what moves gold until March", on 2026-12-22: title "What moves gold", `untilDate` "2027-03-01", place `NEWS`.
2. "gold" asks the question; skipped, a query is "gold price".
3. `StartTopic` twice: one topic, one log line.

**For the builder.** Titles compare by `Words.plain`. `ACTIVE` or `PAUSED`: "You already follow What moves gold". `STOPPED` or `ENDED`: that row becomes `PLANNED` again. `forId` adds a `FOR` link. `StartTopic`: `ACTIVE`, `nextCheckAt = now`, `everyDays` from the plan or 2; a `preset` adds its sources with `LOOKS_IN`.

### R2.2 · Sets how often and how deep to search by itself, and takes a correction
Must · covers R2-03, R2-06, R2-07

**What happens.** `05-rules.md`, 7, 8. `CorrectTopic` uses this table, then `plan_topic` (`PLAN`, `CORRECTION`) if no row fits.

| Sentence | Change |
| --- | --- |
| less about X, no X, without X, not X, not about X | X into `not`, out of `must` and `may` |
| more X, more about X, also X | X into `may`; query "title X" |
| only X | `must` = X; queries "title X" |
| daily, weekly, monthly, every N days | `everyDays` 1, 7, 30, N (1 to 30) |
| only from X, not from X (a domain) | into `sitesOnly`, `sitesNot` |
| until a date; until some words | `untilDate`; `untilEvent` |
| in Japanese, also Hindi (also fr, de, es, zh) | language and a news query in it |

`sitesOnly` and `sitesNot` are applied where items are judged (research).

**What I see.** With **Undo**: "I'll skip “mining companies” from now on.", "I'll look for more on “banks”.", "I'll only look for “bonds”.", "I'll look every 7 days.", "I'll only read reuters.com.", "I'll leave out reuters.com.", "I'll follow this until 1 March.", "I'll read Japanese too.", by AI "I changed what I look for." On a topic's page every sentence of the table is a correction, and **Change** has the field "Say what to change", which shows the line it answers. A line of "I'll look for" taken out takes along the queries and words that share its rarer words; a new or rewritten one adds a query and its words; the last line can't be taken out. **For how long** offers "Until you stop it", "For a month", "Until a date". A rhythm that changes by a third or more writes one line, such as "Looking at Gold every 4 days now: little news", with Undo; "Set how often and how deep to search: Off" leaves every rhythm as it is.

**Limits.** `everyDays` stays if I set it or `alone.rhythm` isn't "alone".

**Without AI.** No row: "I couldn't work out what to change. Try “less about mining” or “weekly”."
**Without internet or money.** Works.
**Log and undo.** The line above; Undo restores the plan.
**Costs.** Nothing by rules.

**It passes when**
1. "less about mining companies": it is in `not`, with the first line.
2. "every 3 days": `plan.everyDays` and `topic.everyDays` are 3.0.
3. "make it better", AI off: no change.
4. "weekly" typed on a topic's page changes that topic; on Today it doesn't.
5. taking out "Central banks buying or selling gold" leaves no query with "central bank"; Undo brings it back.
6. "For a month" on 25 December: `untilDate` 25 January;
7. a feed without news for a month is read less often than one with news, within `feed.minutesPicked` and `feed.minutesMax`.

**For the builder.** `Corrections.read(sentence, plan, title, now: LocalDateTime): Corrected?`, null = no row. `DateReader` reads dates. Research calls `Rhythm.next` with `TopicRules.openedShare`.

### I1.1 · Finds GitHub repositories that suit my projects and interests
Must · covers I1-01, I1-02, I1-03, I1-04

**What happens.** A project is offered a `PROJECT_WATCH` plan, "For Photo book", from its purpose, tasks, problems and `leansOn`. Any number of stars counts; no forks or archived ones.

**What I see.** "Watch for things that help Photo book?" **Follow this**, **Not now**. The card's `what`: the description, then "Last change 3 days ago." (within 90 days), "Quiet since March." (older; year if not this one) or "Archived." In the body "1,240 stars · MIT licence" or "3 stars · No licence given". `whyMe`: "Could help Photo book: mentions photo sorting."

**Limits.** Not for sensitive projects. No query holds its title, names or `Facts.names`.

**Without AI.** The description's own words.
**Without internet or money.** Free; key `GITHUB_READ` optional. Details refused: "Couldn't check how it's looked after."
**Log and undo.** As R2.1.
**Costs.** Just the card.

**It passes when**
1. `pushedAt` 2026-03-02, today 2026-12-22: "Quiet since March."
2. "Photo book", purpose "sort and print family photos": queries hold "photos", never "Photo book".

**For the builder.** `RepoFacts.read(json): RepoInfo?`, `careLine(r, today)`, `detail(r)`; `GET api.github.com/repos/{owner}/{name}`. `ProjectWatch.plan` takes the 6 commonest words that aren't stop words: 2 `REPOS`, 1 `APPS`, 1 `NEWS` query. Refreshed weekly until I edit it. A project's offer (areas/projects.md P1.1) calls `offerWatch`, which makes this `PLANNED` topic.

### I1.2 · Watches the ones I rely on for big releases or signs of being abandoned
Should · covers I1-05

**What happens.** Weekly, for repositories in an `ACTIVE` `HELPS` finding or a standing `leansOn`, from `releases.atom` and the details. Big = the version's first number went up, or "breaking" in the notes. Abandoned = archived, or unchanged for 12 months after 90 days or more of activity.

**What I see.** "llama.cpp 4.0 is out: a big release" with "Photo book relies on it."; "photo-sorter looks abandoned" with "No change since November 2025." or "Its owner archived it."

**Limits.** No pre-releases or releases over 30 days old; each said once.

**Without AI.** Same.
**Without internet or money.** Waits.
**Log and undo.** Nothing to log.
**Costs.** Nothing.

**It passes when**
1. "v1.9.0" then "v2.0.0" is big; "v2.0.0" then "v2.1.0" isn't.
2. made 2024-01-01, changed 2025-11-01, today 2026-12-22: abandoned.

**For the builder.** `RepoWatch.judge(repo, releases, today): RepoNews?`. Kind `RELEASE`, id `Ids.from("release|owner/name|tag")` or `("abandoned|owner/name")`; an existing row, binned too, stays.

### I2.1 · Finds new apps tied to what I follow or a project's problem
Must · covers I2-01, I2-02, I2-03, I2-04

**What happens.** Only plans with place `APPS` look for apps, never every launch. Android apps come from IzzyOnDroid, Show HN, news and web search, as Play has no list; iPhone apps from Apple's App Store.

**What I see.** `what`: what it does differently, then "Free · Android", "₹499 · iPhone only, listed for the idea", "Free · Android and iPhone" or "Price not given · Android". The store says price and platform: IzzyOnDroid and F-Droid free and Android, Google Play Android, the App Store iPhone; what isn't known says so.

**Limits.** New = released within 90 days.

**Without AI.** Key sentences and the price line.
**Without internet or money.** Free places.
**Log and undo.** Nothing to log.
**Costs.** Just the card.

**It passes when**
1. iOS only, "₹499": "₹499 · iPhone only, listed for the idea".
2. an app fitting no topic makes no finding.
3. an app from F-Droid ends "Free · Android".

**For the builder.** `KindLines.app(price: String?, android: Boolean, ios: Boolean): String`, the last sentence of `what`.

### I3.1 · Follows each finance subset as its own topic, with its own rhythm
Must · covers I3-01, I3-02, I3-03, I3-04, I3-05

**What happens.** Eight ready plans (`08-first-topics.md`). A known decision day makes the topic due at 18:00 the evening before and 07:00 the morning after. One looked at weekly or less gets, at most every 28 days, a `SHIFT` finding when a number on one subject changed between months.

**What I see.** "US card late payments: 3.2% in November, 3.5% in December", sourced.

**Limits.** Money topics drop sentences with: "you should buy", "you should sell", "investors should", "buy now", "sell now", "time to buy", "time to sell", "worth buying", "buy the dip", "book profits", "strong buy", "buy rating", "sell rating", "we recommend". Such a title becomes "A view from reuters.com on What moves gold".

**Without AI.** Rules. `write_account` may word it; a new number keeps the rules' text.
**Without internet or money.** Works.
**Log and undo.** Nothing to log.
**Costs.** One `write_account` a shift.

**It passes when**
1. "late payments were 3.2%" (November) and "late payments reached 3.5%" (December) give both, in order.
2. decision day 2027-01-27: due 26 January 18:00, then 28 January 07:00.
3. "It is time to buy gold." is in no card.

**For the builder.** `Shift.find(title, findings, today): ShiftLine?`. Decision days are `plan.knownDates`. Units %, ₹, $, bps, tonnes, bn, tn. Same subject: Jaccard 0.5 or more of the other words, months and years removed. Month: the sentence's, else `publishedAt`, else `foundAt`. `TopicRules.due(next: Long, knownDates: List<String>, now): Long`: the earlier. `KindLines.isMoney(plan, title)`: has gold, stock, share, fund, market, bank, debt, invest, equity, bond, rupee or rate. `KindLines.noAdvice(text)`. Research calls both.

### I4.1 · Follows tech and AI: research, releases, techniques, projects and phones
Must · covers I4-01, I4-03, I4-04, I4-05

**What happens.** Ready plans (`08-first-topics.md`).

**What I see.** What's different, then:
- `RELEASE`: "Could change something in Photo book." or "Nothing in your projects seems to change."
- `PAPER`: "Tried only by its authors so far." or "3 sources report it working."; then "Could help Photo book." or "No use for your projects that I can see."
- `PHONE`: "About ₹79,999 in India." or "No price in India yet." A launch in a topic about phones is a `PHONE` card. `RELEASE` is a new version of software or an AI model, only in topics about tech or a project's tools, never in a money topic or for a decimal number alone; in other topics a release of something a project leans on still says what it could change. A topic with decision days shows "Next decision: 27 January" ("27 and 28 January" when they stand together); when none is left, "The next dates aren't known yet."

**Limits.** No price conversion. Leaks and deals aren't phones.

**Without AI.** As above.
**Without internet or money.** Same.
**Log and undo.** Nothing to log.
**Costs.** Just the card.

**It passes when**
1. "launched in India at ₹79,999": "About ₹79,999 in India."
2. "priced at $799": "No price in India yet."
3. "RBI announces rate decision" in a money topic is `NEWS`; "Ktor 3.4 released" in a tech topic is a `RELEASE`.
4. today 25 December, a decision on 27 January: "Next decision: 27 January".

**For the builder.** `KindLines.release(helps: String?)`, `technique(confirms: Int, helps: String?)`, `phonePrice(text)`: the first ₹ or Rs amount of 5,000 or more within 200 letters of price, starts, starting, priced or launched. `isPhone(title)`: launch, launches, unveiled or price, and no deal, leak, rumour or discount; in a phones topic that's `PHONE`. Research calls these.

### I4.2 · Follows discussions, and how opinions are shifting
Must · covers I4-02, I4-06

**What happens.** A discussion card shows views and disagreement. Monthly, a topic with `FORUMS` compares the last 4 weeks with the 4 before on Hacker News. Reddit counts only through web searches. A card from a Discourse or Lobsters forum I follow gets views and "Discussed in 84 replies" from that forum's own JSON.

**What I see.** "For: “Halved our memory use.” Against: “Worse on long texts.”", linked, and "4 threads, 212 comments". A shift: "On Hacker News, talk on small models turned more doubtful: 4 weeks against the 4 before.", "… turned more positive …" or "… doubled …".

**Limits.** Up to two exact quotes For and two Against, 25 words each, never a name. A shift needs 30 comments in each window and net tone moved by 0.15, or 10 threads and twice as many.

**Without AI.** For: "works well", "impressed", "better than", "switched to", "solved", "worth it". Against: "broken", "worse", "disappointed", "overhyped", "regression", "useless", "stopped using", "doesn't work".
**Without internet or money.** Waits.
**Log and undo.** Nothing to log.
**Costs.** Nothing.

**It passes when**
1. "Works well for us" and "It's worse on long texts": one For, one Against.
2. net +0.30 then +0.05, 40 comments each: "more doubtful".
3. a Discourse topic with six replies gives two quotes, "Discussed in 6 replies" and their links, and no names.

**For the builder.** `Talk.voices(List<Comment>): List<Comment>`, `Talk.shift(topic: String, before: Window, now: Window): String?`; `Comment(text, url)`, `Window(threads: Int, comments: List<Comment>)`. Net = share For minus share Against. HN `search_by_date` and `/items/{id}` (`research/sources-tech.md` 2), 3 top threads a window. `AfterLook` adds voices to new `DISCUSSION` findings; a shift is kind `SHIFT`. `Talk.voices` gives up to two For and two Against, and no sentence that names somebody with "@".

### I5.1 · Adds any new area from one sentence, and now and then suggests one
Must · covers I5-01, I5-02, I5-03, I5-05

**What happens.** A sentence is typed, or is a title I tap **Follow this** on (`forKind`, `forId`). The app suggests a phrase standing in 5 or more notes, opened findings or projects of the last 30 days that fits no topic, and never starts it without my tap. A sentence that says video, channel, podcast or episode searches videos or podcasts too.

**What I see.** "Follow solar pumps? It comes up in 6 things you read or wrote." **Follow this**, **Not now**.

**Limits.** One in 14 days; never one stopped or asked before; nothing sensitive counted.

**Without AI.** Same.
**Without internet or money.** Works.
**Log and undo.** A yes logs as `StartTopic`.
**Costs.** Nothing.

**It passes when**
1. a phrase in 5 notes: one ask; in 4: none.
2. matching a `STOPPED` topic: none.
3. with 100 topics, Following's query answers within 1 s.
4. "podcasts about gold" looks for "gold" in news and podcasts.

**For the builder.** `Suggest.of(things: List<String>, topics: List<Topic>, asked: List<String>): Found?`, `Found(phrase, count)`: runs of 2 or 3 words with no stop word, once per thing. The ask is `START_TOPIC`, running `StartTopic` on a `PLANNED` topic made with it; `asked` = earlier asks in any state.

### I5.2 · Lets a big area hold smaller topics, opened up one at a time
Should · covers I5-04

**What happens.** An `AREA` topic holds others; it's never searched.

**What I see.** Its topics, then "Also in finance: " with a chip per ready plan not started. On a topic, **More**, **Move under an area**: the areas, **New area**, **No area**.

**Limits.** One level.

**Without AI.** Same.
**Without internet or money.** Same.
**Log and undo.** "Moved What moves gold under Finance"; Undo moves it back.
**Costs.** Nothing.

**It passes when**
1. an area under an area: "An area can't go inside another."
2. starting a finance plan with no Finance area makes one and sets `parentId`.

**For the builder.** `parentId` "" takes it out. A binned area's topics show at top level.

### I5.3 · Brings across the radars' interests and my profile as a start
Should · covers I5-06

**What happens.** The import (`areas/app.md`) reads file two, profile and opportunities too. Each interest becomes a `PLANNED` topic, `preset` "import:name", never binned by age (`areas/app.md`, B3.4). Old reports stay in Notion.

**What I see.** "From your radar", the names and **Follow all of these**, beside the ready plans.

**Limits.** Known names are skipped.

**Without AI.** Plans use the interest's search terms.
**Without internet or money.** Same.
**Log and undo.** One "Following …" line each.
**Costs.** Nothing.

**It passes when**
1. 11 interests give 11 topics; importing again adds none.
2. `everyDays` 7 in the file gives `plan.everyDays` 7.

**For the builder.** The topic rows are made by app's `bringIn`; 5 queries at most.

### I6.1 · Follows a topic for a while, pauses or stops it, and catches me up
Must · covers I6-01, I6-03, I6-04, I6-05

**What happens.** A topic ends as in `05-rules.md`, 7, and asks once. **Pause** waits for me or a date. **Stop** is for good. The first look after a resume ends in an account.

**What I see.** **Pause**: "Until I say", "Until a date". **Stop**: "What it found stays searchable." "What moves gold: it's over. Keep following it?" **Keep following**, **Let it end**. "While it was paused (12 March to 4 May)", up to 5 sourced lines "3 April: …", or, on its page only, "Nothing new happened while it was paused."

**Limits.** Stopped is never suggested. The app never pauses or ends a topic of kind `OPPORTUNITY` by itself.

**Without AI.** The findings' own `what`; with AI, `write_account`.
**Without internet or money.** The account waits.
**Log and undo.** See Actions; Undo restores. Ending is logged as `StopTopic` by the app.
**Costs.** One `write_account` a resume.

**It passes when**
1. `untilDate` 2027-03-01: `ENDED` on 2 March, one ask only.
2. `resumeOn` today: the night resumes it.
3. resuming an `ENDED` topic clears `untilDate`, `untilEvent`.

**For the builder.** `StopTopic` fades asks. `Account.of(findings, from, to): AccountText?`; kind `ACCOUNT`, id `Ids.from("account|topicId|day")`, day = the resume day, or "start".

### I6.2 · Pauses a topic by itself, but rarely, and says so
Must · covers I6-02, I6-06, I6-07

**What happens.** `05-rules.md`, 7; no-news pauses get a monthly look.

**What I see.** Those words, **Undo**. With `alone.pauseTopics` "ask": "Pause phones? Nothing new for six weeks." **Pause it**, **Keep it**.

**Limits.** One a week; never while I'm away, under 60 days old, or an `AREA`, `QUESTION`, `PROJECT_WATCH` or `OPPORTUNITY`; "off": never.

**Without AI.** Same.
**Without internet or money.** Needs 6 real looks.
**Log and undo.** The words are the line; Undo resumes.
**Costs.** Nothing.

**It passes when**
1. 6 empty looks over 46 days at home: paused; with 20 of them away: not.
2. two due the same night: one is paused.

**For the builder.** `TopicRules.pause(t, f: PauseFacts, now): String?`, `PauseFacts(emptyLooks, quietDays, idleDays, digestsOpened, shown)`, days away taken out; looks are `run` rows with this `topicId`. No news: `nextCheckAt` = now + 30 days; else null. Research also takes due `PAUSED` topics, and skips watches of inactive projects.

## Actions

| Action | What it changes | The line | Undo |
| --- | --- | --- | --- |
| `PlanTopic` | new topic, `FOR` link | "Planned What moves gold" | Yes |
| `StartTopic` | state, plan, sources, area | "Following What moves gold" | Yes |
| `EditTopic` | title, plan, `parentId`, `everyDays` (both) | "Changed What moves gold" | Yes |
| `CorrectTopic` | plan | R2.2 | Yes |
| `PauseTopic` | state, `resumeOn`, why | "Paused phones"; by the app its reason | Yes |
| `ResumeTopic` | state, next look | "Following phones again" | Yes |
| `StopTopic` | state, asks | "Stopped following phones" | Yes |

## Decided here

| Decision | Why |
| --- | --- |
| AI's plan never changes the title or kind | Simpler |
| No watch for a sensitive project | My data is safe |
| Imported interests don't lapse | Asks less of me |

## Packages

### PK-TP1 · A plan from a sentence
M · first · covers R2.1
- **Read:** `05-rules.md` 15; R2.1; `Parts.kt`; `digest/Shorten.kt` and test
- **Write:** `core/.../research/PlanByRules.kt`, `PlanByRulesTest.kt`
- **Do:** `PlanByRules.plan(sentence, ready: List<ReadyPlan>, country, today: LocalDate): Planned`; `ReadyPlan(key, title, area: String?, plan: TopicPlan, sources: List<String>)`; `Planned(title, kind, plan, preset: String?, ask: String?, answers: List<String>)`.
- **Passes when:** R2.1, 1 and 2.
- **Check:** `./gradlew :core:test --tests "*.PlanByRulesTest"`

### PK-TP2 · Corrections and plain words
M · after PK-T1 · covers R2.2
- **Read:** R2.1, R2.2; `Parts.kt`; `text/Words.kt`
- **Write:** `core/.../research/Corrections.kt`, `PlanWords.kt`, `CorrectionsTest.kt`
- **Do:** `Corrections.read`, `Corrected(plan, line)`; `PlanWords.of(plan)`: the five lines.
- **Passes when:** R2.2, 1 and 2.
- **Check:** `./gradlew :core:test --tests "*.CorrectionsTest"`

### PK-TP3 · Topic actions
M · after PK-TP1, PK-TP2, PK-M3, PK-M4, PK-O2 · covers R2.1, R2.2, I6.1
- **Read:** R2.1, R2.2, I5.2, I6.1; `NoteActions.kt`; `Links.kt`
- **Write:** `data/.../action/TopicActions.kt`, `TopicActionsTest.kt`, `app/AppGraph.kt` (give it its section's arguments)
- **Do:** all seven; `OppPlan` for kind `OPPORTUNITY`. `CorrectTopic` asks `AiDesk` (`Jobs.planTopic`, group = topic id, `Sensitivity`) only when rules give null.
- **Passes when:** R2.1, 3; R2.2, 3; I5.2; I6.1, 3.
- **Check:** `./gradlew :data:testDebugUnitTest --tests "*.TopicActionsTest"`

### PK-TP4 · Repository facts and lines by kind
M · after PK-CH1 · covers I1.1, I1.2, I2.1, I3.1, I4.1
- **Read:** I1.1 to I4.1; `research/sources-tech.md` 4; `text/Words.kt`
- **Write:** `core/.../research/RepoFacts.kt`, `RepoWatch.kt`, `KindLines.kt`, `RepoFactsTest.kt`, `KindLinesTest.kt`
- **Do:** as above; `RepoInfo(name, description, stars, licence, archived, fork, createdAt, pushedAt)`, `RepoNews(title, whyMe, key)`.
- **Passes when:** I1.1, 1; I1.2; I2.1, 1; I3.1, 3; I4.1.
- **Check:** `./gradlew :core:test`

### PK-TP5 · Shifts, accounts and opinion
M · first · covers I3.1, I4.2, I6.1
- **Read:** I3.1, I4.2, I6.1; `text/Facts.kt`, `text/Words.kt`
- **Write:** `core/.../research/Shift.kt`, `Account.kt`, `Talk.kt`, `ShiftTest.kt`, `TalkTest.kt`
- **Do:** the functions as given; `ShiftLine(title, facts)`, `AccountText(title, body)`.
- **Passes when:** I3.1, 1; I4.2.
- **Check:** `./gradlew :core:test`

### PK-TP6 · Pausing, ending, suggesting, watching
M · after PK-TP1 · covers R2.2, I1.1, I3.1, I5.1, I6.2
- **Read:** `05-rules.md` 7; I1.1, I3.1, I5.1, I6.2
- **Write:** `core/.../research/TopicRules.kt`, `Suggest.kt`, `ProjectWatch.kt`, `TopicRulesTest.kt`
- **Do:** `TopicRules.pause`, `due`, `ends(t, today): Boolean`, `openedShare(shown: Int, opened: Int, away: Boolean): Double?` (null under 5 shown or away); `Suggest.of`; `ProjectWatch.plan(title, names, texts: List<String>): TopicPlan`. `pause` and `ends` never take an `OPPORTUNITY` topic.
- **Passes when:** I1.1, 2; I3.1, 2; I5.1, 1 and 2; I6.2, 1.
- **Check:** `./gradlew :core:test --tests "*.TopicRulesTest"`

### PK-TP7 · The nightly care of topics
L · after PK-TP3, PK-TP6, PK-R4 · covers I5.1, I6.1, I6.2
- **Read:** R2.1, I1.1, I5.1, I6.1, I6.2; `data/work/TidyStep.kt`; `data/action/Asks.kt`
- **Write:** `data/.../work/TopicCare.kt`, `TopicCareTest.kt`, `app/AppGraph.kt` (`NightStep("topics")`)
- **Do:** each safe twice: bin old `PLANNED` (not `preset` "import:…"); resume; end, ask `KEEP_TOPIC` (`ResumeTopic`); pause; due days; suggest; watches. Changes use `runner.run(…, By.APP, why)`. Also `offerWatch(projectId): String?` (the `PLANNED` watch's id; null for a sensitive project), which the projects area calls when I open its offer.
- **Passes when:** I6.1, 1 and 2; I6.2, 2; I5.1, 1.
- **Check:** `./gradlew :data:testDebugUnitTest --tests "*.TopicCareTest"`

### PK-TP8 · After a look
L · after PK-TP4, PK-TP5, PK-R1, PK-R4, PK-M3, PK-R22 · covers I1.2, I3.1, I4.2
- **Read:** I1.2, I3.1, I4.2, I6.1, I6.2; `data/work/TidyStep.kt`
- **Write:** `data/.../work/AfterLook.kt`, `RepoStep.kt`, `AfterLookTest.kt`, `app/AppGraph.kt` (`NightStep("watched")`)
- **Do:** `AfterLook.run(topicId)`, called by research once a look's items have cards: account (the first one too), shift, voices, opinion shift, `ResumeTopic` when a no-news pause found something. Step `watched`: `AfterLook` for the topics looked at tonight, and `RepoStep`, weekly: I1.2. Findings use `store.quiet`. The topics looked at come from the night's `run` rows of `RunKind.ONCE`.
- **Passes when:** `startAccount`, 3 findings: one `ACCOUNT`, once; an empty resume: none.
- **Check:** `./gradlew :data:testDebugUnitTest --tests "*.AfterLookTest"`

### PK-TP9 · The plan sheet
M · after PK-TP3, PK-AP2, PK-AP1 · covers R2.1
- **Read:** R2.1; `07-screens.md` Words; `app/ui/notes/NotesScreen.kt`, `NotesModel.kt`
- **Write:** `app/.../ui/following/PlanSheet.kt`, `PlanModel.kt`, `PlanSheetTest.kt`
- **Do:** as R2.1; `withTimeoutOrNull(8_000)`; an answer after a touch is ignored. A changed plan goes in `StartTopic.plan`.
- **Passes when:** five lines and two buttons drawn; a late answer changes nothing.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "*.PlanSheetTest"`

### PK-TP10 · Following
M · after PK-TP9, PK-AP1, PK-A1 · covers I5.1, I5.2, I5.3
- **Read:** `07-screens.md` Following; I5.1 to I5.3; `data/query/NoteQueries.kt`
- **Write:** `data/.../query/TopicQueries.kt`, `app/.../ui/following/FollowingScreen.kt`, `FollowingModel.kt`, `FollowingScreenTest.kt`, `ui/Screens.kt`
- **Do:** the question that waits, areas with their topics, "Paused", "Ended", "Not started yet", "From your radar"; put it in `ui/Screens.kt`. PK-TP12 adds the rest.
- **Passes when:** I5.1, 3; pictures empty and full.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "*.FollowingScreenTest"`

### PK-TP11 · A topic's screen
M · after PK-TP3, PK-D1, PK-TP9, PK-AP1, PK-D13, PK-R21 · covers R2.2, I5.2, I6.1
- **Read:** `07-screens.md` A topic; R2.2, I5.2, I6.1; `app/ui/notes/NotesScreen.kt`
- **Write:** `app/.../ui/topic/TopicScreen.kt`, `TopicModel.kt`, `TopicScreenTest.kt`, `ui/Screens.kt`
- **Do:** those blocks, cards through `FindingEvents`; put it in `ui/Screens.kt`. **Look now** runs `CheckNow`; **Change** opens the plan sheet. **More**: **Look for opportunities** (`PlanTopic`, `OPPORTUNITY`, then the plan sheet), **Check back**, **Pause**, **Stop**, **Sensitive**, **Move under an area**. Left-out reasons in `DropReason` order: "Not about this", "Too old", "Already had it", "From a source you blocked", "Closed already", "Nothing in it".
- **Passes when:** pictures empty and full; **Stop** sends `StopTopic`.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "*.TopicScreenTest"`

### PK-TP12 · Following, put together
S · after PK-TP10, PK-CH11, PK-CH12, PK-O7, PK-R16, PK-AP7, PK-TP11, PK-G9 · covers I5.1
- **Read:** `07-screens.md` Following; `ui/following/FollowingScreen.kt`
- **Write:** `app/.../ui/following/FollowingScreen.kt`, `FollowingModel.kt`, `data/.../query/TopicQueries.kt`, `FollowingFullTest.kt`, `ui/topic/TopicScreen.kt`
- **Do:** add "Sources you picked" (`SourcesBlock`), "Newsletters" (`NewsletterBlock`), "Opportunities" (those I'm interested in on top; opens route `Opportunities`), folded "Answers · 4" (`QUESTION` topics that ended), and **More** with its settings (`SettingRows`). **Follow something new** opens the box with "follow " typed. **More** on a topic also **Study this** (`AddStudy` for it).
- **Passes when:** a picture shows the blocks in `07-screens.md`'s order.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "*.FollowingFullTest"`
