# Web search services for the app (checked 22 Dec 2026)

Legend: **V** = verified in this session (curl or seller page read); **UNVERIFIED** = not seen in a source I could read.
Seller pages were read through an extraction model, so quote-level wording should be re-checked before a launch.

## Part 1. Paid search services with a free allowance

| Service | Free allowance / month | Price beyond it | Card needed for free tier | Hard spending limit | Rate limit | Freshness filter | Country / language | Returns | Storing results / retention | Page |
|---|---|---|---|---|---|---|---|---|---|---|
| **Exa** | $10 credit = up to 2,500 `lite` searches; balance resets on the 1st of each month (V) | `/search` lite/instant $4 per 1k; auto/fast $7 per 1k; deep-lite $12 per 1k; contents $1 per 1k pages (V) | No ("No payment method required", V) | Not stated (UNVERIFIED) | Growth plan 50 QPS; Starter/Developer not stated (V/UNVERIFIED) | `startPublishedDate`, `endPublishedDate` (ISO 8601) (V) | `userLocation` = 2-letter ISO code, no separate country filter (V) | `text`, `highlights`, `summary` via `contents` (V) | Terms PDF unreadable; **UNVERIFIED** | https://exa.ai/pricing , https://docs.exa.ai/reference/search |
| **Tavily** | 1,000 API credits / month (V) | $0.008 per credit pay-as-you-go (= $8 per 1k credits). `basic`/`fast`/`ultra-fast` = 1 credit, `advanced` = 2 credits (V) | No ("No credit card required", V) | Not mentioned (UNVERIFIED) | Not stated; Project plan has "higher rate limits" (V) | `time_range`, `start_date`, `end_date`, `days`-style fields listed in docs: `days` not in docs (V) | `country`, `language` (V) | `content` (snippet), `raw_content` with `include_raw_content` (V) | Retains "for as long as you maintain an account", query data "may be used to improve" the service; deletion on request via support@tavily.com (V) | https://tavily.com/pricing , https://docs.tavily.com/documentation/api-reference/endpoint/search , https://tavily.com/privacy |
| **Brave Search API** | $5 free credit each month (about 1,000 requests at $5 per 1k) (V) | $5 per 1,000 requests (V) | **UNVERIFIED.** Page asks "Why do you ask for a credit card?" and says it is to prevent abuse | No cap setting listed; prepaid credits, "no surprise bills" (V) | 50 QPS for Search (V) | `freshness`: `pd` (24 h), `pw` (7 d), `pm` (31 d), `py` (1 y), or custom `2022-04-01to2022-07-30` (V) | `country` 2-letter code; `search_lang` (V) | `description`, `extra_snippets` (V) | Storage only with a custom plan ("search with storage rights"); ZDR only in Enterprise (V) | https://brave.com/search/api/ , https://api-dashboard.search.brave.com/app/documentation/web-search/get-started |
| **Serper** | 2,500 free queries, "No credit card required" (V). Expiry: **UNVERIFIED** | **UNVERIFIED.** serper.dev/pricing returned HTTP 404 | No (V) | UNVERIFIED | UNVERIFIED | UNVERIFIED | UNVERIFIED | UNVERIFIED | UNVERIFIED | https://serper.dev |
| **Linkup** | $20 credit, topped back up to $20 each month for "eligible accounts" with a professional email (V). Eligibility rule beyond that: UNVERIFIED | Standard `searchResults` $0.005 per call ($5 per 1k); `sourcedAnswer`/structured $6 per 1k; Deep $50 per 1k (V) | Not mentioned (UNVERIFIED) | Not mentioned. Exhausted balance returns HTTP 429 (V) | UNVERIFIED | Not found (UNVERIFIED) | Not found (UNVERIFIED) | Search results / sourced answer (V) | UNVERIFIED | https://docs.linkup.so/pages/documentation/get-started/pricing |
| **Google Programmable Search JSON API** | 100 queries per day free (about 3,000 a month) (V) | $5 per 1,000 queries, capped at 10k per day (V) | UNVERIFIED | UNVERIFIED | UNVERIFIED | UNVERIFIED (not read this session) | UNVERIFIED | UNVERIFIED | UNVERIFIED | https://developers.google.com/custom-search/v1/overview |

**Google Programmable Search is closed to new customers** ("The Custom Search JSON API is closed to new customers"). Existing customers must move by 1 Jan 2027 (V). **Do not build on it.**

**Hard spending limit:** no service documented a monthly cap setting in the pages I read. The safe pattern is prepaid credits with no auto-recharge, so that exhaustion stops calls instead of billing. Turn auto-recharge off in each account. This is a recommendation, not a verified feature for each service.

## Part 2. Exact API shapes

Request shapes below come from seller docs. **No live call was made**, because none of these services has a key in this session. The example responses are trimmed from the documented field names; they are not captured responses.

### 2a. Primary: Exa (most free searches: 2,500 a month, dated filter, no card)

- Endpoint: `POST https://api.exa.ai/search` (V)
- Headers: `x-api-key: <KEY>`, `Content-Type: application/json` (V; `Authorization: Bearer <KEY>` also accepted)
- Request:
```json
{
  "query": "<query text>",
  "type": "lite",
  "numResults": 10,
  "category": "news",
  "startPublishedDate": "2026-12-15T00:00:00.000Z",
  "endPublishedDate": "2026-12-22T23:59:59.000Z",
  "userLocation": "IN",
  "contents": { "text": { "maxCharacters": 2000 } }
}
```
- Example response (trimmed, field names as documented):
```json
{
  "requestId": "...",
  "results": [
    { "title": "...", "url": "https://...", "publishedDate": "2026-12-20T10:00:00.000Z",
      "author": null, "id": "...", "text": "...", "highlights": null, "summary": null }
  ],
  "costDollars": { "total": 0.004 },
  "searchTime": 0.0,
  "warnings": null
}
```
- Quota exhausted / rate limit: the docs mention a `TooManyRequestsResponse` (HTTP 429) but give no body or number. Quota-exhausted code: **UNVERIFIED**.
- Remaining quota: **UNVERIFIED**. No usage endpoint was found. Each response carries `costDollars`, which lets the app track spend itself.

### 2b. Second: Tavily (1,000 credits, time range, country, no card)

- Endpoint: `POST https://api.tavily.com/search` (V)
- Headers: `Authorization: Bearer <KEY>`, `Content-Type: application/json` (V)
- Request:
```json
{
  "query": "<query text>",
  "search_depth": "basic",
  "topic": "news",
  "time_range": "week",
  "max_results": 10,
  "country": "india",
  "include_answer": false,
  "include_raw_content": false,
  "include_usage": true
}
```
(`start_date` / `end_date` are also documented as date-range alternatives to `time_range`. Use one or the other. Format is not confirmed.)
- Example response (trimmed, field names as documented):
```json
{
  "query": "...",
  "answer": null,
  "results": [
    { "title": "...", "url": "https://...", "content": "...", "score": 0.91,
      "raw_content": null, "published_date": "2026-12-20", "favicon": "...", "images": [], "id": "..." }
  ],
  "response_time": 0.8,
  "usage": { "credits": 1 },
  "request_id": "..."
}
```
- Credits: `basic` = 1 credit, `advanced` = 2 credits (V). `include_usage: true` adds credit usage to the response (V).
- Quota exhausted / rate limit HTTP codes: **UNVERIFIED** (not in the pages read).
- Remaining quota: **UNVERIFIED**. The `usage` object shows per-call cost only. No account-level usage endpoint was found.

### 2c. Fallback: Brave Search API (freshness filter, country, prepaid)

- Endpoint: `GET https://api.search.brave.com/res/v1/web/search` (V; `POST` also accepted)
- Headers: `X-Subscription-Token: <KEY>`, `Accept: application/json` (`X-Subscription-Token` is V; `Accept` is standard, UNVERIFIED for this API)
- Query string example:
  `?q=<query>&freshness=pw&country=IN&search_lang=en&count=20`
  (`freshness` values `pd`/`pw`/`pm`/`py`, custom `2026-12-15to2026-12-22` (V). `count` max 20 (V).)
- Request body: none (GET). Shape is query-string only.
- Example response (trimmed, field names as documented):
```json
{
  "query": { "original": "...", "more_results_available": true },
  "web": {
    "results": [
      { "title": "...", "url": "https://...", "description": "...", "extra_snippets": ["..."] }
    ]
  },
  "locations": null
}
```
- Quota exhausted / rate limit: the page names `X-RateLimit-*` headers but I could not confirm them (UNVERIFIED). Rate limit is 50 QPS on Search (V). HTTP codes for quota exhausted: **UNVERIFIED**.
- Remaining quota: **UNVERIFIED**.

## Part 3. Free search, no key (called with curl, 22 Dec 2026)

| Source | Call | Result (V) | Limits and terms that matter | Works today |
|---|---|---|---|---|
| Google News RSS | `curl -A feed-check/1.0 "https://news.google.com/rss/search?q=android+when:7d&hl=en-IN&gl=IN&ceid=IN:en"` | HTTP 200, 100 items, first `pubDate` Wed, 16 Dec 2026 (first attempt returned 429, retry 200) | `when:7d` works in the query (V). No documented rate limit; 429 after bursts. `<link>` is a Google redirect (see below) | Yes |
| Google News link resolution | `curl -sL -A feed-check/1.0 <item link>` | 302 from `/rss/articles/CBMi...` to same path with `?oc=5&hl=en-IN&gl=IN&ceid=IN:en`; the final page is 200 and contains `data-n-a-id`, `data-n-a-ts`, `data-n-a-sg` attributes | Decoding the base64 token into the article URL did not work in my attempt. The real URL needs the `data-n-a-sg`/`ts` pair sent to Google's batchexecute endpoint. **UNVERIFIED** (the exact call was not tested) | Feed yes; resolution **UNVERIFIED** |
| Bing News RSS | `curl "https://www.bing.com/news/search?q=android&format=rss"` | HTTP 200, 2 items for `android`; 9 items for `India technology`, newest pubDate Mon, 21 Dec 2026 | Free, no key. No documented freshness parameter (UNVERIFIED). Terms and continuity **UNVERIFIED** | Yes, today |
| GDELT DOC 2.0 | `curl "https://api.gdeltproject.org/api/v2/doc/doc?query=india&mode=artlist&maxrecords=2&format=json&timespan=3d"` | HTTP 200 once (JSON `articles[]` with `url`, `title`, `seendate`, `domain`, `language`, `sourcecountry`; newest `seendate` 20261222T063000Z). Two later calls returned HTTP 429 | timespan min 15 min, default 3 months coverage; `maxrecords` default 75, max 250; `sourcelang:hindi` syntax; 65 machine-translated languages; FORMAT json/rss/csv; modes artlist, timelinevol, etc. Rate limit: not in the blog, but the 429 body asks for "one every 5 seconds" | Yes, but 429 on bursts. Use spaced calls |
| Wikipedia search | `curl "https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch=Kotlin&format=json&srlimit=2"` and `https://en.wikipedia.org/w/rest.php/v1/search/page?q=Kotlin&limit=1` | HTTP 200 both; `searchinfo.totalhits` 661 | Needs a descriptive User-Agent, not a browser copy. Requests in series, use `maxlag` for non-interactive work (V) | Yes |
| Wikidata search | `curl "https://www.wikidata.org/w/api.php?action=wbsearchentities&search=Kotlin&language=en&format=json&limit=2"` | HTTP 200, `search[]` with `id`, `label`, `description` | Same Wikimedia UA rule | Yes |
| arXiv API | `curl "https://export.arxiv.org/api/query?search_query=all:retrieval&max_results=2"` (**http:// gives 301, use https**) | HTTP 200, `totalResults` 70216, newest `<published>` 2026-11-05 | 3-second delay between calls (V). `max_results` up to 30,000 in slices of 2,000. `sortBy`: relevance, lastUpdatedDate, submittedDate. Prefixes ti, au, abs, cat, all (V) | Yes |
| Crossref | `curl "https://api.crossref.org/works?query=retrieval&rows=2&select=DOI,title,created"` ; date sort `&sort=published&order=desc` | HTTP 200, `total-results` 152764 | No key needed. Add a contact `mailto` for the polite pool (UNVERIFIED wording) | Yes |
| OpenAlex | `curl "https://api.openalex.org/works?search=retrieval&per-page=1&select=id,display_name,publication_date"` | HTTP 200. Notice in response: without a key, the free daily budget is **$0.10 per IP** shared by everyone on that network; with a free key, $1 per day | Key recommended for daily use. Key is free (V) | Yes, quota-limited |
| Semantic Scholar | `curl "https://api.semanticscholar.org/graph/v1/paper/search?query=retrieval&limit=1&fields=title,year"` | **HTTP 429 on every attempt** (3 tries across the session), body "Too Many Requests... apply for a key" | Needs an API key for reliable use. Docs pages read did not contain the rate limits (UNVERIFIED) | No, without a key |
| Hacker News (Algolia) | `curl "https://hn.algolia.com/api/v1/search_by_date?query=android&tags=story&hitsPerPage=1"` | HTTP 200, `nbHits` 24668, newest `created_at` 2026-12-22T14:47:57Z | Free, no key. Rate limit **UNVERIFIED**. Use `search_by_date` for "what is new" and `search` for relevance | Yes |

## Part 4. Recommended order for the app

1. **News-like query** (for example "India fintech regulation"): Google News RSS with `when:7d` first (no key, many items, V). Then Bing News RSS (free, second source). Then GDELT for an older window or non-English sources (space calls out). Paid Exa or Tavily only when the free set returns fewer than 3 items for a query.
2. **Research query**: Crossref (152k+ hits for "retrieval", V) and arXiv (free, 3-second delay, V), then OpenAlex (with a free key). Semantic Scholar only after a key is set up; it returned 429 without one.
3. **"What is new" query**: Hacker News `search_by_date` (V, newest item minutes old), then Google News `when:7d`. For a dated filter on the paid side, use Exa `startPublishedDate`.
4. **Paid takeover**: **Exa first**, because it gives the most free searches (2,500 `lite` a month, $10 credit, resets monthly, no card, V). **Tavily second** (1,000 credits a month, no card, `time_range` and `country`, V). **Brave** is the fallback if neither works (freshness codes and country, V), but it may need a card (UNVERIFIED). Google Programmable Search is not an option (closed to new customers).
5. **Searches a month for 0 rupees**: free sources are unlimited in practice, with rate limits. Paid free tiers add up to **3,500 searches a month** (Exa 2,500 `lite` + Tavily 1,000 `basic`), with no card for either (V). Linkup could add about 4,000 standard calls if the "eligible accounts" top-up applies (UNVERIFIED). Brave's $5 (about 1,000) and Serper's 2,500 (expiry UNVERIFIED) are not counted. Do not open extra accounts to stack free tiers: that is against the terms of these services (UNVERIFIED for each) and it is not a plan to rely on.

## Part 5. OpenRouter facts

Sources: https://openrouter.ai/docs/guides/routing/provider-selection (provider fields), https://openrouter.ai/docs/guides/features/structured-outputs (response_format), https://openrouter.ai/docs/api_reference/limits.md (key limits and rate limits), https://openrouter.ai/docs/faq (fees, rate limits). The ZDR guide URL I tried (`/docs/guides/guides/zero-data-retention`) returned 404, so ZDR wording comes from the provider-selection page.

**Provider control fields (exact names, on the request body under `provider`):**
- `provider.zdr` (boolean): restricts routing to Zero Data Retention endpoints (V). Safety Retention endpoints may be eligible depending on settings (V).
- `provider.data_collection`: `"allow"` (default) or `"deny"`. `deny` uses only providers that do not store user data non-transiently or train on it (V).
- `provider.only` (string array): provider slugs to allow (V).
- `provider.order` (string array): provider slugs to try in order (V).
- `provider.allow_fallbacks` (boolean, default `true`) (V).
- `provider.require_parameters` (boolean, default `false`): only providers supporting every parameter in the request (V).
- `provider.max_price`: object with `prompt`, `completion` (per million tokens), `request` (per request), `image` (per image). Example `{"prompt": 1, "completion": 2}` (V).
- Also present: `provider.ignore` (array), `provider.sort` (`"price"`, `"latency"`, `"throughput"`) (V).

**Structured outputs:** `response_format` with `"type": "json_schema"` and `"json_schema": {"name": "...", "strict": true, "schema": {...}}` (V). Support is decided per endpoint, not per model (V). In the Responses API the same fields go under `text.format` (V).

**Usage and cost:** the `usage.cost` field name and its shape were **not verified**. The usage-accounting page URL I tried returned 404. Treat `usage.cost` as UNVERIFIED until a live call confirms it.

**Key endpoint and limits:**
- `GET /api/v1/key` exists; without auth it returns HTTP 401 `No cookie auth credentials found` (V, curl).
- Fields named on the limits page: `limit`, `limit_remaining`, `limit_reset`, `usage`, `usage_daily`, `usage_weekly`, `usage_monthly` (V). `limit_reset` is `daily`, `weekly`, `monthly`, or `null` (never resets) (V). Full response also listing `label`, `is_free_tier`, `rate_limit`: **UNVERIFIED** (not in the text read).
- Per-key limit: an optional spending cap on one key; `limit` and `limit_remaining` describe only the per-key cap for the current window, not the account balance. Units are USD: `1 credit = $1 USD` (V).
- Monthly reset: set `limit_reset` to `"monthly"` when creating the key (the create endpoint field name is UNVERIFIED).

**Fee on buying credits:** card purchases on PayGo Standard cost **5.5% with a $0.80 minimum**. Crypto is 5%, no minimum (V, faq page).

**Rate limits:**
- Free models (`:free`): 20 requests per minute. 50 requests per day below 10 purchased credits, 1,000 per day at 10 or more (V). Free model IDs confirmed in the public model list (`GET https://openrouter.ai/api/v1/models` returned HTTP 200 with entries such as `prime-intellect/intellect-4:free`, V).
- Paid models: no platform-level request cap. A temporary per-model requests-per-minute limit applies to some paid models for a few days after the first credit purchase. Enterprise, Pro and invoiced accounts are exempt (V).

## Sources

- Tavily pricing: https://tavily.com/pricing
- Tavily search API: https://docs.tavily.com/documentation/api-reference/endpoint/search
- Tavily privacy: https://tavily.com/privacy
- Brave Search API: https://brave.com/search/api/
- Brave web search docs: https://api-dashboard.search.brave.com/app/documentation/web-search/get-started
- Exa pricing: https://exa.ai/pricing
- Exa search reference: https://docs.exa.ai/reference/search
- Exa terms (PDF, unreadable): https://exa.ai/terms
- Serper home: https://serper.dev (pricing page https://serper.dev/pricing returned 404)
- Linkup pricing: https://docs.linkup.so/pages/documentation/get-started/pricing
- Google Custom Search JSON API overview: https://developers.google.com/custom-search/v1/overview
- Google News RSS (curl): https://news.google.com/rss/search?q=android+when:7d&hl=en-IN&gl=IN&ceid=IN:en
- Bing News RSS (curl): https://www.bing.com/news/search?q=android&format=rss
- GDELT DOC 2.0 (curl, blog): https://api.gdeltproject.org/api/v2/doc/doc ; https://blog.gdeltproject.org/gdelt-doc-2-0-api-debuts/
- Wikipedia API etiquette: https://www.mediawiki.org/wiki/API:Etiquette
- arXiv API user manual: https://info.arxiv.org/help/api/user-manual.html
- Crossref REST API (curl): https://api.crossref.org/works
- OpenAlex (curl): https://api.openalex.org/works
- Semantic Scholar (curl, 429): https://api.semanticscholar.org/graph/v1/paper/search ; docs https://api.semanticscholar.org/api-docs/ (navigation only)
- Hacker News Algolia (curl): https://hn.algolia.com/api/v1/search_by_date
- OpenRouter provider routing: https://openrouter.ai/docs/guides/routing/provider-selection
- OpenRouter structured outputs: https://openrouter.ai/docs/guides/features/structured-outputs
- OpenRouter limits: https://openrouter.ai/docs/api_reference/limits.md
- OpenRouter FAQ: https://openrouter.ai/docs/faq
- OpenRouter API overview: https://openrouter.ai/docs/api-reference/overview
- OpenRouter model list (curl): https://openrouter.ai/api/v1/models

## Not settled

1. **Serper** pricing per 1,000, plan list, rate limits, freshness and country parameters, and whether the 2,500 free queries expire. Its pricing page returned 404.
2. **Linkup** eligibility for the $20 monthly top-up, card requirement, freshness and country parameters.
3. **Google News link resolution**: the exact batchexecute request was not tested. Decide with a live test whether the app resolves links or simply stores the Google URL and fetches the article on demand.
4. **Semantic Scholar**: works only with a key. Rate limits and key-request details not read. Test with a key before adopting.
5. **Brave card requirement**, and whether `X-RateLimit-*` headers are returned.
6. **Tavily, Brave, Exa quota-exhausted and rate-limit error codes** and bodies. Not in the pages read. Test with a key in a sandbox.
7. **Remaining-quota endpoints** for Exa and Tavily: none found. The app should count calls itself, using `costDollars` (Exa) and `usage` (Tavily).
8. **Exa and Serper retention terms**: the Exa terms PDF could not be read as text.
9. **Google Programmable Search**: not usable for new projects. Confirm the 1 Jan 2027 cutoff for existing customers before dropping it from any plan.
10. **OpenRouter** `usage.cost` field name, full `GET /api/v1/key` response, and the create-key field for monthly reset.
11. **Bing News RSS** long-term availability and terms, and whether it supports a freshness parameter.
12. **GDELT** exact rate limit. The 429 body asks for one call every 5 seconds; the blog states no limit.
13. **Wikimedia User-Agent**: `feed-check/1.0` is a plain name with no contact. The Wikimedia etiquette page asks for a meaningful User-Agent with contact details. For production, the app should send an app name plus a contact address. This is a policy choice for the user, because the privacy rule forbids personal details in headers.
