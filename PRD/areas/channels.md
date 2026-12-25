# Channels

The YouTube channels, blogs, podcasts, forums and newsletters I pick. Everything new from them is listed, best fit on top. Judging items and making cards is the research area's work (`05-rules.md`, 6).

**How it fits together**

- `:core` `feeds/`: `FeedReader`, `SourceFinder`, `ForumReader`, `NewOnes`, `Videos`, `SourceSuggest`. `mail/`: `MailBox`, `ImapBox`, `Confirm`, `Unsubscribe`, `SplitIssue`.
- `:data`: `action/SourceActions.kt`, `query/ChannelQueries.kt`, `LongReader.kt`, `work/MailStep.kt`.
- `:app`: `ui/following/` (add a source, sources, newsletters).

## Requirements

### I7.1 · Follows the channels, blogs, podcasts and forums I pick, from a link or a name
Must · covers I7-01, I7-02, I7-03

**What happens.** I share a link or type a name. `SourceFinder` turns it into a feed and `FollowSource` adds it, on its own or under a topic. It is checked a few times a day. The first time only the 3 newest are taken, and nothing older ever. The ready plans on tech, AI, science and money come with up to four free channels and podcasts each, in English, and Hindi where good ones exist, picked for depth, not for reach.

| What I give | Feed | `kind` |
| --- | --- | --- |
| `youtube.com/channel/UC…` | `https://www.youtube.com/feeds/videos.xml?channel_id=UC…` | `YOUTUBE` |
| `/@handle`, `/c/`, `/user/` | the page's `<link rel="canonical" href="…/channel/UC…">`, never the first `channelId` | `YOUTUBE` |
| a video, `youtu.be`, `/shorts/`, `/live/` | `channelId` in the watch page | `YOUTUBE` |
| `/playlist?list=ID` | `…/feeds/videos.xml?playlist_id=ID` | `YOUTUBE` |
| Spotify show | name from the page's `og:title`, then iTunes search | `PODCAST` |
| Spotify episode | oEmbed `title`, then iTunes search `entity=podcastEpisode` | `PODCAST` |
| `podcasts.apple.com/…/id123` | iTunes lookup `feedUrl` | `PODCAST` |
| Substack; WordPress | `/feed`; `/feed/` | `FEED` |
| Medium | `medium.com/feed/@name` or `/feed/publication` | `FEED` |
| `github.com/owner/name` | `…/releases.atom` | `FEED` |
| Hacker News | Algolia `search_by_date?tags=story&numericFilters=points>50` | `FORUM` |
| Lobsters | `/hottest.json`, `/t/tag.json` | `FORUM` |
| Discourse | `/latest.json`, a category's `.json` | `FORUM` |
| Stack Exchange tag | API `questions?tagged=…&site=…&sort=creation` | `FORUM` |
| `bsky.app/profile/name` | the same plus `/rss` | `FEED` |
| a feed | itself | `FEED`, or `PODCAST` with audio |
| another page | its `rel="alternate"` feed link, then `/feed/`, `/feed`, `/rss.xml`, `/index.xml`, `/atom.xml`, `/feed.xml`, `/rss` | `FEED` |
| a name | iTunes podcast search and the YouTube handle (spaces removed); if both are empty, a web search for "name blog", top 3 pages | as found |

**What I see.** Under "Sources you picked", **Add a source**: a field "A link or a name". Several matches: up to 5 rows without pictures: title, "YouTube channel", "Podcast", "Blog", "Forum" or "Bluesky account", "Last post 3 days ago". Messages:
- "Reddit closed its feeds. I can look at it through web searches instead." **Follow it as a topic** (`PlanTopic`, "what people say on r/name").
- Spotify music: "I can follow podcasts there, not music."
- "I couldn't find this show's open feed. It may be only on Spotify. Paste its RSS link if it has one."
- "I couldn't find a feed there."
- "You already follow Fireship."

**Also.** **Look** stands beside the field, "Looking…" shows while it looks, and a newly followed source is read at once. **Add many**, there and under **Bring things in**, takes a pasted list (one address or name a line), an OPML file, or the `subscriptions.csv` of a Google Takeout, also in its zip: "34 found", "2 I couldn't read", "5 you follow already", then **Follow all 34**, one log line and one Undo. Nothing is asked of any site before that yes, except for a line that holds only a name. The files are at most 5 MB and 500 entries. The download holds `following.opml`. A topic's page has **Add a source** under "Where it looks"; a source reached from there has **Not for this topic**; a source's page has "Topics" with **Add to a topic**. A source that stays broken says "No answer since 3 December." in its row and on its page; Today's line about quiet sources opens them by name, each with **Stop**, and then waits 30 days. A show that is only on Spotify offers **Follow it as a topic**. Sharing offers **Follow** also for a video, a site's home page, a forum and a repository. A plan that is ready and not followed stays on Following, folded: "Ready to follow · 19". A source's name on a card opens its page, where what is new comes best fit first, then **All from here** by date, 50 at a time; a site known only from a search gets its page then, and can be trusted or blocked.

**Limits.** `https` only. A block is never worked around (`02-architecture.md`, Network). Spotify and Medium are less tested; a failure gets the messages above.

**Without AI.** All of it.

**Without internet or money.** Adding needs a connection: "Needs a connection". Only the web search for a name can cost.

**Log and undo.** "Following Fireship", "Stopped Fireship". Undo takes it back.

**Costs.** Nothing, or one search.

**It passes when**
1. `youtube.com/channel/UCsBjURrPoezykLs9EqgamOA` gives the feed address with that id, with no page fetched.
2. `reddit.com/r/LocalLLaMA` and `open.spotify.com/track/x` give their messages and add nothing.
3. a new source with 15 entries lists 3; the next check of the same feed lists none.
4. starting a ready plan that has them follows its channels and podcasts too.
5. a channel added on the topic "Kotlin" brings its videos under Kotlin; **Not for this topic** leaves it followed.
6. an OPML file with 40 feeds, 2 of them followed already, gives 38 found and "Followed 38 sources"; one Undo takes them back.
7. a `subscriptions.csv` with 30 channels gives 30 YouTube sources without a request before the yes; an OPML file with an entity or 10,000 entries gives "That file can't be read."
8. a source that failed for eight days is listed with its date; after **Stop** the line on Today is gone.
9. a site from a search, blocked from its page, brings nothing the next night.

**For the builder.** `address` is the feed link, unique; id `Ids.from("source|" + address)`; `picked = true`. One feed is one source, however its address is written (`Urls.feed`), also when it comes in from a ready plan or a file. Following a `STOPPED` one makes it `ACTIVE`. With `topicId`, add `LOOKS_IN` from topic to source. Spotify: accept a feed only if one of its first 50 item titles equals the oEmbed title (letters and digits only, lower case); for a show, oEmbed gives the latest episode's title. `NewOnes`: first check = the 3 newest; later = entries published after `source.createdAt` minus 2 days; undated entries are new if no `item` has the key. Each check rewrites `seenAt` of items still in the feed, so they aren't forgotten and listed again. Forum items carry `points` and `comments`. The research area's feed step calls `NewOnes`, and `ForumReader` for `FORUM`.

### I7.2 · Says what a video or episode covers and whether it's worth my time
Should · covers I7-04, I7-05, I7-06

**What happens.** Every one gets its length, what it covers and one line on worth, from title and description. The whole transcript is read only when relevance + importance is 0.9 or more, or I tap **Read it for me**. A transcript comes from the feed's `podcast:transcript`, or from YouTube's captions (`research/channels-and-newsletters.md` 2a). Every video and episode found gets its length and line, not only the best 40. **Read it for me** is there only where a transcript can be had (a YouTube video, an episode with a transcript file) and hasn't been looked for.

**What I see.** "18 min" on the card. Without a transcript: "Going by its description." With one: the main points, each with its words quoted, and "Main points may be enough." or "Worth the whole 18 minutes if you follow What moves gold." After a try: "No transcript for this one. Going by its description." While it reads: "Reading it…"; offline: "Needs a connection".

**Limits.** 24,000 words. A consent page, a check for people, a sign-in demand or "too many requests" is a block: the host rests 24 hours, and I see the line above.

**Without AI.** Points are `Shorten.keySentences(transcript, 5)`; the worth line is "Fits What moves gold: gold price." or "From Fireship, which you follow." With no must-word and no source I picked, the line is "From Fireship, which I read for Making AI models efficient." or "Found by looking for Making AI models efficient."

**Without internet or money.** The description's version.

**Log and undo.** Nothing to log.

**Costs.** One `read_long`, about ₹0.15.

**It passes when**
1. relevance 0.5 and importance 0.3 fetches no transcript; 0.6 and 0.4 does.
2. an SRT file of two cues "Gold rose." and "Banks bought." gives the text "Gold rose. Banks bought."
3. a player answer `LOGIN_REQUIRED` gives the description's version and a rest for the host.
4. an episode without a transcript file has no **Read it for me** and says "Going by its description.";
5. a video whose captions can't be had says "No transcript for this one. Going by its description.", and the button doesn't come back.

**For the builder.** `feeds/Videos.kt`: `fun transcript(bytes: ByteArray, type: String): String` (SRT, VTT, plain); `fun seconds(watchHtml: String): Int?` (`ytInitialPlayerResponse.videoDetails.lengthSeconds`); `suspend fun captions(http: Http, videoId: String): String?` (manual English first, then automatic English, then any). Shorts (`/shorts/` in the link) aren't read. `LongReader.read(findingId, asked: Boolean)` (step `read` calls it for new ones, **Read it for me** on the card for asked ones) sets `seconds`, `worthTime`, `body`, `facts` with `store.quiet`; AI's quotes are checked as in `06-ai.md`.

### I7.3 · Suggests a source that keeps turning up in what I read
Should · covers I7-07

**What happens.** A site I opened 5 or more times in 30 days, from 2 or more topics, that has a feed, is offered.

**What I see.** "You read thehindubusinessline.com often. Follow it?" with "You opened 6 of its stories in 30 days." **Follow**, **Not now**.

**Where many write** (YouTube, Medium, GitHub, Substack, Apple Podcasts), the channel or author is counted, not the site, and **Follow this** on a card follows that one.

**Limits.** One in 14 days. Never a followed, stopped, blocked or declined site.

**Without AI.** Exactly the same.

**Without internet or money.** Waits for a connection to find the feed.

**Log and undo.** A yes logs as `FollowSource`.

**Costs.** Nothing.

**It passes when**
1. 5 opens from 2 topics give one ask; 9 from 1 topic give none.
2. a second site ready 3 days later waits.
3. 5 opens of one YouTube channel's videos from 2 topics ask for that channel by its name.

**For the builder.** `feeds/SourceSuggest.kt`: `fun pick(opens: List<Pair<String, String?>>, known: Set<String>): String?` (site, topic id). Opens are `signal` rows `OPENED` on findings. The ask is `FOLLOW_SOURCE` with `FollowSource(feed)`. The night's step `sources` asks it (PK-R14).

### I8.1 · Takes in newsletters, through an address of its own
Must · covers I8-01, I8-02, I8-05, I8-07

**What happens.** A free mailbox used for nothing else is read every 2 hours over IMAP with an app password. Nothing is ever sent. Each new sender becomes a source of kind `NEWSLETTER`. Paid newsletters are read the same way.

**What I see.** Under "Newsletters", also on Following with nothing followed yet: **Set up the mailbox**, a sheet:
1. "Make a new Gmail account. Use it for newsletters only."
2. "In that account, turn on 2-Step Verification."
3. "Open myaccount.google.com/apppasswords. Name it Mail. Copy the 16 letters."
4. "Paste them here." Fields **Address**, **App password**; button **Check it**.

Good (`status` `mail` ok): "It works. Use this address when you sign up." Refused: "The mailbox didn't let me in. Check the app password." Then the section shows the address with **Copy**.

A newsletter's row opens its page, with "Issues", newest first, each opening the whole issue, also one that brought nothing.

**Limits.** 20 MB a run; a single mail larger than that is skipped. A refused password isn't tried again until it is changed. Yahoo and Zoho work the same. The first read goes back 7 days.

**Without AI.** All of it.

**Without internet or money.** Waits. Free.

**Log and undo.** A new sender: "New newsletter: The Browser". Undo stops it.

**Costs.** Nothing.

**It passes when**
1. two mails with one `List-Id` from different senders make one source.
2. a second run over the same mailbox adds nothing.
3. an unknown sender's ordinary mail in spam is not taken; its confirm mail is.
4. an issue that brought no card is still listed on the newsletter's page and opens.

**For the builder.** `mail/MailBox.kt`: `interface MailBox { fun folders(): List<String>; fun validity(folder: String): Long; fun newAfter(folder: String, uid: Long, since: LocalDate, maxBytes: Long): List<Mail> }`, `class Mail(val uid: Long, val raw: ByteArray)`. `ImapBox`: port 993 TLS; host `imap.gmail.com`, `imap.mail.yahoo.com`, `imap.zoho.com` or `imap.zoho.in` by the address; folders opened read-only, `BODY.PEEK`. Keys `MAIL_ADDRESS`, `MAIL_PASSWORD` (PK-M2). Keep `counter` rows `mail.validity.<folder>`, `mail.uid.<folder>`, saved after each mail; a changed validity means read the last 7 days again. Folders: inbox and the one marked Junk or named Spam. `address` = "mail:" + `List-Id`, else the sender's address, lower case; `title` = sender's name. Wrong password: `status` "mail"; the refused line shows under Newsletters, and Log and status says none were checked.

### I8.2 · Splits an issue into its items, and keeps the whole issue readable
Should · covers I8-04

**What happens.** `SplitIssue` cuts an issue into items. Each goes through `05-rules.md`, 6 like any item, so a story that is also in the news becomes one card. The issue is kept as a page.

**What I see.** Cards from the newsletter, each with **Whole issue**. The issue: subject, sender, date, text and links. Where a picture was: **Show picture**.

**Limits.** Pictures load only when tapped. The app never opens a link from a mail; a link opens only on my tap. Sponsored items make no card.

**Without AI.** The rules. If they find fewer than 2 items in over 300 words and AI has no answer, the issue is one item.

**Without internet or money.** Rules work on what has arrived.

**Log and undo.** Nothing to log.

**Costs.** One `split_issue` when needed.

**It passes when**
1. three `h2` headings, each with a paragraph and a link: 3 items with those titles.
2. no headings, parts divided by two `hr`: 3 items.
3. a list of 5 lines, each starting with a link and having 15 words: 5 items.
4. a 900-word letter with one heading: 1 item, then `split_issue` is asked.

**For the builder.** `mail/SplitIssue.kt`: `fun clean(html: String): List<Block>`, `fun split(blocks: List<Block>): List<IssuePart>`. Algorithm:
1. jsoup: drop script, style, forms, hidden elements and 1-pixel images; keep other pictures as their address. Plain-text mails: paragraphs by blank lines.
2. Blocks in reading order: heading (`h1` to `h4`, or a bold line under 90 letters), rule, list line, paragraph. Drop a "view in browser" block; cut everything from the first "unsubscribe", "manage your preferences" or "you are receiving this" in the last third.
3. Cut before two or more headings. Fewer than 2 parts: cut at rules. Still fewer: two or more list lines or paragraphs that start with a link and have 15 words. A letter that can't be cut cleanly stays whole.
4. Title = the heading, else first 90 letters. Link = first link not about sharing. Drop parts under 12 words with no link. "sponsor", "advertisement" or "partner content" in title or first line: sponsored.

Each item: `url` = its link, else `mail:<id>#<n>`; `summary` = its text; `transcriptUrl` = `mail:<id>`, its issue's key. Page id `Ids.from("page|mail|<id>")`, `state = OK`, text in Markdown. The research step `judge` links finding to page (`HAS_PAGE`). The research area must never fetch the address of an item whose `transcriptUrl` starts "mail:"; kind `ISSUE_ITEM`.

### I8.3 · Shows a sign-up to confirm on Today, and stops a newsletter in one tap
Should · covers I8-03, I8-06

**What happens.** A confirm mail is spotted at the next look, at most 2 hours, and right away when I open the app. **Stop** ends reading at once. Then, one-click unsubscribe is posted when the mail allows it; otherwise the link opens in the browser.

**What I see.** On Today: "Confirm your sign-up for The Browser. Nothing arrives until you do." **Open**, **Not mine**. On a newsletter: **Stop**. After: "Stopped The Browser. Unsubscribe request sent.", "Stopped The Browser. Finish on the page that opened." or "Stopped The Browser. It has no unsubscribe link."

**Limits.** The app never opens a confirm link itself. Only my tap on **Stop** unsubscribes, never the in-app AI's `StopSource`. No mail is sent for a `mailto:` link.

**Without AI.** All of it.

**Without internet or money.** Reading stops at once. With no connection the post isn't queued: "Stopped. Tap Unsubscribe once you're connected."

**Log and undo.** "Stopped The Browser". Undo reads it again; an unsubscribe can't be taken back.

**Costs.** Nothing.

**It passes when**
1. subject "Please confirm your subscription" with an `https` link gives that link.
2. headers with `List-Unsubscribe-Post: List-Unsubscribe=One-Click`, an `https` address and `dkim=pass` give a post; without `dkim=pass`, the browser.

**For the builder.** `mail/Confirm.kt`: `fun link(subject: String, html: String): String?`: subject phrases in `research/channels-and-newsletters.md` 6b, and the first `https` link whose text has confirm, verify, activate or "yes, subscribe". `Source.confirmUrl` keeps it, cleared by **Open**, **Not mine**, the first real issue, or after 14 days. `mail/Unsubscribe.kt`: `fun way(listUnsubscribe: String?, post: String?, authResults: String?): Way` (`OneClick(url)`, `Browser(url)`, `None`). A newsletter source keeps the `https` link in `home` and "one-click" in `etag`. The post body is `List-Unsubscribe=One-Click`. It goes by `Http.send` with type `application/x-www-form-urlencoded`.

## Actions

| Action | What it changes | The line | Undo |
| --- | --- | --- | --- |
| `FollowSource` | new or revived source, `LOOKS_IN` link | "Following Fireship" | Yes |
| `StopSource` | `state = STOPPED` | "Stopped Fireship" | Yes, apart from an unsubscribe |

## Decided here

| Decision | Why |
| --- | --- |
| A YouTube consent page counts as a block | My data is safe |
| "Read it for me" needs no action: it only fills the app's own summary | Simpler |
| A newsletter's first read goes back 7 days | Costs less |
| Items without a link are never searched for one | Costs less |

## Packages

### PK-CH1 · Reading feeds
M · first · covers I7.1
- **Read:** `02-architecture.md` Shared parts; `core/text/Urls.kt`; `digest/Shorten.kt` with its test
- **Write:** `core/.../feeds/FeedReader.kt`, `FeedReaderTest.kt`
- **Do:** `FeedReader`, `Feed`, `FeedItem` as in Shared parts, with `NotAFeed`. RSS 2, RSS 1 (RDF), Atom, JSON Feed; `itunes:duration` (seconds, MM:SS, H:MM:SS), `podcast:transcript` (VTT, else SRT, else text), `content:encoded`, `media:description`. No external entities.
- **Passes when:** (1) RSS 2 item gives title, link, date. (2) RSS 1 reads. (3) Atom `yt:videoId` entry reads. (4) JSON Feed reads. (5) "01:02:03" gives 3723 seconds and the transcript link. (6) pubDate "Tue, 5 Jan 2027 9:00 IST" or "2027-01-05" reads; "soon" gives null; a future date becomes null. (7) Japanese text declared Shift_JIS, and a wrong declaration on UTF-8 bytes, read right. (8) link "/p/1" at `https://a.example/feed` gives `https://a.example/p/1`; an HTML page throws `NotAFeed`.
- **Check:** `./gradlew :core:test --tests "dev.oneapp.core.feeds.FeedReaderTest"`

### PK-CH2 · From what I typed to a feed
M · after PK-CH1, PK-R1, PK-R3 · covers I7.1
- **Read:** this file I7.1; `research/channels-and-newsletters.md` 1b, 3b, 4; `core/text/Urls.kt`
- **Write:** `core/.../feeds/SourceFinder.kt`, `SourceFinderTest.kt`
- **Do:** `class SourceFinder(http: Http, desk: SearchDesk) { suspend fun find(input: String): Found }`; `class Found(val choices: List<Choice>, val message: String?)`, `class Choice(val address: String, val title: String, val kind: SourceKind, val lastAt: Long?)`. Test with `FakeNet`.
- **Passes when:** I7.1, 1 and 2.
- **Check:** `./gradlew :core:test --tests "dev.oneapp.core.feeds.SourceFinderTest"`

### PK-CH3 · Forums and what counts as new
S · after PK-CH1 · covers I7.1
- **Read:** this file I7.1; `research/sources-tech.md` 2
- **Write:** `core/.../feeds/ForumReader.kt`, `NewOnes.kt`, `ForumReaderTest.kt`
- **Do:** `ForumReader.read(bytes: ByteArray, url: String): List<ForumPost>` for the four forum answers; `ForumPost(item: FeedItem, points: Int?, comments: Int?)`. Skip pinned topics. `NewOnes.of(items: List<FeedItem>, createdAt: Long, first: Boolean, seen: Set<String>): List<FeedItem>`.
- **Passes when:** I7.1, 3; a Discourse answer gives its reply count as `comments`.
- **Check:** `./gradlew :core:test --tests "dev.oneapp.core.feeds.ForumReaderTest"`

### PK-CH4 · Follow and stop
M · after PK-CH2, PK-R23 · covers I7.1, I8.3
- **Read:** this file I7.1, I8.3; `data/action/NoteActions.kt`, `Links.kt`
- **Write:** `data/.../action/SourceActions.kt`, `SourceActionsTest.kt`, `app/AppGraph.kt` (give it its section's arguments)
- **Do:** `FollowSource` calls `find`; one choice: add it; several: `CantDo("I found several. Pick one on Following.")`; none: its message. `StopSource` sets the state only.
- **Passes when:** following twice gives one source; undo of a stop makes it active.
- **Check:** `./gradlew :data:testDebugUnitTest --tests "dev.oneapp.data.action.SourceActionsTest"`

### PK-CH5 · Videos and transcripts
M · after PK-R1 · covers I7.2
- **Read:** this file I7.2; `research/channels-and-newsletters.md` 1d, 2a, 3c
- **Write:** `core/.../feeds/Videos.kt`, `VideosTest.kt`
- **Do:** the three functions in I7.2.
- **Passes when:** I7.2, 2 and 3.
- **Check:** `./gradlew :core:test --tests "dev.oneapp.core.feeds.VideosTest"`

### PK-CH6 · Reading a long one
M · after PK-CH5, PK-M3 · covers I7.2
- **Read:** this file I7.2; `06-ai.md`; `data/action/NoteActions.kt`
- **Write:** `data/.../LongReader.kt`, `LongReaderTest.kt`
- **Do:** as I7.2. The research step calls it for new videos and episodes.
- **Passes when:** I7.2, 1.
- **Check:** `./gradlew :data:testDebugUnitTest --tests "dev.oneapp.data.LongReaderTest"`

### PK-CH7 · Confirm and unsubscribe rules
S · first · covers I8.3
- **Read:** this file I8.3; `research/channels-and-newsletters.md` 6
- **Write:** `core/.../mail/Confirm.kt`, `Unsubscribe.kt`, `ConfirmTest.kt`
- **Do:** the two functions.
- **Passes when:** I8.3, 1 and 2.
- **Check:** `./gradlew :core:test --tests "dev.oneapp.core.mail.ConfirmTest"`

### PK-CH8 · Splitting an issue
M · first · covers I8.2
- **Read:** this file I8.2; `digest/Shorten.kt` with its test
- **Write:** `core/.../mail/SplitIssue.kt`, `SplitIssueTest.kt`
- **Do:** the algorithm. `Block(kind, text, links)`, `IssuePart(title, text, link, sponsored)`.
- **Passes when:** I8.2, 1 to 4 (case 4: one part returned).
- **Check:** `./gradlew :core:test --tests "dev.oneapp.core.mail.SplitIssueTest"`

### PK-CH9 · The mailbox
M · first · covers I8.1
- **Read:** this file I8.1; `research/channels-and-newsletters.md` 5d; `core/build.gradle.kts`
- **Write:** `core/.../mail/MailBox.kt`, `ImapBox.kt`, `ImapBoxTest.kt`
- **Do:** as I8.1. No code that sends. By hand: (1) set up a test mailbox, (2) send it a mail, (3) run a read, (4) see it is still unread.
- **Passes when:** the host for `x@zoho.in` is `imap.zoho.in`; no file in `mail/` contains "Transport" or "smtp".
- **Check:** `./gradlew :core:test --tests "dev.oneapp.core.mail.ImapBoxTest"`

### PK-CH10 · Mail into items
L · after PK-CH4, PK-CH7, PK-CH8, PK-CH9, PK-R4, PK-M2, PK-M3, PK-R22 · covers I7.3, I8.1, I8.2, I8.3
- **Read:** this file I7.3, I8.1 to I8.3; `data/work/TidyStep.kt`
- **Write:** `data/.../work/MailStep.kt`, `MailStepTest.kt`, `core/.../feeds/SourceSuggest.kt`, `app/AppGraph.kt` (`NightStep("mail")`, `FeedsStep("mail")`)
- **Do:** read, make sources, split (`Jobs.splitIssue` when allowed), save items and pages, set `confirmUrl`; `SourceSuggest.pick`. Writes use `store.quiet`, except a new sender: `store.write(By.APP, FollowSource(address))` that puts the source row itself. Ignore senders whose row is `STOPPED` or binned.
- **Passes when:** with a fake `MailBox`, I8.1, 1 to 3; I7.3.
- **Check:** `./gradlew :data:testDebugUnitTest --tests "dev.oneapp.data.work.MailStepTest"`

### PK-CH11 · Adding and listing sources
M · after PK-CH4, PK-AP2, PK-AP1 · covers I7.1, I7.2
- **Read:** this file I7.1, I7.2; `07-screens.md` Following; `app/ui/notes/NotesScreen.kt`
- **Write:** `app/.../ui/following/AddSourceSheet.kt`, `SourcesBlock.kt`, `data/.../query/ChannelQueries.kt`, `SourcesBlockTest.kt`
- **Do:** the field, the 5 rows, the messages, "Sources you picked" with `Age`. A tap on a source goes to `SourceOf(id)` (research PK-R19 draws it). PK-TP12 places the block.
- **Passes when:** pictures with 0 and 5 choices; a tap on a choice sends `FollowSource` with its address.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "dev.oneapp.app.ui.following.SourcesBlockTest"`

### PK-CH12 · Newsletters on screen
M · after PK-CH10, PK-CH11, PK-D1 · covers I8.1, I8.2, I8.3
- **Read:** this file I8.1 to I8.3; `07-screens.md` Today and Following; `app/ui/notes/NotesScreen.kt`
- **Write:** `app/.../ui/following/NewsletterBlock.kt`, `MailSetupSheet.kt`, `IssueView.kt`, `ConfirmCard.kt`, `NewsletterBlockTest.kt`
- **Do:** address with **Copy**, set-up, the issue page, the card for Today (PK-TP12 and PK-AP17 place them), **Stop** with `Unsubscribe.way`, and a mail read when the app opens if the last was over 10 minutes ago.
- **Passes when:** pictures of each; **Not mine** sends `StopSource`.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "dev.oneapp.app.ui.following.NewsletterBlockTest"`

### PK-R24 · Lists that aren't feeds
M · after PK-CH1 · covers R1.1
- **Read:** `areas/channels.md` PK-CH1; starter `core/.../research/First.kt`
- **Write:** `core/.../feeds/ListReader.kt`, `ListReaderTest.kt`
- **Do:** `object ListReader { fun read(bytes: ByteArray, url: String, title: String, today: LocalDate): Feed }`.
  - Starts `{` or `[`: the first list of objects found level by level. Title: first of `title`, `story_title`, `name`, `full_name`, `im:name.label`, `id` with a "/" in it, else the first sentence of `text` or `content`, 120 characters. Address: first of `html_url`, `url`, `link`, `story_url`, `canonical_url`, `primary_location.landing_page_url`, `doi`; Hugging Face and OpenRouter models: their page from the `id`; an object inside (`paper`, `post`, `story`) counts as the thing itself. Day: first of `created_at`, `createdAt`, `published_at`, `publishedAt`, `publication_date`, `published`, `created`; ISO, seconds or milliseconds. Text: `description`, `summary`, `abstract`, `text`.
  - Two comma-separated columns with a day in front (FRED): one item, title "10-year real yield: 2.11", text "2.11 on 4 January, 2.05 a month before.", key with the day.
  - A web page: links of the same site inside its main part whose address is longer than the list's and whose words are 4 or more, 40 at most; a day next to it if there is one.
  - Nothing usable: `NotAFeed`.
- **Passes when:** one small sample per shape reads as above.
- **Check:** `./gradlew :core:test --tests "dev.oneapp.core.feeds.ListReaderTest"`
