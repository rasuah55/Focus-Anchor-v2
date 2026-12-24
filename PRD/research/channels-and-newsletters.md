# Channels, podcasts, blogs and newsletters: how the app follows them

Tested 22 Dec 2026 from an ordinary home connection (India). The scripts and raw JSON were working files and are gone (yt1.json, yt2.json, yt_transcripts.json, pod1.json, pod2.json, blogs.json, ch5.json, news.json, news2.json). User-Agent `feed-check/1.0`.

## 1. YouTube channels

### 1a. Channel feed: `https://www.youtube.com/feeds/videos.xml?channel_id=UC...`

| Channel | channel_id | HTTP | Entries | Author in feed | Newest published |
|---|---|---|---|---|---|
| Google for Developers | UC_x5XG1OV2P6uZZ5FSM9Ttw | 200 | 15 | Google for Developers | 2026-12-22T00:00:31+00:00 |
| MrBeast | UCX6OQ3DkcsbYNE6H8uQQuVA | 200 | 15 | MrBeast | 2026-12-19T17:00:17+00:00 |
| Veritasium | UCHnyfMqiRRG1u-2MsSQLbXA | 200 | 15 | Veritasium | 2026-12-15T14:00:07+00:00 |
| Fireship | UCsBjURrPoezykLs9EqgamOA | 200 | 15 | Fireship | 2026-12-21T20:12:46+00:00 |
| TED | UCAuUUnT6oDeKwE6v1NGQxug | 200 | 15 | TED | 2026-12-21T16:00:30+00:00 |

- Always 15 entries (the feed is capped at the latest 15 videos). Namespaces: Atom (default), `yt:` = `http://www.youtube.com/xml/schemas/2015`, `media:` = `http://search.yahoo.com/mrss/`.
- Fields present in an entry (checked on the first entry of each feed): `title`, `published`, `updated`, `yt:videoId`, `yt:channelId`, `link@href` (`https://www.youtube.com/watch?v=ID`), `media:group/media:title`, `media:group/media:description` (full text), `media:group/media:thumbnail`, `media:group/media:community/media:statistics@views` (a view count, e.g. `6092`, `205089452`).
- **Length is NOT in the feed.** No duration or length tag in any entry. Get it from the watch page (1d).
- One observed quirk: a Short appears in the feed with `link` = `https://www.youtube.com/shorts/ID` (MrBeast entry). So a feed link containing `/shorts/` is a Short marker (observed on one entry; not tested across all).

### 1b. Pasted link to channel id (no key)

Work from the link text first, then fetch the page only if needed.

| Pasted form | Rule |
|---|---|
| `youtube.com/channel/UCxxxxxxxxxxxxxxxxxxxxxx` | id is the 24-char `UC...` after `/channel/`. No fetch. |
| `youtube.com/watch?v=ID` / `youtu.be/ID` / `/shorts/ID` / `/live/ID` | Video id. Fetch `https://www.youtube.com/watch?v=ID`, read the channel id from the `"channelId":"UC..."` in the player JSON (or `videoDetails.channelId`). |
| `youtube.com/@handle` | Fetch the page, take `<link rel="canonical" href="https://www.youtube.com/channel/(UC[\w-]{22})">`. |
| `youtube.com/c/name` or `/user/name` | Fetch the page, same canonical rule. |

Exact text to look for in the channel page: `<link rel="canonical" href="https://www.youtube.com/channel/UC...">`. Use the canonical match **first**. Do not use the first `"channelId"` or `"browseId"` in the page: those can belong to a featured or related channel. The test showed this: for @MrBeast the first `"channelId"` pointed to another channel ("Tastebuds"); the canonical tag gave the right one.

Results (canonical rule, 18 handles): 17 resolved, feed 200 for each. `@BloombergTV` returned 404 (not a channel at that handle). Canonical id and feed author matched for all 17. Example: `@TechnicalGuruji` → UCOhHO2ICt0ti9KAh-QHvttQ, feed author "Technical Guruji".

### 1c. Short vs live vs normal video

- **Live:** fetch `https://www.youtube.com/channel/UC.../live`. If it redirects to `watch?v=ID` the channel is live now. If the final URL stays on `/channel/.../live`, nothing is live (observed for @BBCNews, @DWNews, @ndtv, @CNBCtelevision: all stayed on `/live`, i.e. none live at test time). In the watch page, `videoDetails.isLiveContent == true` marks a stream (`isLive` was null in every test; `isLiveContent` is the field to use). Upcoming streams: `videoDetails.isUpcoming`.
- **Short:** the reliable Short list is the channel's Shorts tab: `https://www.youtube.com/channel/UC.../shorts`. Ids are in `/shorts/ID` links. Tested on 5 channels: 2 Short ids each (e.g. @TechnicalGuruji `mM91a4C96Jg`, `CC0v1G_b-Hw`). Also the feed link rule in 1a.
- The `/shorts/ID` URL test was **blocked**: it redirected (302) to `https://www.google.com/sorry/index?...`, which is YouTube's automated-traffic page. So `/shorts/ID` cannot be used as a test from this connection right now. Treat it as UNVERIFIED.
- `microformat.playerMicroformatRenderer.isShortsEligible` is **not** a Short marker: it was true for 65-second and 162-second normal videos too. Do not use it alone.
- Length as a helper only: Shorts seen were 60 to 98 s; normal videos were 54 s (a Short-length MrBeast video) to 1407 s. Use the Shorts tab, not length.

### 1d. Length without a key

Fetch `https://www.youtube.com/watch?v=ID` (plain GET, no key). Parse the JSON after `ytInitialPlayerResponse` (`json.JSONDecoder().raw_decode` starting at the first `{` after the name). Field: `videoDetails.lengthSeconds` (a string of seconds). Tested on 6 videos: values returned (e.g. 54, 65, 319, 1407, 162, 320). Also `videoDetails.title`, `viewCount`, `isLiveContent`, `channelId`, `shortDescription`; `playabilityStatus.status == "OK"`.

## 2. YouTube transcripts

### 2a. How `youtube-transcript-api` (v1.2.6, MIT, Python ≥3.8) gets them today

Read from the installed PyPI package (`youtube_transcript_api/_transcripts.py`, `_settings.py`, `_api.py`). The GitHub raw paths returned 404, so the PyPI wheel is the source used.

1. `GET https://www.youtube.com/watch?v={video_id}` with `Accept-Language: en-US` (set on the session in `_api.py`). Follow consent: if the HTML contains `action="https://consent.youtube.com/s"`, set cookie `CONSENT=YES+<value of name="v" value="...">` and fetch again.
2. From the HTML, take the key with regex `"INNERTUBE_API_KEY":\s*"([a-zA-Z0-9_-]+)"`. If missing and `class="g-recaptcha"` is present, raise IpBlocked.
3. `POST https://www.youtube.com/youtubei/v1/player?key={api_key}` with JSON body `{"context": {"client": {"clientName": "ANDROID", "clientVersion": "20.10.38"}}, "videoId": "<id>"}`.
4. Check `playabilityStatus` (`LOGIN_REQUIRED` + bot reason → RequestBlocked; `ERROR` + `VIDEO_UNAVAILABLE` → VideoUnavailable; other → VideoUnplayable).
5. Read `captions.playerCaptionsTracklistRenderer.captionTracks`. Missing → TranscriptsDisabled.
6. Each track has a `baseUrl`; fetch it and parse the timed text (XML `<text>` elements; `<s>` tags stripped unless formatting kept).
- Retries: `urllib3.Retry` on status 429 only (`_api.py`). Proxy support exists for blocked IPs.

### 2b. Measurement (30 videos, 10 channels, 3 newest from each channel's feed)

Channels: @BBCNews, @DWNews (news); @veritasium, @SciShow (science); @Investopedia, @CNBCtelevision (finance); @Fireship, @LinusTechTips (tech); @ndtv, @TechnicalGuruji (India). Spacing 7 s between videos. The library's `list()` then `fetch()` on the first track (manual English preferred).

| Result | Count |
|---|---|
| Videos tested | 30 |
| Track list returned | 26 (87%) |
| Transcript fetched successfully | 24 (80%) |
| Manual (human-made) English track present | 6 (all from @veritasium, @SciShow, @CNBCtelevision) |
| English track (auto or manual) present | 25 |
| Only auto-generated tracks | 20 |

Languages seen: English (auto and manual), Hindi auto (DW video `kgBiG5W-OfU`), Arabic, Bangla, Dutch, French, German, Hebrew (`iw`) auto-generated on a few Investopedia/NDTV/TechnicalGuruji videos. Some videos list 6+ auto-translated languages.

Failures (messages as the library prints them):
- `TranscriptsDisabled`: "Subtitles are disabled for this video" (2 @ndtv videos).
- `IpBlocked`: "YouTube is blocking requests from your IP" (2 videos at fetch time: one @ndtv, one @TechnicalGuruji). This is intermittent and matches the Shorts "sorry" block in 1c.
- `OSError`: "Could not find a suitable TLS CA certificate bundle, invalid path: ...\lib\certifi\cacert.pem" (2 @TechnicalGuruji videos). This is a local setup error on this PC (a certifi path problem in the scratch install), **not** a YouTube result. Re-test before trusting the 2 missing rows.

Share of recent videos with a transcript from this connection: about 80% (24/30), with the caveat that 2 of the 6 failures are local. Once YouTube blocks the IP the rate falls to zero; the app must handle `IpBlocked` as a normal outcome.

## 3. Podcasts

### 3a. iTunes Search and Lookup (no key)

- Search: `GET https://itunes.apple.com/search?term=TEXT&entity=podcast&limit=5&country=IN` → JSON `{resultCount, results[]}`. Tested: 200.
- Fields in a show result: `collectionId`, `collectionName`, `artistName`, `feedUrl`, `trackCount`, `genres`, `primaryGenreName`, `releaseDate`, `collectionViewUrl`, `artworkUrl600`, `trackId`, `kind`, `wrapperType`.
- Lookup: `GET https://itunes.apple.com/lookup?id=COLLECTIONID&entity=podcastEpisode&limit=N`. Results[0] is the show, the rest are episodes with `trackName`, `releaseDate` (ISO), `trackTimeMillis` (length in ms), `episodeUrl` (the audio file), `episodeFileExtension`, `description`, `shortDescription`, `episodeGuid`, `feedUrl`, `closedCaptioning`.

Show → feedUrl, 8 tested (queries and results):
| Query | Show found | feedUrl |
|---|---|---|
| Joe Rogan Experience | The Joe Rogan Experience | https://feeds.megaphone.fm/GLT1412515089 |
| Lex Fridman Podcast | Lex Fridman Podcast | https://lexfridman.com/feed/podcast/ |
| Huberman Lab | Huberman Lab | https://feeds.megaphone.fm/hubermanlab |
| Stuff You Should Know | Stuff You Should Know | omnycontent RSS (long URL, in pod1.json) |
| Radiolab | Radiolab | https://feeds.simplecast.com/EmVW7VGp |
| The Daily | The Daily (NYT) | https://feeds.simplecast.com/Sl5CSM3S |
| Freakonomics Radio | Freakonomics Radio | https://feeds.simplecast.com/Y8lFbOT4 |
| Hard Fork | Hard Fork (NYT) | https://feeds.simplecast.com/6HKOhNgS |

### 3b. Spotify link → show's open feed

Steps:
1. Spotify oEmbed: `GET https://open.spotify.com/oembed?url=https%3A%2F%2Fopen.spotify.com%2Fshow%2FID` → JSON with `title`, `html` (iframe), `thumbnail_url`, `provider_name`. **Warning:** for a `/show/` link the `title` is the **latest episode's** title, not the show name (e.g. Joe Rogan returned "#2599 - Lucy Biggers"; Lex Fridman returned "#507 – Anthropic, Claude, Claude Code, AI Agents & the Future of Programming"). So oEmbed gives an episode title, not a show name.
2. Search iTunes with that title (or the show's name from the link's iframe) and take `feedUrl` of the best show match.
3. Confirm same show: fetch the candidate feed and check that the oEmbed title equals an item `<title>` in its first 50 items (normalise by removing non-alphanumerics). Tested for 3 of 4 IDs: Joe Rogan (feed had "#2599 - Lucy Biggers"), Lex Fridman (feed had the "#507" title), Huberman (feed had "How Psychedelics Change Your Brain | Dr. Gül Dölen"). All three matched.

Spotify show IDs: the 4 IDs I tried directly. 3 returned 200 and matched their feeds. `0ofXAdFIQQRsCYj9654OnB` (Stuff You Should Know) returned 500 from oEmbed: UNVERIFIED as an ID. Radiolab, The Daily, Freakonomics Radio and Hard Fork: no Spotify show id found (search returned none). **UNVERIFIED** — the app must not depend on these until confirmed. Spotify episode links: a probe with a made-up-looking episode id returned no usable result; not settled.

"Only on Spotify" shows: none found. Web search says Spotify's exclusivity strategy largely ended (2023 to 2024); Call Her Daddy was described on Spotify's newsroom as exclusive, status today UNVERIFIED. Treat "Spotify only" as a rare case: the app should ask for an RSS link or fall back to the Spotify page text.

### 3c. `podcast:transcript` in 25 feeds

25 feeds from iTunes search (one top result per genre query; list in pod2.json). All 25 returned 200.
- 8 of 25 feeds carry at least one `<podcast:transcript>` in their first 20 items.
- Feeds with transcripts: Health Wealth (all 20 items), The Greatest True Crime Stories (20), The Times of India Podcast (20), AI in Education Podcast (19), Sleepy Stories (20), Zero: The Climate Race (20), The 80,000 Hours Podcast (14), Movies.Film.Cinema (4).
- Formats seen (the MIME `type` attribute): `application/x-subrip` and `application/srt` (SRT), `text/vtt` (WebVTT), `text/plain` (TXT). **No `application/json` and no `text/html` were seen** in this sample. JSON is a valid type per the podcast namespace spec, but not measured here.
- Element form: `<podcast:transcript url="..." type="text/vtt" language="en" />`. Some feeds have several per episode (`text/vtt` plus `application/srt` plus `text/plain`).

### 3d. Standard fields

Namespaces: iTunes `http://www.itunes.com/dtds/podcast-1.0.dtd`, Podcast Index `https://podcastindex.org/namespace/1.0`, content `http://purl.org/rss/1.0/modules/content/`.
- Length: `<itunes:duration>`, either seconds or `H:MM:SS` / `MM:SS`. Seen as "49:47", "00:13:40", "1674" in real feeds.
- Episode number: `<itunes:episode>` (and `<itunes:season>`). Seen on some feeds only.
- Description: `<description>` (plain), `<itunes:summary>`, `<itunes:subtitle>`, `<content:encoded>` (HTML, full notes). Seen on most feeds.
- Date: `<pubDate>` (RFC 822). Enclosure: `<enclosure url type length>` (audio file).
- Episode type: `<itunes:episodeType>` (full, trailer, bonus).
- Parse with ElementTree, namespaces above. Feed root: `./channel/item`.

## 4. Blogs: finding the feed from a page link

Order to try for a site URL (the app should stop at the first valid feed):
1. Fetch the homepage. Find `<link rel="alternate" type="application/rss+xml">` or `application/atom+xml` (regex on `<link` tags containing `rel="alternate"` and `+xml`). Use the `href` (resolve relative URLs).
2. `<meta name="generator">` tells the platform (Ghost, WordPress, Hugo). Use it to pick the path below.
3. Common paths, in this order: `/feed/`, `/feed`, `/rss.xml`, `/index.xml` (Hugo), `/atom.xml`, `/feed.xml`, `/rss`.
4. Substack: `https://NAME.substack.com/feed` or on a custom domain `https://DOMAIN/feed` (Substack serves RSS at `/feed`).
5. Medium: `https://medium.com/feed/@name` or `https://medium.com/feed/PUBLICATION`.
6. A feed is valid when it parses as XML, its root is `rss` or `feed` (Atom) or `RDF`, and it has at least one `item` or `entry`.

Tested 12 sites:
| Site | Platform (meta) | Link tag | Working feed | Result |
|---|---|---|---|---|
| simonwillison.net | none | yes | /atom/everything/ | 200, Atom, 30 entries |
| blog.cloudflare.com | EmDash (meta) | yes | /rss/ | 200, RSS2, 20 items |
| daringfireball.net | none | yes | /feeds/main | 200, Atom, 48 |
| kottke.org | none | yes | feeds.kottke.org/main | 200, Atom, 60 |
| github.blog | none | yes | blog.github.com/feed/ | 200, RSS2, 10 |
| go.dev/blog | none | yes | /blog/feed.atom | 200, Atom, 10 |
| lennysnewsletter.com | Substack | yes | /feed | 200, RSS2, 20 |
| ghost.org/blog | Ghost 6.84 | yes | /resources/rss/ | 200, RSS2, 15 |
| gohugo.io | Hugo 0.173.0 | **no** | /index.xml | 404 for /feed/, /feed, /rss.xml; 200 for /index.xml, RSS2, 24 |
| medium.com/@ev | — | — | /feed/@ev | home 403; feed request raised an exception (no status). UNVERIFIED |
| wordpress.org/news | WordPress 7.3-alpha | yes (3) | /feed/ | 200, RSS2, 10 |
| paulgraham.com | none | yes | aaronsw.com/2002/feeds/pgessays.rss | 200, RSS2, 219 (link points off-site) |

Notes: 11 of 12 working feeds came from the link tag or the first common path. Hugo has no link tag, so the path list is needed. Medium is not reachable from this connection; treat Medium as UNVERIFIED. Do not assume a `/feed` on Medium works without a test.

## 5. Newsletters by mail (Gmail IMAP)

### 5a. Gmail: app passwords and IMAP (Google's own pages, read 22 Dec 2026)

- Google's app-password page (support.google.com/accounts/answer/185833) says: an app password is a 16-digit passcode; **app passwords can only be used with accounts that have 2-Step Verification turned on**; and "App passwords aren't recommended and are unnecessary in most cases" (wording as fetched today). It also says to remove app passwords you no longer use.
- Gmail's IMAP page (support.google.com/mail/answer/7126229) says: Gmail "no longer supports third-party apps or devices which require you to share your Google username and password" and, since January 2025, IMAP is always on (the Enable/Disable toggle is gone). It also says to use an app password if 2-Step is on.
- So, with 2-Step Verification on, app passwords are still described as working as of today. Whether they still work in **December 2026** cannot be confirmed from a present-day page: **UNVERIFIED for that date**. Build the app so the login method can be changed without a rewrite.
- Must switch on first: 2-Step Verification on the Google account (required for app passwords).
- IMAP server: `imap.gmail.com`, port **993**, SSL/TLS on connect. Reachability tested: server greeting "* OK Gimap ready ..." on 993 TLS (no login attempted).
- Steps for the new free account: turn on 2-Step Verification, create an app password (label "Mail"), keep the 16 characters in the app's secure storage. Do not use the main account password.

### 5b. Mail library for Android (2026)

- Candidates: **Angus Mail** (`org.eclipse.angus:angus-mail`), the successor to Jakarta Mail (Eclipse Angus project), and **Jakarta Mail** (`com.sun.mail:jakarta.mail`).
- Maven Central (checked):
  - `org.eclipse.angus:angus-mail` latest = **2.1.0-M1** (lastUpdated 2025-09-23). Latest release is a milestone; check for a stable version before pinning. Parent POM `org.eclipse.angus:all:2.1.0-M1` lists licences **EPL 2.0** and **GPL2 with Classpath Exception** (plus an EDL 1.0 entry, truncated in the output).
  - `com.sun.mail:jakarta.mail` latest = **2.0.2** (2025-07-29). Jakarta Mail 2.0.x is the Jakarta EE line (EPL 2.0 / GPL2+CPE, from its licence header).
  - Android-specific artifacts from the same project: `com.sun.mail:android-mail` = **1.6.8** and `com.sun.mail:android-activation` = **1.6.8** (both 2025-07-29). Their POM says packaging is the group's `android` parent; no `<licenses>` in the POM itself and its parent did not list one (UNVERIFIED licence for the android artifacts; they are JavaMail builds under the same licences).
- Known Android problems (from experience, **not yet verified in this session**): the desktop JavaMail jars need `javax.activation`/`jakarta.activation` which Android does not ship, so add the activation artifact (`com.sun.mail:android-activation` or `org.eclipse.angus:angus-activation` 2.1.0-M1) or the app crashes with `NoClassDefFoundError`; the `android-mail` build exists for this reason. Reflection-based providers and the Java 8+ APIs need R8/ProGuard keep rules. Mark these UNVERIFIED until built.
- Recommendation for the PRD: use `com.sun.mail:android-mail:1.6.8` + `com.sun.mail:android-activation:1.6.8` (designed for Android), or Angus Mail 2.x if a stable release is out. Verify the build on a device before the PRD depends on it.

### 5c. Other free providers with IMAP + app password (compared)

| Provider | IMAP host, port | Greeting test (no login) | App password page |
|---|---|---|---|
| Gmail | imap.gmail.com, 993 SSL | OK | Google help 185833 (see 5a) |
| Yahoo Mail | imap.mail.yahoo.com, 993 SSL | "* OK Welcome! IMAP Server up and ready" | help.yahoo.com/kb/SLN15241 says third-party apps need a generated app password |
| Zoho Mail (free) | imap.zoho.com 993 SSL; imap.zoho.in also answered | OK (Zoho IMAP4rev1) | zoho.com/mail/help/imap-access.html lists imap.zoho.com:993 SSL for free personal accounts; note says free plan only in selected data centres |

Outlook.com personal accounts are not compared: Microsoft has moved IMAP to OAuth and basic login is retired. Not tested here, so it is excluded. Proton needs a paid Bridge. Fastmail is paid. So Yahoo and Zoho are the two to compare, plus Gmail.

### 5d. Fetch only new messages (IMAP)

Per mailbox, store `UIDVALIDITY` and `last_uid`:
1. `LOGIN` (app password), `SELECT INBOX` (or the label/folder).
2. Read `UIDVALIDITY` and `UIDNEXT` from the SELECT response. If the stored `UIDVALIDITY` differs, all stored UIDs are invalid: re-sync from scratch and reset `last_uid`.
3. If `UIDNEXT - 1 <= last_uid`: nothing new, stop.
4. `UID FETCH (last_uid+1):* (UID FLAGS ENVELOPE BODY.PEEK[HEADER.FIELDS (List-Unsubscribe List-Unsubscribe-Post List-ID Subject From)])`. Use `BODY.PEEK` so the mail is not marked read. Skip any UID equal to `last_uid` (IMAP returns the last message when the range is empty).
5. Store `last_uid = highest UID fetched`.
- `SINCE` is date-based (day resolution, timezone-dependent). Use it only for the first sync cap (e.g. `UID SEARCH SINCE 01-Dec-2026`), never for incremental sync.
- RFC 3501 defines UIDVALIDITY, UIDNEXT and SELECT responses (sections 2.3.1.1 and 6.3.1 in the RFC). Newer servers implement RFC 9051 (IMAP4rev2); the commands above are the same. Gmail's server greeting confirmed IMAP is reachable.
- Use IDLE (RFC 2177) only while the app is in the foreground. Background sync: periodic poll.

## 6. Newsletter mechanics

### 6a. List headers (RFC 2369, RFC 8058, RFC 2919)

- `List-Unsubscribe: <https://...>, <mailto:list@host?subject=unsubscribe>` (RFC 2369, checked in the RFC text). Angle-bracketed URIs. A `mailto:` needs the user to send mail, so not automatic.
- `List-Unsubscribe-Post: List-Unsubscribe=One-Click` (RFC 8058). The RFC says this header **MUST** contain exactly that pair, the mail **MUST** have a valid DKIM signature covering the headers, and the HTTPS URL receives an **HTTPS POST** with body `List-Unsubscribe=One-Click`. The RFC says the POST is a one-click request and should not need a confirmation page.
- **What a one-tap stop may do safely:** POST to the `https:` URI in `List-Unsubscribe`, only when `List-Unsubscribe-Post: List-Unsubscribe=One-Click` is present and the mail's DKIM passed. Do not GET the link (GET may open confirmation pages or trigger side effects). Do not follow `mailto:` without the user's approval (sending mail is a permission action). Show the user the sender name and the action before POST, and log it.
- `List-ID: <list.example.com>` (RFC 2919): identifies the mailing list. Use it to group mail from one newsletter, even when the sender address changes.

### 6b. "Please confirm your subscription" mail: plain rules

Apply to subject and body text (case-insensitive). A match means "needs user action", not "unsubscribe".
- Subject matches any of: `confirm your subscription`, `confirm subscription`, `please confirm`, `confirm your email`, `verify your email`, `verify your subscription`, `activate your subscription`, `complete your subscription`, `one more step`, `confirm you want`, `confirm your sign up`.
- Body (first 800 chars of text) matches a confirm link word near a URL: `confirm`, `verify`, `activate`, `yes, subscribe`, `click to confirm` followed by an `https://` link.
- Phrasings are not tested against live mail: the list is a starting set, **UNVERIFIED against real newsletters**. Test on the user's mail before relying on it.

### 6c. "View in browser" links

- Text matches (case-insensitive): `view in browser`, `view this email in your browser`, `view online`, `read online`, `view as web page`, `having trouble viewing`. The link is the `<a href>` whose text (or nearby text) matches.
- Observed on the archive pages tested: none of the Substack, TLDR or Buttondown pages showed these phrases on their archive pages (those pages are the archive, not a single mail). Their mail bodies were not tested: UNVERIFIED.

### 6d. Newsletter archive pages (6 fetched, what separates the items)

| Page | Status | Item structure (what separates items) |
|---|---|---|
| lennysnewsletter.com/archive (Substack) | 200, 273 KB | 25 post links `href="/p/slug"`; item blocks are `div.pencraft pc-display-flex pc-flexDirection-column` (67 repeats) with `a.link-*` titles; no `<article>`. |
| newsletter.pragmaticengineer.com/archive (Substack) | 200 | 24 `/p/` links; same `pencraft` blocks (64 repeats). |
| bensbites.com/archive (Substack) | 200 | 24 `/p/` links; same `pencraft` blocks (65 repeats). |
| tldr.tech/tech | 200 (redirects to tldr.tech/) | 50 `<article class="kf-row">` items, each with `kf-row-line1`, `kf-row-meta`, `kf-row-action`. Items are the best separator. Title `TLDR - A Byte Sized Daily Tech Newsletter`. |
| tldr.tech/ai | 200 | No item list; landing page with FAQ JSON-LD (`Question`, `Answer`). Not an archive. |
| buttondown.com/hillelwayne/archive | 200, 40 KB | 20 items: `div.email` with `div.email-image` and `a.email-link` each. No `<time>`. |
| theneurondaily.com/archive | 200, 404 KB | 12 `<time>` elements; item links are `/p/` style (12 unique). Repeated class `h-7 w-7 rounded-full` is an avatar, not the item. Items: find `<time>` near `a` link. |
| ben-evans.com/newsletter | 200 | Squarespace blocks `sqs-block-content` (27), no `<article>`, no `<time>` in the list. Not a list of issues; items need text parsing. |

Rules that held across the pages:
- Substack archive: find `a[href*="/p/"]`, unique, skip `/p/comments` and share links. Date and title in the same block.
- TLDR: `article.kf-row` per item; the link is `a.kf-row-action`; the date is in `kf-row-meta`.
- Buttondown: `div.email` per item; title in `a.email-link`.
- Failing pages: platformer.news/archive (404), stratechery.com (403), thehustle.co/archive (403), morningbrew.com/daily (403), tldr.tech/tech redirected to home. Not used.

## Sources

- YouTube RSS feed: https://www.youtube.com/feeds/videos.xml (tested)
- YouTube channel canonical tags and /live, /shorts tabs: https://www.youtube.com/channel/ (tested)
- youtube-transcript-api 1.2.6 (PyPI wheel source): https://pypi.org/project/youtube-transcript-api/ (source read from installed package)
- iTunes Search and Lookup: https://itunes.apple.com/search, https://itunes.apple.com/lookup (tested)
- Spotify oEmbed: https://open.spotify.com/oembed (tested)
- Google app passwords: https://support.google.com/accounts/answer/185833 (fetched 22 Dec 2026)
- Gmail IMAP / other clients: https://support.google.com/mail/answer/7126229 (fetched 22 Dec 2026)
- Yahoo app password: https://help.yahoo.com/kb/SLN15241.html (fetched)
- Zoho IMAP: https://www.zoho.com/mail/help/imap-access.html (fetched)
- Maven Central: https://repo1.maven.org/maven2/com/sun/mail/android-mail/ , https://repo1.maven.org/maven2/org/eclipse/angus/angus-mail/ , https://repo1.maven.org/maven2/com/sun/mail/jakarta.mail/ (fetched)
- RFC 2369: https://www.rfc-editor.org/rfc/rfc2369.txt ; RFC 8058: https://www.rfc-editor.org/rfc/rfc8058.txt ; RFC 2919: https://www.rfc-editor.org/rfc/rfc2919.txt ; RFC 3501: https://www.rfc-editor.org/rfc/rfc3501.txt (fetched)
- Newsletter archives: https://www.lennysnewsletter.com/archive , https://newsletter.pragmaticengineer.com/archive , https://www.bensbites.com/archive , https://tldr.tech/ , https://buttondown.com/hillelwayne/archive , https://www.theneurondaily.com/archive , https://www.ben-evans.com/newsletter (fetched)
- Blog feeds listed in section 4 (each tested)
- Web search (Spotify IDs and exclusives): no primary sources used for the claims; search results only.

## Not settled

- Gmail app passwords in December 2026: current Google pages only. UNVERIFIED for that date.
- Spotify show IDs for Radiolab, The Daily, Freakonomics Radio, Hard Fork; Stuff You Should Know ID returned 500. UNVERIFIED.
- Spotify-only shows: none found. Call Her Daddy's exclusive status today UNVERIFIED.
- Medium feeds: not reachable from this connection (403 on homepage, feed request failed).
- Shorts detection via `/shorts/ID`: blocked by Google's automated-traffic page during the test. Use the channel Shorts tab and feed link instead; re-test later.
- Transcript measurement: 2 of 6 failures were a local certifi path error (`OSError`); 2 were YouTube `IpBlocked` at fetch time. Re-run the 2 TechnicalGuruji videos before the number is final.
- Transcript formats `json` and `html` in `podcast:transcript`: not seen in 25 feeds. UNVERIFIED.
- Android library problems (activation, R8 rules) listed from experience, not built. UNVERIFIED.
- Mail-confirmation phrase list and "view in browser" wording: not tested on real subscription mail. UNVERIFIED.
- Angus Mail/Jakarta Mail licence exact text: parent POM read partially. Confirm the full EDL/BSD line before publishing.
