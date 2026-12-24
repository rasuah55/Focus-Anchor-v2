# Where a post idea can go: limits, fit checks, timing

Checked 22 Dec 2026. Official help pages were read where a search could reach them. Anything from a vendor blog, a news site or a search snippet is marked **UNVERIFIED**. Platform limits change often; re-check the figure before the app relies on it.

## 1. Hard limits now

| Place and format | Limit | Status and source |
|---|---|---|
| Substack essay | No word limit. Posts over 1,000,000 characters cannot be saved. | Verified: Substack help centre (search snippet of support.substack.com) |
| Substack Notes (text) | No published character limit. Buffer's help page says 10,000; not confirmed by Substack. | Substack gives no number. Buffer figure UNVERIFIED |
| Substack Notes (media) | Up to 6 images or GIFs, one video, 5-minute upload limit | Verified: Substack help centre (search snippet) |
| Medium story | No official limit found. Read time is estimated at 265 words per minute. | UNVERIFIED: third-party only |
| YouTube Shorts | Up to 3 minutes. Vertical 9:16. | Verified: YouTube upload tips page (search snippet). 9:16 from Google Ads help and a community reply |
| Instagram Reels | Recording up to 20 minutes. Reels over 3 minutes are not recommended to new audiences. Upload aspect ratio between 1.91:1 and 9:16; at least 720 px and 30 fps. Boosted ads: 90 seconds or less, 9:16. | From search summaries of Instagram help pages (direct fetch of the Reel size page returned no text, so UNVERIFIED on the page itself). The 3-minute figure is a distribution rule, not a hard cap |
| TikTok | Upload: 30 minutes via TikTok Studio, 60 minutes for uploads in the app. In-app recording: 10 minutes. Upload MP4 or WebM, at least 720 x 1280, under 10 GB. | Verified: TikTok support pages (search snippet). The two upload figures conflict; which applies is UNVERIFIED |
| Single post on X | 280 characters on the standard plan. Premium long post: 25,000 characters. Photos and GIFs do not count toward the limit. | Verified: help.x.com "About different types of Posts" and "Longer posts" (search snippet). One older page says 4,000 for iOS; treated as out of date |
| Thread on X | No thread type in the help pages read. Thread = chained replies. Count limit UNVERIFIED. | UNVERIFIED |
| Meta Threads (text) | 500 characters per post. Text attachment up to 10,000 characters. Up to 10 photos or videos per post. Video up to 5 minutes at launch. | 500 and 5 minutes: Meta 2023 launch posts (verified, dated). 10,000 text attachment: Meta news, Sept 2025 (verified, dated). 10 items: Threads help page (search snippet). Current 5-minute video limit UNVERIFIED |
| Instagram carousel | Up to 20 photos or videos per feed post, mixed allowed. The API and some scheduling tools allow 10. Orientation is the same for all items. | Help centre says 20 (search snippet, current). Older help text says 10. API limit 10: UNVERIFIED third-party claim. Video length in a carousel "up to 60 seconds" UNVERIFIED |
| LinkedIn post | 3,000 characters. Articles up to 125,000 characters. | 3,000 and 125,000: LinkedIn help pages (search snippet). A user report says posts with media may be capped at 2,000; UNVERIFIED |
| LinkedIn document post | PDF, PPT, PPTX, DOC or DOCX. Up to 300 pages and 100 MB. Videos and animations in the document show as static images. | Verified: LinkedIn help a518909 and FAQ a523054 (search snippet) |
| Newsletter issue (Substack email) | No word limit. Gmail clips emails over about 102 KB (links, images and footer count). | Verified: Substack help centre. The 102 KB figure is Substack's, not checked against Gmail's own documentation |

## 2. Length and shape that tends to work

| Place | Shape | Source |
|---|---|---|
| Substack essay | Long enough to make one argument with steps; keep the email under the 102 KB clip size | Substack help (clip); shape itself is editorial judgement, UNVERIFIED |
| Substack Notes | One short idea, up to 6 images; a video is one per note | Substack help (media limits) |
| Medium story | About 1,600 words or about 7 minutes; one source attributes this to Medium's data, not verified | UNVERIFIED |
| Short video | Under 60 seconds gets the first view in the feed; keep to 3 minutes at most | YouTube Shorts ads note (only the first 60 s shown in the feed, for ads); Reels distribution note (3 minutes) |
| Single tweet | One idea under 280 characters | X help (standard limit) |
| Thread on X | Multiple posts in order, each standalone | UNVERIFIED shape |
| Meta Threads | One short post; longer text goes in the text attachment | Meta limits above |
| Instagram carousel | Several slides, first slide carries the idea | UNVERIFIED shape; 20-item limit verified from help |
| LinkedIn post | Opening line, then short paragraphs, under 3,000 characters | LinkedIn limit verified; shape UNVERIFIED |
| LinkedIn document | Several pages, one idea per page; under 300 pages | LinkedIn limit verified; shape UNVERIFIED |

## 3. Checks a program can make without AI

Each check is a rule on the idea's stored text or tags. "Pass" means the idea can go to that place.

| Place | Checks |
|---|---|
| Substack essay | Has a personal turn OR an argument of more than one step (count of "because" / "so" / numbered steps >= 2); word count between 800 and 3,000; not a bare list |
| Substack Notes | Text length <= 500 characters (design limit well under the 10,000 claim); at most 6 media items; at most 1 video |
| Medium story | Word count 800 to 2,000; at least 3 subheadings |
| YouTube Shorts / Reels / TikTok | Hook sentence has a number OR a question in the first 15 words; script length 20 to 60 seconds at about 2.5 words per second (design estimate); has one surprising number (a digit string not in the idea's own sentence context) |
| Single tweet | Length <= 280 characters |
| Thread on X | 4 to 10 posts; each post <= 280 characters; first post <= 200 characters so it fits a preview |
| Meta Threads | Length <= 500 characters, or <= 10,000 with the text attachment flag; photos or videos <= 10 |
| Instagram carousel | 4 to 10 slides (design choice; the platform allows 20); each slide text <= 40 words; first slide has a title line |
| LinkedIn post | Length <= 3,000 characters; first 210 characters hold the hook (design choice; the "see more" cut-off is not verified) |
| LinkedIn document | 5 to 20 pages (design choice); PDF <= 100 MB and <= 300 pages |
| Newsletter issue | Email size estimate <= 102 KB; body contains a link count and image count |

Note: the 4 to 10 range for threads and carousels and the 800-word floor for essays are design choices from the brief, not platform rules.

## 4. How the angle changes from place to place (judgement, no source)

- **Substack essay:** the full argument, with the personal reason first.
- **Substack Notes:** the single sharpest claim, a question for readers.
- **Medium story:** the same essay with a headline that names the problem; more searchable.
- **Short video:** the hook in the first line, one number, one action.
- **Single tweet:** one claim without context; a link is optional.
- **X thread:** a sequence of steps; each post stands alone.
- **Meta Threads:** casual, conversational, a question at the end.
- **Instagram carousel:** a visual story; slide one is the title; the last slide is the takeaway.
- **LinkedIn post:** the lesson for work, with a personal line at the top.
- **LinkedIn document:** a checklist or framework; one step per page.
- **Newsletter issue:** the week's point plus two or three links; the reader's next action.

## 5. How long an idea stays relevant

Signs, as program checks. No source found for any of these; they are design defaults, **UNVERIFIED**.

| Urgency | Rule |
|---|---|
| Send now | Idea tags include a named event date within 7 days, or a news item less than 48 hours old |
| Send soon | Idea tags include a season or a product launch within 30 days |
| Any time | No date tag, or a timeless tag such as "how to" or "checklist" |

## 6. How long to wait before repeating a subject

- **Found:** Buffer's guidance is qualitative: repost top performers after a set period, refresh outdated content first. No number.
- **Found:** True Anthem (a Facebook vendor blog, 2024) reports that 1 to 2 weeks is the most effective window for evergreen content. Its earlier post gave 28 days and 96 hours. Vendor data, UNVERIFIED method.
- **Found:** Edgar's small case study suggests the gap can be shorter than most people think. Not a controlled study.
- **Not found:** no peer-reviewed study or platform rule on repeat intervals.
- **Design default for the app:** do not repeat the same subject on the same platform within 14 days; allow a repeat after 28 days if the idea is evergreen. These are design choices, not sourced.

## Sources

Verified from official help or platform pages (via search snippets; full page not fetched unless noted):
- X help, posts and longer posts: https://help.x.com/en/using-x/types-of-posts
- Substack help, post truncation: https://support.substack.com/hc/en-us/articles/360038866571-Why-does-it-say-Your-post-may-be-truncated-in-the-post-editor
- Substack help, Notes media: https://support.substack.com/hc/en-us/articles/14743550626580-Can-I-add-images-GIFs-or-video-to-a-Substack-note
- Instagram help, Reel size and aspect ratio: https://help.instagram.com/1038071743007909
- Instagram help, carousel (search snippet): https://help.instagram.com/269314186824048/
- YouTube upload tips: https://support.google.com/youtube/answer/12921536 (search snippet; a direct fetch of the YouTube Shorts page returned 404)
- TikTok support, TikTok Studio and creator tools: https://support.tiktok.com/en/using-tiktok/creating-videos/creator-tools-on-tiktok
- LinkedIn help, documents: https://www.linkedin.com/help/linkedin/answer/a518909
- LinkedIn help, post limit (search snippet): https://www.linkedin.com/help/linkedin/answer/a528176
- Meta, Threads text attachment (Sept 2025): https://about.fb.com/news/2025/09/attach-text-threads-posts-share-longer-perspectives/
- Meta, Threads launch (2023): https://about.fb.com/news/2023/07/introducing-threads-new-app-text-sharing/

Third-party or UNVERIFIED:
- Buffer, Substack character count: https://support.buffer.com/en-us/articles/using-substack-with-buffer-lDbUYyIq4R
- True Anthem, repost windows: https://www.trueanthem.com/optimal-recirculation-windows-for-facebook-in-2024/
- Buffer, reposting case: https://blog.bufferapp.com/the-case-for-reposting-content
- Edgar, repost interval: https://meetedgar.com/blog/repost-instagram
- Medium length opinions: https://medium.com/feedium/mediums-optimal-story-length-88013da8c97b
- Carousel 10 vs 20 discussion: https://www.macrumors.com/2024/08/08/instagram-20-photos-carousel-posts/

## Not settled

- Substack Notes text limit: Substack publishes none; Buffer's 10,000 is not confirmed. Test in the composer before use.
- Medium official story length: not found. Check Medium's help centre directly.
- Threads current video length (5 minutes from 2023 launch) and the 10-item limit: confirm in the app.
- Instagram carousel: help text conflicts (10 vs 20). Most recent search result says 20. Confirm in the app.
- TikTok upload limit: 30 vs 60 minutes depends on the upload path. Confirm in the app.
- Reels: 20-minute recording vs 3-minute distribution rule; the hard upload cap for a reel is not settled.
- X thread count limit and the Premium tier names: not verified.
- LinkedIn post: a user report of a 2,000-character cap when media is attached is unverified.
- Newsletter: the 102 KB Gmail clip figure is Substack's claim; Gmail's own documentation was not checked.
- Angles (section 4), urgency rules (section 5) and repeat windows (section 6) are design defaults, not tested.
- Whether any platform penalises repeated content: not checked.
