# Gaps: research, what to follow, new interests

Paths are under `app/`; `core`, `data`, `app` mean `<module>/src/main/kotlin/dev/oneapp/<module>/`. Found by reading; nothing was run.

### 1. Ordinary news is labelled a release and says "Nothing in your projects seems to change."
Kind: broken       Size: S       Sure: shown in the code
Words: "It reports and explains." / "A release says what's different, and whether it changes anything for my projects."
Now: `core/research/Judge.kt:39-40,140` makes a finding RELEASE when its title has launch(es), release(s), released, announce(s), or any decimal not followed by "%" ("3.5 per cent", "Rs 2.5 lakh"), in any topic. `core/research/CardRules.kt:100` then ends `what` with `KindLines.release(null)` (`KindLines.kt:41`): "Nothing in your projects seems to change." So "RBI announces rate decision" or a phone launch says it. The wrong kind also changes the age limit (30 days, `Judge.kt:121`) and Kind filters and likes.
Should: RELEASE only in tech or project-watch topics (not money topics), for software or model releases; the line only when the topic is one of those.

### 2. Phone and app cards never say the price, and app cards never say the platform
Kind: broken       Size: M       Sure: shown in the code
Words: "A phone says what's new and what it costs in India." / "Each one says what it does differently and what it costs."
Now: `Judge.kt:128-142` `kindOf` has no PHONE branch, `KindLines.isPhone` (`KindLines.kt:68`) has no caller, so `CardRules.kt:102` (the price line) never runs. `KindLines.app` (`KindLines.kt:21`) has no caller at all: no card says "Free · Android" or "iPhone only, listed for the idea". The only test is of the functions themselves.
Should: a launch in a phones topic is a PHONE card ("About ₹79,999 in India." / "No price in India yet."); an APP card ends with `KindLines.app` from the store (IzzyOnDroid is free and Android; an App Store link is iPhone; else "Price not given").

### 3. A quiet topic never says "Nothing new since Thursday", and its page can say it was never looked at
Kind: broken       Size: S       Sure: shown in the code
Words: "Every topic shows when it was last checked, so 'nothing new' never looks like 'didn't run'." / "When nothing is worth reporting, it says so in a line instead of padding."
Now: `Judge.newsLine` (`core/research/Judge.kt:184`) has no caller, in the digest or on a page. A topic with no findings shows "Nothing yet. The first look is tonight." (`app/ui/topic/TopicScreen.kt:96`) even after weeks of looks, under "Checked this morning" (`TopicModel.kt:209`).
Should: the topic page shows `newsLine` ("Nothing new since 3 March." / "Nothing yet. Checked this morning."); "The first look is tonight" only while `lastCheckedAt` is null.

### 4. Editing "I'll look for" changes nothing that is searched
Kind: broken       Size: M       Sure: shown in the code
Words: "Putting it right takes a tap or a sentence, such as 'less about mining companies'."
Now: the chips on the plan sheet are editable and removable (`app/ui/following/PlanSheet.kt:66-80`, `PlanModel.kt` `lookFor`), and Change sends `EditTopic(plan)` (`PlanModel.follow`). `data/action/TopicActions.kt` `edit` and `start` store the plan as given. Searching and judging use only `queries`, `must`, `may`, `not` (`data/work/LookStep.kt:104`, `core/research/Fit.kt`); `lookFor` is shown text. I delete "Central banks buying or selling gold" and it is still searched.
Should: an edited or removed line rebuilds queries and words (by rules, or AI as `CorrectTopic` does); or the chips aren't editable and Change has one field "Tell me what to change" that runs `CorrectTopic`.

### 5. Most correction sentences can't be said anywhere
Kind: broken       Size: S       Sure: shown in the code
Words: "Putting it right takes a tap or a sentence" (R2.2's table: only X, weekly, every N days, only from X, not from X, until, in Japanese)
Now: `core/research/Corrections.kt` reads all of these, but the only rule that sends a typed line to `CorrectTopic` is `(?:less|more) about .+` (`core/assistant/Commands.kt:138`). "weekly", "only from reuters.com", "no crypto", "until March", "in Japanese" typed on a topic's page don't reach it, and Change has no field for a sentence.
Should: on a topic's page, every sentence `Corrections.read` understands is a `CorrectTopic`.

### 6. "Read it for me" can do nothing at all, and nothing says there was no transcript
Kind: broken       Size: S       Sure: shown in the code
Words: "Without a transcript, the app goes by the title and description, and says so."
Now: the button shows on every VIDEO and EPISODE (`app/ui/parts/FindingCards.kt`, `readForMe`). `data/LongReader.kt:40-44` returns at once for an episode without a transcript file or a video that isn't a YouTube watch link: the tap does nothing. When captions can't be had, it writes `status long:<id>` "none" (`:69`), which no screen reads.
Should: the card says "No transcript. This goes by the title and description." and the button goes (or answers with that line).

### 7. A site the searches bring can't be trusted or blocked
Kind: missing       Size: M       Sure: shown in the code
Words: "I can mark any source as trusted, or block it."
Now: Trust it / Block it live only on `Route.SourceOf`, reached only from "Sources you picked" and a topic's "Where it looks" (`SourcesModel.kt:107`, `TopicScreen.kt:118`). A card's source row can't be tapped (`app/ui/parts/FindingCard.kt` `SourceRow`), and a site found by search has no `source` row, which `JudgeSource` needs (`data/action/ResearchActions.kt` `judge`: "That source is gone."). Newsletter rows don't open a source page either (`NewsletterBlock.kt`). So most cards' sites can never be blocked.
Should: tapping a source's name on a card opens its page, making the SITE row (id from "site|<site>") if there is none.

### 8. "Three sources have been quiet for a week. Have a look." leads to nothing
Kind: broken       Size: S       Sure: shown in the code
Words: R1.3 "tells me only when something stays broken"
Now: `core/status/Notice.kt:85` gives part "sources"; Today opens `LogStatus("sources")` (`TodayScreen.kt:84`); `app/ui/status/StatusScreen.kt:63` has no such part and no group, and nowhere lists or marks BROKEN sources (`ChannelQueries.kt:19` returns them like any other; topic sources aren't marked).
Should: the tap shows the quiet sources by name, each opening its page, with "No answer since 3 March" and Stop.

### 9. A blog or channel can't be put under a topic, and a topic's source can't be taken away
Kind: missing       Size: M       Sure: shown in the code
Words: "It can belong to a topic or stand alone."
Now: `Action.FollowSource(address, topicId)` has the field (`core/action/Action.kt:77`), but no caller passes it (AddSourceSheet, ShareModel, FindingEvents, Router). A topic I made myself gets no sources ever (`TopicActions.followSources` only for ready plans). A ready plan's source can't be removed from its topic: Stop shows only for `picked` (`SourceModel.kt`, `canStop`).
Should: "Add a source" under "Where it looks" on a topic's page (passing its id), and "Not for this topic" on a source reached from there.

### 10. Ready plans vanish from Following once something else is followed
Kind: hard to find       Size: S       Sure: shown in the code
Words: "The areas named in I1 to I4 are in the app from the start too, as filled-in plans I can approve in one go."
Now: `app/ui/following/FollowingModel.kt` `build`: `offered = if (following) emptyList()`, and "Also in ..." shows only under an area that already has an active topic of mine. Follow one finance plan (or the radar's topics) and all Tech and AI and Science plans, with "Follow all of these", are gone.
Should: a folded "Ready to follow · 19" line stays on Following until none are left.

### 11. Nothing on a topic's page digs, or brings "where things stand" up to date
Kind: hard to find       Size: S       Sure: shown in the code
Words: "A proper dig happens when something deserves it, or when I ask." / "A new topic starts with a short account of where things stand."
Now: a topic's More has no dig (`TopicScreen.kt` `More`); only cards have "Dig deeper". Digging the topic works only by typing "dig deeper" on its page (`Commands.kt:146`). The page shows the 3 newest cards, so after three months the one account written at the start (`AfterLook.accountAtStart`, id "account|topic|start") is buried under Older.
Should: "Dig into this" in a topic's More (with the price line when it is asked), whose account stays at the top of the page until a newer one.

### 12. Videos and podcasts are never searched for any topic
Kind: weak       Size: M       Sure: shown in the code
Words: "Wider. Forums, repositories, apps, videos, podcasts, newsletters and small projects count"
Now: `SearchDesk` can look for `Place.VIDEOS/PODCASTS`, but no ready plan has such a query (`topics.json`) and `PlanByRules.kt:188-193` never adds one; `sources.json` has 1 podcast and 0 YouTube channels among 317. Unless I add channels myself, no video or episode ever turns up.
Should: give the tech and finance ready plans a few channel and podcast feeds (and `PlanByRules` a PODCASTS query when the sentence says podcast or video).

### 13. For how long: the only choice is "Until you stop it"
Kind: missing       Size: S       Sure: shown in the code
Words: "Some topics I only want for a short while." (R2.1: "Until 1 March", "Until the budget is passed")
Now: `PlanModel.forHowLong` offers the one option, which only clears a date. A date can be set only by having typed "until ..." in the first sentence; a running topic can't be given one ("until" doesn't reach `CorrectTopic`, entry 5).
Should: options "Until you stop it", "For a month", "Until a date" (day picker).

### 14. Without a search key, "web pages" searches silently do nothing
Kind: weak       Size: S       Sure: shown in the code
Words: "With no money at all, it still ... writes a daily digest from free sources." / "Reddit ... only counts through what web searches turn up"
Now: `core/research/Search.kt` `freeSources` returns nothing for `Place.WEB`; 18 ready-plan queries (Japanese budget, World Gold Council, new phone review...) need a paid service's key. The plan says "Where: news, web pages", and the look counts as done (lastCheckedAt moves).
Should: with no key, run WEB queries on the free news search, or say on the plan and topic "Web pages need a search key."

### 15. When a decision is due is never shown, and the dates run out
Kind: weak       Size: S       Sure: shown in the code
Words: "A policy decision has a date"
Now: `plan.knownDates` only schedules looks and the digest (`TopicRules.due`, `BuildDigest.kt:79`); no screen shows it, I can't add one, a topic I make gets none, and the shipped ones end April 2027 (Japan), February 2027 (India).
Should: the topic page says "Next decision: 27 January"; once none is left the app looks the next ones up, or says so.

### 16. "What people think" comes only from Hacker News
Kind: weak       Size: M       Sure: shown in the code
Words: "Discussions and opinions count as much as announcements: what people think, where they disagree, and how that's shifting."
Now: For/Against quotes and the thread count are added only to cards with a news.ycombinator.com address (`AfterLook.voices`), and shifts read only Hacker News. A card from one of the 15 followed forums or Bluesky has a title and two sentences, no views, unless AI happens to write them.
Should: the same quotes and count from the followed forums' replies (Discourse gives them as JSON).
