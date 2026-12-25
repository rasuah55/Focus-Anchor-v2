# Gaps: channels, newsletters, opportunities

Paths: `app/` = app/app/src/main/kotlin/dev/oneapp/app, `data/` = app/data/src/main/kotlin/dev/oneapp/data, `core/` = app/core/src/main/kotlin/dev/oneapp/core.

### 1. No way to bring in 50 to 100 sources at once
Kind: missing      Size: M      Sure: shown in the code
Words: "It would follow about 50 to 100 things at the same time" / "I add one by sharing its link or typing its name."
Now: one at a time only: open Following, Add a source, type, keyboard Search, tap a row (app/ui/following/AddSourceSheet.kt:73-92, SourcesModel.kt:65-95). No OPML, no YouTube subscriptions file, no list of links: no hit for "opml"/"subscriptions" in app, data or core. Several links pasted into the box become one note (core/assistant/Router.kt:66-76). Bring things in reads only FocusAnchor, Keep and the radar files.
Should: "Add many" in the add sheet and in Bring things in: paste lines of links, or choose an OPML file or the subscriptions.csv of Google Takeout (YouTube). Show "34 found · 2 I couldn't read", one button "Follow all 34", one Undo.

### 2. An opportunity I'm on is closed by its own deadline, and Done can't be marked
Kind: broken      Size: S      Sure: shown in the code
Words: "I can mark one as interested, in progress, done or not for me."
Now: the nightly check covers IN_PROGRESS too (data/work/OppChecks.kt:40 OPEN_STATES, check() ~170-185); after the deadline, or an event's end, StillOpen.check closes it (core/opps/StillOpen.kt:32-40), and undated ones after 45 days even when Interested. The closed card offers only "Bring it back", which sets NEW (app/ui/opps/OppCard.kt Buttons): an application sent or an event attended can never be marked Done. While "On it" there is also no way to give up: the only button is Done.
Should: what I'm on it is never closed by date (the card says "Applications closed on 12 March"); an event I was on stays until I say Done; "On it" also has "Not for me"; a closed one I had marked offers "Done".

### 3. In the digest, on Today and on a topic's page an opportunity is a plain news card
Kind: broken      Size: M      Sure: shown in the code
Words: "For each one, the app checks whether I qualify or whether it's relevant to me, then lists what's needed and by when."
Now: only the Opportunities screen and the one-thing screen use OppCard (app/ui/Screens.kt:334-364). Digest, Findings, Topic and Today all draw through FindingDeck/FindingCard (DigestModel.kt:94, TopicModel.kt:103, TodayModel.kt:154), and app/ui/parts never reads the opportunity table: no pay, no "You qualify", no needs, no "Interested", no "Not for me". "Don't show again" there dismisses the finding only; the Opportunities list filters on finding.deletedAt, not its state (data/query/OpportunityQueries.kt), so it stays listed.
Should: an opportunity shows its OppCard (or the same lines and buttons) wherever it appears; "Don't show again" sets Not for me.

### 4. Done, Closed and ticking the task don't meet
Kind: broken      Size: S      Sure: shown in the code
Words: "I can mark one as interested, in progress, done or not for me." / "Once it closes, it leaves the list by itself."
Now: Interested adds "Apply for X" (data/action/OpportunityActions.kt:52-66). Done and Closed do nothing to it (setState: `else -> Unit`), so it stays open in Tasks (only its reminder is muted, AlarmPlanner.kt:92). Ticking the task leaves the opportunity at Interested. A deadline found or moved later never updates the task's date.
Should: Done completes the task and its steps, Closed drops an untouched one (and says so: "Closed: X. Its task is gone."), ticking the task moves the opportunity to On it or Done, a changed deadline moves the date.

### 5. "Read it for me" can do nothing, and no card says it goes by the description
Kind: broken      Size: S      Sure: shown in the code
Words: "Without a transcript, the app goes by the title and description, and says so."
Now: the button shows on every video and episode (app/ui/parts/FindingCards.kt:90). A podcast episode without a transcript file, or a Short, returns at once (data/LongReader.read: videoId == null && episode == null); offline or a failed fetch is silent too (FindingDeck.kt:87), with no "reading" state. `status long:<id>` "none" is written and never read; "Going by its description." and "No transcript for this one." are nowhere in the code. Such an episode also gets no worth-my-time line, and only the best 40 new findings get a YouTube length or worth line at all (data/work/ReadStep.kt PAGES).
Should: every video and episode gets its line and, without a transcript, "Going by its description."; after a try "No transcript for this one. Going by its description."; while working "Reading it…"; offline "Needs a connection".

### 6. A source can't belong to a topic
Kind: missing      Size: M      Sure: shown in the code
Words: "It can belong to a topic or stand alone."
Now: FollowSource has a topicId (core/action/Action.kt:77) and SourceActions links it, but no screen ever passes it (AddSourceSheet.kt:88, FindingEvents.kt:37, OpportunitiesModel.kt:138, ShareModel.kt:332). The source page offers trust, block, stop only. So what a picked channel or newsletter brings is never under my topic: it sits in "Picked by you" (core/digest/BuildDigest.kt sectionKey).
Should: on a source's page "Topics" with "Add to a topic" / remove, and the same from a topic's page ("Add a source").

### 7. Before anything is followed there is no way to add a source or set up the mailbox
Kind: hard to find      Size: S      Sure: shown in the code
Words: "I add one by sharing its link or typing its name." / "The app shows it, so I can paste it into a sign-up form."
Now: the Sources, Newsletters and Opportunities blocks draw only when `state.blocks` (app/ui/following/FollowingScreen.kt:60-66, FollowingModel build()). No other screen opens AddSourceSheet or MailSetupSheet. Typing "follow Fireship" in the box makes a topic, not a source (core/assistant/Router.kt:106). (hints.md asks to check this: there is no other way.)
Should: the three blocks always show (on an empty Following too); "follow <name>" offers the sources found next to the topic.

### 8. "Follow this" fails on videos, and a channel is never suggested
Kind: broken      Size: S      Sure: shown in the code
Words: "When a source keeps turning up in what I read, the app can suggest following it."
Now: "Follow this" follows `https://<host>` (app/ui/parts/FindingEvents.kt:37). On a YouTube card that is youtube.com, which SourceFinder answers "I couldn't find a feed there." (core/feeds/SourceFinder.youtube, empty path); same for a podcasts.apple.com card, and a Medium or github card loses the author. The suggestion step also counts hosts only (data/work/CardStep.kt ~255-275), so channels are never offered.
Should: pass the card's own address for youtube, medium, github, substack (SourceFinder already turns a video into its channel); count channels, not youtube.com, for the suggestion.

### 9. Unstop, Devfolio and conference items are a bare title, and no event says why it's worth my time
Kind: weak      Size: M      Sure: shown in the code
Words: "Events, people and communities: when and where, who it's for, and why it's worth my time." / "the rules, the deadline, what it costs or pays, and what it leads to."
Now: these readers give text "" (core/opps/OppReaders.kt unstop, devfolio, confs); only list-page links are read further (data/work/OppHunt.detailed). OppChecks later reads the page for conditions but never fills what it is, "For:" or "Leads to:" (judge() writes the opportunity row only), and the AI answer has no such fields (core/ai/Jobs.kt FitDraft; its `why` is dropped). No event card ever gets a why line.
Should: when the page is read, fill the summary, For/Leads to and pay from it; keep FitDraft.why as "Why it's worth it: …".

### 10. A newsletter can't be opened
Kind: missing      Size: S      Sure: shown in the code
Words: "The whole issue can still be opened."
Now: a row under Newsletters is name, age and Stop, not tappable (app/ui/following/NewsletterBlock.kt). The only way to an issue is "Whole issue" on a card; an issue whose items were all dropped or sponsored can't be read at all, and a newsletter's page (trust, block, what it brought) is unreachable from here.
Should: tapping the row opens its page, with "Issues" newest first, each opening IssueView.

### 11. "Change what I look for?" on Following offers "Keep following" / "Let it end"
Kind: broken      Size: S      Sure: shown in the code
Words: "“Not for me” teaches the app." (PRD: **Change it**, **Keep it**)
Now: OpportunityActions.askAboutReason asks KEEP_TOPIC with CorrectTopic; FollowingModel.question() (app/ui/following/FollowingModel.kt:244-253) only knows pause or not, so it shows the wrong buttons. app/ui/parts/Question.kt:57-61 has it right.
Should: Following uses the same words as Question.kt.

### 12. Judging needs my profile, which hides under Status
Kind: hard to find      Size: S      Sure: shown in the code
Words: "It uses the profile the Opportunities Radar already has."
Now: the only links to My profile are on the status screen (app/ui/status/StatusScreen.kt:132) and box search. With it empty, everything reads "Check: N things", offline events only show with a City, and no screen says so.
Should: on Opportunities a line "My profile" and, while mostly empty, "Add your city and skills, so I can tell what fits."

### 13. No way to put a deadline or an event in the phone's calendar
Kind: idea      Size: S      Sure: shown in the code
Words: "tells me different things … when and where"
Now: no calendar intent anywhere (no CalendarContract / ACTION_INSERT).
Should: "Add to calendar" under More on an opportunity card (and a task with a date): opens the calendar's own new-event screen filled with title, day or time, place and link. Needs no permission.

### 14. Adding a source gives no button and no sign that it is looking
Kind: weak      Size: S      Sure: shown in the code
Words: "I add one by sharing its link or typing its name."
Now: only the keyboard's Search key looks (AddSourceSheet.kt:76-81); the look makes several requests and the sheet stays unchanged meanwhile (SourcesModel.look). After following, "Not checked yet" and "Nothing from here yet." until the next two-hourly run.
Should: a "Look" button, "Looking…" while it runs, and the first check of a new source right away.

### 15. A dead source looks healthy
Kind: weak      Size: S      Sure: shown in the code
Words: "Everything new from a source I picked is listed"
Now: state BROKEN is in the list query but not in the row (data/query/ChannelQueries.kt:12-20); lastCheckedAt moves on failure too, so it says "Checked this morning". Today says "Three sources have been quiet for a week. Have a look." and nothing says which.
Should: the row and the source page say "No answer since 3 December."

### 16. A gap's quotes have no links
Kind: weak      Size: S      Sure: shown in the code
Words: "who is complaining about it" (PRD: "up to 4 quotes with links")
Now: OppHunt stores each quote's address in finding_source, but OppItem has one url (app/ui/opps/OpportunitiesModel.kt item()); the quotes are plain text in `what`.
Should: each quote opens where it was said, with the site's name.

### 17. Sharing a link offers Follow only for a few address shapes
Kind: weak      Size: S      Sure: shown in the code
Words: "I add one by sharing its link"
Now: app/ui/share/ShareModel.kt FOLLOWABLE: a shared video, an ordinary blog's home page, a forum (Discourse, Stack Exchange, Hacker News, Lobsters) or a GitHub repo is just kept as a note, although SourceFinder can follow them.
Should: offer "Follow" for those shapes too (for any site's home page at least).

### 18. A source's page shows the newest 20, with no way to the rest and no best-first
Kind: weak      Size: S      Sure: shown in the code
Words: "Everything new from a source I picked is listed, with what fits me best on top."
Now: data/query/FindingQueries.latestFrom: ORDER BY foundAt DESC LIMIT 20; no "more".
Should: new ones by fit first, and "All from here".

### 19. Only dollars become rupees
Kind: weak      Size: S      Sure: shown in the code
Words: "Pay, fees and prices show in rupees with the original beside them"
Now: data/work/OppChecks.foreign() is `"USD" in money`; core/money/Rates fetches the dollar only. EUR and GBP stay as they are.
Should: rates for EUR and GBP at least.

### 20. An event has a day but no time
Kind: weak      Size: S      Sure: shown in the code
Words: "when and where"
Now: core/opps/OppPages.eventItem and OppReaders take `startDate.take(10)`.
Should: "12 March, 18:30, Mumbai", online ones in my own time.

### 21. A show that is only on Spotify is a dead end
Kind: missing      Size: S      Sure: shown in the code
Words: "a podcast that's only on Spotify is looked up on the web"
Now: SourceFinder answers "…Paste its RSS link if it has one." and stops; only Reddit gets "Follow it as a topic" (AddSourceSheet.addSourceState).
Should: the same button for such a show, so web searches cover it.
