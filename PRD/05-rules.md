# The shared rules

Every calculation that more than one area uses. All of them are pure functions in `:core`: same input, same answer, no clock, no database. They work without AI; where AI can improve one, `06-ai.md` says how.

Numbers in `Settings.kt` are named here by their key and never repeated. Numbers without a key are fixed; change them only with a test that shows why.

## 1. Finished in the starter

Read these before you write anything that touches them. Don't write them again.

| Function | File | What it answers |
| --- | --- | --- |
| `Words.of / all / has / sentences` | `text/Words.kt` | The words of a text; whether a phrase is in it; its sentences |
| `Facts.of / dates / numbers / names` | `text/Facts.kt` | What must survive every shortening |
| `Urls.inText / canonical / site` | `text/Urls.kt` | Links in a text; one spelling per page |
| `SameStory.same` | `research/SameStory.kt` | Do two items report the same news? |
| `Fits.of` | `research/Fit.kt` | Does an item belong to a topic, and how well (0 to 1)? If not, why? |
| `Weigh.importance / engagement / freshness / blend` | `research/Weigh.kt` | How much a finding matters; the normal order |
| `Rhythm.next / feedMinutes` | `research/Rhythm.kt` | When to look again |
| `Shorten.keySentences / line / next / dayWords` | `digest/Shorten.kt` | Shorter forms; days in words |
| `Budget.may / level / dayShare`, `inrOf` | `money/Budget.kt` | May this cost money now? |

## 2. Filing a note

`notes/Filing.kt`

```kotlin
data class Place(val kind: Kind, val id: String, val title: String, val names: List<String>, val words: Map<String, Double>, val links: Set<String>, val lastWorkAt: Long)
data class Target(val kind: Kind, val id: String, val score: Double, val why: String)
data class Guess(val targets: List<Target>, val filing: Filing)          // filing = SURE, UNSURE or NOWHERE
fun guess(text: String, links: List<String>, places: List<Place>, now: Long): Guess
```

One `Place` for each project that isn't dropped and each topic that isn't stopped.

**Score of a place** = the highest of the first two, plus the third, plus the fourth:

| What | Points | `why` |
| --- | --- | --- |
| Its title or one of its `names` stands in the note, word for word and in order | 6 | "Mentions Photo book" |
| The same, but it's a single everyday word (list `EVERYDAY`: home, work, book, garden, house, study, reading, health, money, travel, food, music, video, photo, note, idea, plan, project, app, site, blog, school, family, car, trip) | 2.5 | "Mentions Garden" |
| A link in the note is in `links` (canonical), or starts with the project's `repoUrl` | 5 | "Same link as in Photo book" |
| Words in common: cosine between the note's words and `words`, times 5 | 0 to 5 | "Reads like other notes in Photo book" |
| Worked on in the last 24 hours, and the score so far is above 1 | 0.5 | |

**Words of a place.** From its title and names (each word counts 3), purpose, plan or decisions (2), notes I put there myself (2), notes the app filed there (1); the newest 60 notes. Weight = count × ln(1 + places ÷ places that have the word). Keep the 60 heaviest, then scale so the squares add up to 1. The note's own words get the same weights and scaling. This is how it learns from a fix: a note I move changes the words of the place it went to.

**Result.** Best score 5 or more: `SURE`. From 2.5: `UNSURE`, filed there all the same. Below: `NOWHERE`, no target. Other places join in with 5 or more; three targets at most.

*Example.* "Paper for the photo book: 170 g, matte" with projects "Photo book" and "Book club notes": Photo book gets 6 or more, so `SURE`, "Mentions Photo book". "Compared two printers, the cheaper one is fine" has no name in it; with notes about printers already under Photo book its words give about 2.7, so `UNSURE`.

A sensitive note is only ever filed by these rules, never by AI.

## 3. What a line is

`notes/Update.kt`: `fun kindsOf(line: String): List<Pair<UpdateKind, String>>`

Split the line at `,` `;` `.` and " but ". For each part, the first match wins (whole words, any case):

| Kind | Starts with, or has in it |
| --- | --- |
| `DECISION` | decided, going with, went with, chose, choosing, settled on, will use, switching to, not using, dropping, instead of |
| `PROBLEM` | stuck, blocked, can't, cannot, doesn't work, not working, broken, fails, failed, problem, waiting for, unclear how |
| `NEXT_STEP` | starts with: next, next step, next time, then I'll |
| `TASK` | starts with: todo, to do, need to, needs, must, have to, should, remember to, don't forget, `- [ ]`; or it starts with a verb from the list `DOING` (buy, call, email, write, send, book, fix, check, finish, read, ask, order, pay, print, measure, draft, review, update, clean, plan, find, make, test, submit, apply, register, renew, cancel, upload, install, prepare) and has at most 12 words |
| `PROGRESS` | finished, done, completed, fixed, wrote, made, built, sent, published, started, tested, tried, got |
| `NONE` | anything else |

The note's own `updateKind` is the strongest of them: problem, decision, next step, task, progress. What each kind sets off is in `areas/projects.md` (P3.1).

*Example.* "finished the intro, stuck on the chart" gives `PROGRESS` "finished the intro" and `PROBLEM` "stuck on the chart"; the note is a `PROBLEM`.

## 4. Trust

`research/Trust.kt`: `fun of(site: String, kind: SourceKind?, known: Map<String, Known>): Trust(level: Int, why: String, stateRun: Boolean, paidBy: String?)`

| Level | Who | `why` |
| --- | --- | --- |
| 5 | Central banks, ministries, statistics offices, regulators, courts, standards bodies, peer-reviewed journals | "Official source" / "Peer-reviewed" |
| 4 | News agencies, established newspapers and broadcasters with an editorial code, universities, established research institutes; a maker about its own release | "Established newsroom" / "Its own announcement" |
| 3 | Specialist press, banks and brokers' research, known experts' blogs, preprints | "Sells what it writes about" / "Not reviewed yet" |
| 2 | Personal blogs, aggregators, press-release sites, small sites | "A personal blog" |
| 1 | Nothing is known about it | "Not judged yet" |

`known` comes from the starter list (`08-first-topics.md`) and is looked up by bare domain, then by its parent (`rbi.org.in` for `www.rbi.org.in/x`). Endings `.gov`, `.gov.in`, `.nic.in`, `.gov.uk`, `.europa.eu`, `.go.jp` are 5; `.edu`, `.ac.in`, `.ac.uk`, `.ac.jp` are 4.

- `myRule` wins: `TRUST` makes it 4 at least with "You trust it"; `BLOCK` drops everything from it.
- **A forum is never marked down.** Sources of kind `FORUM` show "Discussion" and take part as `SourceRole.DISCUSSION`; they don't count as confirming.
- **The claim is judged apart from the source.** `confirms` = how many independent sites report it. Sites with the same owner, a copied agency text (the first 200 letters are equal), and two state-run sites of one country count once. Sponsored text ("sponsored", "partner content", "advertorial", "presented by", "paid post") never counts.
- **Highlighted** when `trust.highlight` is on, the best source of the card is 2 or lower, and `confirms` is 1. Tapping it says why: "A personal blog. Nobody else has reported this yet."
- **Learning.** Once a source has 20 findings, and at least 12 of them were confirmed by a site of level 4 or 5, it goes up one level, to 4 at most ("Usually confirmed by others"). Two cards from it that I reported as wrong: down one level ("You reported two of its cards"). Both are logged and can be undone.

## 5. Where a search goes

`research/Search.kt`: `suspend fun look(query: PlanQuery, since: Long): Looked(items, usedPaid: Boolean, inr: Double, failed: List<String>)`

| Place | Free, in this order | Paid, only if the free ones brought fewer than 3 items that fit |
| --- | --- | --- |
| `NEWS` | Google News RSS (`when:7d`, language and country), Bing News RSS | Yes |
| `WEB` | – | Yes, straight away |
| `PAPERS` | arXiv, Crossref, OpenAlex | No |
| `REPOS` | GitHub search: created in the last 60 days, sorted by stars; and by the query, sorted by update | No |
| `APPS` | IzzyOnDroid list (fetched weekly), "Show HN" on Hacker News, app feeds from the starter list | Yes |
| `FORUMS` | Hacker News, Bluesky search. Lobsters and others have no open search and are read through their feeds | Yes, for Reddit and other closed forums |
| `VIDEOS`, `PODCASTS` | iTunes search for podcasts | Yes, for videos |
| `JOBS`, `FUNDING`, `EVENTS` | The feeds and lists in `areas/opportunities.md` | Yes |

- **A paid service's free allowance is used first and is free.** The app counts its own calls: Exa 2,500 a month, Tavily 1,000. Order: `search.services`. The allowance is spread over the month like money: at most `left ÷ days left × 1.5` a day.
- Past the allowance, `Budget.may(cost, For.OTHER)` decides.
- A service that answers 401, 402, 403, 429 or with a fault is skipped for the rest of the run, `status` gets a line `search:<name>`, and the next takes over.
- Exact calls and answers of every service: `research/search-services.md`.
- **What a search may carry:** the words of the plan and a country. Never a name from my notes, my profile's numbers, a project's title when the project is sensitive, or a whole sentence I wrote. `Outgoing.check(query)` in `:core` refuses a query longer than 12 words or with an e-mail address, a phone number or a link in it.
- Google News gives links of its own. Keep them as `url`, take `site` from the item's `<source url>`, and don't try to decode them.

## 6. From item to finding

For each `item` that is `NEW`, oldest first:

1. **Which topics?** The topic whose search found it, or every topic that `LOOKS_IN` its source. A source I picked that belongs to no topic: no topic, always listed.
2. **Does it fit?** `Fits.of` with the longest age its kind allows: news and talk 14 days, releases 30, papers, repositories and apps 60, opportunities no limit but they must be open. On a topic's first look, news may be 30 days old. An item in another language than English is measured by the words of the plan's queries in that language, since `must` is English; one of them is enough. A plan without such a query keeps what its sources bring. Several topics fit: the highest relevance gets it; the others are named on the card.
3. **Dropped?** `state = DROPPED` with the reason. The topic lists it for 31 days under "Left out".
4. **Known already?** Compare with findings of the last 4 days that share at least one word (`SameStory`). Same story: add a `finding_source` (`CONFIRMS`, or `DISCUSSION` for a forum), count `confirms` again, take the higher trust. A finding I've read or dismissed takes the new source quietly and doesn't come back for it.
5. **New finding.** Kind by where it came from: `REPO`, `PAPER`, `VIDEO`, `EPISODE`, `ISSUE_ITEM`, `DISCUSSION`, `APP`, `OPPORTUNITY`; a title with a version number, or with "launches", "releases", "announces" about a product: `RELEASE`; else `NEWS`.
6. **Read the page** for the best 40 of the night (relevance + importance), if it isn't paywalled. An item from a newsletter is never fetched, because its text is in the mail. Text through `feeds/PageText`. Under 500 letters: use the feed's own summary.
7. **Card by rules** (always made first, so there is always a card):
   - `what`: `keySentences(text or summary, 2)`; nothing usable: the title.
   - `whyMe`: "Fits What moves gold: central bank, gold price." or "Could help Photo book: mentions photo sorting." or "From The Daily, which you follow."
   - `unclear`: "Only one source so far." when `confirms` is 1 and trust below 4; "Only the title could be read." when there was no text; otherwise null.
   - `body`: up to 5 key sentences, each as a quote with its source. `facts`: those with a number or date. `keep`: `Facts.of(what)`, plus the deadline.
8. **Score:** `relevance` from step 2, `importance` from `Weigh.importance`.

AI may then rewrite the card (`06-ai.md`, `write_card`).

## 7. Rhythm, pausing, ending

After each quick look, `everyDays = Rhythm.next(…)` unless the plan sets one; `nextCheckAt = now + everyDays`. The night takes a topic that would be due within the next 12 hours.

**Which first?** Order by days late ÷ `everyDays` + how much I like the topic (section 9). When time or allowance runs out, the rest is first in line the next night.

**Paused by the app** (setting `alone.pauseTopics`, at most one a week, never while I'm away, never a topic younger than 60 days):

| Why | When | Words | Afterwards |
| --- | --- | --- | --- |
| No news | 6 looks and 45 days in a row without a finding | "Paused: nothing new for six weeks" | One look a month. Something new: it's on again by itself |
| No interest | 60 days without anything opened, used or linked, while I opened at least 20 digests and 10 of its findings were shown | "Paused: you haven't opened anything on this in two months" | Waits for me |

**Away** means no digest or catch-up opened for `catchUp.afterDays`. Days away don't count towards any of these, and `openedShare` is null.

**Ending.** A topic with `untilDate` ends the day after. With `untilEvent`, or for a while without a date, it ends when no finding came for 21 days. Ending makes one ask: "Gold until the budget: it's over. Keep following it?" No answer: it stays ended, and searchable.

## 8. A proper dig

`research/Dig.kt`. Runs for a finding, a topic or a question, in rounds:

1. **Round 1:** three queries: the subject; the subject with its two heaviest words; the subject with "analysis" (for a question, the question's words). By AI if it's on: the same number, chosen for what is `unclear`.
2. Look them up (news and web, papers when the plan has them), keep what fits, read up to 5 pages that haven't been read.
3. **New?** Count facts (numbers, dates, names) not seen in earlier rounds. Fewer than 10% new, or fewer than 2: stop.
4. Next round's queries come from the names and numbers seen most that were in no query yet. At most `search.digRounds` rounds, 10 minutes, and the cost agreed before.

The result is a finding of kind `ACCOUNT` (topic) or `ANSWER` (question), or a longer `body` for the finding it started from: what is known, what is disputed, what is unclear, every line with its source.

**By itself** at most `search.digsPerDay`, never while I'm away, only at `Level.NORMAL`. It takes the finding with the highest importance (0.6 or more) that has something `unclear` and a topic without a dig in the last 7 days; else a topic with `Depth.DIG` whose turn it is; else none.

## 9. What I like

`digest/Likes.kt`: `fun of(signals: List<Signal>, now: Long): Double` gives a weight from -1 to 1 for one topic, source or kind.

| Signal | Points |
| --- | --- |
| `MORE` / `LESS` | +6 / -6 |
| `LINKED`, `SAVED`, `MADE_TASK`, `ADDED_LINE` | +3 |
| `OPENED` | +1 |
| `DISMISSED` | -2 |
| `LEFT_CLOSED` | -0.4 |

- Each point fades: × 0.5 for every 45 days.
- `weight = sum ÷ (|sum| + 8)`. One opened card gives 0.11; five linked ones 0.65.
- **No time isn't no interest.** `LEFT_CLOSED` is written only when, in the same digest, at least 3 other findings were opened and this topic's section was unfolded or its card was on screen. A digest opened for under 20 seconds writes none.
- **Gradual.** Worked out nightly. The weight moves at most 0.1 a night, except after `MORE` or `LESS`, which count at once.
- **At first** (fewer than 5 signals in all) every weight is 0, and my topics and projects alone set the order.
- A weight I set myself (`by = ME`) stays until I change it.
- A change of 0.2 or more in a week is one line in the log: "Showing more about gold: you opened 8 of 10".

The words for me: 0.5 and more "You care a lot about this"; 0.15 to 0.5 "You like this"; -0.15 to 0.15 "Nothing special yet"; below "You usually skip this".

## 10. Building a digest

`digest/BuildDigest.kt`: `fun build(input: DigestInput): Digest`. The night gathers the input; this function only arranges it.

1. **Take** every finding that is `NEW`, not `RESTED` and not shown in full before, plus those carried over in a shorter form (section 11) and those that come back (section 11).
2. **Hold back** what suits a slower rhythm, unless it is important or has a deadline within 7 days: a topic whose plan says every 2 to 6 days has its section on those days only, counted from the day it was started; findings of kind `SHIFT`, and topics with 7 days or more, wait for the topic's weekday (the one it was started on). Something tied to a day of its own (an event, a day in `knownDates`) comes the day before and on the day, whatever the rhythm. A topic's first findings are never held back: they come with the next digest.
3. **Order** by `Weigh.blend`.
4. **Top** (`digest.top`): first everything with a deadline within 3 days, then in order, skipping one that would make a third from the same source or push its section over `digest.topicShareMax`. Nothing fits any more: fewer items on top.
5. **Today** ("Your day"): tasks due or planned today, reminders set for today, timers running. Left out when empty.
6. **Sections:** one per area, or per topic without an area; then sources I picked that stand alone ("Picked by you"), "Opportunities", "Ideas for posts", "Everything else". Order: `digest.sectionOrder`; otherwise by the three best blends in each, with ideas for posts and everything else last. Inside: new ones in full, then two-line ones, then one line per topic for the rest.
7. **Outside my usual reading:** `digest.outsideShare` of the entries, at least one when there are ten: a story from general feeds that fits no topic but has 3 independent sources, or the best finding of a topic I usually skip. Marked "Outside your usual reading".
8. **The one-line group:** "Six more on gold, mostly about central banks". *Mostly about* = the pair of neighbouring words, or the single word, that most of their titles share, if at least a third do; otherwise "Six more on gold".
9. **The standing line** (at most three short sentences): "Nothing urgent." or "One thing is urgent." (a deadline today or tomorrow); then the next deadline within 7 days: "One deadline on Friday." / "Three deadlines this week."; then what waits: "Two links are waiting for a yes."
10. **The end:** "That's everything for today." With nothing new: "A quiet day. Nothing new worth your time." and the day's own part.

Every finding on a digest gets `lastShownAt`. Nothing that was found is ever left out: what isn't on top is in a section, and what's in a section is counted in its line.

## 11. After a digest

At the next build, for every finding that was in the last digest and is still `NEW`:

- **That digest was opened** (`01-product.md`, words)**:** `shown + 1`, `form = Shorten.next(form, importance, shown)`.
- **It wasn't opened:** nothing changes. Not opening the app says nothing about a finding.

**What comes back.** Findings in form `ONE_LINE` or `RESTED`, found within `digest.skippedLookbackDays`, not read, dismissed or reported, `cameBack` below `digest.returnsMax`, last shown 3 days ago or more (1 day when the deadline is within 2 days). The first reason that holds:

| Reason | The line on top of the card |
| --- | --- |
| Its deadline is within `digest.deadlineSoonDays` | "Back because it closes on Friday. You skipped it on 10 December." |
| Since it was last shown it touches a decision, or was linked to a project | "Back because it touches a decision in Photo book." / "Back because it could help Photo book." |
| Three or more independent sources now, two of them published since it was last shown | "Back because four more sources report it now." |
| Its topic is three times as busy as usual, and it's important | "Back because a lot is happening on gold." |

It returns in full, `cameBack + 1`, with a log line. "Don't bring this back" dismisses it.

## 12. The catch-up

Built nightly once no digest has been opened for `catchUp.afterDays`; replaces the day's digest on Today, and the digest's notification stops until I'm back. Id `back-<day>`; the newest one replaces the one before.

1. **"Closing soon":** opportunities and tasks with a deadline within 7 days, up to 4.
2. **"What mattered":** the most important findings since I left, one per story, so that both parts together have at most `catchUp.items`.
3. **"The rest, by topic":** one line per topic with news, most news first: "Gold · 14 new, mostly about central banks". After 6 lines: "And 5 quieter topics", which opens the rest. The whole catch-up fits on two screens.
4. **"While you were away":** at most 3 lines on what the app did: projects that fell asleep, a topic that came back.

When I open it: findings older than today that aren't in it become `RESTED`, digs and the digest's notification start again, and the next day has a normal digest.

## 13. Big news

Checked by `Feeds` every 2 hours. A finding is big when it wasn't announced before and one of these holds:

- 3 or more independent sites within 24 hours, **and** its topic has 5 or more new items in 24 hours, three times its usual day (mean of the 14 days before). With less than 7 days of history: 5 or more independent sites;
- it touches a decision that stands in an active project, from a source of level 4 or 5.

At most `notify.bigNewsPerDay`, never in quiet hours (it waits for their end), once per story.

## 14. Suggesting a link to a project

`projects/LinkGuess.kt`. For each new finding and each project that isn't finished or dropped, the score of section 2 with the finding's title, `what` and names in place of the note's text, and:

- +6 when it names something a standing decision `leansOn` ("Touches your choice of Printly");
- +3 when it was found for that project's own plan.

3 or more: a link `HELPS`, state `SUGGESTED`, with one line why. At most 3 suggestions per project and night, the best first. A pair that was declined or faded is never suggested again. For a sleeping project it is held there, and doesn't fade.

## 15. A plan from one sentence

`research/PlanByRules.kt`: `fun plan(sentence: String, ready: List<ReadyPlan>, country: String): Planned(title, kind, plan, sources, ask: String?)`. Answers in under a second; `plan_topic` (AI) may then offer a better one.

1. **A ready plan fits?** Cosine between the sentence's words and each ready plan's title and `lookFor` (`08-first-topics.md`): 0.35 or more takes that plan, with its sources. Not for the second meaning in 9: ready plans are about the first.
2. **What kind?** Ends with "?" or starts with who, what, when, where, why, how, is, are, does, can: `QUESTION`. Has job, jobs, gig, freelance, internship, client: opportunity `WORK`; fellowship, grant, scholarship, course, funding, residency: `FUNDING`; event, meetup, conference, workshop, hackathon, festival, community: `EVENT`; "build for", "gap", "complain", "annoying", "no good app": `GAP`. Else `INTEREST`.
3. **The subject:** drop lead-ins ("I want to follow", "keep up with", "news about", "find me", "anything on", "track") and an end ("until March", "for two weeks", which set `untilDate`). What stays, first letter raised, up to 40 letters, is the title.
4. **Terms:** runs of neighbouring words that aren't stop words or movement words (moving, going, happening, changing, growing, new, latest). The longest run is the `must`; the others are `may`. "private equity moving into new niches" gives must "private equity", may "niches".
5. **Where:** paper, study, research → `PAPERS`; repo, github, library, open source, tool → `REPOS`; app → `APPS`; opinion, discussion, people think → `FORUMS`; always `NEWS`; `WEB` for opportunities. A country or language in the sentence adds a query in that language (Japan: Japanese).
6. **Queries:** the must; the must with the first may; for opportunities the subject with my country and with "remote".
7. **`lookFor`:** "News and reports about private equity, above all niches." and one line per extra place, such as "Discussions on forums."
8. **Rhythm:** every 2 days, `Depth.AUTO`. `plan.everyDays` stays empty unless the sentence names a rhythm, so the app can adjust it.
9. **A question to me** only when the subject is one word with two known meanings in the list `TWO_WAYS` (gold: "Gold prices, or gold mining companies?"; apple, python, java, amazon, jaguar, mercury). One question, two buttons, and the first is taken when I skip it.
