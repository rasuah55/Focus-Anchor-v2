# Sources and plain rules for finding opportunities

Checked 22 Dec 2026, no account, User-Agent `feed-check/1.0`, 15 s timeout. Machine list: `sources-opportunities.json` (same rows, with fields, trust, paywall).
JSON conventions: `newest: null` = no publication date in the response (HTML pages; event files hold future dates, not publish dates). `items` for HTML = distinct item links or `startDate` values in the raw page, no JavaScript run. `trust`, `paywall` and `country` are my judgement, not measured. `fields` lists what the source can give; not every item fills every field.

## 1. Sources

### `work`

| Source | Format | HTTP | Items | Newest | URL |
|---|---|---|---|---|---|
| Internshala jobs, Mumbai (IN) | html | 200 | 59 | - | `https://internshala.com/jobs/jobs-in-mumbai/` |
| Internshala internships, Mumbai (IN) | html | 200 | 52 | - | `https://internshala.com/internships/internship-in-mumbai/` |
| Unstop jobs API (IN) | json | 200 | 20 | 2026-12-22 | `https://unstop.com/api/public/opportunity/search-result?opportunity=jobs&per_page=20&oppstatus=open` |
| Hasjob feed (IN) | atom | 200 | 21 | 2026-12-22 | `https://hasjob.co/feed` |
| Himalayas search, India (IN) | json | 200 | 20 | 2026-12-22 | `https://himalayas.app/jobs/api/search?q=writer&country=IN&sort=recent` |
| Jobicy API, India (IN) | json | 200 | 29 | 2026-12-22 | `https://jobicy.com/api/jobs?count=50&geo=india` |
| Remotive API | json | 200 | 13 | 2026-12-18 | `https://remotive.com/api/remote-jobs?limit=50` |
| We Work Remotely RSS | rss | 200 | 100 | 2026-12-22 | `https://weworkremotely.com/remote-jobs.rss` |
| Remote OK API | json | 200 | 100 | 2026-12-22 | `https://remoteok.com/api` |
| Working Nomads API | json | 200 | 39 | 2026-12-21 | `https://www.workingnomads.com/api/exposed_jobs/` |
| Real Work From Anywhere RSS | rss | 200 | 145 | 2026-12-22 | `https://www.realworkfromanywhere.com/rss.xml` |
| Freelancer.com projects API | json | 200 | 20 | 2026-12-22 | `https://www.freelancer.com/api/projects/0.1/projects/active/?limit=20&query=writing` |
| PeoplePerHour listing | html | 200 | 20 | - | `https://www.peopleperhour.com/freelance-jobs` |
| Authors Publish (paying calls for writers) | rss | 200 | 15 | 2026-12-22 | `https://authorspublish.com/feed/` |
| Freedom With Writing (paid calls) | rss | 200 | 10 | 2026-12-18 | `https://www.freedomwithwriting.com/freedom/feed/` |
| FreeJobAlert (government posts) (IN) | rss | 200 | 100 | 2026-12-22 | `https://www.freejobalert.com/feed/` |

### `funding`

| Source | Format | HTTP | Items | Newest | URL |
|---|---|---|---|---|---|
| IndiaBioscience feed (grants and fellowships) (IN) | atom | 200 | 15 | 2026-12-22 | `https://indiabioscience.org/feed` |
| Inlaks Foundation opportunities (IN) | html | 200 | 10 | - | `https://www.inlaksfoundation.org/opportunities/` |
| BIRAC calls for proposals (IN) | html | 200 | 120 | - | `https://birac.nic.in/cfp.php` |
| ICMR calls for proposals (IN) | html | 200 | 9 | - | `https://www.icmr.gov.in/call-for-proposals` |
| Unstop competitions API (IN) | json | 200 | 20 | 2026-12-22 | `https://unstop.com/api/public/opportunity/search-result?opportunity=competitions&per_page=20&oppstatus=open` |
| Unstop scholarships API (IN) | json | 200 | 3 | 2026-12-11 | `https://unstop.com/api/public/opportunity/search-result?opportunity=scholarships&per_page=20&oppstatus=open` |
| WeMakeScholars list (IN) | html | 200 | 37 | - | `https://www.wemakescholars.com/scholarship` |
| Artist Communities Alliance open calls (residencies) | html | 200 | 102 | - | `https://artistcommunities.org/directory/open-calls` |
| CuratorSpace opportunities | html | 200 | 13 | - | `https://www.curatorspace.com/opportunities` |
| Grants.gov search2 (POST) | json | 200 | 25 | 2026-12-14 | `https://api.grants.gov/v1/api/search2` |
| Opportunities Circle | rss | 200 | 10 | 2026-12-22 | `https://www.opportunitiescircle.com/feed/` |
| Opportunities For Africans (global calls) | rss | 200 | 10 | 2026-12-22 | `https://www.opportunitiesforafricans.com/feed/` |
| fundsforNGOs feed | rss | 200 | 25 | 2026-12-22 | `https://www2.fundsforngos.org/feed/` |
| ProFellow | rss | 200 | 12 | 2026-12-20 | `https://www.profellow.com/feed/` |
| Devpost hackathons API | json | 200 | 9 | - | `https://devpost.com/api/hackathons?status[]=open` |

### `gaps`

| Source | Format | HTTP | Items | Newest | URL |
|---|---|---|---|---|---|
| HN Algolia comments: 'i wish there was' | json | 200 | 30 | 2026-12-21 | `https://hn.algolia.com/api/v1/search_by_date?query=%22i+wish+there+was%22&tags=comment&advancedSyntax=true&hitsPerPage=30` |
| HN Ask (Algolia) | json | 200 | 30 | 2026-12-22 | `https://hn.algolia.com/api/v1/search_by_date?tags=ask_hn&hitsPerPage=30` |
| Stack Exchange softwarerecs search | json | 200 | 30 | 2026-10-08 | `https://api.stackexchange.com/2.3/search/advanced?q=%22is+there+an+app%22&site=softwarerecs&order=desc&sort=creation&pagesize=30` |
| Stack Exchange softwarerecs unanswered | json | 200 | 30 | 2026-01-03 | `https://api.stackexchange.com/2.3/questions/no-answers?order=desc&sort=votes&site=softwarerecs&pagesize=30` |
| Stack Exchange webapps | json | 200 | 30 | 2026-12-22 | `https://api.stackexchange.com/2.3/questions?order=desc&sort=activity&site=webapps&pagesize=30` |
| GitHub issue search (most-reacted requests) | json | 200 | 20 | 2026-12-22 | `https://api.github.com/search/issues?q=label:enhancement+state:open+reactions:%3E100&sort=reactions&order=desc&per_page=20` |
| Obsidian forum feature requests | rss | 200 | 25 | 2026-12-20 | `https://forum.obsidian.md/c/feature-requests/8.rss` |
| Consumer Complaints India RSS (IN) | rss | 200 | 200 | 2026-12-22 | `https://www.consumercomplaints.in/rss.xml` |
| WordPress.org plugin 1-star reviews (per plugin) | html | 200 | 30 | - | `https://wordpress.org/support/plugin/woocommerce/reviews/?filter=1` |
| Lobsters ask tag | rss | 200 | 25 | 2026-12-21 | `https://lobste.rs/t/ask.rss` |
| Product Hunt feed (what already exists) | atom | 200 | 50 | 2026-12-22 | `https://www.producthunt.com/feed` |

### `events`

| Source | Format | HTTP | Items | Newest | URL |
|---|---|---|---|---|---|
| Luma Mumbai (IN) | html | 200 | 4 | - | `https://lu.ma/mumbai` |
| Meetup find, Mumbai (IN) | html | 200 | 11 | - | `https://www.meetup.com/find/?location=in--Mumbai&source=EVENTS` |
| Eventbrite Mumbai (IN) | html | 200 | 84 | - | `https://www.eventbrite.com/d/india--mumbai/events/` |
| AllEvents Mumbai (IN) | html | 200 | 82 | - | `https://allevents.in/mumbai` |
| Eventbrite online | html | 200 | 128 | - | `https://www.eventbrite.com/d/online/events/` |
| dev.events India tech (IN) | html | 200 | 26 | - | `https://dev.events/AS/IN/tech` |
| dev.events RSS | rss | 200 | 100 | 2026-12-22 | `https://dev.events/rss.xml` |
| developers.events all CFPs | json | 200 | 4344 | - | `https://developers.events/all-cfps.json` |
| developers.events all events | json | 200 | 7171 | - | `https://developers.events/all-events.json` |
| confs.tech 2027 data | json | 200 | 18 | - | `https://raw.githubusercontent.com/tech-conferences/conference-data/main/conferences/2027/general.json` |
| Reskilll hackathons (IN) | html | 200 | 10 | - | `https://reskilll.com/allhacks` |
| Devfolio hackathons API (IN) | json | 200 | 20 | 2026-12-15 | `https://api.devfolio.co/api/hackathons?filter=application_open&page=1&limit=20` |
| HackerEarth events JSON | json | 200 | 6 | - | `https://hackerearth.com/chrome-extension/events/` |
| FOSS United events (IN) | html | 200 | 3 | - | `https://fossunited.org/events` |

Call notes (from the responses or robots.txt):
- Remotive: asks for at most 4 calls a day; link back and name Remotive; jobs are delayed 24 h; returned only 13 jobs.
- Remote OK: element 0 of the array is a legal notice (skip it); link back with a followed link and name the source.
- Jobicy: credit and link to the original URL. Use `https://jobicy.com/api/jobs` (the `/api/v2/remote-jobs` form answers but calls itself legacy). `geo=india`, `tag=writer` work.
- Himalayas: `jobs/api/search?q={word}&country=IN&sort=recent` (180 hits for `writer`); the unfiltered API has 124,798, so never crawl it.
- GitHub search: 10 requests/minute without a key (from `/rate_limit`). Stack Exchange: 300 requests/day per IP (`quota_max`).
- robots.txt allowed `feed-check` on: Internshala, Meetup, Luma, AllEvents, Eventbrite, Inlaks, Artist Communities, dev.events, Unstop, WordPress.org, WeMakeScholars, ICMR, Freelancer, PeoplePerHour. BIRAC, CuratorSpace, ICSSR have no robots.txt (404).
- Unstop, Devpost, Devfolio, HackerEarth, Luma URLs are the sites' own front-end endpoints, not published APIs: they can change without notice.
- fundsforNGOs: the feed answers, its article pages returned 403. Use feed text only.

Failed or rejected (do not use):

| Source | Result |
|---|---|
| reddit.com `.rss` | 404 / 429 |
| Apple review RSS (`/in/rss/customerreviews`) | 200 but zero review entries for 3 apps |
| Google Play reviews | no feed found; UNVERIFIED |
| opportunitydesk.org, serb.gov.in | timeout |
| dst.gov.in, scholarships.gov.in, indiascienceandtechnology.gov.in | TLS certificate check failed |
| goethe.de, khojstudios.org, in.usembassy.gov, guru.com, submittable.com | 403 |
| sarai.net feed | 200 but hijacked: casino spam posts |
| noticebard, remote.co, thewritelife, resartis feed, Home Assistant feature RSS | stale (newest 2025 or April 2026) |
| GDG search API (`q=mumbai`) | 0 future Mumbai events, mostly past ones |
| Bing `format=rss` | 200 but results unrelated to the query |

## 2. Given by the source, or read from the page

| Source | Direct fields (exact names) | Must read from text |
|---|---|---|
| Unstop (`data.data[]`) | `title`, `organisation.name`, `end_date`, `regnRequirements.end_regn_dt`, `jobDetail.min_salary/max_salary/currency/locations/type`, `region`, `locations[].city`, `isPaid`, `prizes`, `filters[].name` (eligibility), `regn_open`, `status`, `seo_url` | application fee, age (in `details`, `eligibility`) |
| Internshala detail page JSON-LD `JobPosting` | `title`, `hiringOrganization`, `jobLocation`, `datePosted`, `validThrough`, `baseSalary.value.minValue/maxValue/unitText` (INR; missing on some), `experienceRequirements`, `skills` | listing page has links only; fetch each detail page |
| Himalayas | `title`, `companyName`, `minSalary`, `maxSalary`, `currency`, `salaryPeriod`, `locationRestrictions`, `timezoneRestrictions`, `seniority`, `pubDate`, `expiryDate` (epoch s), `applicationLink` | degree, visa; salary often null |
| Jobicy | `jobTitle`, `companyName`, `jobGeo`, `jobLevel`, `jobType`, `pubDate`, `expiryDate`, `url` | pay, eligibility |
| Remotive | `title`, `company_name`, `candidate_required_location`, `salary` (free text, often empty), `job_type`, `publication_date`, `url` | deadline |
| We Work Remotely | `title` ("Company: Role"), `region`, `country`, `state`, `type`, `skills`, `expires_at`, `pubDate` | pay |
| Remote OK | `position`, `company`, `location`, `salary_min/max` (0 = unknown), `date`, `apply_url` | deadline |
| Freelancer (`result.projects[]`) | `title`, `budget.minimum/maximum`, `currency.code`, `type` (fixed/hourly), `submitdate`, `bidperiod` (days; deadline = sum), `status`, `seo_url` | everything else |
| Hasjob | `title`, `location`, `published`, `link` | pay, organiser |
| Writer and funding RSS | title, link, date, summary/`content:encoded` | deadline, pay, fee, eligibility. Many posts are round-ups with 15–40 calls each: split on headings/links |
| Inlaks, BIRAC, ICMR, IndiaBioscience | title, link | deadline ("Deadline:", "Last Date"), amount, age, nationality; ICMR items are PDFs |
| Artist Communities, CuratorSpace detail pages | title, link | "Deadline", "Application Fee", "Eligibility", city/country labels |
| Grants.gov | `title`, `agency`, `openDate`, `closeDate`, `oppStatus`, `number` | eligibility (mostly US bodies) |
| Devpost (`hackathons[]`) | `title`, `organization_name`, `submission_period_dates`, `open_state`, `time_left_to_submission`, `displayed_location.location`, `prize_amount` (contains HTML), `invite_only` | country eligibility |
| Devfolio | `name`, `starts_at`, `ends_at`, `is_online`, `city`, `country` | application close date |
| Event pages with JSON-LD `Event` (Meetup, Luma, Eventbrite, AllEvents, dev.events) | `name`, `startDate`, `endDate`, `location`, `eventAttendanceMode`, `url`; `organizer` (not Eventbrite list page); `offers` (Luma, AllEvents); `eventStatus` (not Eventbrite list page) | fee when `offers` missing |
| developers.events | CFPs: `link`, `untilDate` (epoch ms), `conf.name/location/status`. Events: `name`, `date[]` (ms), `country`, `city`, `status`, `cfp`, `scholarship`, `tags` | only 13 of 638 future events are in India |
| Stack Exchange | `title`, `link`, `score`, `view_count`, `answer_count`, `is_answered`, `creation_date`, `tags` | body |
| HN Algolia | `comment_text` or `title`/`story_text`, `points`, `num_comments`, `created_at`, `objectID` | link = `https://news.ycombinator.com/item?id={objectID}` |
| GitHub issues | `title`, `reactions.+1`, `comments`, `state`, `created_at`, `updated_at`, `repository_url`, `html_url` | |
| Obsidian `.../l/top.json?period=monthly` (Discourse; also 200) | `topic_list.topics[].title/like_count/posts_count/views/created_at/closed` | |

## 3. Query templates, good words, junk words

Where to run them: the keyword APIs above (Himalayas `q`, Jobicy `tag`, Unstop `searchTerm`, Freelancer `query`, Grants.gov `keyword`), and Google News RSS
`https://news.google.com/rss/search?q={urlencoded}&hl=en-IN&gl=IN&ceid=IN:en` (200; 79 items, newest 22 Dec, for "writing fellowship 2027 India deadline"). A query with an exact phrase + city + `when:30d` returned 0 items: start broad, filter locally. Links are Google redirect links. Terms of use for this feed: UNVERIFIED. No general web search without a key was found.
Slots: `{subject}`, `{role}`, `{skill}`, `{year}`, `{city}`=Mumbai, `{month}`, `{problem}`, `{product}`.

`work`
1. `{role} freelance India {year}`
2. `{subject} "call for pitches" paid {year}`
3. `{subject} commission open call artists India apply`
4. `remote {role} "open to India"`
5. `{subject} contract {role} Mumbai apply by {month}`
6. `"call for submissions" {subject} paying {year}`
7. `{skill} consultant requirement India "last date"`

`funding`
1. `{subject} fellowship {year} deadline eligibility India`
2. `{subject} grant "Indian citizens" apply {year}`
3. `{subject} scholarship Indian students {year} "last date to apply"`
4. `{subject} residency open call {year} international artists`
5. `{subject} competition {year} India "no entry fee"`
6. `{subject} course stipend fully funded {year}`
7. `travel grant {subject} Indian applicants {year}`

`gaps`
1. `"is there an app" {subject}`
2. `"I wish there was" {subject}`
3. `"why is there no" {subject}`
4. `"is there a tool" {problem}`
5. `"alternative to {product}" {problem}`
6. `"feature request" {product}`
7. `{product} complaint India`

`events`
1. `{subject} meetup Mumbai {month} {year}`
2. `{subject} workshop Mumbai this weekend`
3. `{subject} online event free {month} {year}`
4. `{subject} conference India {year} "call for proposals"`
5. `{subject} community Mumbai join`
6. `{subject} hackathon {year} online India`
7. `{subject} open mic OR reading circle Mumbai`

| Kind | Marks a real one (+1 each) | Marks junk or scam |
|---|---|---|
| work | named organiser, stated pay with period, apply link on organiser's domain, deadline, "rate", "per word" | "earn from home", "registration fee", "security deposit", "training fee", "pay to apply", "daily payout", "typing/data entry" with high daily pay, contact only on WhatsApp/Telegram, gmail/yahoo apply address with a fee |
| funding | "eligibility", "selection", "stipend", "jury", official domain (.ac.in, .gov.in, .nic.in, .org of the funder), "no application fee" | "guaranteed", "processing fee", "publication fee", "pay to publish", "nomination fee" for an award, deadline always "ongoing" on a list site, aggregator "Join our Telegram" blocks |
| gaps | several different people, workaround described, "I'd pay", open for months, high votes | promo of the poster's own product ("I built", "check out my"), affiliate "best X in {year}" lists, support requests for a bug |
| events | date, venue or join link, organiser, RSVP count | "free webinar" that sells a course, "certificate fee", no organiser, same event repeated for many cities |

Rules: a fee is a warning, not proof (Unstop competitions show "Entry Fee: ₹200"). Do not treat the words WhatsApp/Telegram alone as junk: they are share buttons and official groups on real pages; count them only next to "contact/apply/send". "No payment, security deposit, training fee" also appears on a real listing: check for a negation ("no", "never") within 30 characters before a junk word.

## 4. Reading facts without AI

Run on visible text: remove `script`/`style`, strip tags, decode HTML entities, collapse spaces. Case-insensitive. All patterns below were run on 2026 pages fetched today (≈150 documents); the listed examples each match.
`DATE` = `(?:\d{1,2}(?:st|nd|rd|th)?[\s\-]+(?:Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|June?|July?|Aug(?:ust)?|Sep(?:t(?:ember)?)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?)\.?,?[\s\-']*(?:20)?\d{2}|(?:Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|June?|July?|Aug(?:ust)?|Sep(?:t(?:ember)?)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?)\.?\s+\d{1,2}(?:st|nd|rd|th)?,?\s*'?(?:20)?\d{2}|\d{1,2}[/.\-]\d{1,2}[/.\-]20\d{2}|20\d{2}-\d{2}-\d{2})`
(covers "31st January, 2027", "7 Jan' 27", "Dec 22, 2026", "23/12/2026", ISO). Read numeric dates as day/month (India, UK); for US sources as month/day. No year: take the next future occurrence and flag it.

**Deadline (group 1 = date)** — examples: `LAST DATE TO APPLY – 31ST OCT 2026` · `Applications close: Dec 22, 2026` · `APPLY BY 20 Jan' 27`
```
\b(?:last\s+date(?:\s+(?:to\s+apply|for\s+[a-z ]{0,40}?))?|deadline|closing\s+date|apply\s+(?:by|before)|applications?\s+(?:will\s+)?(?:close[sd]?|due)(?:\s+on)?|submit\s+by)\s*[:\-–—]?\s*(?:is\s+)?(DATE)
```
**Pay (`cur`, `lo`, `mul`, `hi`, `per`)** — examples: `INR 15,000 per month` · `₹ 7,000 - 10,000 /month` · `INR 3,00,000/- for a period of one year`
```
(?<![A-Za-z])(?P<cur>₹|INR|Rs\.?|US\$|USD|\$|€|EUR|£|GBP)\s?(?P<lo>\d[\d,]*(?:\.\d+)?)\s?(?P<mul>lakhs?|lacs?|L\b|crores?|cr\b|k\b)?(?:/-)?(?:\s?(?:-|–|to)\s?(?:₹|INR|Rs\.?|\$|€|£)?\s?(?P<hi>\d[\d,]*(?:\.\d+)?)\s?(?:lakhs?|lacs?|L\b|k\b)?)?(?:\s*(?:/|per\s+|a\s+|for\s+a\s+period\s+of\s+(?:one\s+)?)(?P<per>hour|hr|day|week|month|annum|year|yr|word|article|piece|project))?
```
**Age limits** — examples: `born on or after 1st January 1996` · `aged between 18 and 35 years` · `at least 18 years old`
```
\b(?:born\s+on\s+or\s+after\s+(?P<born>\d{1,2}(?:st|nd|rd|th)?\s+\w+,?\s+\d{4}|\w+\s+\d{1,2},?\s+\d{4})|aged?\s+(?:between\s+)?(?P<lo>\d{2})\s*(?:and|to|-|–)\s*(?P<hi>\d{2})|(?:under|below|not\s+(?:more|older)\s+than|maximum\s+age(?:\s+of)?)\s+(?P<max>\d{2})\s+years|(?:at\s+least|minimum(?:\s+age)?(?:\s+of)?|over)\s+(?P<min>\d{2})\s+years\s+(?:old|of\s+age)|(?P<plus>\d{2})\+\s*years\s+of\s+age|aged\s+(?P<a>\d{2})\s+and\s+(?:above|over))
```
**Nationality / residency** — examples: `open to candidates residing anywhere in India` · `residents of the United States only` · `must be based in an APJ / APAC timezone`
```
\b(?:(?:open\s+to|only\s+for)\s+(?:all\s+)?(?:Indian\s+(?:citizens|nationals|residents)|(?:\w+\s+){0,3}(?:worldwide|from\s+all\s+(?:nations|countries)))|Indian\s+(?:citizens?|nationals?)|(?:citizens?|nationals?|residents?)\s+of\s+(?:the\s+)?[A-Z][\w\-/]+|residing\s+(?:anywhere\s+)?in\s+\w+|must\s+be\s+(?:based|located|residing)\s+in\s+[^.;\n]{2,40}|(?:US|USA|U\.S\.|UK|EU)[\s\-]+(?:only|based\s+only)|(?:anywhere|worldwide)\s+(?:in\s+the\s+world|applicants))
```
**Degree** — examples: `Bachelor's Degree` · `Master’s or PhD degree` · `PhD degree holders`
```
\b(?:Bachelor(?:'|’)?s?|Master(?:'|’)?s|Ph\.?D|B\.?Tech|M\.?Tech|MBA|MBBS|graduat(?:e|ion)|diploma|12th\s+pass)\b(?:\s+(?:or\s+Ph\.?D\s+)?degree)?
```
**Experience (`lo`, `hi`)** — examples: `At least 3 years of professional experience` · `1-2 Yrs of experience` · `5+ years of software development experience`
```
\b(?:(?:minimum|at\s+least)\s+(?:of\s+)?)?(?P<lo>\d{1,2})\s*(?:\+|(?:-|–|to)\s*(?P<hi>\d{1,2}))?\s*(?:years?|yrs?)(?:\s+of)?(?:\s+[\w\-]+){0,3}?\s+experience\b
```
**No fee** — examples: `Application Fee: No Fee` · `There is no registration fee` · `charge no submission fees`
```
\b(?:no\s+(?:application|entry|submission|reading|registration)\s+fees?|(?:application|entry|submission|registration)\s+fee\s*:?\s*(?:no\s+fee|nil|free|none)|free\s+to\s+(?:apply|enter|submit))\b
```
**Fee amount (`amt`)** — examples: `Application Fee 400 US Dollar` · `Entry Fee: ₹200` · `Registration Fee: ₹700`
```
\b(?:application|entry|submission|reading|registration)\s+fee\s*(?:of|is|:)?\s*(?P<amt>(?:₹|INR|Rs\.?|\$|US\$|€|£)\s?\d[\d,]*|\d[\d,]*\s*(?:US\s+Dollar|USD|INR|EUR))
```
**Closed** — examples: `Applications Closed for 2027` · `Chevening: "Applications are closed"` · `the deadline has passed`
```
\b(?:applications?\s+(?:are\s+|is\s+|now\s+)*closed|(?:registrations?|submissions?|entries)\s+(?:are\s+|is\s+|have\s+)?closed|no\s+longer\s+(?:accepting|available)|(?:position|role)\s+has\s+been\s+filled|deadline\s+has\s+passed|this\s+(?:job|internship|call|opportunity)\s+(?:has\s+expired|is\s+closed))\b
```

Extra rules:
- Deadline: take the match nearest a deadline word; if several, the earliest future one; all past → closed. Without a keyword a bare date is never a deadline.
- Pay: `\$|Rs` needs the leading `(?<![A-Za-z])`, otherwise "followers. 5" reads as rupees. Accept only with a period, or within 80 characters of stipend/salary/pay/fee/prize/grant/award/rate; adverts ("₹599 Custom job alerts") otherwise match. `lakh`/`L` ×100,000, `crore`/`cr` ×10,000,000, `k` ×1,000; `3,00,000` is Indian grouping (strip all commas). Keep cash prize and prize pool separate from salary.
- Age: `born on or after D` → must be born on or after D. Compare with the user's own birth date stored on the phone.
- Nationality: fail only on an explicit exclusion (`US only`, `residents of X only`, `must be based in {not India}`); anything unclear = "check".
- Fee: `fee_none` wins over `fee_amt`; "Application Fee 0 US Dollar" = none.

## 5. Is it still open?

Apply in this order; stop at the first that decides.

| Signal | Result |
|---|---|
| HTTP 404 or 410 | closed (seen 404: Greenhouse, Lever, Internshala, Luma, IndiaBioscience) |
| Soft 404: Unstop returns 200 with `data.status_code: 404`; Remote OK returns 200 for a bad job URL | check body; for Remote OK require the id to still be in the API or the title on the page |
| JSON-LD `JobPosting.validThrough` < now | closed (Internshala: `2027-01-07 23:59:59`, no time zone: treat as IST) |
| Source expiry field past: `end_regn_dt`, `expiryDate`, `expires_at`, `closeDate`, `untilDate` | closed |
| `regn_open: 0`, `oppStatus` not posted, `open_state` not open, Freelancer `status` not active | closed |
| `eventStatus` contains `Cancelled` or `Postponed`; event `endDate`/`startDate` past; Luma `registration_availability: sold-out` | closed / full |
| `closed` regex (section 4) in main text | closed. Ignore hits inside lists of other items; "the deadline has passed for international j[ournalists]" may apply to one group only → "check" |
| Parsed deadline < today | closed |
| Redirect to home or listing page | probably closed → "check" (rule not tested) |
| Still listed in a fresh feed, future deadline | open |
| No date at all and older than 45 days | "stale, check" (threshold is a proposal) |

Recheck: daily for items due within 7 days, weekly otherwise, and always before showing a reminder (proposal).

## 6. Gaps: finding complaints

Phrase regex (match on one sentence):
`\b(i wish (there (was|were)|i could)|is there (an?|any) (app|tool|site|way|software)|why (is|are) there no|why can'?t (i|you)|someone should (build|make)|i'?d (gladly |happily )?pay for|(looking for|need) an? (app|tool) (that|to|which)|there'?s no (good )?way to|please add|feature request|frustrat\w+|so annoying|still (no|not possible))\b`

Real hits seen today (HN, last 30 days): "I wish there was a way to add my votes…" (44 comments use "i wish there was"), "why is there no BASIC interpreter" (8), "I'd pay for a service like that" (1). "is there an app that" and "is there a tool that" had 0 hits in 30 days on HN: they are common on Q&A sites, not in comments.
HN call: `https://hn.algolia.com/api/v1/search_by_date?tags=comment&advancedSyntax=true&query=%22{phrase}%22&numericFilters=created_at_i>{epoch}` (encode `>` as `%3E`). Without quotes and `advancedSyntax=true` it matches loose words.

| Source | Gap signal |
|---|---|
| Stack Exchange `softwarerecs` | `is_answered=false`, high `view_count`/`score`, old `creation_date`. Low volume (newest unanswered-by-votes item is January 2026) |
| GitHub `search/issues` | `reactions.+1`, open, age. Top hit today: a Linux desktop request with 3,154 thumbs-up |
| Discourse forums (`/c/{slug}/{id}.rss`, `/l/top.json`) | `like_count`, `posts_count`, not closed |
| WordPress.org `…/plugin/{slug}/reviews/?filter=1` | one-star reviews of one product; repeated nouns |
| Consumer Complaints India RSS | company + problem; service failures far more than software gaps, so filter by subject words |
| HN, Lobsters | phrase regex on text |
| Product Hunt feed | to check whether something already exists |
| Play/App Store reviews, Reddit, YouTube comments | not available free and keyless (see failed table) |

Real gap or one person's annoyance (thresholds are proposals, not tested):
- Group by (product or topic) + 2 to 3 key nouns (drop stopwords, stem).
- Score: distinct authors ×3 (cap 10) + distinct sites ×4 + distinct months ×2 + 3 if "pay" language + 2 if a workaround is described + `log2(1 + votes + comments)`.
- "Candidate" needs: ≥3 distinct authors, and (≥2 sites or ≥2 months apart). "Strong": ≥5 authors, ≥2 sites, ≥3 months; or one request with ≥100 thumbs-up, or an unanswered question with ≥1,000 views.
- Demote: accepted answer exists, status closed/completed, maintainer reply "added in", a matching Product Hunt item or app (`https://itunes.apple.com/search?term={words}&country=in&entity=software`, 200) → show "exists already: {name}", let the person judge.
- Store author ids only as salted hashes; they are used only to count distinct people.

## Exchange rates to rupees (no key)

Primary: `GET https://open.er-api.com/v6/latest/USD` → 200. Trimmed real response:
```json
{"result":"success","provider":"https://www.exchangerate-api.com","terms_of_use":"https://www.exchangerate-api.com/terms",
 "time_last_update_utc":"Tue, 22 Dec 2026 00:02:31 +0000","time_next_update_utc":"Wed, 23 Dec 2026 00:26:21 +0000",
 "base_code":"USD","rates":{"USD":1,"AED":3.6725,"EUR":0.934632,"GBP":0.782516,"INR":92.496665}}
```
`rupees = amount / rates[CUR] * rates["INR"]`. One call a day. Attribution is expected on the free tier (link `documentation` in the response): exact wording UNVERIFIED.

Fallback: `GET https://cdn.jsdelivr.net/npm/@fawazahmed0/currency-api@latest/v1/currencies/inr.min.json` or `https://latest.currency-api.pages.dev/v1/currencies/inr.min.json` → 200 (both files), `{"date":"2026-12-22","inr":{"usd":0.010809445,…}}`; keys are lower case, `rupees = amount / inr[cur]`. (jsDelivr `usd.min.json` also 200, `usd.inr` = 92.5117.)
Third option: `https://api.frankfurter.dev/v1/latest?base=USD&symbols=INR` → 200 `{"amount":1.0,"base":"USD","date":"2026-12-22","rates":{"INR":92.8}}` (fewer currencies; central-bank rates, 0.3% from the others today).
If all fail: keep the last stored rate and show its date.

## Sources
- Every URL in `sources-opportunities.json` (called today), plus:
- https://remotive.com/api-documentation (link from the API notice) · https://jobi.cy/apidocs (link from the response, not opened)
- https://api.github.com/rate_limit · https://www.exchangerate-api.com/docs/free (link from the response, not opened)
- https://github.com/fawazahmed0/exchange-api (project behind the fallback, not opened) · https://api.frankfurter.dev
- Detail pages read for the patterns: inlaksfoundation.org, birac.nic.in, internshala.com, artistcommunities.org, curatorspace.com, chevening.org, indiabioscience.org, opportunitiescircle.com, opportunitiesforafricans.com, freedomwithwriting.com

## Not settled
- Terms of use of Unstop, Internshala, Eventbrite, Meetup, AllEvents, Google News RSS and the other scraped pages were not read; only robots.txt for some. A personal, low-rate reader is assumed.
- Tests ran from a PC, not from a phone on an Indian mobile network; some sites may block or behave differently.
- No good keyless source found for: Mumbai arts/writing opportunities (Khoj 403), India government scholarships (TLS failure), app store reviews.
- WeMakeScholars, Inlaks, BIRAC and ICMR listings include closed or old calls; counts are links, not open calls.
- Precision and recall of the patterns and junk words were not measured; gap thresholds and staleness limits are proposals.
- AllEvents and Eventbrite lists are mostly nightlife and commercial events: they need a subject filter.
