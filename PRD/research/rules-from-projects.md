# Rules instead of AI: what public projects actually do

Read on 22 December 2026 from source (shallow clones). Nothing was run. "Proposed" marks a recipe or constant that comes from no project and is untested.

## Projects

| Project | Licence | Last commit | Code use |
|---|---|---|---|
| LearnPrompt/ai-news-radar | MIT | 2026-12-22 | reusable |
| koala73/worldmonitor | AGPL-3.0 | 2026-12-22 | ideas only |
| miniflux/v2 | Apache-2.0 | 2026-12-21 | reusable |
| samuelclay/NewsBlur | MIT | 2026-12-21 | reusable |
| sansan0/TrendRadar | GPL-3.0 | 2026-12-18 | ideas only |
| Thysrael/Horizon | MIT | 2026-12-19 | reusable |
| karpathy/arxiv-sanity-lite | MIT | 2022-02-13 | reusable |
| mvanhorn/last30days-skill | MIT | 2026-12-21 | reusable |
| taranis-ai/taranis-ai | EUPL-1.2 | 2026-12-22 | ideas only |
| smicallef/spiderfoot | MIT | 2023-11-05 | reusable |
| career-ops-hq/career-ops | MIT | 2026-12-22 | reusable |
| MISP/misp-taxonomies | CC0 or BSD (dual) | not checked | reusable |

"Ideas only" is a caution: write the Kotlin from the description, copy no code.

## 1. Same story from several sources

### Link cleaning

| Project (file) | Removed |
|---|---|
| Miniflux (`internal/reader/urlcleaner/urlcleaner.go`) | prefixes `utm_`, `mtm_`; `fbclid _openstat fb_action_ids fb_action_types fb_ref fb_source fb_comment_id hmb_campaign hmb_medium hmb_source itm_campaign itm_medium itm_source gclid dclid gbraid wbraid gclsrc campaign_id campaign_medium campaign_name campaign_source campaign_term campaign_content srsltid yclid ysclid twclid msclkid mc_cid mc_eid mc_tc wickedid hsa_cam _hsenc __hssc __hstc __hsfp _hsmi hsctatracking rb_clickid oly_anon_id oly_enc_id vero_id vero_conv mkt_tok sc_cid _bhlid _branch_match_id _branch_referrer __readwiselocation`(1); `ref` only when its value is the feed's or site's host |
| Horizon (`src/processing/deduplication.py`) | `utm_*`, `_ga dclid fbclid gclid igshid li_fat_id mc_cid mc_eid msclkid ttclid twclid vero_id`; key = scheme, host, non-default port, path without trailing `/`, other query parts in order; fragment ignored |
| career-ops (`url-key.mjs`) | `utm_* gh_src fbclid gclid mc_cid mc_eid igshid _hsenc _hsmi trk trackingid msclkid gbraid wbraid yclid ttclid twclid li_fat_id mkt_tok`; force https, lowercase host, sort query. Deliberately keeps `ref source src` |
| AI News Radar (`scripts/update_news.py`) | `utm_* ref spm fbclid gclid igshid mkt_tok mc_cid mc_eid _hsenc _hsmi`; for story identity keeps only `id`, `item`, `p` |
| TrendRadar (`trendradar/utils/url.py`) | `utm_*`(5), `ref referrer source channel _t timestamp _ random share_token share_id share_from` |

(1) Miniflux lowercases the incoming name before the lookup, so its mixed-case `__readwiseLocation` entry never matches.

Faults: AI News Radar's story URL drops `v=`, so two different YouTube videos from different sites become the same URL and merge. TrendRadar removes `source` and `channel`, which some sites use to identify the page.

### Title similarity, window, blockers

| Project | Measure and threshold | Window | Blocks a merge |
|---|---|---|---|
| AI News Radar `merge_story_items` | tokens `[a-z0-9]+` and CJK runs, minus 18 stopwords. `seq` = Python SequenceMatcher ratio; score = `max(seq, 0.6*seq + 0.4*jaccard)` >= 0.86. Only titles with >=4 tokens and >=18 chars | 6 h | both name a vendor and the sets are disjoint; both name a model+version and disjoint |
| AI News Radar, same-site near-duplicate | jaccard >= 0.5 and score >= 0.90 (last 60 kept) | 6 h | same |
| AI News Radar overlap audit (`evaluate_source_overlap.py`) | >=0.88 duplicate; 0.62–0.88 "possible" if they share an entity and are <=2 days apart | 2 days | |
| WorldMonitor `news-clustering-core.js` | token Jaccard >= 0.5; or, different publishers, Jaccard >= 1/3 and >=4 shared non-generic non-numeric terms | none seen | |
| WorldMonitor `story-identity.js` / `story-dedupe.js` | cosine of 512-dim hashed vector (weights token 2.0, bigram 1.5, char-gram 1.0; entity x3, number x2) >= 0.604; top-strip also merges on >=4 shared terms making >=50% of the shorter title | | |
| last30days `dedupe.py`, `cluster.py` | `max(char-trigram Jaccard, token Jaccard)`; duplicate >=0.7 (within one source, over title+body+author); cluster >=0.48 (0.42 for breaking news); second pass merges small clusters with >=2 shared entities and overlap >=0.45, max size 3 | search range | |
| career-ops `role-matcher.mjs` (job titles) | token Jaccard >= 0.6 plus a non-generic shared word | 90 days | different seniority; a unique content word on each side; superset title with an extra specialty word; different short acronyms |
| career-ops `fingerprint-core.mjs` (bodies) | 64-bit SimHash over 3-word shingles, similarity >=0.92 (<=5 bits); text >=200 chars | 90 days | same-company check |

Faults in AI News Radar: vendor aliases are substring matches (`meta` hits "metadata"); `deepseek[-\s]?[a-z0-9.]+` captures the next word ("deepseek raises" vs "deepseek announces" blocks a true merge); plain numbers and money amounts never block; only 8 vendors.

**Recommended (Kotlin).**
1. Clean: Miniflux list + `igshid li_fat_id ttclid _ga spm`; lowercase names before matching; drop fragment; sort remaining query; keep every other parameter.
2. Same cleaned URL = same story (skip when the URL is a feed or home page).
3. Else, within 48 h (proposed; 6 h suits hourly crawling and a phone may not run for hours): tokens of title without the trailing " - Publisher" credit; merge if Jaccard >= 0.5, or (different publisher and Jaccard >= 0.33 and >=4 shared non-generic words). Compute only for pairs that share a token (inverted index).
4. Block (number rule proposed): both titles contain numbers, money, percentages or version strings and the sets are disjoint after normalising units; or both contain known names (user's entity list, whole-word match) and the sets are disjoint.

## 2. Ranking items for a digest

| Project (file) | Formula |
|---|---|
| AI News Radar `calculate_item_importance` | `0.30 editorial + 0.22 source tier + 0.20 topic relevance + 0.18 recency + 0.10 heat`. Recency `0.5^(ageHours/48)`; heat `min(1,(copies-1)/4)`; tiers official 1.0, vertical 0.78, builders 0.62, media 0.58, community 0.54, user OPML 0.50, self-media 0.48, discussion 0.32, other 0.25. Brief entry only if >=2 sources or score >=0.72; max 20; empty brief allowed |
| WorldMonitor `list-feed-digest.ts` | `0.55 severity + 0.20 tier + 0.15 corroboration + 0.10 recency`, 0–100. Severity 100/75/50/25/0 (keyword classifier); tier 1–4 = 100/75/50/25; corroboration `min(publishers,5)*20`; recency linear to 0 at 24 h; plus small keyword and entity boosts (4 per source, max 5) |
| TrendRadar `calculate_news_weight` | `0.6 rank + 0.3 frequency + 0.1 hotness`; rank = mean(11-min(rank,10))*10; frequency = `min(times seen,10)*10`; hotness = share of sightings at rank <=5, x100 |
| last30days `rerank.py`, `fusion.py` | with AI: `0.60 rerank + 0.20 RRF + 0.10 freshness + 0.05 source quality`; without: `0.7 local relevance + 0.1 source quality`. RRF `weight/(60+rank)` |
| Horizon | score comes from an AI model; rules only threshold and apply quotas |

Faults: AI News Radar's "editorial" term is an external AI score or a relevance fallback, so without it relevance counts twice. TrendRadar needs a ranked hot list; RSS has none. WorldMonitor's severity keywords are built for conflict news.

**Recommended** (proposed blend), all terms 0–1:
`score = 0.35 relevance + 0.20 learned preference + 0.15 source grade + 0.15 corroboration + 0.15 recency`
relevance = job 8; corroboration = `min(independent publishers-1, 4)/4`; recency = `0.5^(ageH/48)`; learned preference = 0.5 until job 6 has enough data. Store the five parts with each item so the app can say why. Gate: >=2 publishers or score >= a threshold tuned on the labelled set (start 0.6).

## 3. Feed check interval, caching, errors

**Miniflux** (`internal/model/feed.go`, `reader/handler/handler.go`, `reader/fetcher/response_handler.go`, `storage/feed.go`, `config/options.go`)
- Default scheduler `round_robin`: 60 min (max 24 h). Option `entry_frequency`: `interval = 7 days / (weeklyCount * factor 1)`, clamped 5 min–24 h; weeklyCount = 0 gives 24 h. weeklyCount = `ceil(1 week / average gap between entries published in the last week)`, so one or zero entries counts as 0.
- `interval = max(interval, refreshDelay)`, refreshDelay = max(feed TTL, `Cache-Control: max-age`, `Expires`); then capped again at the maximum.
- Sends stored ETag and Last-Modified. Not modified if 304, or ETag equal, or (no ETag) Last-Modified equal. `Expires: 0` = ignore validators. On 304 it still stores a new Last-Modified.
- 429: `Retry-After` (seconds or HTTP date) used as refreshDelay.
- Errors increment a counter; success resets it; at 3 (`POLLING_PARSING_ERROR_LIMIT`) the scheduler stops picking the feed. Cloudflare challenge detected by 403 + `cf-mitigated: challenge` + HTML.
- Faults: Retry-After longer than 24 h is cut to 24 h; three failures (easy on a phone with bad signal) disable a feed until someone resets it; no jitter.

**NewsBlur** (`apps/rss_feeds/models.py`, `get_next_scheduled_update`, `set_next_scheduled_update`), minutes; `spd` = stories last month / 30; one-reader column:
- spd >= 1: 45. 0 < spd < 1: `360 - spd*360`. spd = 0: 720, times months since last story (if >1).
- One-reader cap 4 h (no-reader cap 48 h).
- 429: at least 60 min. Other errors: `interval * errorCount`, cap 7 days.
- Jitter: adds `random(0..interval)/4` (0..interval when interval <=5).
- Fault: `360 - spd*360` approaches 0 as spd nears 1.

**Recommended** for a phone (values proposed): interval = `7 days / max(weeklyCount,1) / 2`, clamped 60 min–24 h; weeklyCount 0 → 24 h, and after 90 silent days → 7 days; never below max-age/TTL (cap at 24 h); Retry-After honoured in full up to 7 days; errors `interval * 2^min(n,5)`, cap 7 days, never auto-disable, show "broken" after 7 failing days; no error counted when the phone is offline; jitter +0–25%. Send ETag/If-Modified-Since, accept gzip. 410 → mark dead. WorkManager runs periodic work at >=15 min and may delay it: treat `nextCheckAt` as "due", not a timer.

## 4. Big news / spike detection

**WorldMonitor** (`shared/keyword-spike-core.js`, `src/services/trending-keywords.ts`): unit = term (tokens, plus CVE/APT/FIN ids and 17 leader names). Window 2 h; baseline = count in last 7 days / 7, refreshed hourly. Spike if `count >= 5` and `count > 3 * baseline` (baseline 0: count >= 5); >=2 distinct publisher families (`publisher-families.js`); per-term cooldown 30 min; blocked-terms list; max 10,000 terms; max 5 auto summaries an hour.
Fault: the baseline is a per-**day** average compared with a **2-hour** count, so a term must hit 3 days' rate in 2 hours; the week includes the current window. A cooldown shorter than the window can re-alert on the same items.
Other forms: AI News Radar calls "multi-source" at >=3 copies; last30days needs no baseline.

**Recommended:** run on story clusters, not words. Big = a cluster with >=3 independent publishers (syndicated copies count once) within 24 h, one alert per cluster ever. Topic surge (proposed): items in last 24 h >= 5, >= 3 × the mean 24 h count of the previous 14 days (excluding today), >=2 publishers, cooldown 24 h; off until 7 days of history.

## 5. Judging a source

- **MISP admiralty scale** (`admiralty-scale/machinetag.json`): two separate, exclusive fields. Source reliability A completely (100), B usually (75), C fairly (50), D not usually (25), E unreliable (0), F cannot be judged (50), G deliberately deceptive (0). Information credibility 1 confirmed by other sources (100), 2 probably true (75), 3 possibly true (50), 4 doubtful (25), 5 improbable (0), 6 cannot be judged (50). Fault: F=50 ranks an unknown source above D.
- **WorldMonitor** (`scripts/shared/source-tiers.json`, `shared/source-provenance.ts`): tier 1 wire and official bodies, 2 major outlets, 3 specialist/regional/think tank, 4 aggregators and blogs; unlisted = 4 (counts 161/749/228/68). Separate type (`wire gov intel mainstream market tech other unknown`), and propaganda risk `low medium high unknown` plus `stateAffiliated: <country>`; unreviewed is shown as unknown, never as independent. Public broadcasters with an editorial charter keep the badge but are grouped apart. An uncorroborated item from an opt-in local feed is ranked no higher than tier 3 and capped at score 81. Fault: hand-maintained list.
- **AI News Radar** (`evaluate_source_overlap.py`, `audit_source_quality.py`): admission of a new source: <5 sample items → watchlist; duplicate rate >=0.65 reject; >=0.35 watchlist; else accept. Pruning: >=5000 items, keep <5%, selected <0.1% → delete; >=1000 and (keep <30% or selected <1%) → demote.
- **last30days** (`signals.py`): fixed quality 0.5–0.9 by platform, default 0.6.
- No project read raises a source's grade automatically.

**Recommended:** per source: `grade` A–F (shipped list; user override), `type`, `stateAffiliated` (country or null), `sponsored` (bool), `firstParty` (entity it speaks for). Per claim/story, separately: credibility 1–6, computed: >=2 independent publishers = 1; one A/B source = 2; one C/F = 3; contradicted = 4–5. Numeric for ranking: A 1.0, B 0.8, C 0.6, F 0.4, D 0.3, E/G 0. New source = F, on probation: apply the 5-item / 0.35 / 0.65 overlap test; suggest C (user confirms) after 30 days with >=20 items and no user "junk" mark (proposed). State-run: show badge, do not count two outlets of one state as independent. Sponsored: detect "sponsored", "partner content", "advertorial", "presented by" and label; never counts as corroboration.

## 6. Learning from use

**NewsBlur** (`apps/analyzer/models.py` `compute_story_score`, mirrored in `apps/reader/models.py`): explicit like (+1), dislike (-1), hide (-2) on title phrase, author, tag, text, URL, regex, publisher. Order: any -2 → hidden; else any +1 → focus; else any -1 → hidden; else publisher's own score. Title phrases must start at a word boundary. No weights, no decay, one click is enough. Fault: one broad like overrides many dislikes.

**arxiv-sanity-lite** (`compute.py`, `serve.py`, `send_emails.py`): TF-IDF over title+abstract+authors: 1–2 grams, English stopwords, `min_df=5`, `max_df=0.1`, 20,000 features, sublinear tf, smooth idf, L2 norm. A tag is a set of items. Rank: LinearSVC, `class_weight='balanced'`, `C=0.01`; positives = items with the tag, **negatives = everything else**; sort by decision value x100; show top 40 and bottom 20 words as explanation. Daily mail drops already-tagged and old items. Works from 1 positive. Faults: unlabelled items are treated as negatives; retrains per request.

**career-ops** (`analyze-patterns.mjs`), minimum data before advice: 5 applications, 8 per channel, 20 per role family with >=2x lift, 3 positive outcomes before a threshold.

**Recommended:** (1) NewsBlur explicit rules first, but hide > dislike > like when the dislike is more specific (proposed); they act at once. (2) Implicit model: per topic and project, a centroid of TF-IDF vectors (Rocchio, or L2 logistic regression once >=50 labels; both proposed). Weights (proposed): saved/used in note or post +3, opened and read >=30 s +1, shared +2, "less like this" -3, shown and skipped 0. Half-life 90 days. Model affects ranking only after 20 positive events; before that, preference = 0.5. Never let an implicit signal hide an item.

## 7. Shortening text without AI

No project read has extractive summarisation (search for textrank/lexrank/extractive/sumy found none). What exists:
- last30days `snippet.py`: cut at the last sentence end in the last 40% of a 400-char limit, else last space; best passage = 110-word windows with 30 overlap, the one with highest query relevance.
- Taranis, Horizon, NewsBlur use an AI model for summaries.

**Recommended (proposed, extractive, whole sentences only):**
1. Sentences with `java.text.BreakIterator` / ICU.
2. Score = `0.35 position (1/(1+i)) + 0.25 title-word overlap + 0.20 mean TF-IDF + 0.10 has number/date/money + 0.10 has known name`.
3. Penalise: starts with he/she/it/this/that/they (needs the previous sentence: take both or neither); <8 or >45 words; boilerplate (subscribe, cookie, read more).
4. Pick up to 3 by MMR (lambda 0.75, as last30days), output in original order.
5. Never cut inside a sentence, so numbers, dates, names, "not" and "may" stay as written. Show as quotes, linked to the source.

## 8. Filing under a topic or project

- **TrendRadar** (`core/frequency.py`): a block per group; plain words = OR; `+word` all required; `!word` excludes; `@N` max items; `/regex/`; `word => label`; `[GLOBAL_FILTER]` wins over all. Title only, case-insensitive substring. Faults: substring ("AI" hits "rain"); a `!word` in any group blocks the item for all groups; first matching group wins.
- **Taranis** `wordlist_bot.py`: Aho-Corasick shortlist, then `\bterm\b`. Fault: `\b` fails for "C++", ".NET". `grouping_bot.py` groups by regex `CVE-\d{4}-\d{4,7}`.
- **last30days** `relevance.py`: `0.55*coverage^1.35 + 0.25*informative coverage + 0.20*precision` (precision = overlap/min(text tokens, query tokens+4)), +0.12 exact multi-word phrase (+0.16 single); text matching only generic words is capped.
- **AI News Radar** `ai_relevance.py`: keyword lists + per-source prior (0.15–0.45), threshold 0.65; host only, never full URL, is matched (URL paths produced false hits).
- **career-ops** `prescore.mjs`: title .35, requirements .35, domain .10, comp .20; unknown = 4/5; gate 3.0.

No project read uses BM25.

**Recommended:** per topic/project: `any`, `all`, `not` (scoped to that topic), phrases, aliases. Whole-word matching with `(?<![\p{L}\p{N}])term(?![\p{L}\p{N}])`; 2–3 letter terms case-sensitive. Match title+summary. Then BM25 (k1 1.2, b 0.75, standard defaults) or cosine against the topic's description + its filed items. Decision (proposed thresholds, tune): rule hit and similarity >=0.15 → file; rule hit only or similarity >=0.30 → "suggested"; else unfiled. Allow several topics. Show the matched word.

## 9. Stopping one topic or source taking over

| Project | Rule |
|---|---|
| AI News Radar `select_diverse_stories` | greedy; effective score = `score - 0.03 * already picked from that source`; skip near-duplicates of picked (>=0.86) |
| Horizon `processing/filtering.py` | named groups of categories with a `limit`, a default group limit, overall `max_items`; taken in score order |
| last30days `fusion.py`, `cluster.py` | max 3 per author (8 first-party); min 2 per source if that source is relevant; MMR `0.75*score - 0.25*max similarity*100` |
| TrendRadar | `@N` / `max_news_per_keyword` (0 = off) |
| WorldMonitor | max 20 per category; `source-cap.ts` shares source slots round-robin so every category keeps one |

Fault: 0.03 is weak when scores differ by more; hard quotas drop big news in one topic.

**Recommended:** greedy pick with `score - 0.05*sameSource - 0.08*sameTopic` (proposed), hard caps 3 per source, 30% of the digest per topic (min 2), one slot reserved for each active project with an item above the gate. A story with >=3 publishers ignores the topic cap.

## 10. Linking related items (SpiderFoot)

Format (`correlations/README.md`, YAML): `id`, `version`, `meta{name, description, risk INFO|LOW|MEDIUM|HIGH}`; `collections[] → collect[] → {method: exact|regex, field: type|module|data, value}` (first selects, rest refine; `not ` prefix negates; `source.`, `child.`, `entity.` prefixes reach related records); optional `aggregation.field`; optional `analysis[]` with `threshold{field, minimum, maximum, count_unique_only}`, `outlier{maximum_percent, noisy_percent=10}`, `first_collection_only{field}`, `match_all_to_first_collection{match_method: contains|exact|subnet}`; `headline` with `{field}`. 37 rule files.

Three examples:
1. `multiple_malicious`: collect types `MALICIOUS_*`/`BLACKLIST_*` (not COHOST/AFFILIATE) → group by `source.data` → threshold minimum 2.
2. `outlier_country`: collect `COUNTRY_NAME` → group by `data` → outlier maximum_percent 10.
3. `email_only_from_pasteleak_site`: two collections (from leak site; from elsewhere) → group by `data` → `first_collection_only`.

Fault: exact/regex only, no time condition, no fuzzy match; runs after a scan, not continuously.

**Recommended:** same shape as Kotlin data classes over SQLite, four operators (threshold distinct, outlier, first-only, shared-with-first), plus `withinDays`. Starter rules (proposed): entity named by >=2 independent publishers in 7 days; entity in a news item that also appears in a project's notes; opportunity mentioning a saved contact or organisation.

## 11. Main text of a web page on the phone

| Option | State (checked) |
|---|---|
| `net.dankito.readability4j:readability4j:1.0.8` | Kotlin port of Mozilla Readability, Apache-2.0; newest release 2021-10-26, 19 open issues; POM pins jsoup 1.11.2 |
| `com.chimbori.crux:crux:5.1.0` | Apache-2.0, but since v5.0 extracts metadata only, **not article text** (README) |
| `org.jsoup:jsoup:1.24.1` (2026-11-03) | parser to build on |
| Mozilla `Readability.js` | maintained reference; defaults: 5 top candidates, 500-char threshold |
| Miniflux `reader/readability/readability.go` | Apache-2.0, ~350 lines, easy to port |

Miniflux algorithm: remove script/style and elements whose class/id contains banner, comment, footer, sidebar, share etc. (unless also article/body/content/main); score each `section,h2-h6,p,td,pre,div` with >=25 chars: `1 + commas + 1 + min(len/100, 3)`, full to parent, half to grandparent; container base div +5, pre/td/blockquote +3, lists/form -3, headings -5; class/id weight ±25; multiply by `1 - link density`; take best; add siblings scoring >= `max(10, best/5)`, or `<p>` with >=80 chars and link density <0.25.

Weaknesses: fails on JavaScript-rendered pages, paywalls, listing pages, pages split into several containers; negative word "meta"/"com-" can delete real content.

**Recommended:** feed full text first; else Readability4J with jsoup forced to the current version (compatibility untested: run its output on 20 real pages), 5 MB body limit; if result <500 chars, use `og:description` and mark "open original". Keep it behind an interface so a Miniflux-style port can replace it.

## 12. Splitting a newsletter into items

No project read does this. Nearest: AI News Radar only finds the issue's public URL, scoring links (+100 "view online" text, +40 "read more"/"read the full issue", +15 beehiiv/substack host, -20 YouTube/LinkedIn, -100 unsubscribe-type), and keeps one item per URL, preferring real titles over "详情/原文链接" anchors.

**Recommended (proposed):**
1. jsoup; drop `script, style`, hidden preheaders, tracking pixels; unwrap layout tables into a flat list of blocks in reading order.
2. Boundaries, in order of preference: h1–h3; a block whose whole text is bold/large and <=120 chars; `<hr>` or a line of `---`, `***`, `===`; numbered or emoji-led lines.
3. Fallback: each paragraph/list item with an external link and >=80 chars of text is one item.
4. Item = title (heading or link text), text to next boundary, primary link = first non-social external link; resolve redirect tracking links with one HEAD request, then clean as job 1. Never follow unsubscribe or confirm links (rejecting them matters: following acts on the account).
5. Drop blocks matching unsubscribe, manage preferences, view in browser, share, follow us, ©; mark "sponsor/advertisement" blocks as sponsored.
6. If <2 items come out, keep the whole issue as one item.

## Summary

Test sets are labelled by the user once, from their own real items, and kept as unit-test fixtures. Targets are proposed.

| Job | Rules alone can | Clearly worse than AI | Measure with |
|---|---|---|---|
| 1 Same story | exact and near-copy titles, syndication | reworded or cross-language reports; same names, different event | 200 title pairs (same/different): precision >=0.95, then recall |
| 2 Ranking | recency, authority, corroboration, match | judging significance or novelty | 5 days x 50 items marked keep/skip: precision@20 |
| 3 Interval | all of it | nothing | replay 30 days of feed timestamps: fetches/day and median delay |
| 4 Spike | volume and publisher counts | telling a real event from a campaign or a common word | 30 days with marked big events: hits and false alarms per week |
| 5 Source | lists, badges, copy counting | judging an unknown source; finding contradictions | 50 sources graded by hand: exact and within-one-grade agreement |
| 6 Learning | explicit rules, topic centroids | knowing why something was liked | hold out last 20% of actions: precision@10 against recency-only |
| 7 Shortening | verbatim key sentences | merging facts, rephrasing, newsletters and opinion | 40 articles with 3 must-keep facts: share kept, broken-reference count |
| 8 Filing | named terms and aliases | implicit relevance, synonyms, ambiguity | 200 items labelled with topics: precision and recall per topic |
| 9 Diversity | all of it | same theme under different words | largest topic/source share per digest; keep-marked items lost |
| 10 Linking | shared exact names, counts | aliases, relations stated in prose | 50 expected links: recall; false links per 100 |
| 11 Extraction | most article pages | (AI not needed) script-rendered pages still fail | 40 pages with first and last sentence recorded: both present, no menus |
| 12 Newsletter | consistent templates | prose newsletters with inline links | 15 issues with hand-counted items: exact count, title+link accuracy |

## Sources

- https://github.com/LearnPrompt/ai-news-radar (`scripts/update_news.py`, `ai_relevance.py`, `evaluate_source_overlap.py`, `audit_source_quality.py`)
- https://github.com/koala73/worldmonitor (`shared/`, `scripts/shared/`, `server/worldmonitor/news/v1/list-feed-digest.ts`, `src/services/trending-keywords.ts`, `source-cap.ts`)
- https://github.com/miniflux/v2 (`internal/`)
- https://github.com/samuelclay/NewsBlur (`apps/analyzer/models.py`, `apps/rss_feeds/models.py`)
- https://github.com/sansan0/TrendRadar (`trendradar/core`, `utils/url.py`, `config/config.yaml`)
- https://github.com/Thysrael/Horizon (`src/processing`, `src/orchestrator.py`)
- https://github.com/karpathy/arxiv-sanity-lite
- https://github.com/mvanhorn/last30days-skill (`skills/last30days/scripts/lib`)
- https://github.com/taranis-ai/taranis-ai (`src/worker/worker/bots`)
- https://github.com/smicallef/spiderfoot/tree/master/correlations
- https://github.com/career-ops-hq/career-ops
- https://github.com/MISP/misp-taxonomies/tree/main/admiralty-scale
- https://github.com/dankito/Readability4J , https://github.com/chimbori/crux , https://github.com/mozilla/readability , https://repo1.maven.org/maven2/

## Not settled

- UNVERIFIED: no code was run; every fault above is from reading it.
- UNVERIFIED: large files were read by targeted search, so a rule elsewhere in a project may be missed (for example a clustering time window in WorldMonitor, or a summariser in a language not searched).
- UNVERIFIED: Readability4J with jsoup 1.24.1 on Android. From memory, not checked here: jsoup 1.11.2 has published security advisories.
- All "proposed" weights and thresholds need the labelled sets above.
- Hindi or other Indian-language titles: the tokenisers described are English/CJK; use Unicode `\p{L}` classes and test.
