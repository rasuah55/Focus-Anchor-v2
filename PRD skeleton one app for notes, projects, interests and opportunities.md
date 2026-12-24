# PRD skeleton: one app for notes, projects, interests and opportunities

Dec 22, 2026 · @Chinmay

One phone app for one person. It holds every note, makes growing projects easy to return to, follows interests in the background, finds opportunities that fit, and comes up with ideas for what to post.

This is the frame of the PRD (product requirements document). What the intent document settles is written in as short requirements. Each one gets filled out later, like the sample in section 7.

As it stands, 83 of the 119 requirements can be written up in full. The other 36 wait for research, and none waits for an answer from me.

**Worth reading first:** section 2 for the scope, section 9 for what the app may do alone, and section 15 for what happens unless I say otherwise. The rest is mostly for whoever builds it. Whoever fills it in starts with the cautions in section 16.

**How to read it**

- **Numbers.** A requirement’s number starts with the idea it comes from in the Doc, so N1.2 is the second one from idea N1.
- **Priority.** *Must* means the app isn’t done without it: everything I asked for, plus what keeps my notes safe and the facts right. *Should* is detail Claude suggested, and it stays unless it costs too much or gets in the way. *Bonus* is only worth doing if it’s easy.
- **Status.** *Ready* can be written up in full. *Research* waits for something in section 12. *Decide* waits for an answer from me, which nothing does right now.
- **\[Square brackets\]** mark a first guess, usually a number, that gets settled before the full PRD.

## 1. Purpose and success

The app is for me alone, on one phone, and the time I have for it changes from day to day.

**The problem.** My notes sit in several places, and projects are hard to pick up again after a break. Most of what I’d like to keep up with goes unfollowed. The radars I have miss their schedule, and FocusAnchor looks like too much to start using.

**How I’ll know it works.** The app counts these by itself, so there’s never a survey to fill in.

| It’s working when | What to count | Target |
| --- | --- | --- |
| I open it most days | Days I opened it, out of the last 30 | \[20\] or more |
| I feel up to date | Digests I opened out of the last 30, and important items that expired before I saw them | \[20\] or more, and \[none\] |
| Projects are easy to return to | Time from opening a sleeping project to doing something in it | \[5 minutes\] or less |
| It never becomes a chore | Things waiting for an answer from me at any one time | \[5\] or fewer |

## 2. Scope

The first version holds everything in section 6, done well. Only a few things are optional or left out.

**Only if it’s easy**

- Reading activity from my GitHub repositories (N2)
- Sending each group of similar queries to its own AI provider (C3)
- Taking over the Side Quests Radar, which would need a lot of customising (M8)

**Left out on purpose**

- Voice notes, and files other than photos
- Connections to anything but GitHub and an inbox for newsletters, so not to my own mail or calendar
- A laptop or web version, accounts for other people, and an app lock
- Points, streaks and other game features
- Applying, buying or messaging anyone for me, and any advice to buy or sell
- Writing, researching or publishing posts, since the app only comes up with ideas and tags them
- Music, since only podcasts count on Spotify
- Backups kept online, since GitHub only passes encrypted data on to my desktop

## 3. Rules that hold everywhere

Every requirement has to respect these twelve rules, so they aren’t repeated in each one.

1. **Save first.** Whatever I add is stored on the phone before anything else happens to it.
2. **Rules before AI.** Every job has a version that works without AI. AI only makes it better.
3. **One thing to decide.** A screen asks for one thing at most, with an answer already filled in. Skipping it is always fine.
4. **Small things alone.** The app acts alone on small things, and asks before starting or linking anything (section 9).
5. **Everything can be undone,** apart from what can’t be taken back, such as a search already sent.
6. **Nothing hides its age.** Topics, projects and backups always show when they were last updated.
7. **Gaps are said out loud.** When the app doesn’t know, it says so. A guess is always marked as one.
8. **The spending limit holds.** The app does less before it spends more.
9. **No scolding.** There’s no backlog, no red counter and no word like “overdue”.
10. **Nothing to maintain.** Nothing needs running, tidying or updating by hand, and anything worth tuning is in the app’s settings.
11. **Reading isn’t obeying.** Nothing the app reads outside, such as a web page or a newsletter, can make it do something.
12. **My data stays with me.** Everything is kept on my phone and my desktop. As little as possible goes online, for as short as possible.

## 4. The seven moments, as tests

The intent document describes seven moments the app should get right. It isn’t done until all seven pass.

| Moment | It passes when |
| --- | --- |
| A normal morning | The digest is ready by \[8 am\]. The first screen says what matters before I scroll. Linking a finding to a project takes one tap. |
| Something catches my eye | Sharing it from another app takes \[two\] taps and works without internet. It turns up under the right project or topic, and one tap puts it right if not. |
| A new interest | One sentence gives me a filled-in plan within \[10 seconds\]. One tap starts it, and its first results are in the next digest. |
| Back to a project after five months | It opens on where I left off and the next step. Past decisions show what has changed since. I can carry on without typing anything. |
| Three weeks away | One catch-up covers it all, no longer than \[two screens\]. Anything about to expire is at the top, and nothing is marked as late. |
| A tight month | With no money left, a digest still comes every day. Notes, projects, tasks and timers work as before. |
| Something to post about | A week of work gives at least \[five\] ideas, each based on something I did or read. Each one is tagged with places, formats and how urgent it is, and none uses anything tagged sensitive. |

## 5. The things in the app

*Diagram: Everything can end up in a project, and from there in an idea for a post (the things in the app, and how they connect)*

+ Topic · Something I follow, or a kind of · opportunity I’m looking for
+ Goal · Something I want to reach, with · milestones on the way
+ Source · A site, a channel, a blog, a podcast, · a forum or a newsletter
+ Finding · A piece of news, a repository, an app · or an opportunity, with its sources
+ Digest · Each day’s findings, plus short · versions of what went unread
+ Note · Text, a link or a photo, kept · word for word
+ Project · Everything about one piece of work
  + Notes and findings · Can help several projects
  + Decisions · What I chose, and why
  + Tasks · What’s next, with any timers
  + Time spent · Counted, and easy to correct
+ Idea for a post · Something I could post about, tagged · with where, what format and how soon
+ Log: everything the app does to any of these, with the reason and an undo
+ Topic → Source: looks in
+ Source → Finding: brings back
+ Finding → Digest: goes into
+ Finding → Project: once I approve
+ Note → Project: filed by itself
+ Goal → Project: holds
+ Goal → Topic: can hold topics too
+ Project → Topic: can start a topic
+ Project → Idea for a post: gives ideas for

A note can also belong to a topic. An idea starts as a note, and can become a topic, a goal or a project without being typed again (M5). An idea for a post that I keep is a note with a few extra tags (M11). Habits and study prompts stand alone, or belong to a goal or a project.

What I read, use or skip in a digest changes how often its topic is searched. A quick look is a few searches, and a proper dig keeps going until nothing new turns up.

**Built once, used everywhere.** The intent document lists where ideas could merge. The PRD builds each of these a single time:

- **One way to follow.** Interests, opportunity searches and the sources I pick work alike, with different rules for each (M1, M8).
- **One catch-up.** A sleeping project, a paused topic and weeks away all get the same kind of summary (M2).
- **One way to shorten.** Unread results and project summaries both use it (M3).
- **One judge of what deserves attention.** It serves the digest, alerts, reminders and the next thing to do, so nothing shows up twice (M4, M10).
- **One box** to add, find or ask anything (M6).
- **One picture of me,** with what I care about and when I’m active (M7).

## 6. Requirements

Every idea about the app itself has at least one requirement here, one line each for now. The ideas about outside projects (E) and about how the work runs (W) are in sections 12 and 13.

### Notes

| No. | What it does | Priority | Status |
| --- | --- | --- | --- |
| N1.1 | Takes in text, links and photos in one step, from inside the app or by sharing to it | Must | Ready |
| N1.2 | Saves each one word for word before anything else happens, with or without internet | Must | Ready |
| N1.3 | Files it by itself under a topic or project, and picks out any tasks and dates | Must | Research |
| N1.4 | Shows where it went, marks the ones it’s unsure of, and learns from a one-tap fix | Should | Ready |
| N1.5 | Keeps the text of a linked page, and makes the words in photos searchable | Should | Research |
| N1.6 | Lets me edit a note, and keeps simple formatting and checklists | Must | Ready |
| N1.7 | Lets me add a line of my own to anything: a finding, a project, a topic or an opportunity | Should | Ready |
| N2.1 | Syncs to my desktop through a private GitHub repository that only holds encrypted data, and only until the desktop has it | Must | Ready |
| N2.2 | Reads what changed last in the repositories tied to my projects, without ever changing them | Bonus | Ready |
| N3.1 | Lets me download every note, photo and project as ordinary files | Must | Ready |
| N3.2 | Backs itself up on the phone, outside the app, and restores from that copy or the one on my desktop | Must | Ready |
| N4.1 | Brings in my Google Keep notes with their tags and photos, and lists anything that didn’t arrive | Must | Research |

### Projects

| No. | What it does | Priority | Status |
| --- | --- | --- | --- |
| P1.1 | Holds 25 to 50 projects or more, each with its notes, tasks, decisions, findings and time spent | Must | Ready |
| P1.2 | Lets a quiet project fall asleep after \[30 days\], and wakes it when I come back | Should | Ready |
| P1.3 | Copes with growth: offers to split off a big side branch, and keeps changed goals on record | Should | Ready |
| P1.4 | Lets me finish or drop a project properly, and keeps what’s in it searchable | Should | Ready |
| P2.1 | Opens on where I left off, then the next step, in a few lines | Must | Research |
| P2.2 | Lets me trace past decisions, with what has changed since shown inside them | Must | Research |
| P2.3 | Says more the longer I’ve been away | Should | Research |
| P3.1 | Takes a one-line update, and works out which project it’s for and what kind of update it is | Must | Research |

### Background research

| No. | What it does | Priority | Status |
| --- | --- | --- | --- |
| R1.1 | Searches on every active topic by itself, while the app is closed | Must | Research |
| R1.2 | Chooses a quick look or a proper dig, and digs when I ask, even for a one-off question | Must | Ready |
| R1.3 | Tries again when a search fails, and tells me only about what stays broken | Should | Ready |
| R1.4 | Reads sources in other languages, and reports in English | Should | Ready |
| R2.1 | Turns one sentence into a filled-in plan that one tap approves | Must | Ready |
| R2.2 | Sets how often and how deep to search by itself, and takes a correction in a tap or a sentence | Must | Research |
| R3.1 | Reports what’s new since last time, why it matters to me and what’s still unclear | Must | Ready |
| R3.2 | Ties every fact to its source, marks guesses, and redoes a card I report as wrong | Must | Ready |
| R4.1 | Puts trusted sources first and highlights the rest, with a switch to turn that off | Must | Research |
| R4.2 | Judges trust topic by topic, and lets me trust or block a source | Should | Research |

### What to follow

| No. | What it does | Priority | Status |
| --- | --- | --- | --- |
| I1.1 | Finds GitHub repositories that suit my projects and interests, small and new ones included | Must | Research |
| I1.2 | Watches the ones I rely on for big releases or signs of being abandoned | Should | Ready |
| I2.1 | Finds new Android and iOS apps tied to what I follow or a problem a project has | Must | Research |
| I3.1 | Follows each finance subset as its own topic, with its own rhythm | Must | Research |
| I4.1 | Follows tech and AI: research, releases, techniques, small projects and phones | Must | Research |
| I4.2 | Follows discussions, and how opinions are shifting | Must | Research |
| I5.1 | Adds any new area from one sentence, and now and then suggests one | Must | Ready |
| I5.2 | Lets a big area hold smaller topics, opened up one at a time | Should | Ready |
| I5.3 | Brings across the radars’ interests and my profile as a start | Should | Ready |
| I6.1 | Follows a topic for a while, pauses it or stops it, and catches me up when it resumes | Must | Ready |
| I6.2 | Pauses a topic by itself, but rarely, and says so | Must | Ready |
| I7.1 | Follows the YouTube channels, blogs, Spotify podcasts and forums I pick, from a link or a name | Must | Research |
| I7.2 | Says what a new video or episode covers and whether it’s worth my time, with the main points when there’s a transcript | Should | Research |
| I8.1 | Takes in newsletters, through an address of its own or another way to sign up | Must | Research |
| I8.2 | Splits an issue into its separate items, and keeps the whole issue readable | Should | Ready |
| I8.3 | Shows a sign-up that needs confirming on Today at once, and stops a newsletter in one tap | Should | Ready |

### Opportunities

| No. | What it does | Priority | Status |
| --- | --- | --- | --- |
| O1.1 | Starts a search from any idea, project, interest or goal | Must | Ready |
| O1.2 | Looks for all four kinds, each in its own way | Must | Research |
| O2.1 | Checks each one against my profile: whether I qualify, what’s needed and by when | Must | Ready |
| O2.2 | Says what it couldn’t find out, and checks that it’s still open | Should | Ready |
| O2.3 | Keeps track of the ones I’m interested in, moves them up as a deadline nears, and learns from “not for me” | Should | Ready |
| O2.4 | Shows me my profile, and suggests changes for me to approve | Should | Ready |
| O2.5 | Shows pay, fees and prices in rupees with the original beside them, and deadlines in my own time | Should | Ready |

### Ideas for posts

| No. | What it does | Priority | Status |
| --- | --- | --- | --- |
| A1.1 | Comes up with ideas for posts from my projects, notes and findings, and leaves the writing and research to me | Must | Ready |
| A1.2 | Shows what each idea is based on, and never uses anything tagged sensitive | Must | Ready |
| A1.3 | Keeps the ideas I like with my notes, learns from the ones I use, and lets the rest fade | Should | Ready |
| A1.4 | Brings ideas when I ask, and in a section of the daily digest | Must | Ready |
| A2.1 | Tags each idea with every place and format it suits, with a similar or a different angle for each | Must | Research |
| A2.2 | Lets me change the list of places and formats, and filter ideas by them | Should | Ready |
| A2.3 | Tags how urgent each idea is, and whether it would need a new angle or more research to work later | Must | Ready |

### Digests

| No. | What it does | Priority | Status |
| --- | --- | --- | --- |
| D1.1 | Shortens what I didn’t read, keeps its deadline and key facts, and adds it to the next digest | Must | Research |
| D2.1 | Brings back important things I skipped, and says why | Must | Ready |
| D3.1 | Leaves nothing out: the top items first, the rest folded into sections and cards | Must | Ready |
| D3.2 | Merges the same news from several places into one card | Should | Research |
| D3.3 | Lets me change the order, the folding and when it arrives | Must | Ready |
| D4.1 | Keeps older digests, and the full version of everything with its sources | Must | Ready |
| D5.1 | Arrives every day by \[8 am\], with a slower rhythm for items that suit one | Must | Ready |
| D5.2 | Covers enough to stand in for Claude’s morning brief, apart from mail and calendar | Must | Ready |

### Learning from what I use

| No. | What it does | Priority | Status |
| --- | --- | --- | --- |
| L1.1 | Ranks by what I engage with, without ratings or surveys | Must | Research |
| L1.2 | Tells “no time” from “not interested”, and acts at once when I ask for more or less of something | Should | Research |
| L2.1 | Shows more or less of a topic by itself, gradually, without hiding important news | Must | Ready |
| L2.2 | Shows me what it thinks I care about, and lets me correct it | Should | Ready |
| L2.3 | Keeps a little room for things outside my usual reading, marked as such | Should | Ready |

### Finding things

| No. | What it does | Priority | Status |
| --- | --- | --- | --- |
| F1.1 | Filters everything by topic, project, kind, source, date, deadline, and read or unread | Must | Ready |
| F2.1 | Sorts by relevance, importance, engagement or date, with a blend as the normal order | Must | Ready |
| F3.1 | Jumps to any section, and searches the whole app from one box | Must | Ready |

### Sharing between projects

| No. | What it does | Priority | Status |
| --- | --- | --- | --- |
| X1.1 | Suggests links between findings and projects, and lets me approve several at once | Must | Research |
| X1.2 | Lets a suggestion I ignore fade away, so nothing piles up waiting for a yes | Should | Ready |
| X2.1 | Brings up what other projects taught me when I start something similar | Must | Ready |
| X3.1 | Checks what it already knows before searching, and keeps a finding for a sleeping project until I return | Must | Ready |

### Tasks, timers and notifications

| No. | What it does | Priority | Status |
| --- | --- | --- | --- |
| T1.1 | Shows what needs doing across all projects in one short list | Must | Ready |
| T1.2 | Adds tasks alone only where I’ve allowed it, or when a deadline or opportunity calls for one | Must | Ready |
| T1.3 | Takes a task as one typed line, and offers to shrink, move or drop one that keeps slipping | Should | Ready |
| T2.1 | Runs countdowns, reminders and “check back” timers, several at once, while the app is closed | Must | Research |
| T2.2 | Counts time spent on each project, and lets me add or correct it afterwards | Must | Ready |
| T3.1 | Notifies me only about deadlines, the digest, big news, and timers and reminders | Must | Ready |
| T3.2 | Works out what counts as big news for each topic | Must | Research |
| T3.3 | Keeps quiet hours, and lets me switch each kind off by itself | Should | Ready |
| T3.4 | Shows problems and money warnings on Today, never as a notification | Should | Ready |

### Goals, habits, study and Pick for me

| No. | What it does | Priority | Status |
| --- | --- | --- | --- |
| H1.1 | Holds goals with milestones, with projects and topics under them | Must | Ready |
| H2.1 | Tracks habits so that one missed day breaks nothing | Must | Ready |
| H3.1 | Sends short study prompts, timed to when I really study | Must | Research |
| H4.1 | Picks one thing for me to do, with a reason | Must | Ready |

### Acting alone, and undo

| No. | What it does | Priority | Status |
| --- | --- | --- | --- |
| U1.1 | Logs every action with its reason, and lets me undo it | Must | Ready |
| U1.2 | Brings back anything I deleted myself, for \[30 days\] | Should | Ready |
| U1.3 | Lets me set how much it does alone, and asks first after I’ve undone the same thing twice | Should | Ready |

### Simplicity, screens and the in-app AI

| No. | What it does | Priority | Status |
| --- | --- | --- | --- |
| S1.1 | Is useful on the first day, with nothing to set up but the notes and a few interests | Should | Ready |
| S1.2 | Shows one short catch-up after weeks away | Should | Research |
| S1.3 | Keeps parts I don’t use out of sight | Should | Ready |
| S2.1 | Keeps to three layers, with each thing’s settings on the thing itself | Should | Ready |
| S3.1 | Has an in-app AI that can do everything the app can, from any screen, and asks where a wrong move would matter | Must | Ready |
| S3.2 | Answers from my own notes and findings first, shows where from, and says what a long dig will cost | Should | Ready |
| S3.3 | Keeps its answers, so I can find one again or save it as a note | Should | Ready |
| S3.4 | Never takes what it reads outside the app as an instruction | Must | Ready |
| S4.1 | Opens on where things stand, one next thing, the top of the digest and a project to pick up again | Must | Ready |
| S5.1 | Looks calm and readable in light and dark, and works with one hand | Must | Research |

### Cost, privacy and plain rules

| No. | What it does | Priority | Status |
| --- | --- | --- | --- |
| C1.1 | Never spends more than ₹2,000 a month on everything together, and does less as the money runs down | Must | Research |
| C1.2 | Shows what’s been spent and on what, and lets me change models and limits in settings | Must | Ready |
| C2.1 | Keeps working through months with little or no money | Must | Research |
| C2.2 | Catches up on what mattered once there’s money again | Should | Ready |
| C3.1 | Sends AI requests only to providers that keep nothing, in rotation, and more often for sensitive things | Must | Ready |
| C3.2 | Treats nothing as sensitive until I tag it, then keeps it apart from everything else | Must | Ready |
| C3.3 | Sends each group of similar queries to its own provider | Bonus | Ready |
| C4.1 | Gives every job a version that works without AI | Must | Research |

### Platform

| No. | What it does | Priority | Status |
| --- | --- | --- | --- |
| B1.1 | Runs on any recent Android phone, alerts me while closed, takes shares from other apps, and works without internet | Must | Research |
| B2.1 | Is built in a new repository, reusing FocusAnchor’s date reading, task ranking, study timing and provider rotation | Should | Ready |
| B3.1 | Switches to another model, provider or source when one stops working, and puts what it can’t fix into one report for Claude Code | Should | Ready |
| B3.2 | Updates without effort, backs up first, and never touches my notes | Should | Research |
| B3.3 | Shows in one place whether everything is running: the last search, the last backup, the last copy on my desktop and the money spent | Should | Ready |

## 7. One requirement, filled in

This is how much detail each line in section 6 gets later. The numbers are examples.

**D2.1 Brings back important things I skipped, and says why**

- **What happens.** Before each digest is put together, the app looks through what I’ve skipped in the last \[30\] days. Something comes back if it now affects one of my projects or decisions, if its deadline is within \[7\] days, or if it marks a big change in something I follow. It counts for more when several independent sources confirm it.
- **What I see.** A normal card with one extra line on top: “Back because the deadline is Friday. You skipped it on 3 December.” If something new has happened, that comes first.
- **Limits.** The same thing comes back at most \[twice\], and never after I’ve dismissed it.
- **Without AI.** The same rules choose what comes back, and the reason is a fixed sentence with the date filled in.
- **Without internet or money.** It works from what’s already on the phone.
- **Log and undo.** Each return is logged with its reason. “Don’t bring this back” stops it for good.
- **It passes when,** in a month of test data, everything skipped with a deadline comes back before that deadline, and nothing dismissed ever does.

## 8. Screens

Each screen answers one question. There’s a sketch of Today in the intent document, under S4.

| Screen | The question it answers | What’s on it |
| --- | --- | --- |
| **Today** | What matters right now? | One line on where things stand, one thing to do next, the top of the digest, and a project to pick up again |
| **Tasks** | What needs doing? | A short list from every project, with any timers that are running. It opens from the next thing to do |
| **Digest** | What’s new? | The most important items, then a line per section that folds open. Ideas for posts have their own section. It has an end, and says so |
| **Projects** | Which one am I looking for? | The few I’m working on, then the sleeping ones, then the finished ones. Goals sit above them once I have any |
| **A project** | Where was I? | Where I left off and the next step, then decisions, then its notes, tasks, findings and time |
| **Following** | What is the app looking for? | Topics, opportunity searches, and the channels, blogs, podcasts, forums and newsletters I’ve picked, each with when it was last checked. Also the opportunities I’m interested in |
| **A topic** | What has it found? | Its findings, its plan in plain words, and how to change, pause or stop it |
| **Notes** | Where did I put that? | Every note, newest first, with filters. Ideas for posts that I’ve kept are here too |
| **The box** | Where does this go, or where is that? | On every screen. It takes a note, a link, a task, a search or a question |
| **Log and status** | What has it done, and is it working? | Everything the app did by itself, each with an undo. Also the last search, the last backup, the last copy on my desktop and the money spent |

Today, Projects, Following and Notes are always one tap away. A thing’s own settings sit on that thing, and the few that cover the whole app are next to the status. Habits and study prompts appear on Today once I use them, and only notify me if I set a reminder.

For each screen, the full PRD also says what it shows when it’s empty, without internet, and after weeks away.

## 9. What the app may do alone

The app decides small things by itself and leaves the rest to me. All of it goes in the log, with the reason.

| Action | Who decides | Can it be undone? |
| --- | --- | --- |
| Search, sort, and set how often and how deep to look | The app | Yes, apart from a search already sent |
| File a note | The app | Yes |
| Show more or less of a topic | The app, a little at a time | Yes |
| Let a quiet project fall asleep | The app | Yes, by opening it |
| Pause a topic | The app, but rarely, and never because I was away | Yes |
| Add a task | The app, where I’ve allowed it, or when a deadline or an opportunity calls for one | Yes |
| Do something I ask the in-app AI for | The app. It checks with me first if that would delete something, change more than \[5\] things at once, cost more than \[₹20\], or use something tagged sensitive | Yes, apart from money already spent |
| Start following a topic | Me, with one tap on a filled-in plan | Yes |
| Link a finding to a project | Me | Yes |
| Change my profile, or split a project in two | Me | Yes |
| Delete a note, a project or a topic | Only me | Yes, for \[30 days\] |
| Go over the monthly limit, or sign up, apply, buy, post or send anything | Nobody. The app can’t do it | It never happens |

What waits for a yes doesn’t pile up. If I haven’t answered within \[14 days\], it fades from view, and the log still has it.

## 10. When something is missing

The app stays useful through all of these. It says what’s going on in one line on Today, not in a notification.

| What happens | What still works | What changes |
| --- | --- | --- |
| No internet | Everything I’ve added or already received, such as notes, projects, tasks, timers and old digests | New findings and AI answers arrive once there’s a connection |
| AI doesn’t answer | Everything | The app tries another provider, then lets rules do the job. Cards and summaries get plainer, and a question gets search results instead of a written answer |
| No money left this month | Everything rules can do. A digest still comes every day, from free sources | Proper digs and polished wording stop. The app says so once, and catches up on what mattered when there’s money again |
| A source or a search service stops working | The other sources | The app tries again, then switches to another one. The topic shows when it was last checked |
| I’m away for weeks | Searching carries on, as quick looks | Proper digs wait until I’m back, and no topic is paused for it. One short catch-up is ready when I return |
| The phone is lost or replaced | The copy on my desktop | Everything up to the last sync comes back on the new phone. If the old one is lost, whatever came after that is lost with it |

## 11. How good it has to be

These targets are what the audits measure. The research on cost and on building for Android may still move the numbers in brackets.

| Quality | Target |
| --- | --- |
| Quick | Today opens within \[2 seconds\], and a note is saved within \[1 second\], with or without internet |
| On time | At least \[29\] of every 30 digests are ready by \[8 am\] |
| Safe | No note is ever lost while I have the phone. A backup runs every \[day\], my desktop gets a copy whenever it’s on, and a new phone is ready within \[30 minutes\] |
| True | Every fact on a card is in its source. A check of \[50\] random cards finds none that isn’t |
| Room to grow | It stays as quick with \[100\] projects, \[10,000\] notes, 100 topics and sources to follow, and \[3 years\] of digests |
| Cheap | A normal month stays under ₹2,000, and no month goes over it |
| Light on the phone | It uses at most \[3%\] of the battery in a day. Photos and backups wait for Wi-Fi |
| Private | AI requests go only to providers that keep nothing, and anything tagged sensitive is sent on its own |
| Easy to read | Text follows the size set on the phone, and everything works with one thumb |
| Any phone | It works the same on my Samsung S23 and on phones from \[two\] other makers |

## 12. What the PRD still waits for

Sixteen things have to be looked up, and ten of them come before the full PRD. Each one holds up only the requirements next to it.

| What to find out | What it holds up | When |
| --- | --- | --- |
| What makes it easy to return after a long break, how LifeOS-type projects handle it, and why people stop using them | P2.1, P2.2, P2.3, S1.2 | Before the full PRD |
| How OSINT projects find and watch sources, judge them, and link related items | R4.1, R4.2, X1.1, D3.2, T3.2 | Before the full PRD |
| How far plain rules can go for each job | C4.1, N1.3, P3.1, R2.2, D1.1, D3.2, L1.1, L1.2, R4.1, R4.2, T3.2 | Before the full PRD |
| Which sources cover each interest, free ones first | I1.1, I2.1, I3.1, I4.1, I4.2, C2.1 | Before the full PRD |
| Where each kind of opportunity can be found | O1.2 | Before the full PRD |
| What it would all cost each month | C1.1, C2.1 | Before the full PRD |
| What can run the searches while the phone is off, and whether Fathom can do the searching | R1.1 | Before the full PRD |
| The best way for one person to build an Android app, Google’s rules for installing it, and what Samsung and other makers do to apps in the background | B1.1, B3.2, T2.1 | Before the full PRD |
| How to follow YouTube channels and Spotify podcasts for free, and where their transcripts can come from | I7.1, I7.2 | Before the full PRD |
| The cheapest and most private way to receive newsletters, with or without a mailbox | I8.1 | Before the full PRD |
| Which apps get the look and feel right | S5.1 | Before the design |
| How to match each Google Keep photo to its note | N4.1 | With the detailed plans |
| How well a phone reads the text in photos by itself | N1.5 | With the detailed plans |
| Whether the design for watching institutions’ research pages can be reused | I3.1 | With the detailed plans |
| When to ask a study question again | H3.1 | With the detailed plans |
| What works in each place and format for posts, and how long to wait before a subject can come back | A2.1 | With the detailed plans |

Some of this has been started. The notes are in the project, in one-app-research-notes.md.

## 13. Building it in stages

Each stage is finished and audited before the next one starts. I test the app once, when all of them have passed.

| Stage | What it adds | It passes when |
| --- | --- | --- |
| 1. Design | Every screen, card and message in the app, drawn | A fresh reviewer gets through the seven moments on the drawings alone |
| 2. Notes and safety | Adding, filing and finding notes, the Google Keep import, backup, the sync to my desktop, and the log with undo | Every old note has arrived, and the desktop’s copy restores onto an empty phone |
| 3. Projects and tasks | Projects, the return summary, decisions, tasks, timers and reminders | A project left alone for five pretend months opens on where it was left |
| 4. Research by rules | Topics, the channels, podcasts and newsletters I pick, trust, and a daily digest made without AI | It runs for \[14 days\] with the phone off, on time and from free sources |
| 5. AI on top | Better filing, summaries and wording, the in-app AI, the spending limit and provider rotation | It still works with AI switched off, and a month of use costs under ₹2,000 |
| 6. Learning, opportunities and post ideas | Ranking by use, things that come back, links between projects, all four kinds of opportunity, and ideas for posts | Three months of pretend use stay calm, and nothing with a deadline is missed |
| 7. Goals, habits and study | What comes along from FocusAnchor, with Pick for me | Each part stays out of sight until it’s used |
| 8. The whole app | Nothing new | It passes the seven tests in section 4, the targets in section 11 and every audit listed under W2 in the intent document |

Rules come before AI on purpose. That way, every job has a version that works without AI from the start.

**What I’ll have to provide**

- Before stage 2: FocusAnchor’s backup file, the Google Takeout file, a new GitHub repository for the code, and a private one for the sync
- Before stage 4: an account with whichever service runs the searches, and an address for newsletters if one is needed
- Before stage 5: an AI account with a spending limit set on it

## 14. Risks

| What could go wrong | What keeps it in check |
| --- | --- |
| It becomes too much, and I stop opening it | One thing to decide per screen, three layers, and nothing on show that I don’t use (S1.3, S2.1) |
| I test it only at the end, so a misunderstanding comes out late | The seven moments are checked at every stage. One look at the drawn screens before the build would help most (section 15) |
| Searches miss their schedule, as the radars’ do now | They run online instead of on the phone, a failed one is tried again, and Today says when something stays broken (R1.1, R1.3) |
| A card says something that isn’t true | Every fact leads to its source, a guess is marked as one, and a card I report gets redone (R3.2) |
| It costs more than planned | Rules do each job first, the limit can’t be crossed, and the cost is worked out before the full PRD (C1.1, C4.1) |
| Notes get lost | They’re saved before anything else happens, backed up on the phone, and copied to my desktop. Today says so when the desktop hasn’t had a copy for \[three days\] (N1.2, N2.1, N3.2) |
| Android silences timers, or makes the app harder to install | Both are looked into before the full PRD, then tried on phones from several makers (B1.1, T2.1) |
| A model, an AI provider or a source disappears | The app switches to another by itself, and rules fill in until it has (B3.1) |
| It learns the wrong thing and hides what matters | Importance overrules habit, and I can see and correct what it thinks I care about (L2.1, L2.2) |
| It keeps growing and never gets finished | New ideas go on a list for the next version, and every stage has an end |
| A web page or a newsletter tries to steer the AI | What the app reads outside is never taken as an instruction, and whatever matters still needs my tap (S3.4) |
| An idea for a post gives away something private | Nothing tagged sensitive is used, and each idea shows what it’s based on (A1.2) |

## 15. Questions still open

None of these holds anything up. All my answers so far are in the intent document, under Question rounds.

**What happens unless I say otherwise**

| Question | What happens |
| --- | --- |
| When is the digest ready? | By 8 am, around when Claude’s morning brief comes |
| When is it quiet? | From 10 pm to 8 am. Timers and reminders I’ve set still ring |
| Do I see the screens before anything is built? | Once, as drawings, at the end of stage 1. I can skip it |
| Does the backup have its own password? | Not on my phone or desktop. What passes through GitHub is encrypted, with a passphrase I type once on each |
| What if a video or a podcast has no transcript? | The app goes by its title and description, and says so |
| What about articles behind a paywall? | It uses what’s free to read, and labels the rest |
| Do I have one account in each place I post, or several? | One in each. I can add more to the list |
| What comes across from the radars? | Their interests, my profile, and opportunities that are still open. Old reports stay in Notion |
| What is the app called? | It has no name yet, and only needs one by the end of stage 1 |

## 16. Cautions

Reading this against the intent document turned these up. They’re only written down here, not fixed. The codes in brackets say where the intent document has the answer.

| Where | What has to be fixed |
| --- | --- |
| All of section 6 | The one-line versions are older than the intent document. Each requirement has to be written from every point under its idea, not from its line here |
| Row 7 of section 12, stage 4 in section 13, and the missed schedule in section 14 | They still have the searches running online, with the phone off. The phone does them now (R1). Stage 4’s test becomes two weeks with the phone on and the app never opened |
| D5.1, On time in section 11, and A normal morning in section 4 | 8 am can’t hold after a night with the phone off. Only nights when it was on and had a connection can count (D5) |
| Nothing covers it yet | The first start has no requirement and no screen. Without it, Samsung stops the app during Three weeks away (B1) |
| N2.1 | One line for what is really a second program. It needs requirements of its own for installing it, for the folder that feeds the app, for clearing GitHub and for restoring a phone (N2). Section 2 has to say that it isn’t the laptop version that’s left out |
| C3.1, and Private in section 11 | They only cover AI. Searches follow another rule, and nothing says where the keys are kept (C3) |
| C1.1 | The limit can still be read in several ways (C1) |
| D1.1, D3.1, L1.1 | “Didn’t read” and “leaves nothing out” can’t be tested until they’re defined (D1, D3, and the words in Handover) |
| S3.1 against section 9 | “Everything the app can” clashes with “Only me” and “Nobody”. The AI can do what I can, asks where section 9 says so, and is bound by the last row too |
| N1.4, S1.2, B3.2 | They’re marked Should, but two of the seven moments and the safety of my notes depend on them. They have to be Must |
| Section 8 | There’s no way in to the log, the settings, my profile, older digests, search results or an opportunity’s own page. Each needs a place within three layers (S2, S4) |
| H1.1 to H4.1, T1.3, T3.1 | Too thin to build from. H1 to H4 follow FocusAnchor, and T1 and T3 have the rest |
| I4.2, I7.1 | Reddit only counts through web searches now, so no test may depend on it (I4) |
| I5.3, O2.1, O2.4 | The interests and my profile are in Notion. They reach the app as a file (Handover) |
| S3.4 | One line isn’t enough to be safe. A step that reads outside text may only hand text back, and pictures in a newsletter load only when tapped |
| Any phone in section 11, and all of section 13 | Weeks, months and other makers’ phones can’t be tested in real time, or by me. The tests need a clock that can be moved forward, saved results, and phones used remotely (W3) |
| Light on the phone in section 11 | The backup never leaves the phone, so only the sync has to wait for Wi-Fi |
| Section 12 | Five of the sixteen rows are answered, or nearly. The notes file it names can’t be opened from elsewhere, so use Research so far in the intent document |
| What I’ll have to provide, in section 13 | It’s incomplete. The list in Handover replaces it |
| Accounts, in section 15 | “One in each” is probably wrong. A place can be on the list twice (A2) |
| X3.1 against section 9 | A suggestion for a sleeping project waits for me there. It can’t fade after 14 days like the others (S1) |
| The counts at the top and in section 12 | Fixing all this adds requirements, so they change |
