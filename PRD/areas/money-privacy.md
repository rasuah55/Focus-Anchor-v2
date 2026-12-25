# Money and privacy

Money stays within my limit; little leaves the phone.

**How it fits together.** `:core`: `Budget` (starter), `Rates`, `Gate`, `Keys`, `Outgoing`, `ModelList`. `:data`: `MoneyBook`, `AiDesk`, `Sensitivity`, `MoneyPage`, `MoneyBackStep`. `:app`: `KeyVault`, `ui/money/`.

## Requirements

### C1.1 · Never over the month's limit
Must · covers C1-01, C1-05, C1-06, C1-07, C1-08, C1-09

**What happens.** Each cost goes `hold`, call, `book` (`06-ai.md` "Money"); `Budget.may` decides. The digest's share of each day is kept first. Topics I read come first (`05-rules.md`, 7), so they get the money.

**What I see.** See C2.1.

**Limits.** `money.monthLimitInr` can only be 0 to 2000. Cost in rupees: `inrOf` with `money.feePercent`, `money.taxPercent`. Each service also has its own cap: a monthly limit on the OpenRouter key, automatic top-up off.

**Without AI.** Searches still count.

**Without internet or money.** No holds.

**Log and undo.** See C3.1.

**Costs.** A normal month about ₹100, under ₹600 with 1,000 extra searches.

**It passes when**
1. ₹1.00 left, two `hold`s of ₹0.60 at once: one gets null;
2. a hold never booked still counts after 2 hours;
3. a cost at 23:59 on 31 January and one at 00:01 on 1 February count in different months;
4. after February spend, a clock set back to January frees no money;
5. the played month below never passes its limit.

**For the builder.** Holds are `spend` rows. `refId` = `"hold:<For>"` while open, `"<For>"` once booked (`For` = `DIGEST`, `OTHER`, `MINE`). `service` = "openrouter:<provider slug>", "exa", "tavily", "brave". `job` = a `Job.id` or "search".

- `hold(usd, service, job, what)`: one `store.quiet` block that reads the month's rows, builds `Budget`, checks `may`, and puts the row, so the same money is never promised twice. `usd == 0.0` (free allowance) is always granted.
- `book(held, usd, units)`: same row, real `usd`, `inr`, `units`. A row that is gone is written anew: the money was spent. Booking twice doesn't count twice.
- `release(held)`: bins the row. Only when no request went out.
- Open holds younger than an hour are `Budget.held`; older ones count as spent. `spentToday` = other rows of the local day; `otherToday` = those of them with `OTHER`.
- Month = the later of the clock's "YYYY-MM" and the newest `month` in `spend`. When the newest is later than the clock, `dayOfMonth` = 1.
- Rate: `core/money/Rates.kt`: `fun parse(body: String): Double?` (reads `rates.INR`, refuses outside 50 to 200), `suspend fun fetch(): Double?` from `https://open.er-api.com/v6/latest/USD`, then `https://api.frankfurter.dev/v1/latest?base=USD&symbols=INR`. `MoneyBook` keeps it as `status` "rate" (`detail`), fetches once a day; older than 7 days: `money.inrPerUsd`.

**The played month** (test through `MoneyBook` with `TestClock`, 30 days, 60 topics, rate and fees folded into rupee prices). Each day: read the level. Cards: 12 requests (`NORMAL`), 3 (`CAREFUL`), 1 (`TIGHT`), ₹0.10 each, `DIGEST`. Read the level again, then paid searches: 20 (`NORMAL`) or 10 (`CAREFUL`), ₹0.50, `OTHER`, stopping once `TIGHT` or `NONE`. If `NORMAL`, one dig ₹3, `OTHER`. Unless `NONE`, 2 questions ₹0.20, `MINE`. A refused hold is skipped.

| Limit | Spent at the end (±5, never over) |
| --- | --- |
| 2000 | ₹438, `NORMAL` every day |
| 600 | ₹423 |
| 300 | ₹278 |
| 100 | ₹99 |
| 10 | ₹9, passing all four levels |
| 0 | ₹0 |

### C1.2 · What was spent, and the knobs
Must · covers C1-02, C1-03, C1-04

**What happens.** Settings pages "AI and money" and "Keys for AI and search"; changes are `ChangeSetting`. "AI and money" shows `ai.on`, `ai.model`, `ai.spareModels`, `ai.providersOff`, `money.monthLimitInr` and `money.askAboveInr`.

**What I see.** "AI and money": "₹148 of ₹2,000 this month". "By job": rows below. "By service": "AI (9 providers)", "Exa", "Tavily", "Brave", each "₹12 · 340 uses". "By day". "Earlier months": "December · ₹132". More than three rows of a kind fold behind "5 more". Empty: "Nothing spent this month." Each model has **Use** and **Keep as spare**; a spare has **Take off spares**. "Providers never to use" lists the known providers to tick. While money is short the page names what is off.

"Use AI" switch. "Model": name, "about ₹75 a month at your pace", **Use**; the list shows each model with that line. "Spare models". "Providers never to use". "Most the app may cost in a month, in rupees". "Ask before one thing costs more than this, in rupees". Over 2000 typed: "₹2,000 is the most."

| `job` | Words |
| --- | --- |
| `write_card` | Writing cards |
| `read_long` | Reading long pieces |
| `split_issue` | Splitting newsletters |
| `next_queries`, `write_account` | Proper digs |
| `group_lines` | Grouping headlines |
| `read_note`, `split_task` | Sorting notes and tasks |
| `plan_topic` | Search plans |
| `back` | Picking projects up |
| `check_fit` | Checking opportunities |
| `post_ideas` | Ideas for posts |
| `understand`, `answer` | The box and questions |
| `study_cards` | Study questions |
| `search` | Searches |

"Keys for AI and search", per service:

| Service (`KeyName`) | For and cost | Get a key at |
| --- | --- | --- |
| OpenRouter (`OPENROUTER`) | "The AI: DeepSeek, unless you pick another model. It takes a key from OpenRouter; a DeepSeek key goes below. About ₹100 a month. Set a monthly limit on the key, leave automatic top-up off, and switch zero data retention on." | openrouter.ai/settings/keys |
| DeepSeek (`DEEPSEEK`) | "Web search only: the AI uses the OpenRouter key. About ₹90 per 1,000, none free." | platform.deepseek.com/api_keys |
| Exa (`EXA`) | "Web search. 2,500 a month free, then about ₹460 per 1,000." | dashboard.exa.ai/api-keys |
| Tavily (`TAVILY`) | "Web search. 1,000 a month free, then about ₹920 per 1,000." | app.tavily.com |
| Brave (`BRAVE`) | "Web search. About 1,000 a month free, then about ₹575 per 1,000. It may ask for a card." | api-dashboard.search.brave.com |
| GitHub copy (`GITHUB`) | "Passes encrypted copies to your desktop. Free." | github.com/settings/personal-access-tokens |
| GitHub reading (`GITHUB_READ`) | "Reads your repositories and searches GitHub. Free." | the same |

`MAIL_ADDRESS`, `MAIL_PASSWORD` and `DESKTOP_PASSPHRASE` are fields here with no **Test it**; their areas test them. A filled field shows "Saved on this phone", **Replace**, **Remove**, never the key.

| **Test it** says | When |
| --- | --- |
| "Works. This test cost nothing." | OpenRouter `GET /api/v1/key`, DeepSeek `GET https://api.deepseek.com/user/balance`, GitHub `GET https://api.github.com/user` |
| "Works. This test used 1 free search." | One search for "weather", 1 result |
| "Works. This test counted as one paid search, under ₹1." | Brave, whose searches the app counts as paid: the same, booked in this month's money first |
| "This month's money is used up, so I didn't test it." | Brave only: nothing is sent |
| "That key wasn't accepted." | 401, 403 |
| "That account has nothing left this month." | 402, 429 |
| "Needs a connection" | No network |
| "The service didn't answer. Your key is saved." | Anything else |

**Limits.** Past the free allowance a test says "Free searches are used up, so I didn't test it."

**Without AI.** The pages work; the model rows stay.

**Without internet or money.** Totals show.

**Log and undo.** "Changed: Model", undoable. Keys aren't logged.

**Costs.** At most a free search.

**It passes when**
1. rows of ₹100 `write_card` and ₹48 `search` show "₹148 of ₹2,000 this month" and those two job lines;
2. a fake 401 shows "That key wasn't accepted.";
3. a model at twice the price per 9 read + 2 written shows twice the monthly figure;
4. a provider ticked off is in no request.

**For the builder.** `query/MoneyPage.kt`: `fun month(month: String): Flow<MoneyMonth(total, byJob, byService, byDay, earlier)>`. `ai/ModelList.kt`: `fun models(zdr: String, maxInUsd: Double, maxOutUsd: Double): List<ModelRow(id, inUsd, outUsd)>`, cheapest provider of each. Month at my pace = AI rupees of the last 30 days × (9×in + 2×out of that model) ÷ the same of `ai.model`; with under 7 days of spend, ₹100 × (9×in + 2×out) ÷ that of `ai.model`. Price caps come from `ai.maxInUsd`, `ai.maxOutUsd`.

### C2.1 · Keeps working with little or no money
Must · covers C2-01, C2-02, C2-03, C2-04

**What happens.** One function, `Gate`, answers for every area what may run at the level.

| What | Normal | Careful | Tight | None |
| --- | --- | --- | --- | --- |
| Notes, projects, tasks, timers, reminders, search, undo, backup | Yes | Yes | Yes | Yes |
| Digest from free sources | Yes | Yes | Yes | Yes |
| Cards written by AI | All | Best 15 | Best 5 and deadlines | No |
| Paid searches | Yes | Half the pace | No | No |
| Digs by itself | Yes | No | No | No |
| Long texts, grouped lines, study questions, post ideas by itself | Yes | Yes | No | No |
| What I ask for (question, dig, plan) | Yes | Yes | Yes | By rules |

**What I see.** Today's line, made by `notice()` (areas/app.md S4.1). `CAREFUL`: "Money is running low this month. Digs are off until the 1st." `TIGHT`: "Money is running low this month. Digs, paid searches and long reading are off until the 1st." "AI and money" names what is off too. `NONE`: "This month's money is used up. The digest keeps coming, in plainer words." A limit of 0 says the same.

**Limits.** Each line on one day per month and level. Free search allowances go on at every level.

**Without AI.** Only searches cost.

**Without internet or money.** As above.

**Log and undo.** Nothing.

**Costs.** Nothing.

**It passes when**
1. `cardsByAi` gives all, 15, 5, 0 for the four levels;
2. at `TIGHT`, `notice()` gives the line on one day of the month and not on the next;
3. with limit 0, a note saves, a timer rings and a digest is built, with no request to openrouter.ai.

**For the builder.** `money/Gate.kt`: `enum class Doing { AI_CARD, PAID_SEARCH, AUTO_DIG, AUTO_EXTRA, ASKED }`, `fun allows(level: Level, doing: Doing): Boolean`, `fun cardsByAi(level: Level): Int` (`Int.MAX_VALUE`, 15, 5, 0). The sentences are `notice()`'s. Half the pace = the research area caps paid searches at half its usual count.

### C2.2 · Catches up when there's money again
Should · covers C2-05

**What happens.** At the first night at `NORMAL` or `CAREFUL` after `money:said` was `TIGHT` or `NONE` (new month, or I raised the limit), AI rewrites the last 14 days' cards that are important or have a deadline ahead, deadlines first, 20 at most.

**What I see.** Today's line: "There's money again." (`notice()`, on the first day a month starts after money was used up or low).

**Limits.** Only findings with `by = RULES`, not dismissed or reported.

**Without AI.** With `ai.on` off it does nothing.

**Without internet or money.** It waits.

**Log and undo.** "Wrote up 12 findings now there's money again", `undo = NEVER`.

**Costs.** About 4 requests, under ₹1.

**It passes when**
1. 30 findings, 25 matching: 20, every deadline among them;
2. a second night does nothing.

**For the builder.** `work/MoneyBackStep.kt`: pure `fun toRedo(findings: List<Finding>, today: LocalDate, now: Long): List<String>`; rewrite with the same `write_card` caller the night uses, `quiet`, `by = AI`. The step `moneyback` writes `status` `money:said` ("2027-01:TIGHT:2027-01-05", read by `notice()` too) when the level is below `NORMAL` and none stands for that month and level, and keeps its own memory in `moneyback`: the low month not yet caught up, emptied once it is.

### C3.1 · Only providers that keep nothing, in rotation
Must · covers C3-01, C3-10, C3-13, C3-14, C3-15, C3-16

**What happens.** `AiDesk.ask` does the eight steps of `06-ai.md` "Asking".

**What I see.** In Log and status: "AI is answering." or "AI isn't answering." (areas/app.md B3.3).

**Limits.** No list under 7 days old: no request. The only AI host is `openrouter.ai`, never DeepSeek's.

**Without AI.** `ask` returns null; the caller keeps the rules' answer.

**Without internet or money.** Null, with no request and no hold.

**Log and undo.** Once a day: "Asked AI 41 times, ₹1.90, 9 providers", `undo = NEVER`. A switch to a spare model writes one line: "Asking another AI model: the usual one didn't answer."

**Costs.** As C1.1.

**It passes when** (fake server)
1. every job's body has `zdr: true`, `data_collection: "deny"`, one slug in `only`, `allow_fallbacks: false`;
2. a 500 then a good answer: two providers, one booking per request made;
3. three unreadable answers: null, third try with a spare model;
4. two sensitive requests in a row use two different providers;
5. the same `group` in one week gives one provider;
6. 402 stops further requests until the 1st;
7. an 8-day-old list and a failing fetch: null and nothing sent.

**For the builder.** `AiDesk(http: Http, keys: Keys, money: MoneyBook, settings: SettingsBook, store: Store, dir: File, connected: () -> Boolean, base: String = "https://openrouter.ai")`; `suspend fun <T> ask(job: Job<T>, input: String, group: String, sensitive: Boolean = false, notProvider: String? = null): T?`; `notProvider` is left out of the choice (a reported card), and `fun providerFor(group: String, at: Long): String?` says which one the group went to that week. `ask` keeps `status` `ai` (ok, or bad when it got nothing). Keep the list in `dir/zdr.json`, its fetch time as `status` "ai:list". Resting: `status` "rest:ai:<slug>". Sensitive use: "ai:sensitive:<slug>" (`at`); pick never used, else oldest; if the only one left is the last used, null. A time-out or fault after sending books the estimate; no connection releases. `suspend fun dayLine(day: String)` counts that day's `openrouter:` spend rows, logged with `Action.BuildDigest(day)`. Never log input or output.

### C3.2 · Sensitive only when I tag it, then kept apart
Must · covers C3-02, C3-04, C3-05, C3-06, C3-07, C3-08

**What happens.** `Sensitivity.of` is asked before anything leaves the app. Nothing is guessed. No app lock.

**What I see.** A chip **Sensitive** in the box while adding (`AddNote.sensitive`). Under **More** on a note, project and topic: a switch "Sensitive". A tag "Sensitive" on tagged things, tap: "Sent to AI only alone, and kept out of notifications." On something tagged through its project: "Sensitive, because Tax papers is." The tag stands on the page of a note, project and topic.

| Where | What changes |
| --- | --- |
| AI: `read_note`, `group_lines`, `post_ideas`, `study_cards` | Never sees it |
| AI: `answer`, `understand` | Asks first, then alone |
| AI: `back`, `split_task` | Rules' answer, and **Use AI for this** beside it: that tap is the yes; alone, `sensitive = true` |
| AI: cards and digs of a sensitive topic | One thing per request, no `PROJECTS`, `sensitive = true` |
| `THINGS`, `PLACES` | Left out |
| Searches | Plan words only, never its title or names |
| Notifications, lock screen | "Reminder about something you marked as sensitive"; "something sensitive" in a list; "Something on a topic you follow" |
| Ideas for posts | Never based on it |
| Suggestions on screen | Rules only, shown as usual |
| Backup, desktop copy, download | Included; a note's `.md` says `sensitive: true` |
| The app's own screens and search | Shown as usual |

**Limits.** Covered: notes filed `IN` a tagged project or topic; topics under a tagged area; my lines about a tagged thing; a project's tasks, decisions, time and timers; tasks made from a tagged note; tasks and projects made from an idea for a post that rests on a tagged thing; a tagged topic's findings and those that `HELPS` a tagged project; a note's photos and saved pages; answers that used any of these. What was sent before tagging can't be recalled.

**Without AI.** All holds.

**Without internet or money.** The same.

**Log and undo.** "Marked as sensitive", "No longer sensitive", both undoable. The in-app AI removing a tag asks first.

**Costs.** A few more requests, under ₹1 a month.

**It passes when**
1. a note filed in tagged "Tax papers" is sensitive, and not after **No longer sensitive** on the project;
2. a long note that rules file in "Tax papers" makes no request;
3. no search made for a tagged project contains "Tax papers";
4. a finding of a topic under a tagged area is sensitive;
5. a note in a sensitive project shows the tag and the reason, its own switch still off.

**For the builder.** `class Sensitivity(db: AppDatabase) { suspend fun of(kind: Kind, id: String): Boolean }`. `NOTE`: own tag, an `ACTIVE` `IN` link, or `aboutId`. A binned project or topic still counts. `CHAT_TURN`: if what it was about or used is. `GOAL`: what it was `MADE_FROM` is (a `MILESTONE`: its goal). `POST_IDEA`: what it is `BASED_ON` is. `HABIT`: what it is `UNDER` is. `STUDY_SUBJECT`: what it is for is. `SOURCE`, anything else: false. A project made from something sensitive is tagged in the same write: "Started Tax papers. Sensitive, like the note." Follow `parentId` with a seen-set. File a note by rules before any AI job looks at it. `TagSensitive` is finished in `CommonActions`.

### C3.3 · Similar queries to one provider
Bonus · covers C3-03, C3-16

**What happens.** `group` is the topic id (cards, digs), project id (`back`, `split_task`) or job id; one group, one provider a week.

**What I see.** Nothing.

**Limits.** Sensitive requests ignore `group`.

**Without AI.** Nothing happens.

**Without internet or money.** The same.

**Log and undo.** Nothing.

**Costs.** Saves a little: repeated text is cheaper.

**It passes when**
1. 50 groups in one week use at least 4 of 8 providers;
2. one group, two requests, one provider.

**For the builder.** No code of its own.

### C3.4 · What may leave the phone; keys stay
Must · covers C3-09, C3-10, C3-11, C3-12, C3-13, C3-14

**What happens.** Only these go out, all through `Http` (the mailbox through its mail library):

| To | What | Never |
| --- | --- | --- |
| OpenRouter and one provider | A job's input, my OpenRouter key | Keys of others, more than the job needs |
| Exa, Tavily, DeepSeek, Brave | A short query, country, language, dates | Names from my notes, profile figures, sensitive titles |
| Free search and feeds | The same kind of query, or a feed's address | The same |
| A web page's site | Its address | Anything of mine |
| GitHub | Encrypted batches; repository searches and names | Readable notes |
| My mailbox | Sign-in, reading | Sending mail |
| Rate services | Nothing of mine | |

**What I see.** The table in plain words under "What leaves this phone", ending: "Search companies keep their own records of searches. OpenRouter sees each AI request and says it doesn't keep the words." "Keys for AI and search" starts with "Everything works without keys. An AI key makes the cards read better and lets me answer in whole sentences. A search key finds more." Each service has three or four numbered steps, folded under "How to get one", and a link that opens; the three other fields have one line each.

**Limits.** A query `Outgoing.check` refuses isn't sent. Keys are in no database, backup, download, log, report or desktop copy.

**Without AI.** Searches follow the same check.

**Without internet or money.** Nothing leaves.

**Log and undo.** A sent search can't be taken back; the run's line says so.

**Costs.** Nothing.

**It passes when**
1. `check` gives null for 13 words, "a@b.co prices", "call +91 98765 43210", "see https://x.org"; it passes "gold prices India 2026-2027";
2. with every key set to "SECRET-9f3k-<name>", no byte of the database, a backup zip and its contents, the readable copy, a desktop batch, the log or a report holds "SECRET-9f3k";
3. by hand on the phone: (1) save a key, (2) restart, **Test it** says "Works", (3) restore a backup on another phone: the field is empty;
4. each service has its steps, and every link opens the address shown.

**For the builder.** `net/Outgoing.kt`: `object Outgoing { fun check(query: String): String? }`: trimmed, or null if over 12 words (a run of Japanese letters counts one word per 4), an e-mail address, a link (`Urls.inText`), or 10 or more digits joined only by spaces, "-", "+", brackets. `net/Keys.kt` as in `02-architecture.md`. `phone/KeyVault.kt`: `class KeyVault(dir: File, box: SecretBox = KeystoreBox()) : Keys { fun set(name: KeyName, value: String); fun remove(name: KeyName) }`, `interface SecretBox { fun seal(plain: ByteArray): ByteArray; fun open(sealed: ByteArray): ByteArray }`, AES-GCM with an Android Keystore key; `dir` = `no_backup/keys`. A file that won't open gives null, and the field says "Type it again." Trim pasted keys; save by `.part` and rename.

### C4.1 · Every job works without AI
Must · covers C4-01, C4-02, C4-03, C4-04

**What happens.** Each job's caller makes the rules' answer first and keeps it when `ask` gives null.

| Job | By rules | AI adds |
| --- | --- | --- |
| `read_note` | filing, kind, dates | Better filing, summary |
| `plan_topic` | `PlanByRules` | A better plan |
| `write_card` | Key sentences | Plain wording |
| `read_long` | Title and description | Main points |
| `split_issue` | Split by headings and links | Harder issues |
| `next_queries`, `write_account` | Queries from names and numbers; quoted sentences | A readable account |
| `group_lines` | Commonest words | A better line |
| `back` | The facts as short lines | A short story |
| `check_fit` | Conditions with dates, places, numbers | The rest |
| `post_ideas` | Finished, decided, saved things | Angles |
| `understand` | `route`, then search | Unusual wordings |
| `answer` | Best passages | A written answer |
| `study_cards` | Fill the gap | Real questions |
| `split_task` | Three fixed steps | Steps that fit |

**What I see.** Nothing.

**Limits.** Rules' results are never shown as AI's.

**Without AI.** The whole test suite runs with `ai.on` false and no keys; only AI tests switch both on for themselves.

**Without internet or money.** The same.

**Log and undo.** Nothing.

**Costs.** Nothing.

**It passes when**
1. every id in `Jobs.all` has an entry naming a rules function that exists;
2. adding a job without an entry fails the test;
3. the test graph starts with `ai.on` false and an empty `Keys`.

**For the builder.** `core/src/test/kotlin/dev/oneapp/core/ai/RulesForEveryJobTest.kt` holds `mapOf(job id to "path under core/: function")`, such as `"read_note" to "notes/Filing.kt:guess"`, `"plan_topic" to "research/PlanByRules.kt:plan"`, `"understand" to "assistant/Router.kt:route"`, `"answer" to "assistant/Passage.kt:best"`. It checks that each file holds "fun <name>(". Rules that live only in `:data` today must have their pure part in `:core`.

## Actions

| Action | What it changes | The line | Undo |
| --- | --- | --- | --- |
| `TagSensitive` | `sensitive` on a note, project or topic (starter) | "Marked as sensitive" / "No longer sensitive" | Yes |

## Decided here

| Decision | Why |
| --- | --- |
| A hold is a `spend` row | Simpler |
| A clock set back doesn't reopen an earlier month | Costs less |
| A time-out after sending is booked at the estimate | Costs less |
| Tasks made from a sensitive note are sensitive | My data is safe |
| **Test it** never spends money | Costs less |
| Searching on my own phone shows sensitive things | Asks less of me |

## Packages

A bare file name sits beside the one before.

### PK-M1 · The money book
M · first · covers C1.1, C2.1
- **Read:** this file C1.1, C2.1; `money/Budget.kt`; `data/Store.kt`
- **Write:** `core/.../money/Rates.kt`, `Gate.kt`, `GateTest.kt`, `data/.../MoneyBook.kt`, `MoneyBookTest.kt`
- **Do:** C1.1 and `Gate`.
- **Passes when:** C1.1, 1 to 5; C2.1, 1.
- **Check:** `./gradlew :core:test --tests "dev.oneapp.core.money.GateTest"` and `:data:testDebugUnitTest --tests "dev.oneapp.data.MoneyBookTest"`

### PK-M2 · Keys
S · first · covers C3.4
- **Read:** this file C3.4; `02-architecture.md` "Shared parts" and "Files on the phone"
- **Write:** `core/.../net/Keys.kt`, `app/.../phone/KeyVault.kt`, `KeyVaultTest.kt`
- **Do:** the test uses a fake `SecretBox`.
- **Passes when:** C3.4, 3 (by hand); in the test a saved key reads back and its file doesn't contain it in clear.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "dev.oneapp.app.phone.KeyVaultTest"`

### PK-M3 · Asking AI
L · after PK-M1, PK-M2, PK-R1, PK-R22 · covers C3.1, C3.3
- **Read:** `06-ai.md`; this file C3.1; `ai/AiRequest.kt`; `money/Budget.kt`
- **Write:** `data/.../AiDesk.kt`, `AiProviders.kt`, `AiDeskTest.kt`
- **Do:** C3.1; `AiProviders.kt` holds the list, the choice and resting. Fake server with `mockwebserver3`.
- **Passes when:** C3.1, 1 to 7; C3.3, 1 and 2.
- **Check:** `./gradlew :data:testDebugUnitTest --tests "dev.oneapp.data.AiDeskTest"`

### PK-M4 · What is sensitive, and what may be searched
M · first · covers C3.2, C3.4
- **Read:** this file C3.2, C3.4; `03-data.md`; `data/action/Links.kt`
- **Write:** `core/.../net/Outgoing.kt`, `OutgoingTest.kt`, `data/.../query/Sensitivity.kt`, `SensitivityTest.kt`
- **Do:** `check`, `of`.
- **Passes when:** C3.2, 1 and 4; C3.4, 1.
- **Check:** `./gradlew :core:test --tests "dev.oneapp.core.net.OutgoingTest"` and `:data:testDebugUnitTest --tests "dev.oneapp.data.query.SensitivityTest"`

### PK-M5 · Money figures and the AI and money page
M · after PK-M1, PK-M3 · covers C1.2
- **Read:** this file C1.2; `07-screens.md`; `app/ui/notes/NotesScreen.kt`
- **Write:** `core/.../ai/ModelList.kt`, `data/.../query/MoneyPage.kt`, `app/.../ui/money/MoneyScreen.kt`, `MoneyModel.kt`, `MoneyScreenTest.kt`
- **Do:** page one, with the settings of C1.2; it is the "AI and money" group PK-AP18 places.
- **Passes when:** C1.2, 1 and 3.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "dev.oneapp.app.ui.money.MoneyScreenTest"`

### PK-M6 · Keys for AI and search page
M · after PK-M2, PK-M5 · covers C1.2, C3.4
- **Read:** this file C1.2, C3.4; `research/search-services.md` "Part 2"; `app/ui/notes/NotesScreen.kt`
- **Write:** `data/.../KeyTest.kt` (`suspend fun testKey(name: KeyName): String`), `app/.../ui/money/KeysScreen.kt`, `KeysModel.kt`, `KeysScreenTest.kt`
- **Do:** C1.2, C3.4, with the table "What leaves this phone"; it is the "Keys for AI and search" group PK-AP18 places.
- **Passes when:** C1.2, 2; no picture or state holds a key.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "dev.oneapp.app.ui.money.KeysScreenTest"`

### PK-M7 · Low-money line and catching up
S · after PK-M1, PK-M3, PK-R4, PK-D1, PK-AP4 · covers C2.1, C2.2
- **Read:** this file C2.1, C2.2; `data/work/TidyStep.kt`
- **Write:** `data/.../work/MoneyBackStep.kt`, `MoneyBackStepTest.kt`, `app/AppGraph.kt` (money's section)
- **Do:** `NightStep("moneyback")`: C2.2 and `money:said`.
- **Passes when:** C2.1, 3; C2.2, 1 and 2.
- **Check:** `./gradlew :data:testDebugUnitTest --tests "dev.oneapp.data.work.MoneyBackStepTest"`

### PK-M8 · No keys in files, no job without rules
S · after PK-M2, PK-M3, PK-M4, PK-N1, PK-A5 · covers C4.1, C3.2, C3.4
- **Read:** this file C3.4, C4.1; `ai/Jobs.kt`; `03-data.md` "One format for every copy"
- **Write:** `core/.../ai/RulesForEveryJobTest.kt`, `data/.../NoKeysInFilesTest.kt`, `SensitiveStaysTest.kt`
- **Do:** those checks with fakes; `ai.on` false in the shared test graph. Comes after every package that holds a rules function.
- **Passes when:** C4.1, 1 to 3; C3.4, 2; C3.2, 2 and 3.
- **Check:** `./gradlew :core:test --tests "dev.oneapp.core.ai.RulesForEveryJobTest"` and `:data:testDebugUnitTest`
