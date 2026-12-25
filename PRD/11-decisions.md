# What was decided without me

My words left these open. Each was settled by the first of five questions that pointed one way: is my data safe from loss and exposure; does it cost less; does it ask less of me; can it be undone; is it simpler to build and keep going. Whoever builds adds a line here for every new one.

## The big ones

| Decision | Why |
| --- | --- |
| A native Android app in Kotlin, for Android 13 and later | Only a native app can search at night while closed, ring in a sleeping phone and take shares offline. My S23 came with Android 13 |
| Names, types and numbers live once, in the Kotlin contracts of the starter; the documents only explain them | Simpler: two copies would drift apart |
| No libraries for tracking, crash reports or cloud services, and none that phone home | My data stays with me |
| Words in photos are read on the phone; the part of that library that reports usage to Google is taken out | My data stays with me |
| From FocusAnchor: reading dates from a typed line, ranking tasks, study timing and rotating providers, rewritten in Kotlin and checked against their old tests | Simpler: they already work |
| The app's code and these documents live together in one repository of their own. Only I push it, to a private repository | My words: "a new app, in its own repository"; nothing gets published, and another computer has everything in one step |
| The app is called "One" and has a plain icon until I name it | Can be changed in one place |

## My data and copies

| Decision | Why |
| --- | --- |
| What goes to my desktop passes GitHub as files attached to a release, not as commits | Safe: a deleted file is gone, while a commit stays in the history |
| It is encrypted on the phone (AES-256, the key made from a passphrase I type once on each side) | Safe |
| The phone deletes its own files there after 30 days; a computer that was off longer gets a full copy | Safe; nothing for me to do |
| The desktop's folder is a complete backup in the same format as every other. A new phone is filled from one file made there, not through GitHub | Safe: the least possible goes online |
| Secrets on the desktop are locked with my Windows account | Safe |
| A backup counts as late after 48 hours, a desktop copy after 3 days | Safe; the desktop may be off for a weekend |
| The bin keeps things for 30 days, earlier wording of a note too; everything else in the log can be undone for 400 days | Can be undone, without growing for ever |
| A note holds up to 200,000 characters; a longer text becomes several notes | Safe: Android can't read back larger rows |
| When the mailbox refuses its password, the app doesn't try it again until I change it | Safe: repeated tries can get the account locked |
| Notes that come in from Keep or FocusAnchor make no tasks and no questions, and don't go to AI by the thousand | Asks less of me; costs less |
| From FocusAnchor's file, notes, habits and goals come in at once; projects and tasks only after a question | My words: the first projects are those in my list, without old tasks |
| Bringing in the same file again doubles nothing, and brings back what an undo had taken away. A photo without a name gets a note of its own; a decision without a day gets the day it came in | Nothing is lost |
| File two brings the radars' interests as filled-in plans, not started. One tap starts all of them | Starting to follow something is mine to decide |

## AI and searching

| Decision | Why |
| --- | --- |
| AI goes through OpenRouter, each request to one named provider that keeps nothing, never to a fallback it picks itself | Safe |
| The first model is DeepSeek V4.1 Flash at other providers, never at DeepSeek's own service, which doesn't promise to keep nothing; three spare models | Safe, and the cheapest that did the jobs |
| Fifteen fixed jobs with checked answers, no free prompts | Safe; simpler |
| The job that may act on my line never sees text from outside; every job that sees outside text has no way to act | Safe: a web page can't make the app do anything |
| A fact whose quote isn't in its source is dropped, even if it means a plainer card | Every fact has to be true |
| Free searches first (news feeds, papers, code, forums), then the free allowance of paid services in the order Exa, Tavily, then DeepSeek and Brave, which cost money from the first search | Costs less. DeepSeek's Search API since 25 December 2026, asked for by the user, for searches only |
| Reddit only through web searches, and nothing depends on it | It closed its feeds, and a block is never worked around |
| On something sensitive, summaries and smaller steps come from rules, with **Use AI for this** beside them; that tap is my yes | My words: "the in-app AI asks before using it" |
| A search carries the words of a plan I've seen, a country, and a city only for events | Safe |
| One dig a night by itself at most | Costs less |
| Only photos and copies for the desktop wait for Wi-Fi; searches use any connection | My words: a digest every day |
| A newsletter is cut into parts only when it has two or more headings; otherwise it stays whole. A mail that asks to confirm a sign-up is known by its subject | Nothing is lost; simpler |
| The two-hourly check brings news from my sources, but never makes up for a missed night by itself; that has its own start | Costs less; on time |
| Only an end date or an end event I agreed to ends a topic | Stopping to follow something is mine to decide |
| Answers, findings and ideas for posts never set anything off by themselves | Safe: text from outside can't make the app do anything |
| AI may move a finding's weight a little (0.15 of 1), and that is kept when the night weighs everything again | The rules decide; AI only adjusts |
| A transcript is looked for once for each long video or episode, even when there is none | Costs less |

## Day by day

| Decision | Why |
| --- | --- |
| A digest counts as opened when I open it, tap something of it on Today, or have Today in front of me for 5 seconds | Asks less of me: reading the top of Today is enough to be "here" |
| The digest is built 20 minutes before its time at the latest, with what is there | On time comes before complete; the rest is in the next one |
| Opening a sleeping project wakes it, but only doing something in it counts as work | Otherwise a look around would hide how long it rested |
| On a project's page the one box adds to that project; there is no second field | Simpler |
| The catch-up lists six topics, then "And 5 quieter topics" | It has to fit on two screens |
| When I'm away, the digest's notification stops; reminders and deadlines go on | Asks less of me |
| "Check back" shows on Today and in the digest, and doesn't ring | Asks less of me; reminders are there for ringing |
| A deadline is announced a week before and the day before, at nine in the morning | Two chances to act, no nagging |
| "Interested" on an opportunity makes one task with what's needed as its steps | Asks less of me |
| A second, silent notification channel "Work in the background" | Android demands a notification while the night's work runs |
| The app counts for itself whether it's working for me ("How it's going"), and never asks | Asks less of me |
| Fonts are the phone's own | Simpler, and Hindi and ₹ are covered |
| A running timer says what I'm doing and comes first on Today; a question or a sign-up waits below it, unfilled | Asks less of me: one thing at a time |
| A tap on a note in the list opens it; there I read it and change it | Simpler |
| With filing switched off a note says "Not filed" and no AI reads it; tasks in it are still picked up | Costs less; nothing is lost |
| A card's **More** or **Less** is my own word and never fades; a change of weight the night made that I undo comes back and holds for 30 days | My words count more than a guess |
| Only a day's first digest can bring the notice that something came later | Asks less of me |
| "You opened 8 of 10" counts the last 7 days | Simpler |
| Sharing something in offers three guesses and **Somewhere else**; the full list of places is folded away | Asks less of me |
| The Projects list has no group chips; filters appear from 15 projects on | Simpler |
| A task made in a note takes the note's project | Asks less of me |
| When a project is split, a running timer goes along with its task; time already counted stays where it was spent | True to what happened |
| Opening a finished project again never starts a watch that was only planned, or one I had paused | Starting to follow something is mine to decide |
| "Nothing changed" is only said after a check really ran; a topic never checked says nothing | Every line has to be true |
| A deadline within three days is always among the digest's first cards, even past their number | On time comes before short |
| Undoing a list brought back puts it to rest again, and it still counts as brought back | Asks less of me: it won't come again tomorrow |

## Changes to the PRD's skeleton

| Change | Why |
| --- | --- |
| N1.4, S1.2 and B3.2 are Must | Moments 2 and 5 and the safety of my notes depend on them |
| New requirements: N2.3 to N2.7 (the desktop's program, its folder, clearing GitHub, a lost phone, late copies), S1.4 (no upkeep), S1.5 (nothing piles up), S3.5 (search), I7.3 (suggested sources), C3.4 (what may leave the phone, and keys), B1.2 (first start), B3.4 (my lists from files) | My points asked for them, and no requirement did |
| Stage 1 ends with drawings of every screen; stage 4 is tested with the phone on and the app never opened | The phone does the searches now |
| Every number that stood in brackets is a default in `Settings.kt`, and can be changed in the app | – |

## Ideas that could be one thing

| Pair | What it became |
| --- | --- |
| M1 Interests, opportunities, local events, my sources | One kind of thing: a topic with a plan. Opportunities and events are topics with rules of their own; a source I pick stands on its own or under a topic |
| M2 Picking up a project, resuming a topic | One catch-up: both open with what happened while they rested |
| M3 Condensing unread results, summarising a project | One way of shortening: `Shorten` |
| M4 Digests, alerts, reminders, timers | One judge: `Weigh` for what matters, one planner for all alarms, one place for notifications. The same thing is never announced twice |
| M5 Ideas, interests, goals, projects | Four things; each can become another with one tap (`MADE_FROM`) |
| M6 Filters, sections, the in-app AI | One box for finding, adding and asking; filters and sections for browsing |
| M7 FocusAnchor's two kinds of learning | One: `signal` rows feed what I like and when I study |
| M8 The three radars | One engine. The interests and rules of two come along; the Side Quests Radar fits as one more topic if I want it |
| M9 The digest and Claude's morning brief | Two things. The digest shows the day too, so it could take over |
| M10 Pick for me, Next | One: Next is already picked; "Something else" picks again |
| M11 Kept ideas for posts, notes | One: a kept idea is a note |

## What only time or a phone can show

| Not certain yet | When it is measured |
| --- | --- |
| What a month really costs (worked out: about ₹100) | Stage 5, over a pretend month with real prices; then in use |
| Whether my phone wakes on time at night | Two weeks with the little wake test (PK-Q14), if I like; in any case stage 8 |
| Battery use, and whether the night's alarm holds on phones by other makers | Stage 8, on my S23 and on two remote phones |
| Whether Keep's export still looks as described | When the file arrives, before stage 2 is closed |
| Whether GitHub accepts release files in an empty repository (the app asks for a README, which avoids the question) | Stage 2, with my key |

<!-- From here on written by tools/make_lists.py -->

## Area by area

Smaller choices, made while the areas were written. Each area file has its own.

**Notes**

| Decision | Why |
| --- | --- |
| Trashed and archived Keep notes come in as tagged notes | My data is safe: the bin empties after 30 days |
| Interests, findings and study subjects come too, interests paused | B2-06; asks less of me |
| A line typed on the share sheet joins that note | Simpler |
| The copy before restoring stays inside the app | My data is safe: it can't overwrite the copy being restored |

**Desktop**

| Decision | Why |
| --- | --- |
| New batches hold rows after `desktop.sent`; after a loss, after `desktop.confirmed` | Costs less: an off computer doesn't get the same rows every 2 hours |
| After clearing, nothing is sent until the desktop shows up | Costs less |
| Old desktop data is kept aside, and a much smaller new phone is asked about | My data is safe |
| A public repository is refused | My data is safe |

**Projects**

| Decision | Why |
| --- | --- |
| Under 3 days, only step and problems | Asks less of me |
| AI's "In short" replaces no line | My data is safe |
| Sensitive projects aren't checked outside | My data is safe |
| An outside result needs a change word | Asks less of me |
| Offers last 14 days | Asks less of me |
| Reopening doesn't restart the watch | Can be undone |
| "Ask first" about sleep: one question per project and quiet spell | Asks less of me |
| A suggested link counts as new for 7 days | Asks less of me |
| One question about splitting waits per project, never more | Asks less of me |

**Research**

| Decision | Why |
| --- | --- |
| Without searching, still build a digest; search in full later | Asks less of me |
| "Look now" doesn't repeat a search of the last 20 hours | Costs less |
| No Lobsters search: none is documented | Simpler |

**Topics**

| Decision | Why |
| --- | --- |
| AI's plan never changes the title or kind | Simpler |
| No watch for a sensitive project | My data is safe |
| Imported interests don't lapse | Asks less of me |

**Channels**

| Decision | Why |
| --- | --- |
| A YouTube consent page counts as a block | My data is safe |
| "Read it for me" needs no action: it only fills the app's own summary | Simpler |
| A newsletter's first read goes back 7 days | Costs less |
| Items without a link are never searched for one | Costs less |

**Digest**

| Decision | Why |
| --- | --- |
| Opening a card on Today opens the digest too | Asks less of me |
| Deadlines stay out of group lines | My data is safe |
| "Two more sources" = two published since last shown | Simpler |
| Closed catch-up items shrink as usual | Asks less of me |
| Nothing returns while I'm away | Simpler |

**Opportunities**

| Decision | Why |
| --- | --- |
| One topic holds several kinds, by its queries' places | Simpler |
| The app never pauses or ends an opportunity topic | Asks less of me |
| Of my profile, only my city goes into event searches | My data is safe |
| Only rules can put one under "Not for me, as far as I can tell" | Asks less of me: no guess pushes it away |

**Ideas for posts**

| Decision | Why |
| --- | --- |
| Short video is one place for Reels, TikTok and Shorts; it can be split by adding places | Asks less of me |
| Open ideas are listed under Notes, chip "Ideas for posts", above the kept ones | Simpler: no new screen |
| Rule ideas stay beside AI ones, so a full week never gives fewer | Asks less of me |
| Likes are worked out from the ideas themselves, not stored | Simpler |

**Goals, habits and study**

| Decision | Why |
| --- | --- |
| "3 of 5 done" counts milestones only | Simpler |
| Habits and study sit on Projects, with no new tab | Simpler |
| FSRS without learning steps or random spread of days | Simpler |
| Study time is the time of day only, not weekdays | Asks less of me |

**In-app AI, the box and the log**

| Decision | Why |
| --- | --- |
| A seventh chip, "Command" | Asks less of me: I see it acts, not saves |
| A chosen kind goes by two words and stays on the phone | Simpler |
| Long or multi-line text is never a command | My data is safe |
| A sensitive answer sends only the best sensitive thing | My data is safe |
| A check left open becomes a question | Can be undone |

**Money and privacy**

| Decision | Why |
| --- | --- |
| A hold is a `spend` row | Simpler |
| A clock set back doesn't reopen an earlier month | Costs less |
| A time-out after sending is booked at the estimate | Costs less |
| Tasks made from a sensitive note are sensitive | My data is safe |
| **Test it** never spends money | Costs less |
| With less than 7 days of AI use, the estimate for a month starts from ₹100 | Simpler |
| Searching on my own phone shows sensitive things | Asks less of me |
| The in-app AI can't answer the app's questions for me, undo, rewrite my notes or my profile, back up, send to the desktop or clear digests; I do these with one tap | My data is safe; my words stay mine |
| What I erase for good also leaves the log: the line and its day stay, its words and contents go, and it can't be undone any more | My data is safe |

**Small comforts**

| Decision | Why |
| --- | --- |
| Selected text from other apps is saved first, asked about afterwards | My data is safe |
| A link I already have opens its note, with no second one | Asks less of me |
| Notifications about one task or habit have buttons; the digest's doesn't | Asks less of me |
| A pull on a task ticks it or moves it to tomorrow, and never deletes | Can be undone |
| No voice notes, no PDFs or other files: my first document leaves both out | My words |
| Projects as targets in the share menu, reading the digest aloud, handling several notes at once: not now | Simpler |

**The app itself**

| Decision | Why |
| --- | --- |
| Faults are `status` rows, one per code place | simpler |
| The report holds only allowed values, not scrubbed text | my data is safe |
| No update check in the app | simpler |
| A failed update waits on one screen for a fixed file | my data is safe |
| A copy made before an update replaces the last one only when the files in use can be read | my data is safe |
| First start never returns once finished | asks less of me |
| A file's source with a topic isn't "picked" | asks less of me |
