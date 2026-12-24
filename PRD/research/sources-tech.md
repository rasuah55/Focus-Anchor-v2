# Sources: tech topics (checked 22 Dec 2026)

Machine list: `sources-tech.json` (126 entries, 14 topics; every URL returned HTTP 200 with parsed items on 22 Dec 2026 from one Windows PC on an Indian connection, **not from a phone**). `newest` is null where the feed has no item dates.
Dates inside URLs (GitHub `created:`/`pushed:`, OpenAlex `from_/to_publication_date`) are examples: the app must recompute them on each run. `checked`/`items`/`newest` are a snapshot.

## 1. Topic plans

Rhythm is for searches and AI reading; feeds in the JSON can be polled more often (conditional GET, §7).

| Topic | Rhythm | Search queries | Topic words | Off-topic words | Typical bias |
|---|---|---|---|---|---|
| `ai-efficiency` | every-2-days | "LLM quantization method 2026 benchmark"; "knowledge distillation small language model results"; "speculative decoding OR KV cache serving speedup"; "on-device LLM Android inference"; "mixture of experts pruning memory reduction"; "small model beats larger model evaluation" | quantization, quantisation, distillation, pruning, KV cache, speculative decoding, GGUF, int4, inference, throughput, latency, small language model, on-device, MoE | stock, funding round, image quantization, vector quantization art, signal processing | Speed-ups measured by the authors or the chip vendor, on favourable hardware |
| `ai-papers` | daily | "arXiv language model paper this week"; "new benchmark large language models paper"; "reasoning models training method arxiv"; "agent evaluation paper"; "interpretability findings new paper" | arXiv, preprint, benchmark, training, pretraining, reinforcement learning, reasoning, alignment, interpretability, evaluation, transformer | webinar, sponsored, course, hiring, press release | Preprints overclaim; popularity lists favour big labs |
| `ai-releases` | daily | "new model released today open weights"; "API price change LLM"; "model deprecation notice"; "coding agent new version release"; "open-weight model licence announcement" | release, launch, available, open weights, API, pricing, context window, deprecation, preview, changelog, SDK | rumour, leak, teaser, opinion, stock price | Makers report their best benchmarks |
| `ai-techniques` | weekly | "does [technique] actually work replication"; "negative results language model technique"; "ablation study shows no improvement"; "independent evaluation of new LLM method"; "technique adopted in production LLM" | technique, method, replication, ablation, baseline, reproduce, negative result, scaling, fine-tuning, RAG, agents, context engineering | top 10 tools, prompt pack, sponsored, course | Early claims rarely retested; write-ups favour what worked |
| `ai-discussions` | every-2-days | "people changing their mind about [model or method]"; "site:news.ycombinator.com LLM disappointed OR impressed"; "LocalLLaMA community consensus model"; "criticism of [release] developers say"; "why I stopped using AI coding agent" | experience, opinion, disappointed, switched, regression, hype, skeptical, worth it, vs, consensus, backlash | giveaway, meme, job post, referral | Loud early adopters; complaints travel further than satisfaction |
| `ai-economy-governance` | weekly | "AI impact on jobs new study data"; "India AI policy MeitY announcement"; "AI regulation passed OR in force 2026"; "AI compute investment capex economics"; "Economic Index AI usage report"; "AI antitrust OR copyright ruling" | regulation, act, policy, labour, productivity, employment, compute, capex, export control, copyright, antitrust, governance, safety institute | product review, how to, phone, gaming | Think tanks and AI firms have positions; US and EU over-covered |
| `ai-open-web` | weekly | "AI crawlers blocking publishers data 2026"; "AI licensing standard robots.txt RSL"; "website traffic decline AI answers study"; "RSS OR public API closed because of AI"; "IETF AI preferences vocabulary"; "court ruling AI training scraping" | crawler, scraping, robots.txt, licensing, pay per crawl, referral traffic, open web, standards, fair use, API closure, bot | SEO tips, affiliate, web design tutorial | Publishers and advocates dominate; platforms argue their own case |
| `tech-infrastructure` | weekly | "India data centre capacity new 2026"; "internet outage cause report"; "UPI OR digital public infrastructure change"; "submarine cable India"; "TRAI consultation OR 5G rollout data"; "cloud region launch India" | data centre, network, outage, subsea cable, spectrum, 5G, fibre, cloud region, semiconductor, IPv6, BGP, UPI, DPI | tariff plan offer, recharge, deal, gadget review | Operators and vendors announce plans, not delivery |
| `cool-projects` | every-2-days | "Show HN side project I built"; "weekend project open source self-hosted"; "I made a small tool for"; "site:github.io interactive project 2026"; "maker project Raspberry Pi OR ESP32 new" | I built, I made, Show HN, showdev, side project, weekend, tiny, self-hosted, open source, local-first, hack | hiring, course, raises funding, listicle, waitlist | Self-promotion; polished demos beat useful tools |
| `new-phones` | every-2-days | "smartphone launched in India price this week"; "site:91mobiles.com launched in India price"; "site:gadgets360.com price in India availability"; "upcoming phone India launch date confirmed"; "phone price hike India" | launched, price in India, starting at, ₹, Rs, 5G, variant, RAM, sale date, availability | deal, discount, under Rs, best phones, leak, rumour, renders, case, recharge | Affiliate links; leaks presented as news; offer price quoted as price |
| `new-repos` | every-2-days | "new open source GitHub repository [project words]"; "awesome list [project words] 2026"; "github.com [project words] alternative self-hosted"; "Show HN open source [project words]"; GitHub API queries of §4 | filled per project from its plan: stack, problem, library names, GitHub topics (seed: android, kotlin, jetpack-compose, local-first, llm) | awesome-only lists, leetcode, interview, crack, hack tool, airdrop, bot farm | Stars follow social media, not quality; bought stars exist |
| `new-apps` | weekly | "new Android app launch this week"; "new iOS app indie launch 2026"; "open source Android app first release F-Droid"; "Show HN app iOS OR Android"; "app of the week indie developer" | app, launch, new, Android, iOS, open source, version 1.0, indie, widget, offline | casino, loan, VPN deal, game codes, mod apk, cracked | Launch sites are self-submitted; news favours big firms |
| `cognitive-science` | weekly | "new study working memory attention"; "ADHD executive function study 2026"; "replication cognitive psychology result"; "meta-analysis learning memory"; "Trends in Cognitive Sciences review new" | cognition, attention, memory, executive function, decision making, learning, perception, metacognition, fMRI, behavioural, ADHD, replication | horoscope, personality quiz, self-help, brain-boosting supplement | Small samples; press releases overstate; positive results published |
| `bayesian-statistics` | weekly | "Bayesian workflow new paper"; "Stan OR PyMC OR NumPyro release"; "Bayesian vs frequentist discussion 2026"; "prior elicitation method"; "simulation-based inference new" | Bayesian, prior, posterior, MCMC, HMC, variational, hierarchical, multilevel, credible interval, Stan, PyMC, brms | Bayesian spam filter, job post, marketing mix consultancy ad | Software makers and consultancies promote their own tools |

`[...]` in a query is replaced by the app from topic or project words. **Never put a project's name in a query**; use generic technical words.

## 2. Forum and social APIs (no key)

| Service | Exact request | Works | Limit seen | Fields to use |
|---|---|---|---|---|
| HN Algolia | `GET https://hn.algolia.com/api/v1/search_by_date?tags=story&query=Q&numericFilters=points>20,created_at_i>T&hitsPerPage=N` (URL-encode `>`). `/search` = by relevance; tags `front_page`, `show_hn`, `comment`; `/items/{id}` = comment tree | 200 | no header (UNVERIFIED) | `objectID,title,url,points,num_comments,created_at_i,children`; `nbHits` |
| HN Firebase | `https://hacker-news.firebaseio.com/v0/topstories.json` (500 ids), `showstories.json` (151), `item/{id}.json` | 200 | none seen | `score,descendants,kids,time,title,url` |
| Lobsters | `/hottest.json`, `/newest.json`, `/t/{tag}.json`, `.rss` of the same | 200 | none seen; sends ETag (got 200, not 304, on retry) | `short_id,created_at,title,url,score,flags,comment_count,tags,comments_url` |
| Lemmy | `https://lemmy.world/api/v3/post/list?community_name=localllama@sh.itjust.works&sort=New&limit=20`; RSS `/feeds/c/technology.xml?sort=Active`. (`/api/v4` is 404) | 200 | `max-age=60` | `post.name,post.ap_id,post.published,counts.{score,upvotes,downvotes,comments,newest_comment_time}`, `next_page` |
| LessWrong | `https://www.lesswrong.com/feed.xml?view=frontpage-rss&karmaThreshold=30` or `?view=curated-rss` | 200 | none | title, link, pubDate, full HTML (no counts) |
| Discourse | `{base}/latest.rss`, `/top.rss?period=weekly`, `/c/{slug}/{id}.rss`, `/tag/{tag}.rss`; same as `.json` | 200 (tag missing → 404) | none; no ETag | JSON `topic_list.topics[]`: `id,slug,title,posts_count,reply_count,views,like_count,created_at,bumped_at,tags` (first rows are pinned: skip `pinned`) |
| Stack Exchange | `https://api.stackexchange.com/2.3/questions?order=desc&sort=creation&tagged=bayesian&site=stats&pagesize=20`; count only: add `fromdate,todate&filter=total`; RSS `https://stats.stackexchange.com/feeds/tag?tagnames=bayesian&sort=newest` | 200 | `quota_max:300` per day per IP; responses are gzip | `question_id,title,link,score,answer_count,view_count,is_answered,creation_date` |
| GitHub Discussions | `https://github.com/{o}/{r}/discussions.atom` (REST `/repos/{o}/{r}/discussions` returned only 2023-era rows: do not use) | 200 | ETag | title, link, published, updated, HTML body |
| HF daily papers | `https://huggingface.co/api/daily_papers?limit=20` | 200 | 500 per 300 s | `paper.{id,title,summary,upvotes,githubRepo,githubStars,publishedAt},numComments` |
| HF forum | `https://discuss.huggingface.co/latest.rss` (Discourse) | 200 | | |
| Mastodon | `https://mastodon.social/api/v1/timelines/tag/llm?limit=40`; `/tags/llm.rss`; `/api/v1/tags/llm` (7-day history); `/api/v1/trends/links` | 200 | 300 per 5 min | `created_at,content,replies_count,reblogs_count,favourites_count,url,language` |
| Bluesky | search: `https://api.bsky.app/xrpc/app.bsky.feed.searchPosts?q=llm&sort=top&since=ISO&until=ISO&limit=25` (**`public.api.bsky.app` gives 403 for search**). Author: `https://public.api.bsky.app/xrpc/app.bsky.feed.getAuthorFeed?actor=HANDLE`. Feed: `.../app.bsky.feed.getFeed?feed=at://...`. RSS: `https://bsky.app/profile/HANDLE/rss` | 200 | numbers UNVERIFIED | `uri,record.text,record.createdAt,likeCount,repostCount,replyCount,quoteCount,hitsTotal` (capped at 10000) |
| Reddit | `/r/LocalLLaMA/.rss` → **429**; `new.json` → **403**; `old.reddit.com/.rss` → **403**; `/r/technology/.rss` → **404** "Not Found" feed from `rss.reddit.com` | **dead** | | Announced 30 Sep 2026: RSS ended 13 Nov 2026, public API ends March 2027 (TechCrunch, MediaNama via search). Use web search only |

Eight useful Discourse forums (all `/latest.rss` 200): `discuss.huggingface.co`, `discuss.pytorch.org` (quantisation: `/c/quantization/17.rss`), `discourse.mc-stan.org` (`/tag/brms.rss`, `/c/modeling/5.rss`), `discourse.pymc.io`, `community.openai.com` (`/tag/api.rss`), `discuss.ai.google.dev`, `discuss.kotlinlang.org`, `forum.obsidian.md` (`/c/share-showcase/9.rss`). Also 200: `forum.f-droid.org`, `discuss.privacyguides.net`, `forum.cursor.com`, `users.rust-lang.org`, `discuss.python.org`, `community.home-assistant.io`, `discourse.julialang.org`. `community.cloudflare.com` → 403.

### Trimmed responses (22 Dec 2026)

```
HN Algolia: {"hits":[{"objectID":"50736518","title":"Quantization Everywhere with Rotated Fourier Surrogate",
 "url":"https://arxiv.org/abs/2612.00568","points":82,"num_comments":9,"created_at_i":1796246951,"children":[50789691]}],
 "nbHits":53,"page":0,"hitsPerPage":2,"exhaustive":{"nbHits":false}}
HN Firebase item: {"by":"dhouston","descendants":71,"id":8863,"kids":[9224],"score":104,"time":1175714200,
 "title":"My YC app: Dropbox - Throw away your USB drive","type":"story","url":"http://www.getdropbox.com/u/2/screencast.html"}
Lobsters: [{"short_id":"azcrgi","created_at":"2026-12-22T04:59:44.279-06:00","title":"AI in programming languages theory: a position paper",
 "score":19,"flags":2,"comment_count":5,"tags":["pdf","plt"],"comments_url":"https://lobste.rs/s/azcrgi/..."}]
Lemmy: {"posts":[{"post":{"id":56037255,"name":"GLM 5.3 Flash, ...","ap_id":"https://lemmy.dbzer0.com/post/80312456","published":"2026-12-22T09:12:37Z"},
 "counts":{"comments":1,"score":8,"upvotes":10,"downvotes":2,"newest_comment_time":"2026-12-22T09:20:11Z"}}],"next_page":"P356d8..."}
LessWrong RSS: <item><title><![CDATA[A dialogue on AGI timelines]]></title><description><![CDATA[<p>...]]></description>...
Discourse latest.json: {"topic_list":{"topics":[{"id":8,"title":"Welcome to the Stan Forums!","posts_count":1,"reply_count":0,"views":16451,
 "like_count":6,"created_at":"2016-08-06T15:26:22.993Z","bumped_at":"2016-08-14T23:07:33Z","pinned":true,"tags":[]}]}}
Stack Exchange: {"items":[{"question_id":680020,"title":"Bayesian region of harm/benefit","score":0,"answer_count":1,"view_count":74,
 "is_answered":false,"creation_date":1797605399,"link":"https://stats.stackexchange.com/questions/680020/..."}],"has_more":true,"quota_max":300,"quota_remaining":293}
   filter=total: {"total":2}
Discussions atom: <entry><id>tag:github.com,2008:10231988</id><link href="https://github.com/ggml-org/llama.cpp/discussions/24401"/>
 <title>multiple users on the same llama.cpp server: is it possible?</title><published>2026-06-10T08:57:10Z</published><updated>2026-12-22T15:22:30Z</updated>
HF daily: [{"paper":{"id":"2612.33998","title":"Where Thought Meets the World: ...","upvotes":0,"githubRepo":"https://github.com/...","githubStars":9,
 "publishedAt":"2026-12-21T00:00:00.000Z"},"numComments":1}]
Mastodon status: {"id":"117830793615178673","created_at":"2026-12-22T16:00:24.841Z","replies_count":0,"reblogs_count":0,"favourites_count":0,"language":"en","content":"<p>..."}
   /api/v1/tags/llm: {"name":"llm","history":[{"day":"1797897600","accounts":"73","uses":"235"},{"day":"1797811200","accounts":"86","uses":"236"}, ...7 days]}
Bluesky: {"posts":[{"uri":"at://did:plc:.../app.bsky.feed.post/3n5...","record":{"createdAt":"2026-12-22T04:23:13Z","text":"..."},
 "replyCount":41,"repostCount":721,"likeCount":4053,"quoteCount":15}],"cursor":"...","hitsTotal":10000}
   web link = https://bsky.app/profile/{author.handle}/post/{last part of uri}
```

## 3. Noticing a shift in opinion by counting

Data: points/score, comment count, date everywhere in §2; votes down (Lemmy) and `flags` (Lobsters); HN comment text (no comment points). LessWrong RSS has no counts.

Store per topic term, per ISO week:
| Measure | How |
|---|---|
| `stories` | HN `nbHits` with `tags=story&numericFilters=created_at_i>A,created_at_i<B,points>5&hitsPerPage=0` |
| `mentions` | HN `nbHits` with `tags=comment` (seen: "quantization", 1–22 Dec = 107); Mastodon `history[].accounts` (backfill 7 days only) |
| `heat` | median of `num_comments / max(points,1)` over stories with points ≥ 20 |
| `neg_share` | top 3 stories, their comments via `/items/{id}`: share containing a negative-word list hit (broken, worse, disappointed, overhyped, regression, scam, useless, stopped using, doesn't work) |
| `pos_share` | same with (works well, impressed, better than, switched to, solved, worth it) |
| `net` | `pos_share − neg_share` |

Rules (baseline = previous 8 weeks; need ≥4 weeks of data; HN can be backfilled with date filters):
- **Spike:** `mentions ≥ 10` and `≥ 2 × median(baseline)`.
- **Tone shift:** ≥ 30 comments this week and `|net − median(net)| ≥ 0.15`.
- **Contested:** `heat ≥ 1.0` with `num_comments ≥ 50`.
- **Fading:** `mentions ≤ 0.5 × median` two weeks running (median ≥ 10).
- A flag from only one forum is labelled "on Hacker News", never "people think". Word lists ignore negation and sarcasm: AI may only reword or confirm a flag.
`nbHits` can be approximate (`exhaustive.nbHits:false`). The thresholds are proposals, not tested on history.

## 4. Spotting good GitHub repositories early

### Requests
| Use | Request | Notes |
|---|---|---|
| New and rising | `GET https://api.github.com/search/repositories?q=created:>D14+stars:>50&sort=stars&order=desc&per_page=30` (D14 = today−14) | 4,487 results for 8–22 Dec: add topic words |
| Active, small, on topic | `?q=topic:local-first+pushed:>D21+stars:10..2000&sort=updated` | also `language:kotlin`, `"words" in:name,description,readme` |
| Limits | search **10/min without token, 30/min with**; 1,000 results max; query ≤256 chars, ≤5 AND/OR/NOT (docs). Core **60/h without token** (header seen); 5,000/h with (UNVERIFIED this session) | Without a token a 304 still costs quota (seen 24→23). The IP's search quota ran out during testing: handle 403 + `X-RateLimit-Reset` |
| Star velocity | **`GET /repos/{o}/{r}/stargazers/history`** → 200 without token. Weeks newest first, `per_page`≤30, `page`≤100 | New endpoint (Sep 2026) |
| Old stargazer list | `/repos/{o}/{r}/stargazers` → **401**; since July 2026 only admins and collaborators | Do not design on `starred_at` |
| Releases | `https://github.com/{o}/{r}/releases.atom` | 200, ETag → 304, no API quota |
| Trending | `https://github.com/trending?since=daily|weekly`, `/trending/{language}` | HTML only, no API; parse `<h2 class="h3 lh-condensed">…<a href="/o/r"` (21 matches today, may include one non-repo link; skip paths without exactly two parts) |
| Topics | `https://github.com/topics/{t}` (HTML) or `topic:` in search | |
| Dead third parties | `api.ossinsight.io/v1/trends/repos` → 410 | |

```
search: {"total_count":4487,"incomplete_results":false,"items":[{"full_name":"walidboulanouar/freefall","stargazers_count":..,"created_at":..,
 "pushed_at":..,"license":{..},"fork":false,"archived":false,"topics":[..],"open_issues_count":..}]}
history: [{"week":1797724800,"total":243,"days":[112,92,39,0,0,0,0]},{"week":1797120000,"total":2169,"days":[800,380,247,210,199,175,158]}]   (days start Sunday, UTC)
releases.atom: <entry><updated>2026-12-18T13:18:22Z</updated><link href=".../releases/tag/v0.36.0rc1"/><title>v0.36.0rc1</title>
repo: {"stargazers_count":96015,"forks_count":14700,"open_issues_count":389,"archived":false,"pushed_at":"2026-12-22T14:54:29Z","license":{"spdx_id":"AGPL-3.0"}}
```

### Scoring rule (proposal, untested against a labelled set)
Gate (drop): `fork`, `archived`, `disabled`, no push in 30 days, no README.

| Signal | Request (cost) | Points |
|---|---|---|
| README size | `/repos/{o}/{r}/readme` → `size` (1 core) | ≥8,000 B: 15; 3,000–7,999: 8 |
| Tests | `/contents/` (1 core): name `test`, `tests`, `spec`, `e2e`, `src/test`* | 15 |
| CI | `/contents/.github/workflows` (1 core) non-empty | 5 |
| Licence | repo `license.spdx_id` not null and not `NOASSERTION` | 10 |
| Several people | `/commits?since=D90&per_page=100` (1 core): distinct non-bot authors | ≥4: 20; 2–3: 12; 1: 0 |
| Issues answered | `/search/issues?q=repo:o/r+is:issue+created:>D90` and same `+is:closed` (2 search) `total_count` | if ≥5 issues: closed share ≥0.6: 15; 0.3–0.59: 8. If <5 issues: 5 |
| Releases | `releases.atom` entry within 90 days | 10 |
| Star velocity | history (1 core): stars in last 7 days ÷ total | ≥30 stars and ≥5%: 10; ≥10 stars: 5 |
| Penalty, bought or one-off stars | one day >60% of all stars and <2 authors | −15 |

Max 100. **≥60 "looks useful"; 40–59 "worth a look"; <40 hide.** `stars≥1000` and score <40 → label "popular, weak signals". For a project match also require ≥2 project words in name, description, topics or README. *For Gradle layouts `src/test` is nested: if root has `build.gradle(.kts)`, check `app/src/test`.
Cost ≈5 core + 2 search calls per repo: **about 12 repos an hour without a token, hundreds with one.** Use the user's own read-only token. Run cheap signals first; skip the rest if 40 is out of reach.

### Abandoned
| State | Rule |
|---|---|
| Abandoned (certain) | `archived` or `disabled`, or repo returns 404, or README top 2,000 chars match `unmaintained|no longer maintained|deprecated|has moved to|archived` |
| Likely abandoned | no non-bot commit for 365 days **and** no issue closed in 180 days |
| Quiet | no non-bot commit for 180 days, but issues closed or releases since |
| Finished-library exception | quiet, 0 open issues, has a release: label "stable", not abandoned |
Do not use `updated_at` (stars change it). `pushed_at` includes bot and branch pushes: confirm with commits.

## 5. Spotting new apps early

| Source | Request | What it gives |
|---|---|---|
| IzzyOnDroid | `https://apt.izzysoft.de/fdroid/repo/entry.json` then `index-v2.json` (15.2 MB, 1,406 apps) or `/diff/{ts}.json` (151 KB+, 10 diffs kept) | `packages{id}.metadata.{added,lastUpdated,name,summary,license,categories,sourceCode}` in ms. 4 added in 7 days, 110 in 30. Best structured feed |
| F-Droid | `https://f-droid.org/feed.xml` = weekly "This Week in F-Droid" prose (new apps named in text). Index: `/repo/entry.json` → `index-v2.json` **79 MB**, diffs ≥2.6 MB | Too big for daily mobile use; use the weekly feed, pull a diff only on Wi-Fi. `/api/v1/packages/{id}` = versions only |
| Apple new apps | `https://itunes.apple.com/in/rss/newapplications/limit=100/json` (also `newfreeapplications`) → 200, 109 entries | `im:name,im:artist,im:price,category,im:releaseDate`. Legacy, undocumented: may vanish; unfiltered and noisy |
| Apple charts | `https://rss.marketingtools.apple.com/api/v2/in/apps/top-free/25/apps.json` | charts only; `name,artistName,releaseDate,url` |
| iTunes Search/Lookup | `https://itunes.apple.com/search?term=X&country=in&entity=software&limit=20`, `/lookup?id=N&country=in` | ~20 calls/min (docs). `releaseDate,currentVersionReleaseDate,price,currency,userRatingCount,description`. "New" = `releaseDate` < 90 days |
| Product Hunt | `https://www.producthunt.com/feed` (`?category=android` also 200; whether it filters is UNVERIFIED) | 50 entries, ETag → 304; title, tagline, link; **no votes** |
| Show HN | §2, `tags=show_hn`, keep URLs on `apps.apple.com`, `play.google.com`, `f-droid.org` or title words app/iOS/Android | points and comments |
| BetaList | `https://feeds.feedburner.com/BetaList` (`betalist.com/feed` → 404) | 25 pre-launch products |
| AlternativeTo | `https://alternativeto.net/news/feed/` | news about apps, not a new-app list |
| Tech sites | `androidauthority.com/apps/feed/`, `techcrunch.com/category/apps/feed/`, `theverge.com/rss/apps/index.xml`, `9to5mac.com/guides/app-store/feed/`, `macstories.net/feed/` | editorial picks |

```
iTunes: {"resultCount":1,"results":[{"trackId":1110145109,"releaseDate":"2016-05-23T21:11:44Z","currentVersionReleaseDate":"2026-10-26T23:35:51Z",
 "formattedPrice":"Free","currency":"INR","primaryGenreName":"Productivity","trackViewUrl":"https://apps.apple.com/in/app/notes/id1110145109?uo=4"}]}
Apple charts: {"feed":{"country":"in","updated":"Tue, 22 Dec 2026 16:01:50 +0000","results":[{"id":"6760173601","name":"Muse from Meta","releaseDate":"2026-12-15","url":".."}]}}
Izzy entry.json: {"timestamp":1797446954000,"index":{"name":"/index-v2.json","size":15238990,"numPackages":1406},"diffs":{"1796928741000":{"name":"/diff/..","size":419919}}}
Product Hunt: <entry><published>2026-12-17T12:27:13-08:00</published><link href="https://www.producthunt.com/products/ample-computer"/><title>Ample Computer</title>
```

**Google Play: not possible.** No official feed or public API lists new apps (`/store/apps/new` → 404). Collection web pages load, but parsing them is unsupported scraping (their content and terms: UNVERIFIED). New Play apps arrive only through Product Hunt, Show HN, news sites and web search.

## 6. New phones with Indian prices

Measured today: items where the title looks phone-related and the item text has a rupee amount.

| Feed | Items | Phone + ₹ | Notes |
|---|---|---|---|
| `feeds.feedburner.com/gadgets360-latest` | 100 | 8 | **Primary.** Full text. `gadgets360.com/rss/...` is 403; `ndtvgadgets-latest` carries the same stories (do not add both) |
| `news18.com/commonfeeds/v1/eng/rss/tech.xml` | 200 | 20 | includes "under Rs" listicles |
| `telecomtalk.info/feed/` | 20 | 10 | also telecom news |
| `smartprix.com/bytes/feed/` | 20 | 2 | rupee price in title when a launch |
| `indiatvnews.com/rssnews/topstory-technology.xml` | 10 | 1 | |
| `thehindu.com/sci-tech/technology/gadgets/feeder/default.rss` | 60 | 8 items with ₹ (any gadget) | reviews with prices |
| `gsmarena.com/rss-news-reviews.php3` | 20 | 0 | earliest global launch news, no ₹ |
| Google News RSS `?q=smartphone+launched+price+in+India+when:7d&hl=en-IN&gl=IN&ceid=IN:en` | 34 | titles only | catches 91mobiles and others; links are Google redirects |

No working feed: 91mobiles (`/feed/` 404; `/hub/.../feed/` empty or comment feeds), MySmartPrice (stale since Jan 2026 or empty), Gadgets360 direct 403, HT Tech 403, Digit 404, BGR India no response. Indian Express mobile feed stale (30 Sep), ToI gadgets stale (7 Oct).

Price rule:
1. Keep items whose title has a brand or model **and** (`launch|price`), drop `deal|discount|offer|under Rs|best|leak|rumou?r|expected|review vs`.
2. Price regex over title, description, `content:encoded`: `(₹|Rs\.?|INR)\s?\d{1,3}(,\d{2,3})+|(₹|Rs\.?|INR)\s?\d{4,}`.
3. Take the first amount ≥ 5,000 within 200 characters of `price|starts|starting|priced|launched`. Show it as "from ₹X (source)". Never convert a foreign price into an "India price".
4. No match → "India price not announced". Merge duplicates by model name.

## 7. Other APIs and fetch rules

| API | Request and sample |
|---|---|
| arXiv RSS | `https://rss.arxiv.org/rss/stat.ME` (join with `+`). `<item><title>…</title><link>https://arxiv.org/abs/2612.31524</link><description>arXiv:2612.31524v1 Announce Type: new Abstract: …` cs.LG is 2 MB, ~950 items; ETag → 304 |
| arXiv API | `https://export.arxiv.org/api/query?search_query=cat:cs.LG+AND+all:quantization&sortBy=submittedDate&sortOrder=descending&max_results=10` (Atom). **1 request per 3 s, one connection** (RSS included) |
| OpenAlex | `…/works?search=Q&filter=from_publication_date:D7,to_publication_date:TODAY&sort=publication_date:desc` `{"meta":{"count":2720,..},"results":[{title,publication_date,cited_by_count,doi}]}`. Without `to_publication_date` it returned dates in **2027**. Keyless budget is $0.10/day shared per IP (its own notice): unreliable on mobile networks |
| OpenRouter models | `https://openrouter.ai/api/v1/models` `{"id":"openai/gpt-6.2-cyber","created":1797888342,"context_length":1050000,"pricing":{"prompt":"0.00004","completion":"0.0002"}}` new id = release; changed price = price change |
| HF models | `…/api/models?sort=trendingScore&limit=20` `[{"id":"mistralai/NemoChonk-Nano-95B-A7B-Preview","likes":2332,"downloads":29753,"createdAt":"2026-12-16T13:29:19Z","pipeline_tag":..}]`; `sort=createdAt` is mostly noise |
| Federal Register | `…/api/v1/documents.json?conditions[term]=artificial+intelligence&order=newest` `{"count":1653,"results":[{title,type,abstract,document_number,html_url,publication_date}]}` |
| DEV | `https://dev.to/api/articles?tag=showdev&per_page=30&top=7` `[{title,url,published_at,public_reactions_count,comments_count,tag_list}]` |
| HTML listings | Anthropic news `href="(/news/[a-z0-9-]+)"`; research `href="(/research/[a-z0-9-]+)"` (no dates: new = unseen link); Claude release notes: date headings; DeepSeek `id="date-YYYY-MM-DD"` |

Fetch rules for the build:
- Send `If-None-Match` / `If-Modified-Since`: 304 seen from arXiv, GitHub atom and API, Product Hunt, HF blog. None offered by OpenAI (916 KB), Tech Policy Press (1.8 MB, 4,278 items), Discourse, GSMArena: stream-parse, stop at the first already-seen GUID where the feed is newest-first, poll the large ones once a day.
- Always send a User-Agent; accept gzip.
- Clamp item dates later than now to the fetch time (Kagi Small Web and Apple returned future dates).
- A source with no success for 7 days, or no new item for 6× its usual gap, is marked "check source".
- Dedupe across sources by canonical URL (strip `utm_*`), then arXiv id, then repo `owner/name`.

## Sources
- https://docs.github.com/en/rest/search/search
- https://docs.github.com/en/rest/activity/starring?apiVersion=2026-03-10
- https://blog.github.com/changelog/2026-09-04-new-api-endpoint-provides-privacy-safe-star-history-data/
- https://info.arxiv.org/help/api/tou.html
- https://performance-partners.apple.com/search-api
- https://techcrunch.com/2026/09/30/reddit-is-killing-rss-feeds-ending-public-api-access-because-of-ai-bots/ (seen in search results; MediaNama, CNET headlines via Google News RSS)
- https://www.techrepublic.com/article/news-reddit-rss-public-api-shutdown/ (search result)
- Live calls to every endpoint quoted above.

## Not settled
- UNVERIFIED: behaviour from an Android phone and mobile carrier IPs (blocks and shared per-IP quotas may differ); HN Algolia and Bluesky rate limits; GitHub 5,000/h with token; feed terms of use for Google News, Product Hunt, Apple legacy RSS, Bluesky `api.bsky.app` search.
- Scoring, opinion and price rules are proposals; test on 30 hand-labelled repositories, 8 weeks of HN history and one week of phone items.
- PsyArXiv dropped: OSF API shows nothing published after 3 Dec 2026 (date filter from 15 Dec returns 0); cause unknown.
- PIB RSS dropped: items have no dates and came back in Hindi even with `Lang=2`.
- Also failed, not listed: Semantic Scholar 429, dblp 202, OpenReview 400, `transformer-circuits.pub` RSS 403, IMF blog 403, NPCI RSS 403.
- Weak spots: India-specific digital-infrastructure feeds (only TRAI, TelecomTalk, MediaNama); India AI policy has no working official feed (IndiaAI 404, MeitY not a feed): use web search.
- `new-repos` sources are queries; the `topic:local-first` query and `pymc` release feed are examples the app replaces per project.
