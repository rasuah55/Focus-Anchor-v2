# Opportunities

Work, funding, gaps and events for me, checked against my profile. It never applies.

**How it fits together:** rules in `:core` `opps/`; `OpportunityActions`, `OpportunityQueries`, `OppHunt`, `OppChecks` in `:data` (night step `opps`); screens in `:app` `ui/opps/`. An opportunity is a `finding` of kind `OPPORTUNITY` plus an `opportunity` row with its id.

## Requirements

### O1.1 · Starts a search from any idea, project, interest or goal
Must · covers O1-01, O1-08, O1-09

**What happens.** **Look for opportunities** (**More** on a note, project, topic, goal; or the box) runs `PlanTopic(subject, TopicKind.OPPORTUNITY, forKind = …, forId = …)`. A kind is on when the plan queries its place (`JOBS` work, `FUNDING`, `FORUMS` gaps, `EVENTS`). It runs until I stop it: the app never pauses or ends it.

**What I see.** On the plan sheet, "Look for", with the fitting chips on: **Work and income**, **Courses and funding**, **Gaps to build for**, **Events and people**. The last one on stays on. No usable subject: "In a few words, what should I look for?" and **Look**. **More** on an opportunity: **Make it a project**, **Make it a goal**, **Follow this**.

**Limits.** Subject: 40 letters.

**Without AI.** Rules.

**Without internet or money.** It waits.

**Log and undo.** Topic actions'.

**Costs.** None.

**It passes when**
1. from project "Photo book", work, funding and gaps are on, and there's no `EVENTS` query;
2. "grants for Balcony garden" gives funding only;
3. a sensitive project with no field gives no subject, so the question shows.

**For the builder.** `OppPlan.kt`:
- `subject(kind: Kind?, title, field: String?, text, sensitive): String?`: title or a note's first line; sensitive: the field, else null.
- `fitting(sentence, from: Kind?): Set<OppKind>`: by `05-rules.md`, 15, step 2. None: goal = funding, events; project = work, funding, gaps; note = gaps, funding; else all.
- `make(subject, kinds, country, city: String?): TopicPlan`: `must`, `may` as in step 4; `opp` only for one kind. Queries, `{s}` = subject: `{s} freelance {country}`; `{s} fellowship deadline {country}`; `"is there an app" {s}`; `{s} meetup {city}` (or `{country}`), `{s} online event free`.

`TopicActions` calls these (no country: India). **More** buttons run `AddProject`, `AddGoal` and `PlanTopic` from the finding, nothing typed again.

### O1.2 · Looks for all four kinds, each in its own way
Must · covers O1-02, O1-03, O1-04, O1-05, O1-06, O1-07

**What happens.** Step `opps` reads, for each due opportunity topic, the lists of its kinds and keeps what passes `Fits.of` (`maxAgeDays = 45`). Under 3 new ones: the plan's queries go through `SearchDesk.look` too.

Lists (fields: `research/sources-opportunities.md`, section 2; feeds: `FeedReader`):

Work:
- `jobicy` `https://jobicy.com/api/jobs?count=50&geo={country}`, `jobs[]`
- `himalayas` `https://himalayas.app/jobs/api/search?q={word}&country=IN&sort=recent`, `jobs[]` (dates in seconds)
- `wwr` `https://weworkremotely.com/remote-jobs.rss`; `hasjob` `https://hasjob.co/feed`
- `unstop` `https://unstop.com/api/public/opportunity/search-result?opportunity={jobs|competitions|scholarships}&per_page=20&oppstatus=open`, `data.data[]`; also funding

Funding:
- feeds `https://indiabioscience.org/feed`, `https://www.opportunitiescircle.com/feed/`, `https://www2.fundsforngos.org/feed/` (feed text only; its pages refuse)
- `https://devpost.com/api/hackathons?status[]=open`, `hackathons[]`
- pages `https://www.inlaksfoundation.org/opportunities/`, `https://artistcommunities.org/directory/open-calls`

Events:
- pages with JSON-LD `Event`: `https://lu.ma/{city}`, `https://www.meetup.com/find/?location=in--{City}&source=EVENTS`, `https://www.eventbrite.com/d/india--{city}/events/`, `https://www.eventbrite.com/d/online/events/`, `https://dev.events/AS/IN/tech`
- `https://api.devfolio.co/api/hackathons?filter=application_open&page=1&limit=20`, `result[]`
- `confs` `https://raw.githubusercontent.com/tech-conferences/conference-data/main/conferences/{year}/general.json`, root array: `name`, `url`, `startDate`, `endDate`, `online`, `cfpEndDate`

City addresses need a city in my profile.

**Gaps**, from complaints of the last 90 days:
- `https://hn.algolia.com/api/v1/search_by_date?tags=comment&advancedSyntax=true&query=%22{phrase}%22%20{word}&numericFilters=created_at_i%3E{epoch}`, `hits[]`, phrases "i wish there was", "why is there no", "is there a tool"
- `https://api.stackexchange.com/2.3/search/advanced?q={word}&site={softwarerecs|webapps}&order=desc&sort=creation&pagesize=30`, `items[]` (person: `owner.user_id`)
- `https://api.github.com/search/issues?q={word}+label:enhancement+state:open&sort=reactions&order=desc&per_page=20`, `items[]` (person: `user.login`)
- web results of the `FORUMS` queries (app reviews turn up only here)

**A gap needs 3 different people.** A complaint is a sentence matching section 6's pattern that holds a plan word, not "I built" or "check out my". Oldest first, it joins the first group whose first sentence shares 2 other words with it, else starts one. What exists: up to 3 `trackName`s from `https://itunes.apple.com/search?term={2 commonest words}&country=in&entity=software&limit=3`.

**What I see.** Lines, only if known:
- Work: what the work is · "Pays …" · "You meet 3 of 4. Short of: 3 years of experience."
- Funding: the rules · "Apply by 12 March" · "Pays …", "Costs …" · "Leads to: …" or "Couldn't find out where it leads."
- Gap: "Gap: {shortest complaint}" · "4 people in 90 days", up to 4 quotes with links · "Exists already: A, B" or "Found nothing like it." · "Falls short: …" or "Couldn't find out why."
- Event: "12 March, Mumbai" or "Online" · "For: …" or "Couldn't find out who it's for." · why it's worth my time

Closed card: title; pay or place, "closes …", then "You qualify", "Check: 2 things" or "Short of: …". Or "Be careful: it asks for a fee to apply."

**Limits.** A night: 10 new per topic, 15 single pages. No complainer's name is shown or saved. Events: online, or in my city. Left out: a page with 3 different deadlines (a round-up); work that says "registration fee", "security deposit", "training fee", "pay to apply", "earn from home" or "daily payout" without "no" before it.

**Without AI.** Same.

**Without internet or money.** No net: no look. No money: free lists.

**Log and undo.** "Found 3 opportunities for Photo book", `Undo.NEVER`.

**Costs.** Search: `05-rules.md`, 5.

**It passes when**
1. a `jobicy` job titled "Writing tutor" and a writing topic make one `WORK` opportunity; run twice, still one;
2. watering complaints by people a, b, c make one gap with 3 quotes; three by a alone, none;
3. with my city Mumbai, an offline event in Pune is left out.
4. on a gap's card each quote stands on its own line with the site's name, and opens where it was said.

**For the builder.** `look(topicId)` also serves **Look now** (`CheckNow`); other looks skip these topics. `{word}` is the first `must`, URL-encoded. A failing list is noted in `status` as `opps:<name>`; the others go on. Pages: JSON-LD from `PageText`, else same-site links with a longer path than the list's. "Leads to" = first sentence with "you will", "fellows" or "selected candidates"; "For" = with "open to" or "who should attend"; "Falls short" = a complaint with "but". `finding.importance = fit`; one `finding_source`; id `Ids.from("opp|" + Urls.canonical(url))`.

### O2.1 · Checks each one against my profile: whether I qualify, what's needed and by when
Must · covers O2-01, O2-02, O2-04, O2-06

**What happens.** Rules check the conditions, `check_fit` adds what they can't, a score orders the list. When the page of a listing without words is read, the rules fill its summary, "For:", "Leads to:", pay and cost from it; what AI says it is worth stands as "Why it's worth it: …".

**Verdicts** `MET`, `SHORT`, `UNKNOWN` carry why. A `SHORT` one ends "There's time to fix it." or "Can't be changed in time." There's time when the days left are at least: fee 30, language 180, team 14, each missing year of experience 365; no deadline is enough. Age, citizenship, residency, degree and student status can't be changed.

| Page says | Profile | Verdict and why |
| --- | --- | --- |
| "aged between 18 and 35 years" | 25 to 29 | `MET` "You're 25 to 29." |
| "aged between 27 and 40" | 25 to 29 | `UNKNOWN` "Depends on your exact age." |
| "US only" | India | `SHORT`, can't |
| "Master's degree required" | Bachelor's | `SHORT`, can't |
| "At least 3 years of experience" | 1 year, 40 days left | `SHORT` "It wants 3 years, you have 1. Can't be changed in time." |
| "Entry Fee: ₹200" | money ₹2,000 | `MET` "Within what you can put in." |
| any condition | that line empty | `UNKNOWN` "Your profile doesn't say." |

**Not for me.** Unknowns never count against one. A `SHORT` that can't be changed puts it at the end, under "Not for me, as far as I can tell". Only rules do that, never AI.

**Fit score:** `0.35 subject + 0.25 skills + 0.2 wants + 0.1 place-and-time + 0.1 money`. Nothing to go on = 0.5. Words are `Words.of`.
- subject: words shared with the topic's and linked projects' titles, purposes and plan terms, ÷ 3, at most 1;
- skills: shared with `skills` and `field`, ÷ 2; wants: with `wants` and `workKinds`, ÷ 2; at most 1;
- place-and-time: more hours a week than my `hours` = 0.2; else online or my city = 1; elsewhere = 0.2;
- money: no fee = 1; fee within `money` = 0.8; above = 0.2.

Minus 0.15 if the title shares 2 words with one I declined as "Wrong subject". With AI: the mean of the two.

*Example.* Skills "writing, Kotlin", wants "paid writing", Mumbai; topic "Photo book" with "writing"; "Paid writing fellowship for photo books, online, no fee": 0.875.

**What I see.** "What's asked": "You meet this", "Short of this" or "Not sure", with why. "What's needed": "Writing sample · by 10 March". "Opportunities" has the line "My profile"; while city and skills are both empty it reads "Add your city and skills, so I can tell what fits."

**Limits.** 10 `check_fit` a night, best first.

**Without AI.** Patterns only; needs from lines with "submit", "send", "attach" or "upload".

**Without internet or money.** Same.

**Log and undo.** None.

**Costs.** About ₹0.1 a check.

**It passes when**
1. each row of the table gives that verdict;
2. the example scores 0.875;
3. "US only" is in the last group until my country is the US;
4. the page of a listing without words gives its summary, "For:", pay and cost.

**For the builder.** `Conditions.kt`: `fun check(text: String, profile: Map<String, String>, today: LocalDate, deadline: LocalDate?): List<Condition>`, `fun cantBeDone(c: List<Condition>): Boolean`. Patterns: that file's section 4. School < Diploma < Bachelor's (also "BA", "B.Tech") < Master's < PhD. `OppFit.kt`: `score(FitInput(title, text, topicWords, profile, where, remote, hours, fee, declined)): Double`. `check_fit` gets only the lines that matter: never citizenship or age for work, never city for funding; skills, hours, money, wants for gaps. Sensitive: `sensitive = true`. A `deadline` needs its `deadlineQuote` on the page. Rules win over AI.

### O2.2 · Says what it couldn't find out, and checks that it's still open
Should · covers O2-05, O2-07

**What happens.** Checked before first shown, then daily if I'm interested or on it, else weekly. Closed by the first of: the deadline passed in the organiser's zone; page 404 or 410; the source's end date past, `regn_open` 0, or `eventStatus` cancelled; the "Closed" pattern of section 4. It leaves the list by itself. What I'm on is never closed, by a date or a page; the card then says "Applications closed on 12 March." Closing drops its task if I never touched it: "Closed: {title}. Its task is gone."

**What I see.** "Couldn't find out: pay, cost and deadline." Folded: "Closed on Friday." (last 6 days), "Closed on 12 March.", "Closed: the page has gone." or "Closed: they say so."

**Limits.** Undated and over 45 days old: left out, or closed.

**Without AI.** Same.

**Without internet or money.** Only the deadline closes; a fault never does.

**Log and undo.** "Closed: {title}", by the app. Undone, only a 404 closes it again.

**Costs.** None.

**It passes when**
1. a deadline of yesterday closes it with no network;
2. a 500 or time-out leaves it open, a 404 closes it;
3. no pay or fee: `unknown` = pay, cost;
4. one I'm on, ten days after its deadline and 50 days old, is still "On it" with that sentence, and **Done** works.

**For the builder.** `StillOpen.kt`: `fun check(o: Opportunity, page: Got?, read: PageRead?, now: Long, zone: ZoneId): String?` (why, or null). `unknown`: pay, cost, deadline, where, who can apply. Close with `store.write(By.APP, SetOpportunity(id, CLOSED), why)`, set `checkedOpenAt`; look in the log for an undone one first. A redirect doesn't close.

### O2.3 · Keeps track of the ones I'm interested in, moves them up as a deadline nears, and learns from "not for me"
Should · covers O2-08, O2-10

**What happens.** **Interested** adds one task, by `alone.addTasks`: "alone" with its `needs` as steps; "ask" by `AskKind.ADD_TASK`, no steps; "off" none. "Apply for {title}" (work, funding), "Register for {title}" (events), "Look into {title}" (gaps); `dueOn` = the deadline, else the start. **Not for me** drops the task if still `OPEN`. Within 7 days of its deadline, an open one I might still do moves up the digest, read or not. Notifications: `areas/tasks.md`, T3.1. **Done** ticks its task with its steps. Ticking the last of its tasks sets an interested one to "On it". A deadline found or moved later moves the task's, unless I set that one myself. In the digest, on Today, on a topic's page and in lists of findings an opportunity is its own card; "Don't show this again" there is **Not for me** without the question.

**What I see.** Card buttons: new **Interested**, **Not for me**, **Open the page**; interested **I'm on it**; on it **Done**; done or declined **Bring it back**. **Not for me** opens "Why not?": **Wrong subject**, **Can't go**, **Pays too little**, **Not my level**, **Just not for me**. The same reason twice for one topic asks "Change what I look for?" with the sentence, **Change it**, **Keep it**:
Wrong subject: "less about {a word both titles share}"; Can't go: "only online"; Pays too little: "not unpaid"; Not my level: "less about {senior, lead, manager, intern or beginner, if in both titles}". No such word: no question. On it also has **Not for me**; a closed one I was interested in or on has **Done** beside **Bring it back**. **Put it in my calendar** under **More** (also on a task with a day and a goal with a target day) opens Android's new event with title, day or time, place and link; a sensitive thing asks first; not offered when no app takes it.

**Screen "Opportunities":** chips **Interested**, **Work**, **Funding**, **To build for**, **Events**. Deadlines within 30 days first, soonest on top; then by fit. Then the "Not for me" group of O2.1, folded "Done and closed · 4", "You said no · 2". Empty: "Nothing yet that fits you." and **Look for opportunities**; with a search running "The first look is tonight."

**Limits.** One task each. The opportunity and its task are announced once, by the task.

**Without AI.** Same.

**Without internet or money.** Same.

**Log and undo.** "Interested in {title}", "You're on …", "Done: …", "Not for me: …" (reason in `why`). Undo restores all.

**Costs.** None.

**It passes when**
1. **Interested** on "Small Grants Fund" (deadline 2027-02-01, two needs), "alone": one task "Apply for Small Grants Fund", due then, two steps; undone and tapped again: still one;
2. "ask": one ask, no task;
3. two "Can't go" in one topic make one ask with "only online";
4. a read one due in 5 days is in `urgent`; a declined one isn't;
5. **Done** leaves no open "Apply for X"; Undo opens the task again;
6. the same one in the digest, on its topic and on Today shows "You qualify" and **Interested**, and a tap there changes it everywhere;
7. the calendar gets "Apply for X", all day on the deadline, with the link; an event its start and place.

**For the builder.** Task id `Ids.from("opptask|$id")` (steps add `|$i`), `by = APP`, `fromKind = FINDING`, written in the same `write`. **Not for me** also does `signal(DISMISSED)`; count reasons from `log` rows by `why`; the question is `ask(AskKind.KEEP_TOPIC, …, CorrectTopic(…))`. The digest takes ids to move up from `OpportunityQueries.urgent(today, until): Flow<List<String>>` and leaves out `CLOSED` and `NOT_FOR_ME`.

### O2.4 · Shows me my profile, and suggests changes for me to approve
Should · covers O2-03, O2-09

**What happens.** Only these keys, first filled from my Radar's facts (`areas/app.md`, B3.4). In brackets, what stays unused when empty:
- `city` City (no city lists); `country` Country (residency unchecked; searches say India);
- `citizenship` Citizenship, `languages` Languages, `education` Education, `years` Years of work, `ageBand` Age band (their conditions unchecked);
- `field` Field of work, `skills` Skills; `wants` What I want next, `workKinds` Kinds of work (their part of the score is 0.5);
- `hours` Hours a week (time unused); `money` Money I could put in (fees unjudged);
- `remote` Remote or not: "Online only" or "Either" (Either).

Education: School, Diploma, Bachelor's, Master's, PhD, each also "Studying: …". Age band: Under 18, 18 to 24, 25 to 29, 30 to 34, 35 to 39, 40 to 49, 50 or more. "Online only" scores anything not online 0.2 on place.

**Suggestions**, one a week at most, from 30 days of my notes: "I live in X" or "I moved to X" (city); "started learning X", "finished" or "completed a course in X" (skills); "I speak X" (languages); a finished project's `field` (skills). Asked as "Set your city to X?" or "Add X to your skills?", with "You wrote “started learning Kotlin” on 3 January." **Yes**, **No**.

**What I see.** "My profile": one line a fact, "City · Mumbai"; folded "Not filled in · 6". A tap opens a sheet: the field, "Used for: …", **Save**, **Remove**. On top: "No name, address or number goes in here."

**Limits.** 200 letters a line. E-mail, link or 10+ digits: "Leave that out: no names, addresses or numbers."

**Without AI.** Same.

**Without internet or money.** Same.

**Log and undo.** "Saved to your profile: Skills", "Removed from …". Undo.

**Costs.** Nothing.

**It passes when**
1. `SetProfile("skills", "Skills", "+Kotlin")` on "writing" gives "writing, Kotlin"; again, the same;
2. "started learning Kotlin" makes one ask; in a sensitive note, none; a second within 7 days waits;
3. value "" removes the line.

**For the builder.** Row id `Ids.from("profile|$key")`; unknown key: `CantDo("That isn't part of your profile.")`; `label` from `ProfileKeys`. Value "" bins the row. "+X" adds X to a comma list, once. Empty `words` = `Words.of(value)`. `ProfileHints.kt`: `fun find(text: String): List<Hint>` (key, value, words found). Skip sensitive notes and origins `KEEP`, `FOCUSANCHOR`, `FILE`. Ask: `AskKind.PROFILE` with `SetProfile`.

### O2.5 · Shows pay, fees and prices in rupees with the original beside them, and deadlines in my own time
Should · covers O2-11

**What happens.** Amounts and deadlines are converted (`Rates`) and stored as shown. Euros and pounds become rupees too, from the same request. An event has its time where the page gives one: "12 March, 18:30, Mumbai"; online ones in my own time, "19:30 your time".

**What I see.** "about ₹42,000 a month (USD 450)", "about ₹42,000 to ₹56,000 a month (USD 450 to 600)". In rupees already: "₹15,000 a month". "Costs about ₹1,900 (USD 20)", "Free to apply". No rate: "USD 450 a month". "closes Friday at 17:29 your time (23:59 AoE)", or with no time given "closes 12 March".

**Limits.** Round half up: under 100 to 1; under 1,000 to 10; under 10,000 to 100; above, to 1,000. Indian grouping (₹4,63,000); rupee amounts stay exact. `lakh` ×1,00,000, `crore` ×1,00,00,000, `k` ×1,000. No fee or tax added.

**Without AI.** Same.

**Without internet or money.** The last rate; none: the original.

**Log and undo.** None.

**Costs.** None.

**It passes when**
1. USD 450 a month at 92.5 gives "about ₹42,000 a month (USD 450)";
2. "23:59 AoE, Thursday 14 January 2027" in `Asia/Kolkata` gives 2027-01-15 17:29;
3. "Deadline: 12 March 2027", organiser in India, me in `Europe/London`: closes 2027-03-12 at 18:29;
4. "followers. 5" is not money;
5. "€500 a month" and "£300" show about how much in rupees with the original beside it;
6. an event at 14:00 UTC, online, says "19:30 your time" in India.

**For the builder.** In `opps/`: `Rupees.kt`: `data class Amount(val low: Double, val high: Double?, val currency: String, val per: String?)`, `fun find(text: String): List<Amount>`, `fun show(a: Amount, inrPer: (String) -> Double?): String`. Pattern: section 4; pay needs a period, or "stipend", "salary", "pay", "prize", "grant" or "fee" within 80 letters. `Deadlines.kt`: `fun read(text: String, organiserCountry: String?, mine: ZoneId, now: Long): Deadline?` (`instant`, `day` in my zone, `words`). `ET`, `PT` follow summer time; `AoE` is UTC−12. "EOD", "midnight" or no time = 23:59; "noon" = 12:00. No zone: India Kolkata, UK London, US New York, Japan Tokyo, else mine. `opportunity.deadline` and `finding.deadline` = `day`; `deadlineWords` = `words`.

## Actions

| Action | What it changes | The line | Undo |
| --- | --- | --- | --- |
| `SetOpportunity` | `opportunity.state`; task and signal as in O2.3 | "Interested in Small Grants Fund" | Yes |
| `SetProfile` | one `profile_fact` | "Saved to your profile: Skills" | Yes |

## Decided here

| Decision | Why |
| --- | --- |
| One topic holds several kinds, by its queries' places | Simpler |
| The app never pauses or ends an opportunity topic | Asks less of me |
| Of my profile, only my city goes into event searches | My data is safe |
| Only rules can put one under "Not for me, as far as I can tell" | Asks less of me: no guess pushes it away |

## Packages

### PK-O1 · Profile keys, conditions and hints
M · first · covers O2.1, O2.4
- **Read:** this file O2.1, O2.4; `research/sources-opportunities.md` section 4
- **Write:** `core/.../opps/ProfileKeys.kt`, `Conditions.kt`, `ProfileHints.kt`, `ConditionsTest.kt`, `ProfileHintsTest.kt`
- **Do:** keys, `check`, `cantBeDone`, `find`.
- **Passes when:** O2.1, 1; O2.4's phrases give their keys.
- **Check:** `./gradlew :core:test`

### PK-O2 · Plan and fit score
S · first · covers O1.1, O2.1
- **Read:** this file O1.1, O2.1; `05-rules.md` 15
- **Write:** `core/.../opps/OppPlan.kt`, `OppFit.kt`, `OppPlanTest.kt`
- **Do:** both.
- **Passes when:** O1.1, 1 to 3; O2.1, 2.
- **Check:** `./gradlew :core:test`

### PK-O3 · Rupees, deadlines, still open
M · after PK-M1, PK-R2 · covers O2.2, O2.5
- **Read:** this file O2.2, O2.5; `research/sources-opportunities.md` sections 4, 5; `text/Facts.kt`
- **Write:** `core/.../opps/Rupees.kt`, `Deadlines.kt`, `StillOpen.kt`, `RupeesTest.kt`, `StillOpenTest.kt`
- **Do:** both sections.
- **Passes when:** O2.5, 1 to 4; O2.2, 1 to 3.
- **Check:** `./gradlew :core:test`

### PK-O4 · Readers for lists and pages
M · after PK-CH1, PK-R2, PK-O3 · covers O1.2
- **Read:** this file O1.2; `research/sources-opportunities.md` section 2; `feeds/FeedReader.kt`; `feeds/PageText.kt`
- **Write:** `core/.../opps/OppSources.kt`, `OppReaders.kt`, `OppPages.kt`, `OppReadersTest.kt`, `OppPagesTest.kt`
- **Do:** lists as data; `read(source, bytes): List<OppItem>` with `url, title, text, kind` and optional `organiser, where, remote, pay, deadlineText, startsOn, endsOn, publishedAt`; JSON-LD events, list links, one page, round-up and junk marks.
- **Passes when:** O1.2, 3; 2 sample items per JSON shape give their fields; a changed shape, none; three deadlines mark a round-up.
- **Check:** `./gradlew :core:test`

### PK-O5 · Gaps from complaints
S · first · covers O1.2
- **Read:** this file O1.2; sources file section 6; `text/Words.kt`
- **Write:** `core/.../opps/Gaps.kt`, `GapsTest.kt`
- **Do:** `group(complaints: List<Complaint>, terms, today): List<Gap>`; `Gap(title, complaints, people)`; `Complaint(author, text, url, at)`; web results have no author.
- **Passes when:** O1.2, 2.
- **Check:** `./gradlew :core:test`

### PK-O6 · The two actions
M · after PK-O1 · covers O2.3, O2.4
- **Read:** this file O2.3, O2.4; `action/NoteActions.kt` with its test
- **Write:** `data/.../action/OpportunityActions.kt`, `OpportunityActionsTest.kt`
- **Do:** `SetOpportunity`, `SetProfile`.
- **Passes when:** O2.3, 1 to 3; O2.4, 1 and 3; undo restores.
- **Check:** `./gradlew :data:testDebugUnitTest --tests "*OpportunityActionsTest"`

### PK-O7 · The list and the card
M · after PK-O6, PK-D1, PK-AP1, PK-D2 · covers O2.1, O2.3
- **Read:** this file O1.2, O2.3; `ui/notes/NotesScreen.kt`; `ui/parts/FindingCard.kt`
- **Write:** `data/.../query/OpportunityQueries.kt`, `app/ui/opps/OpportunitiesScreen.kt`, `OpportunitiesModel.kt`, `OppCard.kt`, `OpportunitiesScreenTest.kt`
- **Do:** list, card, "Why not?", **Filter** and the sort chip (`FilterRow`); in `ui/Screens.kt`: `Opportunities`, and the opportunity's line in `OneThing`. My lines about it, newest first (N1.7).
- **Passes when:** O2.3, 4; the picture shows the order and groups.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "*OpportunitiesScreenTest"`

### PK-O8 · My profile
S · after PK-O6, PK-AP1 · covers O2.4
- **Read:** this file O2.4; `ui/notes/NotesScreen.kt` and `NotesModel.kt`
- **Write:** `app/ui/opps/ProfileScreen.kt`, `ProfileModel.kt`, `ProfileScreenTest.kt`, `ui/Screens.kt`
- **Do:** route `Profile`, put in `ui/Screens.kt`.
- **Passes when:** empty and filled pictures match the words.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "*ProfileScreenTest"`

### PK-O9 · The hunt in the night
L · after PK-O2, PK-O4, PK-O5, PK-R1, PK-R3, PK-R4, PK-R23 · covers O1.2
- **Read:** this file O1.2; `work/TidyStep.kt`; `opps/OppSources.kt`
- **Write:** `data/.../work/OppHunt.kt`, `OppHuntTest.kt`, `app/AppGraph.kt` (`NightStep("opps")`)
- **Do:** `look(topicId: String? = null)`: lists, gaps, search; also as `huntNow` in the opportunities' section of `AppGraph` (**Look now** calls that); `store.quiet`; set `lastCheckedAt`, `nextCheckAt`. Save after each topic; what's left at the time limit goes first next night.
- **Passes when:** O1.2, 1; one failing list doesn't stop the rest; run again adds nothing.
- **Check:** `./gradlew :data:testDebugUnitTest --tests "*OppHuntTest"`

### PK-O10 · Checks, AI and suggestions
L · after PK-O3, PK-O9, PK-M3, PK-M4 · covers O2.1, O2.2, O2.4
- **Read:** this file O2.1, O2.2; `06-ai.md`; `work/OppHunt.kt`
- **Write:** `data/.../work/OppChecks.kt`, `OppChecksTest.kt`, `app/AppGraph.kt`
- **Do:** in step `opps`, after the hunt: rows for `OPPORTUNITY` findings without one; conditions, fit, `check_fit`, due open checks, one suggestion; recheck after `SetProfile`.
- **Passes when:** O2.1, 3; O2.2, 2; O2.4, 2; with AI off, rows by rules.
- **Check:** `./gradlew :data:testDebugUnitTest --tests "*OppChecksTest"`
