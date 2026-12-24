# Intent document: projects, interests and opportunities in one app

Dec 22, 2026 · @Chinmay

One phone app that holds all my notes, keeps growing projects easy to return to, follows a wide range of interests in the background, finds opportunities that fit me, and comes up with ideas for what to post. It has to stay simple enough that I keep using it.

This sets out in detail what I want it to do and how it should feel. It isn’t the PRD (product requirements document): exact screens, limits and technical choices come later. Nothing is tied to how FocusAnchor works today.

**How to read it.** Every idea has a code, such as R2, so it can be picked up on its own later. The first points under each idea come from what I’ve said, with my answers in full in Question rounds. Points under **Suggested** are detail Claude filled in. I strike what’s wrong, and the rest goes into the PRD. **Research needed here** marks what has to be looked up before it’s settled, and [one list near the end](#mzj8e3m588y.84326) gathers all of those. The PRD that’s being built from this is Doc. What I already have is in What exists today. Whoever writes the PRD or builds the app starts with Handover.

## The intent at a glance

*Diagram: One research loop feeds both the digest and the projects (how the wanted parts connect)*

+ One phone app: simple on top, layers underneath, and an in-app AI that can do it all
+ Interests and ideas · Topics, channels, podcasts · and newsletters to follow
+ Background research · News, repositories, apps, · papers and opportunities
+ Daily digest · New items, plus a short · version of unread ones
+ Tasks and timers · What needs doing now, · from every project
+ Projects · Share findings, and are · easy to resume later
+ Opened or skipped · Shapes what is searched · and what is shown
+ Notes · All of them in one place: this app, synced to my desktop
+ Ideas for posts · Tagged with where each · could go, and how soon
+ Interests and ideas → Background research
+ Background research → Daily digest
+ Daily digest → Opened or skipped
+ Opened or skipped → Background research: adjusts
+ Background research → Projects: approved findings
+ Projects → Background research: topics
+ Projects → Tasks and timers
+ Notes → Projects: keep projects up to date
+ Projects → Ideas for posts: give ideas

Interests and projects both send topics into the same research. What comes back goes to the digest and, once approved, to every project it helps. Notes keep the projects up to date. What happens in the projects then gives ideas for what to post.

- **Notes.** Put every note into this app, the one place they go.
- **Projects.** Manage ones that keep growing, and pick them up again months later.
- **Interests.** Research many areas in the background, read the channels, blogs, podcasts, forums and newsletters I pick, and condense whatever goes unread.
- **Opportunities.** Start from any idea, project, interest or goal and find what fits me.
- **Posts.** Come up with ideas for what to post, tagged with where each one could go and how soon. Ideas only, never the posts themselves.
- **Around them.** Goals, habits, study prompts and Pick for me come along from FocusAnchor.
- **Across all of it.** Very little input, research shared between projects, easy filtering and sorting, timers and reminders, a log where anything can be undone, and a simple surface. An in-app AI can do everything the app can, and plain rules keep the app working without it.

It’s working if I open it most days and feel up to date.

## Left to Claude

I left these open on purpose. This is what was chosen, and any of it can still change.

| Left open | What was chosen |
| --- | --- |
| What the first screen shows (S4) | Where things stand in one line, then one thing to do next, the top of today’s digest, and the project to pick up again. One box at the bottom adds, finds or asks anything. |
| How it looks and feels (S5) | Calm and easy to read, closer to a good reading app than to a dashboard. |
| What tagging something as sensitive changes (C3) | It gets a different AI provider every time, is never sent along with anything else, and stays out of notifications. The in-app AI asks before using it. |
| A new app, or FocusAnchor rebuilt (B2) | A new app in its own repository, which takes over the parts of FocusAnchor that work well. |
| How the build is staged (W2) | In stages, each one audited before the next starts. I see it only when everything is done and has passed. |
| How much outside research comes before the PRD | Only what could change what the app does. The rest waits for the detailed plans. The research list near the end marks which is which. |

## What using it should be like

Seven moments the app should get right. The details in them are made up.

**A normal morning.** The digest is ready when I open the app. One line tells me nothing is urgent and three things are worth a look. I read two and leave the rest folded. One is a new repository that would help a project, so I link it with a tap.

**Something catches my eye.** I share an article to the app and get on with my day. It keeps the link and the text, files it under the right project, and shows where it went.

**A new interest.** I type “private equity moving into new niches”. The app answers with a plan that’s already filled in: what it’ll look for, where and how often. I tap once, and it starts.

**Back to a project after five months.** The top says where I left off, then the next step. Below that are the decisions I made, with a note that a tool I’d picked has since been discontinued. I’m working again within minutes.

**Three weeks away.** Nothing is red and nothing has piled up. One short catch-up has the few things that mattered and whatever is about to expire. The rest is a line per topic.

**A tight month.** The app says once that money is running low and what it’ll do less of. The digest still comes every day, put together from free sources, with plainer cards.

**Something to post about.** I’ve spent the week on three projects in three different fields, and I ask what I could post. It comes back with a handful of ideas, each from something I did or read. One would make an essay on Substack, and its most surprising number would make a short video. Another is tagged as urgent, since the news behind it won’t last the week. I keep two, and the rest fade away.

## Notes

Every note should go into one place, and that place is this app.

### N1 · One place for every note

- Text, links and photos all go in. Voice notes are out, and files can be left out too.
- Every note goes here, instead of being spread across apps.
- The app files each note by itself. I never have to pick a folder or a tag first.

**Suggested**

- Adding takes one step, from inside the app or by sharing to it from another one.
- A note is saved the moment I add it, word for word. Filing happens afterwards, so a weak connection or a failed AI call can’t lose anything.
- Filing means working out what the note is about, which project or topic it belongs to, and whether it holds a task or a date. A note can belong to several projects and topics, or to none. A task found in it is offered, and only added by itself where T1 allows that.
- When the app isn’t sure, it files the note anyway and says so. I can put it right in one tap, and it learns from that.
- My wording never changes. A summary sits beside the note, not in its place.
- A link keeps the page’s title and text, so it can still be found and read if the page disappears.
- Old notes come back when they help: in a search, inside a project they belong to, or in an answer from the in-app AI.
- I can edit a note whenever I like. Simple formatting, lists and checkboxes are kept, including the ones from Google Keep.
- I can add a line of my own to anything else too, such as a finding, a project or an opportunity. That line is a note like any other.

**Research needed here:** how well plain rules can file notes without AI, and how well a phone can read the text in photos by itself.

### N2 · Syncing to my desktop through GitHub

- It would be nice for the app to connect to my GitHub. It’s only short-term storage, holds only encrypted data, and is only there to sync to a desktop. Apart from that, the app only needs an inbox for newsletters (I8).

**Suggested**

- FocusAnchor already syncs this way, so the method can carry over. What passes through GitHub is encrypted, and it’s cleared once the desktop has it.
- The desktop ends up with everything, as ordinary files to read. One more file beside them holds the rest, such as settings and the log, so a lost phone can be restored in full.
- Notes are only changed on the phone. One folder on the desktop works the other way, though: whatever I put in it becomes a new note in the app.
- The desktop’s side is a small program, installed once, that runs by itself whenever the computer is on. If it’s off for days, the app just waits. After a month, whatever is still waiting is cleared from GitHub, and a full copy follows once the computer is back.
- The app shows when the desktop last got a copy, and says so when that was too long ago.
- Separately, and only if it’s easy, the app could read what changed last in the repositories tied to my projects. “Where I left off” would then be right even when I forgot to add a note.

### N3 · Getting notes back out

- I can download all my notes from the app. How it arranges them in folders doesn’t matter to me.
- The backup is local only.

**Suggested**

- They come out as ordinary text files with the photos beside them, so other apps can open them.
- The same copy is made by itself as a backup, in a folder on the phone but outside the app. Reinstalling the app doesn’t lose it, and I never have to remember to make it.
- Loading that copy, or the one on my desktop, onto a new phone brings everything back. If the old phone is lost, whatever I added after the last sync is lost with it.
- Projects can be downloaded the same way, with their decisions and saved findings.

### N4 · Bringing in my Google Keep notes

- These are the only old notes that matter. I have them as a Google Takeout backup, and FocusAnchor has already tagged them.
- FocusAnchor’s backup file is the easier place to start. The photos have to come from the Takeout file, because FocusAnchor only took in the text.

**Suggested**

- Tags that are already there are kept, not worked out again.
- At the end the app shows how many notes and photos came in, and lists any that didn’t.

**Research needed here:** how to match each photo to its note.

## Projects

Projects keep growing, and it should be easy to pick one up again after months away.

### P1 · Projects that keep growing

- They keep growing, in number and in size. The app should hold 25 to 50 projects, maybe more, counting the sleeping ones.

**Suggested**

- Each project keeps its notes, tasks, decisions, findings and time spent in one place.
- Only the few I’m working on sit in front of me. The rest are asleep: out of sight, easy to find, and never shown as behind.
- A project falls asleep by itself when nothing happens in it for a while, and wakes when I open it or add something.
- Growth can mean more tasks, more notes, a side branch or a changed goal. The app takes all of these in without me reorganising anything.
- When a side branch gets big, the app offers to make it a project of its own and keeps the link between them.
- When a goal changes, the old one stays on record with the reason.
- Finishing or dropping a project is a proper ending, though it can always be opened again. What’s in it stays searchable and can still help others.
- The projects I already have come in as a list, all asleep, so there’s nothing to sort out on the first day. Their old task lists stay in Notion.

### P2 · Picking one up months later

- The top shows where I left off, then the next step.
- From there I can trace past decisions. What has changed outside since then shows up inside the decisions it affects.

**Suggested**

- It’s a few lines, with everything else folded underneath.
- It’s put together from what’s already in the project: what I last added or finished, what’s still open, and what I decided. Plain rules can do that much, and AI only makes it read better.
- A decision keeps what I chose, what I turned down, and why. Only the choice is needed. The rest is filled in from what I wrote, and the app never asks for it.
- When I never wrote down a next step, the app offers one and says it’s a guess.
- When it doesn’t know something, it says so instead of filling the gap.
- The longer I’ve been away, the more it reminds me of. After a few days, that’s just the next step. After months, it’s also what the project was for.
- An outside change counts when it touches a decision, a tool or a source the project relies on. While a project sleeps, that’s checked about once a month, and again when I open it.

**Research needed here:** what makes it easy to return to work after a long break, and how other apps handle it.

### P3 · Adding to a project, wherever its work happens

- The work can happen in any tool, and the app doesn’t need to follow it there. Adding what matters has to be easy.
- The in-app AI should help a lot with this. When it isn’t available, plain rules do as much of the job as they can.

**Suggested**

- One line is enough, such as “finished the intro, stuck on the chart”. The app works out which project it belongs to, and whether it’s progress, a problem, a decision or a task.
- It never asks me for an update, and a gap is never treated as a failure. The project just shows how old its latest news is.

## Background research

Research should run by itself on anything I’m interested in, with very little setting up.

### R1 · Searches that run in the background

- It searches on the ideas I’m interested in, without me starting it.
- It decides by itself how deep to go.

**Suggested**

- The phone does the searching by itself, whether or not the app is open, and keeps going while I’m away for weeks. If it was off overnight, it catches up once it’s back on.
- Most searches are a quick look. A proper dig happens when something deserves it, or when I ask. By itself, the app does one of those a day at most.
- If a search fails, it tries again by itself, and tells me only when something stays broken. Keeping to a schedule is where the radars I have now fall short.
- Every topic shows when it was last checked, so “nothing new” never looks like “didn’t run”.
- I can have something looked up just once, without following it.
- Sources in other languages count, and come back in English with the original linked. That helps with topics such as Japanese policy.
- While I’m away it keeps to quick looks, and saves proper digs for when I’m back.

**Research needed here:** whether a real phone keeps to its schedule for weeks. It can, once Android and Samsung have been told to leave the app alone, but only a trial shows how well. The app doesn’t depend on Fathom (my DeepSeek research tool).

### R2 · Very little input from me

- I give as little input as possible on how, where, how many and how often to search.
- A new topic opens a plan in a simple layout, filled in intelligently, and one tap approves it.
- After that, the app sets how often and how deep to search by itself.

**Suggested**

- I describe a topic in my own words. The plan answers in plain words: what it’ll look for, where, how often, how deep and for how long.
- It asks a question only when the answer would really change the search, and one at a time: “Gold prices, or gold mining companies?”
- It looks more often when a lot is happening or I’m reading along, and less when it’s quiet, anywhere from daily to monthly. The sources I pick are checked a few times a day, since that costs nothing.
- Putting it right takes a tap or a sentence, such as “less about mining companies”.
- A new topic starts with a short account of where things stand. After that, only what’s new comes in.

### R3 · Much better than the current radar

- An intelligence radar already exists, and this one should be so much better.
- The one comment left on its reports was about depth and novelty, so both have to improve.

**Suggested:** what “better” means

- **Newer.** It leads with what has changed since last time, not background I’ve already read.
- **Deeper.** It says what happened, why it matters to me, and what’s still unclear.
- **Wider.** Forums, repositories, apps, videos, podcasts, newsletters and small projects count, as well as reports and papers.
- **On time.** It runs when it should.
- **Honest.** When nothing is worth reporting, it says so in a line instead of padding.
- **No surveys.** Reading or skipping is enough feedback.
- **Same strengths.** It still checks who paid for a source, searches until nothing new turns up, and says what’s new since last time.
- **True.** Every fact leads to its source, and a guess is marked as one. A card I report as wrong gets redone.

### R4 · Trusted sources first

- Trusted sources are better. Anything from a less trusted one is highlighted, and I can turn that highlighting off.

**Suggested**

- Two things are judged separately: how reliable a source usually is, and whether anyone independent backs up this particular claim.
- Trust depends on the topic. A forum is the right place for opinions and small projects, so there it’s labelled as discussion, not marked down.
- Tapping the highlight says why it’s there.
- I can mark any source as trusted, or block it.
- An article behind a paywall is labelled, and the app only uses what’s free to read.

**Research needed here:** how to judge trust with plain rules, topic by topic.

## What to follow

The interests are wide and varied, well beyond the examples named so far.

### I1 · New GitHub repositories

- I want to hear about ones related to projects I’m working on, or might be interested in.

**Suggested**

- A project’s own notes and tasks tell the app what to look for. I don’t have to write searches. The plan is offered when I start a project, and one tap approves it (R2).
- Each one says what it does, which project it could help and how, and whether it’s still looked after.
- Small and new ones count, not just popular ones.
- The ones linked to my projects are watched too, for big releases or signs of being abandoned.

**Research needed here:** how to spot good repositories early, and what separates a useful one from a popular one.

### I2 · New apps, on Android or iOS

- I want to know about new apps on either one.

**Suggested**

- Mostly the kinds tied to something I follow, or to a problem a project has, rather than every launch.
- Each one says what it does differently and what it costs.
- iPhone-only apps still count, for the ideas in them.

**Research needed here:** where new apps can be spotted early.

### I3 · Finance

- There are many subsets. Named so far: the economy, Japanese policy, individual debt in the US, what moves gold, how foreign investors see India, new niches where private equity is moving, what hedge funds are doing, and new releases by brokerages and banks.

**Suggested**

- Each subset is a topic of its own, with its own rhythm. A policy decision has a date, household debt moves slowly, and gold can move in a day.
- A slow shift is shown as a change over time, not as daily noise.
- “New releases” means both research and products, until I say otherwise.
- It reports and explains. It doesn’t tell me what to buy or sell.

**Research needed here:** the best source for each subset, free ones first, and whether my earlier design for watching 100 to 120 institutions’ research pages can be reused.

### I4 · Tech and AI

- Named so far: research on efficiency methods, discussions on forums, latest releases, developing techniques, shifting opinions, cool projects people made, and new phones.

**Suggested**

- Discussions and opinions count as much as announcements: what people think, where they disagree, and how that’s shifting.
- A release says what’s different, and whether it changes anything for my projects.
- A technique says whether it’s been shown to work, and whether I could use it.
- A phone says what’s new and what it costs in India.
- Reddit [closed its feeds](https://www.techrepublic.com/article/news-reddit-rss-public-api-shutdown/) in November 2026 and ends its free access in March 2027. So it only counts through what web searches turn up, while forums that still have feeds are followed directly.

**Research needed here:** how to follow forum discussions and shifts in opinion, and how to find small projects before they’re widely known.

### I5 · Everything else I want to keep up with

- There are many more areas I want to keep up with but don’t, too many to list in one go. I add them in the app, a few at a time.
- It would follow about 50 to 100 things at the same time, counting topics, channels, podcasts, blogs, forums and newsletters.

**Suggested**

- Adding one takes a sentence, and the plan does the rest (R2).
- A big area can hold smaller topics, so finance can be opened up piece by piece.
- Now and then the app suggests an area, based on what I read, follow or write about. It never starts one without my tap.
- The eleven interests in the Intelligence System can be brought across as a start, along with my profile and any opportunity that’s still open. Old reports stay in Notion. The areas named in I1 to I4 are in the app from the start too, as filled-in plans I can approve in one go.

### I6 · For a while, paused, or stopped

- Some topics I only want for a short while. Others I’ll pause, or stop engaging with entirely.
- The app may pause one by itself when there’s little news or I rarely engage with it, but that should be rare.

**Suggested**

- A short-term topic ends on a date, after an event, or when the news dries up. The app then asks once whether to keep it.
- When a paused topic resumes, it starts with a short account of what happened in between.
- A stopped topic goes quiet for good and isn’t suggested again. What it found stays searchable.
- Being away from the app never counts as losing interest, so no topic is paused for it.
- A topic the app paused for lack of news still gets a look once a month, and comes back by itself when there is some. Any other paused topic waits for me.

### I7 · Channels, blogs, podcasts and forums I pick

- The app should be able to track YouTube channels, blogs, podcasts on Spotify (podcasts only, no music) and forums.

**Suggested**

- I add one by sharing its link or typing its name. It can belong to a topic or stand alone.
- Everything new from a source I picked is listed, with what fits me best on top.
- A new video or episode says what it covers, how long it is and whether it’s worth my time. When there’s a transcript to read, the main points come with it.
- Without a transcript, the app goes by the title and description, and says so.
- Long ones cost more to read, so the app looks at the title and description first, and reads the whole transcript only when it seems worth it.
- When a source keeps turning up in what I read, the app can suggest following it.

**Research needed here:** how often a transcript can really be had, for videos and for podcasts. Following them is answered. YouTube channels and most podcasts have open feeds that cost nothing, and a podcast that’s only on Spotify is looked up on the web.

### I8 · Newsletters

- I want an email inbox, or any other way to sign up for newsletters, that the app can scan.

**Suggested**

- It’s an address for newsletters only, kept apart from my own mail. The app shows it, so I can paste it into a sign-up form.
- A mail asking me to confirm a sign-up shows on the first screen straight away, since nothing arrives until I do.
- Each issue is split into its separate items, and an item that’s also in the news elsewhere becomes one card. The whole issue can still be opened.
- Newsletters I pay for can go there too.
- Stopping one takes a tap. The app stops reading it, and opens its unsubscribe link for me.

**Answered:** a new, free mailbox that’s used for nothing else. The app reads it, and never sends anything from it.

## Opportunities

Any idea, project, interest or goal should be able to start a search for things that fit me personally.

### O1 · Starting from anything

- I can take an idea, a project, an interest or a goal, and have the app look for opportunities, and things like them, that relate to me.
- Four kinds matter: work and income; courses, fellowships and funding; gaps I could build for; and events, people and communities.

**Suggested**

- Each kind is looked for in its own way, and tells me different things:
  - **Work and income:** what the work is, what it pays, and how close I am to what they ask for.
  - **Courses, fellowships and funding:** the rules, the deadline, what it costs or pays, and what it leads to.
  - **Gaps I could build for:** who is complaining about it, what exists already, and why that falls short.
  - **Events, people and communities:** when and where, who it’s for, and why it’s worth my time.
- It keeps looking until I end it, like any other topic.
- An idea can become an interest, a goal or a project without being entered again.

**Research needed here:** where each kind can be found, including sources that cover India and remote work.

### O2 · Judging what fits me

- Opportunities vary a lot, so finding and judging them takes nuanced planning.
- For each one, the app checks whether I qualify or whether it’s relevant to me, then lists what’s needed and by when. It stops there.
- It uses the profile the Opportunities Radar already has.

**Suggested**

- Relevant means more than allowed. It fits what I’m working on, what I’m good at, what I want next, and the time and money it takes.
- The app says what it couldn’t find out, and a missing detail never counts against something.
- When I’m short of a requirement, it says which one, and whether there’s time to fix that.
- It checks that something is still open before showing it to me. Once it closes, it leaves the list by itself.
- I can mark one as interested, in progress, done or not for me. “Not for me” teaches the app.
- When my notes or projects show something new about me, the app suggests a change to the profile, and I approve it.
- As a deadline gets closer, it moves up the digest, whether or not I’ve read it.
- Pay, fees and prices show in rupees with the original beside them, and deadlines in my own time.

## Ideas for posts

What I work on and read should give me ideas for what to post.

### A1 · Ideas from what I’m doing

- I work on a wide variety of projects, and on most days on several things in several fields. The in-app AI should be able to come up with ideas for social media posts.
- Ideas only. It doesn’t create the posts.
- They come when I ask, and in a section of the daily digest.

**Suggested**

- Ideas come from what I’ve really done or read, such as progress, decisions, mistakes and findings. Some of them bring two of my fields together.
- Each one is a few lines: the point, why it’s worth saying now, and what it’s based on, with links back. It says when a fact is still missing.
- Old notes count too. Some of my Google Keep notes are already ideas for content, such as “No Wrong Answers”, a series that shows one idea through several lenses.
- I can keep an idea, mark it as used or turn it down, and the app learns from that. The rest fade away, instead of coming back shorter the way news does.
- A used idea doesn’t come back, but its subject can once enough time has passed. How long that should be is something I’ve already asked in an old note.
- Nothing tagged sensitive is used, and each idea shows which notes it draws on, so nothing private slips out.
- Kept ideas sit with my notes, under a filter of their own.
- Without AI, the app can still list what might be worth posting, such as something I finished, decided or saved.
- Their section in the digest opens on the best three, with the rest folded under them. On a day with nothing good, the section isn’t there.

### A2 · Where each idea can go

- Each idea is sorted and tagged with where it can go and in what format. One idea can fit several places, with a similar angle or a different one.
- The places are Substack, Medium, short videos (Instagram Reels, TikTok, YouTube Shorts), tweets and Twitter threads (which can also go on Meta’s Threads), Instagram carousels and, at the very end, LinkedIn. Maybe a newsletter too.
- The app works out how quickly an idea might lose relevance, and whether it would need a new angle or more research to still work after a delay. It only tags the idea with that, by urgency and platform. It doesn’t do the research or the preparation.

**Suggested**

- Each place gets one line on what changes there: the angle, the format and a rough length. The best fit comes first.
- For example, one finding could be an essay on Substack, a short video about its most surprising number, and a thread that goes through the steps.
- Three levels of urgency are enough: now, soon and any time. An idea that could wait says in one line what would have to change by then, such as its angle or an old number.
- I can add and remove places and formats. The same place can be there twice, for accounts on different subjects. Ideas can be filtered by place, format, project or field.
- An idea I pick can become a task or a project without being typed again.
- The newsletter could also be a private one. An old note of mine describes writing one only to gather my own thoughts, not for an audience.

**Research needed here:** what works in each place and format, and how long to wait before a subject can come back.

## Digests and unread results

Results that go unread should be condensed and brought back, so they neither pile up nor disappear.

### D1 · Unread results get shorter

- When I don’t read something, the app condenses it without being asked and adds it to the next digest.
- Each time it goes unread it comes back shorter, and the app decides by how much.

**Suggested**

- For example: a full card, then two lines, then one line for everything left on that topic, such as “Six more on gold, mostly about central banks buying”.
- A deadline, a key number or a name survives every cut.
- Opening a card counts as reading it. Scrolling past doesn’t, and leaving it closed doesn’t mean I disliked it.
- After its shortest version it stops coming back, and waits with the older digests.

**Research needed here:** how well plain rules can shorten text without AI.

### D2 · Important things come back

- Things I skipped are shown again later if they’re important. The app decides which ones are.

**Suggested**

- Important means it affects a project or decision of mine, has a deadline, or marks a big change in something I follow. It counts for more when several independent sources confirm it.
- It says why it’s back, and leads with what’s new about it.
- Something I dismiss outright doesn’t return.

### D3 · Nothing left out, nearly everything folded

- The app never leaves things out to keep a digest short. If I miss something because I couldn’t get through it all, that’s on me.
- Cards inside cards and lists that fold open keep it clean, however much there is.
- I can customise it, on top of what the app works out by itself.

**Suggested**

- Before I open anything, it shows the few most important items, then one line per section with a count.
- A closed card says what happened and why it’s here, which is enough to decide whether to open it.
- The same news from five places is one card that lists all five.
- The order does the hard work, since whatever is at the bottom is the easiest to miss.
- It has an end, and says so when I get there.
- I can change the order of sections, what starts out folded, and when the digest arrives.
- What’s off topic, out of date or a repeat isn’t a finding, so it stays out. The topic keeps a list of it for a month, in case I want to check.

### D4 · Older digests and full versions

- Older digests stay within reach, and the full version of anything can always be opened.

**Suggested**

- They’re kept for good unless I clear them, and search covers them.
- The full version links to every source it used.

### D5 · Daily, with exceptions

- A digest comes every day. The app can move some items to alternate days, weekly, or a date of their own.
- It should be able to take over from Claude’s morning brief, though both will probably keep their own place.

**Suggested**

- A quiet day gets a short digest, never padding.
- It’s ready by 8 am to begin with, and I can move that. After a night with the phone off, it’s ready soon after it’s back on.
- Slow-moving topics suit a weekly rhythm. Anything with a date, or anything urgent, comes the same day.
- To do the morning brief’s job, it also shows the day itself: what’s due, what’s next and which reminders are set. My mail and calendar stay with the brief.

## Learning from engagement

What I open, use or ignore should shape what the app finds and shows.

### L1 · Noticing what I engage with

- Results are sorted and prioritised by what I engage with.

**Suggested**

- Using something counts most: linking it to a project, saving it, or turning it into a task. Opening and reading it comes next.
- The app tells “no time” from “not interested”. Skipping everything on a busy day says nothing about a topic. Skipping one topic while reading the others does.
- There are no ratings or surveys to fill in. When I do say “more like this” or “less of this”, that counts straight away, and for more than anything the app guessed.
- In the first weeks there’s nothing to learn from yet, so it goes by the topics and projects I’ve added.

**Research needed here:** how much can be learned from use alone, with plain rules.

### L2 · Showing more of one thing and less of another

- The app revises what it shows me more of, by itself.

**Suggested**

- It changes gradually, so one odd week doesn’t reshape everything.
- Important news stays visible even when I usually skip its topic.
- A little room always goes to things outside my usual reading, marked as such.
- I can see in plain words what it thinks I care about, and correct it.
- Every change is in the log with its reason, and can be undone (U1).

## Finding, filtering and sorting

Everything the app finds should be easy to filter, sort or jump into.

### F1 · Filter

- I can filter through everything the app finds.

**Suggested**

- Filters cover topic, project, kind, source, date, deadline, and read or unread. The two or three I use most stay in view, and the rest fold away.
- The same filters work on notes, projects, opportunities and older digests.

### F2 · Sort

- I can sort by relevance, importance, what I engage with, or what’s latest.

**Suggested**

- The four mean different things. **Relevance** is how closely something fits what I follow or work on. **Importance** is how much it matters, whether or not I usually read about it. **Engagement** is how much I’ve used things like it. **Latest** is newest first.
- The normal order blends them, so I never have to choose.

### F3 · Jump to a section

- I can jump straight to an individual section.

**Suggested**

- Sections follow what I follow. They appear when I add an area and go when I stop it.
- One search box finds anything in the app, even when I only half remember it.

## Research shared between projects

One finding can help several projects, so research shouldn’t stay locked to the topic that found it.

### X1 · A finding can help several projects

- Research, or anything else the app tracks, can benefit several projects at once.
- Linking a finding to a project needs my approval. My own notes are different: those are filed under a project without asking (N1).

**Suggested**

- The app suggests a link with one line on why. I can approve one, several, or all of them together. That goes for what a project’s own plan finds, too.
- Inside a project, only the part that helps it shows on top. The full finding is a tap away.

### X2 · One project’s results can help others

- What comes out of one project can benefit any number of others.

**Suggested**

- A result can be a decision and its reasons, a method that worked or didn’t, some data, or a finished piece.
- When I start something similar, the app brings up what I learned before.

### X3 · Research for one project feeds the rest

- Research done for one project can benefit any number of other projects.

**Suggested**

- Before searching, the app checks what it already knows, so nothing is researched twice.
- When a finding helps a sleeping project, it waits there for my return, unless it can’t wait.

## Tasks and timers

When several projects need something at once, the app should show it all in one place, with timers.

### T1 · Several things at once

- I can keep track of everything I need to do or take care of, across different projects.
- The app adds a task by itself only in projects where I’ve allowed it, or when something else warrants it.

**Suggested**

- The list is short: what’s due soon, what I’ve already started, and the next step of the projects I’m active in. The rest is folded.
- “Something else” means a deadline in a note I added, or a step for an opportunity I’ve said yes to. Apart from that, adding tasks by itself is off in every project until I switch it on there.
- When a task keeps getting put off, the app offers to make it smaller, move it or drop it. It never turns red for being late.
- A task needs nothing but its text. A date, a project, a length, a repeat or smaller steps are read from the line I type, or added later.

### T2 · Timers

- There are four kinds: a countdown while I work, a reminder at a set time, a “check back in two weeks”, and time spent on each project.
- They’re there to keep track of several things, so several can run at once.

**Suggested**

- They work when the app is closed, and running ones show among the phone’s notifications.
- “Check back” works on anything: a task, a project, a topic, an opportunity or a note.
- Starting a countdown on a task counts towards its project’s time. I can add or fix time afterwards, so nothing depends on remembering to press start.

### T3 · Notifications

- There are four kinds: a deadline coming up, the digest being ready, big news on a topic, and timers and reminders.

**Suggested**

- Nothing else ever notifies me.
- Big news means several independent sources at once and far more than is normal for that topic, or something that changes one of my decisions. It can reach me a few hours late.
- Quiet hours run from 10 pm to 8 am to begin with, though timers and reminders I’ve set still ring. Each kind can be switched off by itself.
- A notification opens the exact thing it’s about.
- Problems and money warnings show on the first screen instead. So do habits and study prompts, unless I set a reminder for them.
- A deadline is announced a week before and again the day before. That’s for tasks with a fixed date, and for opportunities I’ve marked as interested.

## Goals, habits, study and Pick for me

FocusAnchor already has these four, and all of them are wanted here.

**Suggested:** each stays out of sight until I use it. Where nothing else is said, they work the way they do in FocusAnchor now.

### H1 · Goals with milestones

**Suggested**

- A goal sits above projects. Projects, interests and opportunities can all belong to one.
- Milestones show how far along it is, without scores or points.

### H2 · Habits

**Suggested**

- One missed day doesn’t break anything, as in FocusAnchor now.
- A habit can belong to a goal or a project, or stand alone.

### H3 · Study prompts

**Suggested**

- They’re short questions on what I’m learning, timed to when I really study.
- They can come from my own notes and from what the research finds.

**Research needed here:** when to ask something again so that it sticks.

### H4 · Pick for me

**Suggested**

- When I can’t decide what to do, it offers one thing with a reason. I can ask for another.
- It takes into account how much time and energy I have, if I say so.

## What the app may do on its own

The app handles small things by itself, asks before starting or linking anything, and logs all of it.

| Action | Rule |
| --- | --- |
| Search, sort, and set how often and how deep | On its own |
| File a note | On its own |
| Pause a topic | On its own, but rarely: when there’s little news or little engagement |
| Add a task | On its own in projects where I’ve allowed it, or when something else warrants it |
| Start following a new topic | Shows a filled-in plan to approve in one tap |
| Link a finding to a project | Asks first |
| Anything I ask the in-app AI to do | Asks first where a wrong move would matter |

### U1 · A log where everything can be undone

- Every action the app takes is logged, and I can undo any of them from there.

**Suggested**

- It reads like a short diary: what was done, when and why, grouped by day.
- A few things can’t be taken back, such as a search already sent or money already spent. The log says so.
- When I undo the same kind of thing more than once, the app asks before doing it again.
- How much it may do alone can be changed for each kind of action.
- It goes all the way back, and search covers it.
- Anything I delete myself can be brought back for 30 days, and so can the earlier wording of a note I changed.

## Simplicity, layers and the in-app AI

The app fails if it gets overwhelming, however much it can do.

### S1 · Simple enough to keep using

- The processes stay simple, or I’ll stop using the app because it’s overwhelming.
- An app becomes too much when it asks for too many decisions, shows too many things at once, or has to be kept up to date by hand.

**Suggested**

- Each screen asks for one thing at most, with an answer already filled in. Not answering is always fine.
- It’s useful on the first day. My notes come in, I name two or three interests, and the first digest is there the next morning.
- It’s worth opening for one minute or for thirty, since the time I have varies a lot.
- After weeks away there’s one short catch-up, with no backlog to clear. It takes over once I haven’t opened the digest for three days, and the digest then stops notifying me until I’m back.
- Nothing needs me to run it, tidy it or maintain it.
- Nothing piles up waiting for a yes. Five things show at most, and the rest stay folded where they belong. What I don’t answer fades after two weeks, or waits inside its project if that’s asleep. The log still has it.

### S2 · Layers, designed with care

- As features grow, a simple interface may end up with layers upon layers and menus within menus. All of that has to be designed intricately.
- More options aren’t overwhelming when they’re designed well: filled in already, folded away, and approved in one tap.

**Suggested**

- The top layer is what matters now. Under it are the places things live: projects, what I follow (opportunities included), and notes. Under those is the one thing I’ve opened.
- The settings for a thing are on that thing, not in one long settings page.
- A card looks and works the same everywhere, whether it’s a finding, an opportunity or a task.
- Search or the in-app AI reaches anything directly, so I never have to remember where it is.

### S3 · An in-app AI that can do everything the app can

- It finds things, tells me what I need to do or could do next, changes and organises things, digs deeper, and does anything else the app can.
- It asks first where a wrong move would matter.
- It’s also there to help when the rest of the app feels like too much.

**Suggested**

- I can say things like “what did I decide about this?”, “pause phones until March” or “dig deeper into this one”.
- It’s within reach on every screen and knows what I’m looking at, so “this” is enough.
- It uses the same actions as the buttons do, so everything it does is in the log and can be undone.
- It answers from my own notes and findings first, and shows where the answer came from.
- It’s given only what a question needs, never everything I have.
- Before a long dig, it says roughly what that will cost.
- It rarely speaks up unasked.
- When it isn’t available, everything can still be done by hand.
- A wrong move matters when it would delete something, change many things at once, cost more than a little, or use something tagged sensitive.
- Its answers are kept, so I can find one again or save it as a note.
- What it reads from outside, such as a web page or a newsletter, is never taken as an instruction.

### S4 · The first screen

I left this to Claude. It should answer one question: what matters right now?

*Embedded content: a rough sketch of the first screen, with made-up contents*

+ Tuesday morning
+ Nothing urgent. One deadline on Friday.
+ Two links are waiting for a yes
+ Next
+ Sketch the title page
+ Photo book · about 20 minutes
+ Start · Something else
+ Today’s digest
+ A fellowship I qualify for closes on Friday
+ Opportunity · needs one reference
+ A new repository sorts photos by date
+ Could help Photo book
+ Three banks changed their view on gold
+ Finance · five sources agree
+ Finance · 7 more ›
+ Tech and AI · 11 more ›
+ Everything else · 4 more ›
+ Pick up again
+ Balcony garden
+ Left off choosing planters
+ Next: measure the railing
+ Add, find or ask anything · +
+ Today · Projects · Following · Notes

**Suggested:** one line, three blocks and one box

1. **Where things stand,** in one line, such as “Nothing urgent. One deadline on Friday. Two links waiting for a yes.”
2. **Next:** one thing to do, which I can swap for another. A running timer shows here.
3. **Today’s digest:** the top three items, then one line per section that folds open.
4. **Pick up again:** the project I touched last, with its next step.
5. **Add, find or ask anything:** one box within thumb’s reach, for a note, a link, a task, a search or a question. It shows which of these it takes my line for, and one tap changes that. When it isn’t sure, it’s a note.

Below the box are the four places: Today, Projects, Following and Notes. The first screen never shows red counters, statistics or settings, and I can reorder or hide its blocks. Tapping the first line opens the log, the status and the few settings that cover the whole app.

### S5 · Look and feel

I left this to Claude too.

**Suggested**

- Calm and easy to read, closer to a good reading app than to a dashboard.
- One accent colour, which always means “tap here”. Red is kept for a deadline that’s really close.
- Light and dark, following the phone.
- Large text, plenty of space, and everything reachable with one hand.
- Cards open where they are, instead of jumping to another screen.
- Plain, friendly words that never scold: “from last week”, not “overdue”.
- No points, streaks or game features, as decided before.

**Research needed here:** a few apps that get this right, to learn from before the design starts.

## Cost, privacy and plain rules

The app should be cheap enough to keep through a lean month, and private enough that no single company sees the whole picture.

### C1 · At most ₹2,000 a month

- About $20 is the most I’d pay each month. More would have to be truly worth it, and would still be difficult.
- No AI model is fixed. Whichever does the job well for the least money gets it.
- That choice, and anything else worth tuning, is made in the app’s settings and never in its code.

**Suggested**

- I can always see what’s been spent, and on what.
- The limit is never crossed. As the money runs down, the app does less, in a sensible order, and says so once.
- Money follows use, so topics I read get more of it than topics I skip. Each day has its share, with the digest’s part set aside first, so one busy week can’t use up the month.
- The limit covers everything the app costs to run: the AI, the searches, and anything else it has to pay for.
- It’s counted per calendar month, with fees and tax. Each service gets a limit of its own where that’s possible, and together they stay within mine. Automatic top-up stays off, so even a fault can’t go past it.

**Answered, as an estimate:** about ₹400 to ₹1,300 in a normal month at this scale, as long as free searches go first and long texts are only read when they look worth it. Searching every topic daily and reading it all in full would go past the limit.

### C2 · Still useful when money is tight

- Intelligent safeguards let me keep using the app through a tight month, or several.
- It then uses free sources where it can and leans on plain rules. How much is still done will differ from job to job.

**Suggested**

- With no money at all, it still keeps my notes, projects and tasks, runs timers and reminders, finds things, and writes a daily digest from free sources.
- Deep digs and polished wording are the first to go. Deadlines and my own projects are the last.
- When there’s money again, it catches up on what mattered, not on everything.

**Research needed here:** which topics free sources can cover by themselves.

### C3 · Private by design

- The app rotates between AI providers that keep nothing (zero data retention, or ZDR), and more often for sensitive queries.
- Nothing is sensitive until I tag it.
- If it runs without much trouble, similar queries go to the same provider, so none of them sees everything. That’s nice to have, and not worth losing sleep over.
- The app doesn’t need a lock.

**Suggested:** what the sensitive tag changes

- A tagged note, topic or project gets a different provider every time, and is never sent along with anything else. The tag covers everything inside a project or topic.
- Plain rules handle it where they can, and the in-app AI asks before using it.
- It stays out of notifications. A reminder about it says only that there is one.
- I can set the tag while I’m adding a note. A note that rules place in a tagged project counts as tagged before any AI sees it.

**Suggested:** what may leave the phone

- A search carries only what it needs, such as the subject and the country, so any search service will do.
- AI requests go only to providers that keep nothing. My notes, projects and profile never go anywhere else.
- The keys for these services are typed into the app once. They stay on the phone, and never go into its code or a backup.

Some gaps remain, and I’ve accepted all of them:

- **The search itself.** ZDR covers the AI provider only. [Web search tools set their own retention terms](https://openrouter.ai/docs/guides/features/zdr.md), so a search company still sees each topic.
- **The go-between.** If every provider is reached through one gateway, such as OpenRouter, that gateway handles every query. It says it keeps token counts and costs but [not the prompts](https://openrouter.ai/blog/insights/zero-data-retention/). New personal accounts also [allow some retention by default](https://openrouter.ai/docs/guides/features/zdr.md), so ZDR has to be switched on.
- **Trust.** ZDR is a promise. In November 2026, after outside tests, OpenRouter [dropped three providers and took 125 endpoints off its ZDR list](https://thenewstack.io/?p=22844499), some only as a precaution.
- **DeepSeek’s own service.** Its [privacy policy](https://cdn.deepseek.com/policies/en-US/deepseek-privacy-policy.html) stores data in China for as long as the account exists, and mentions no ZDR option. So it may get a search, but never my notes or profile.
- **Cost.** Switching provider on every query gives up the [discount for repeated text](https://openrouter.ai/blog/tutorials/prompt-caching-sticky-routing/). Sending each group of similar queries to its own provider should keep most of it.

### C4 · Plain rules before AI

- Plain rules (deterministic processes) are used instead of AI wherever possible, even complex ones, so the app works well without AI.
- Finding out how far that goes takes several passes over every feature, until there’s nothing left that rules could do.

**Suggested**

- Rules do each job first, and AI makes the result better. Nothing important works only with AI.
- This is a first guess at the split, for the research to correct:

| Job | What rules can likely do | What AI adds |
| --- | --- | --- |
| File a note | Match names, links, dates and wording with earlier notes | Notes that are vague or about something new |
| Decide how often to search | Count how much news there’s been, and how much of it I read | Very little |
| Merge the same story | Compare links, names and wording | Stories told in very different words |
| Judge a source | Check a list of known sources, and count who else agrees | Sources it hasn’t met before |
| Order a digest | Weigh fit, freshness, deadlines and what I use | Why something matters to me |
| Shorten what’s unread | Keep the key sentence, dates and numbers | One smooth line across several items |
| Write a return summary | List what was last done, decided and left open | A short, readable account |
| Check whether I qualify | Compare dates, places and other fixed conditions | Conditions that are worded loosely |
| Answer a question | Search and filter | A written answer |
| Split up a newsletter | Follow its headings and links | Items that run into each other |
| Suggest something to post | Pick out what I finished, decided or saved, and match it to places by length and kind | The idea itself, and the angle for each place |

**Research needed here:** how far rules can go for each job, learned from public projects that already do it (E3).

## Platform and earlier choices

The app doesn’t have to stay a PWA (a website that installs like an app), and it isn’t tied to how FocusAnchor works or is built.

### B1 · A phone app

- It’s for the phone only, and free to stop being a PWA.
- Mine is a Samsung S23, but the app shouldn’t depend on the device.

**Suggested**

- It has to search by itself while it’s closed, ring a timer or show an alert even then, take in things shared from other apps, and work without internet. Whatever it’s built as has to manage all four.
- Everything is on the phone, including what the research finds. Only searching and AI need a connection, and they wait for one.
- It backs itself up on the phone, and the copy on my desktop covers a lost one (N2, N3).
- The first start asks for what the phone has to allow, one thing at a time: notifications, running in the background, and a folder for the backup. Samsung [stops an app in the background](https://developer.samsung.com/mobile/app-management.html) after about 16 days unopened unless it’s on a list, so the app helps me put it there.

**Research needed here:** the best way for one person to build an app that manages all four. Installing it is answered. It comes from outside the Play Store, and [Google’s free account for hobbyists](https://developer.android.com/blog/posts/android-developer-verification-building-a-safer-ecosystem-together) covers that when its checks go worldwide in 2027.

### B2 · A new app, with FocusAnchor’s best parts

- Rebuilding FocusAnchor, taking parts from it or starting from scratch are all fine, whichever works out better.
- Nothing has to work the way FocusAnchor does, or be structured like it.

**Suggested**

- Make a new app in its own repository, and bring over the parts of [FocusAnchor](https://github.com/rasuah55/ADHD-tracker-try-one) worth keeping.
- The reason is its shape. FocusAnchor is built around tasks, with research as a small extra, while this app is built around notes, projects and research. Its screens are also the part that looked like too much, and about a fifth of its code serves a Notion link that isn’t needed any more.
- Four parts are worth taking first: reading dates from a typed line, ranking tasks, study timing, and rotating AI providers. Each is close to self-contained and still passes its own tests.
- Anything saved in it comes across through its backup file (N4).

### B3 · Looking after itself

**Suggested**

- A model, an AI provider or a source will stop working at some point. The app switches to another by itself, and the log says so.
- What it can’t fix goes into one short report that an AI coding tool can work from.
- An update never touches my notes, and the app backs itself up before each one.
- One place shows whether everything is running: the last search, the last backup and the money spent.

Choices made earlier in December, and where each one stands:

| Earlier choice | Where it stands |
| --- | --- |
| Alerts are made when the app opens. | Changed. Research runs while the app is closed, and notifications are wanted. |
| AI use is privacy-first, and data stays on the phone. | Still holds. The phone does the searching too, and only what a search or an AI request needs goes out. |
| The AI proposes and I approve. | Partly changed. The app acts alone on small things and logs them. |
| The app is for daily life; Claude Duet handles projects. | Settled. Project work can happen in any tool, and this app holds what I add about it. |
| The intelligence system moves into the app, with its data on GitHub instead of Notion. | Settled. The app replaces it, and its data stays on the phone. GitHub only carries encrypted copies to the desktop. |
| Save money first, then Claude’s usage limits, then my own attention. | Still holds, now with a ₹2,000 monthly limit. |
| The app is mostly used on an Android phone. | Settled: phone only. |
| No points or game features. | Still holds, as nothing here asks for them. |

## Outside projects to study

Three groups of existing projects deserve a close look, deep enough to borrow from.

### E1 · LifeOS-type projects

- There are many of these already (systems for running a whole life in one place). They’re worth looking into, as deeply as it takes to analyse them and benefit from them.

**Research needed here:** how they hold projects, goals and interests together, how they bring someone back after a break, why people stop using them, and what to borrow or avoid. Good places to start: [LifeOS](https://github.com/danielmiessler/LifeOS), [lifeos-template](https://github.com/seandavi/lifeos-template), [My Brain Is Full Crew](https://github.com/gnekt/My-Brain-Is-Full-Crew), [Khoj](https://github.com/khoj-ai/khoj) and [Super Productivity](https://github.com/super-productivity/super-productivity).

### E2 · OSINT projects

- Open-source intelligence is about gathering and checking public information, so its projects may help here too.

**Research needed here:** how they find and watch sources, notice changes, judge reliability, and link related items. Good places to start: [World Monitor](https://github.com/koala73/worldmonitor), [Taranis AI](https://github.com/taranis-ai/taranis-ai) and [SpiderFoot](https://github.com/smicallef/spiderfoot).

### E3 · Public projects that lean on plain rules

- There are plenty of public GitHub repositories, including personal, side and passion projects, to confirm ideas with and learn from.

**Research needed here:** where they use rules for jobs that usually go to AI, how well that works, and how to tell when nothing more can be moved to rules. Good places to start: [AI News Radar](https://github.com/LearnPrompt/ai-news-radar), [TrendRadar](https://github.com/sansan0/TrendRadar), [Miniflux](https://github.com/miniflux/v2), [arxiv-sanity-lite](https://github.com/karpathy/arxiv-sanity-lite), [last30days](https://github.com/mvanhorn/last30days-skill) and [career-ops](https://github.com/career-ops-hq/career-ops).

## Where ideas could merge

Several of these ideas overlap. Building the shared part once would leave fewer things to learn.

| Could be one thing | What it could become (suggested) |
| --- | --- |
| **M1** Interests, opportunities, local events and the sources I pick | One kind of thing to follow, with different rules for each. Adding, pausing and reading them works the same way. |
| **M2** Picking up an old project and resuming a paused topic | One catch-up: what happened while this was asleep. |
| **M3** Condensing unread results and summarising a project | One way of shortening whatever built up since the last look. |
| **M4** Digests, alerts, reminders and timers | One judge of what deserves attention now, so they never compete or repeat each other. |
| **M5** Ideas, interests, goals and projects | Four different things, but any of them can turn into another without being entered again. |
| **M6** Filters, sections and the in-app AI | One box to find, add or ask anything. Filters and sections are for browsing. |
| **M7** FocusAnchor’s two kinds of learning | One picture of what I care about and when I’m active. |
| **M8** The three radars | One engine with different rules. It replaces the Intelligence System and the Opportunities Radar. The Side Quests Radar could follow, but only if its rules fit into a plan like any other topic’s. Until then, it keeps doing Mumbai’s weekly events. |
| **M9** The digest and Claude’s morning brief | Two things. The digest should be able to do the brief’s job, but both will probably stay. |
| **M10** Pick for me and Next on the first screen | One thing. Next is already picked for me, and swapping it is the same as asking for another. |
| **M11** Kept ideas for posts, and notes | One thing. A kept idea is a note with a few extra tags, so it needs no place of its own. |

## Where ideas pull against each other

Some wants pull against each other. This is which way to lean when they do.

| Pull | Which way to lean (suggested) |
| --- | --- |
| Little input against nuanced searches (R2, O2) | Start from a good guess. Ask later, and only when the answer matters. |
| Wide research against low cost (I5, C1) | Go wide and shallow by default, and deep where it’s earned. |
| Rotating providers against low cost (C3, C1) | Rotate by group, and every time only for what’s tagged sensitive. |
| Many features against a simple app (S1, S2) | Something new gets a place on the first screen only by replacing something there. |
| Nothing left out against too much on screen (D3, S1) | Keep everything, and fold nearly all of it. |
| What I engage with against what matters (L1, D2) | Importance can overrule my habits, never the other way round. |
| Condensing against keeping detail (D1) | Deadlines, numbers and names survive, and the full version is always there. |
| Work in any tool against one place to return to (P3, P2) | Make adding easier than remembering, and always show how old the news is. |
| Acting by itself against staying in my control (U1) | Act alone on small things, log all of it, and let me undo it. |
| Asking me first against nothing piling up (X1, S1) | Ask once, with the answer filled in. If I don’t answer, it fades, and nothing depends on it. |
| Posting in public against keeping notes private (A1, C3) | Never use anything tagged sensitive, and always show what an idea draws on. |
| More sources to read against low cost (I7, I8, C1) | Read titles and descriptions first, and the whole text only when it looks worth it. |

## Research needed

Everything marked “Research needed here” is gathered in this list. Whatever could change what the app does comes before the PRD. The rest can wait. The last column settles each one without me. What’s known already is in Research so far.

| What to find out | For | When | How it’s settled without me |
| --- | --- | --- | --- |
| What makes it easy to return after a long break, how LifeOS-type projects handle it, and why people stop using them | E1, S1, P2 | Before the PRD | Take what two or more of them do well. Where they disagree, the way that asks less of me wins. |
| How OSINT projects find and watch sources, judge them, and link related items | E2, R4, X1 | Before the PRD | Take only what plain rules can do on a phone. |
| How far plain rules can go for each job, from filing and shortening to judging sources and learning from use | C4, E3, N1, D1, L1, R4 | Before the PRD | For the PRD, go by what public projects already manage with rules. In the build, rules go first on every job, and AI steps in where they clearly do worse. It’s finished when two passes in a row find nothing more. |
| Which sources cover each interest, free ones first. This includes early signs of new repositories and apps, forum discussions, and shifts in opinion | I1, I2, I3, I4, C2 | Before the PRD | At least two good sources for each, one of them free. Where none is free, web searches cover it. |
| Where each kind of opportunity can be found | O1 | Before the PRD | The same, starting with India and remote work. |
| What it would all cost each month | C1 | Before the PRD | Estimated: ₹400 to ₹1,300 in a normal month. If real use costs more, the app looks less often before it gives anything up. |
| What can run the searches while the phone is off, and whether Fathom can do the searching | R1 | Before the PRD | Answered: the phone does it. If a trial shows that it misses nights, the searching starts when the phone is first used in the morning, and nothing moves online. Search services can be swapped, and free allowances go first. |
| The best way for one person to build an Android app, Google’s rules for installing it, and what Samsung and other makers do to apps in the background | B1 | Before the PRD | The rules are answered. Of the ways to build it, take the one that manages the four things under B1 and that one person can keep going with an AI’s help. |
| How to follow YouTube channels and Spotify podcasts for free, and where their transcripts can come from | I7 | Before the PRD | Following is answered: open feeds. Without a transcript, the title and description are enough. |
| The cheapest and most private way to receive newsletters, with or without a mailbox | I8 | Before the PRD | Answered: a new free mailbox, used for nothing else. |
| Which apps get the look and feel right | S5 | Before the design | Two or three are enough. What’s borrowed from each gets written down. |
| How to match each Google Keep photo to its note | N4 | With the detailed plans | By the file names in the Takeout file. What doesn’t match is listed, never dropped. |
| How well a phone reads the text in photos by itself | N1 | With the detailed plans | Only what runs on the phone itself. A photo it can’t read is kept all the same. |
| Whether the design for watching institutions’ research pages can be reused | I3 | With the detailed plans | If that design isn’t at hand, the institutions’ own feeds will do. |
| When to ask a study question again | H3 | With the detailed plans | FSRS, an open method that’s ready to use. |
| What works in each place and format for posts, and how long to wait before a subject can come back | A1, A2 | With the detailed plans | From each platform’s own help pages. A subject can come back after three months, unless something better turns up. |

## How the work should run

Getting it right comes first, and I only want to test it once it’s done.

### W1 · Back and forth before building

- Analysis, research and planning can happen in any order, any number of times, before the build. The build may send things back to them.
- The scope has expanded considerably, so the planning has to expand by a lot too.

**Suggested**

- The research marked “Before the PRD” comes next, then the full PRD, a detailed plan for each area, and the build. What the research finds goes into the PRD. This document only changes when what I want does.
- Design gets as much planning as the features do.

### W2 · Not a one-shot

- The build is staged however Claude sees fit. I don’t test the stages. I test once it’s done and the audits have passed.

**Suggested:** what the audits check before I see it

- Every idea here is in the app, or its change is written down with a reason.
- A reviewer who hasn’t seen the app before gets through the seven moments near the top without help.
- It does its job with AI off, with no internet, and with no money left.
- Everything it did by itself can be undone, apart from what the log marks as permanent.
- All my notes arrive complete, and a backup restores onto an empty phone.
- Three months of pretend use, including weeks away, leave it calm and not piled up.
- A normal month costs less than ₹2,000.

### W3 · Not over-engineered, and not endless

- The first version does all of this, and does it well.
- Detail and getting it right come first. The time limit is mine to worry about, so it doesn’t shape the planning.
- Claude Code will most likely build it. That, and what the building costs, gets dealt with later.

**Suggested**

- The PRD’s frame is there already. It gets filled in once nothing marked “Before the PRD” is left.
- After the PRD, a new idea goes on a list for the next version, unless it fixes something that doesn’t work.
- Building and testing stay within the same ₹2,000 a month. Weeks and months of use are played back from saved results, and phones I don’t own are tried remotely.

## Sources

- [FocusAnchor](https://github.com/rasuah55/ADHD-tracker-try-one), version of 15 December 2026: its code, and its own tests as run on 22 December 2026
- OpenRouter on zero data retention: [documentation](https://openrouter.ai/docs/guides/features/zdr.md) and [explainer](https://openrouter.ai/blog/insights/zero-data-retention/)
- [Vercel will make AI providers prove they don’t keep prompts](https://thenewstack.io/?p=22844499), The New Stack, 24 November 2026
- [Prompt caching and sticky routing](https://openrouter.ai/blog/tutorials/prompt-caching-sticky-routing/), OpenRouter
- [DeepSeek privacy policy](https://cdn.deepseek.com/policies/en-US/deepseek-privacy-policy.html), last updated 10 February 2026
- [Reddit is killing RSS and public API access](https://www.techrepublic.com/article/news-reddit-rss-public-api-shutdown/), TechRepublic, 2 October 2026
- Samsung on [apps in the background](https://developer.samsung.com/mobile/app-management.html), and Google on [checking who made an app](https://developer.android.com/developer-verification), read on 22 December 2026

# Handover

For whoever writes the PRD, builds the app or checks it. What they need is in these documents, so nobody should have to ask me anything along the way. Wherever these pages say Claude, any AI that can do the job is meant.

## What goes with it

- This document with all of its tabs, and the PRD skeleton (Doc). The cautions at the end of the skeleton come first.
- [FocusAnchor’s repository](https://github.com/rasuah55/ADHD-tracker-try-one), for the parts named in B2 and for whatever H1 to H4 leave open.
- Links to Notion only open for me. Nothing behind them is needed for the PRD. What the build needs from there comes as two files, made by an AI that can open my Notion and listed at the end of this tab.

## Three choices that are mine

Claude set these, and they hold until I change them. If I change one, this table wins over everything else.

| Choice | How it’s set | The other way |
| --- | --- | --- |
| **Where the background searching happens** (R1) | On the phone. No list of what I follow is kept online, and there’s no extra account. After a night with the phone off, the digest is late that day. | A small online service. The digest is on time even then, but what I follow and what it finds pass through that service. |
| **What my desktop gets** (N2) | A copy to read, plus one folder where anything I put in becomes a new note on the phone. | Only the copy. Or editing on both sides, which means sorting out clashes. |
| **Which projects are there on the first day** (P1) | The ones listed in Notion and on GitHub, all asleep, without their old task lists. | None. I add each one when I next work on it. |

## Which words win

When two places disagree, the one higher on this list is right.

1. The table above
2. My latest answer in Question rounds
3. The first points under each idea, which come from me
4. The points under **Suggested** that I haven’t struck
5. The PRD skeleton, with its numbers in brackets. Those stand unless research shows they can’t be met, and any that change how the app behaves go into its settings

## When nothing here covers something

It gets decided without me. Among the options that do the job well, the first of these that points one way settles it:

1. My data can’t be lost or exposed.
2. It costs less money.
3. It asks less of me.
4. It can be undone.
5. It’s simpler to build and to keep going.

Each of these decisions goes on one list with its reason, and I go through that list when the PRD is done and again when the app is. Nothing gets added that no idea here asks for.

I’m only asked when something would cost more than ₹2,000 a month, lose or publish anything of mine, or go against my own words.

## How the PRD gets written

1. Settle the research marked “Before the PRD”, with the last column of the table under “Research needed” in the main tab. What’s already known is in Research so far.
2. Fix what the cautions list.
3. Write out every requirement like the sample in section 7 of the skeleton, plus a line on what it costs to run.
4. Check that every idea has a requirement, that the seven moments can pass, and that no number is left in brackets.

## Words with one meaning

| Word | What it means here |
| --- | --- |
| Idea, idea for a post | An idea is any thought I note down. It can become a topic, a goal or a project. An idea for a post is something I could publish. |
| Topic, interest, area | A topic is one thing I follow, with its own plan. An interest is the same thing. An area is a big topic that holds smaller ones. |
| Source | A site, a channel, a blog, a podcast, a forum or a newsletter. |
| Finding, card | A finding is one new thing the research brought back. A card is how anything is shown. |
| Quick look, proper dig | A quick look is a few searches. A proper dig goes on until nothing new turns up. |
| Read, used, dismissed | Read: I opened it. Used: I linked it, saved it or made something from it. Dismissed: I said I don’t want it. |
| Asleep, paused, stopped | Projects fall asleep. Topics get paused or stopped. |
| Backup, desktop copy | The backup is on the phone, outside the app. The desktop copy is on my computer. |
| Month | A calendar month. |
| Only if it’s easy | It needs no new account, no extra money and no new screen. |

## What I provide, and when

The stages are the ones in section 13 of the skeleton.

| Before | What |
| --- | --- |
| The PRD | Access to FocusAnchor’s repository, if it’s private |
| Stage 2, notes | FocusAnchor’s backup file, the Google Takeout file, and two private repositories (one for the code, one for the sync), and a key that only opens the second |
| Stage 3, projects | **File one:** the list of my projects, made from Notion and GitHub. I look it over once |
| Stage 4, research | A new mailbox for newsletters only, and keys for two search services with a free allowance. **File two:** the radars’ interests, my profile and the opportunities still open, made from Notion |
| Stage 5, AI | An OpenRouter key with a spending limit set on it, automatic top-up off and zero data retention switched on |
| The end | The app and the desktop’s program, each installed once |

Two things are up to me, and nothing waits for either. One is a look at the drawn screens after stage 1. The other is two weeks with a tiny test app on my phone before stage 4. It only records whether it wakes on time, and it’s the one check that can’t be done without my phone.

# Question rounds

Each round’s answers, lightly trimmed, with the ideas they shaped. The codes match the main tab.

## Round 1: the big picture and how it should behave

Answered on 22 December 2026.

| Question | Answer | Shaped |
| --- | --- | --- |
| If the first version did only one thing really well, which should it be? | We’re making the detailed plans first, so it can be worked on slowly. The first version should be able to do all the things well. | W3 |
| What has kept me from using FocusAnchor so far? | Haven’t got round to it. It looks like too much. | S1 |
| What makes an app feel like too much? | Too many decisions to make, too many things on screen, and having to keep it updated. | S1 |
| Where would I use this app? | Phone only. | B1 |
| How long would I want to spend in it on a normal day? | It varies a lot. | S1 |
| What may the app do without asking first? | Search and sort, and decide how often and how deep. Pausing completely should ideally be rare, depending on how few new updates there are or how little I engage with things, but that too. It can add tasks if I allow it for the project, or if something else warrants it. Linking findings should require approval. I should be able to undo everything, so a log of actions taken where I can do that would be swell. | U1, R2, X1, T1 |
| Searching while the app is closed means an online service does the work. What may it see? | Rotating between different providers with ZDR for each query or group of queries will help this concern, I think. Deterministic processes instead of AI where possible, even if complex. | C3, C4 |
| What’s the most it should cost to run each month? | ₹2,000 / $20 at most sounds reasonable, given how cheap good models like DeepSeek Flash are. More would have to be only if it’s truly that good, but a greater budget would be difficult. There should be intelligent safeguards so I can use the app when budget is tight for a month or a few months. | C1, C2 |
| What should the app read so it can keep projects up to date by itself? | I want to store or dump all my notes into one place, and I want this app to be where that happens. If it can connect to my GitHub, that’d be a nice bonus. It won’t need anything else. | N1, N2 |
| When a project is reopened after months away, what should be at the top? | Where I left off, then the next step. Options to trace past decisions, and what changed outside where relevant within those. | P2 |
| About how many projects would it hold, counting sleeping ones? | 25 to 50, maybe more. | P1 |
| What should happen when I give it a new topic to follow? | It shows a plan with an easy interface, filled in intelligently, and a one-click approve. More options aren’t overwhelming if the interface is designed well. | R2, S2 |
| How often should a digest come? | Daily digests for sure. Some items might need to show up on alternate days, weekly or on custom dates, based on what the system decides. | D5 |
| How many items can one digest show before it feels like too many? | If the interface is clean and designed well, with collapsible cards within cards and collapsible lists, then nothing feels like too many. I’d rather not miss things because the app limited itself. If I miss something because I couldn’t go through everything, that’s on me. Customisability on top of intelligence would be even nicer. | D3 |
| What should happen to findings I never open? | Shorten once more, deciding intelligently on how much. Bring back important ones, also decided intelligently. Shorter each time, with an option to go deeper and see the full thing. Older digests should be accessible. | D1, D2, D4 |
| Which notifications would I want, if any? | Deadlines coming up, the digest being ready, big news on a topic, and timers and reminders. | T3 |

## Round 2: notes, opportunities, interests and scope

Answered on 22 December 2026.

| Question | Answer | Shaped |
| --- | --- | --- |
| Are the privacy gaps found after round 1 acceptable? | They’re fine. For rotation, let’s find a balance and rotate based on how sensitive the query is. Deterministic processes could send only similar queries to each provider, so none has everything. If that’s possible and not too much trouble to run, go for it, but it isn’t worth losing much sleep over. | C3 |
| What will I drop into the app as notes? | Text, links and photos. Rarely or almost never files, and it’s fine if I can’t add files. No voice notes. I should also be able to download them back from the app. It can store them however it wants. | N1, N3 |
| What should happen to the notes already in Obsidian and Notion? | I have a Google Takeout backup, and that’s all that’s relevant. The app right now already has those tagged and processed, so I can take a backup if that’s easier. | N4 |
| When I drop in a note, what should the app do with it? | File it by itself. | N1, U1 |
| Which kinds of opportunity matter? | Work and income; courses, fellowships and funding; gaps I could build for; events, people and communities. | O1 |
| When it finds a good opportunity, how far should it go? | Check if I qualify or if it’s relevant to me, then list what’s needed, and by when. | O2 |
| May it use the profile the Opportunities Radar already has? | Yes, reuse it. | O2 |
| Which timers would I really use? | A countdown while working, a reminder at a set time, “check back in two weeks”, and time spent on each project. | T2 |
| What would I ask the in-app AI to do? | Everything the app can do, with approvals where appropriate. That includes, but isn’t limited to, finding things, telling me what I need to do or can do next, changing or organising things, and digging deeper. | S3 |
| Besides finance, tech and AI, which areas do I want to follow? | I want to be able to add this in the app. There’s too many to list right now or in one go. | I5 |
| How strict should it be about sources? | Trusted are better. Highlight if something is from a lower-trust source, and give the option to disable highlighting this. | R4 |
| In a month with almost no money to spend, what should the research do? | Free sources where possible, and plan so the app can work through deterministic processes as much as it can. This will require planning in variable depth for different things. | C2, C4 |
| Where will the actual work on a project happen? | It depends on the project, and it shouldn’t matter. The app doesn’t need to track; it needs to be easy enough for me to add. The in-app AI should help a lot with that. If it’s not available for any reason, let’s plan deterministic processes as much as we can, with multiple passes to ensure there’s truly nothing else they can do, and extensive research as needed to confirm and learn from. Plenty of public GitHub repos and personal, side or passion projects exist. | P3, C4, E3 |
| Which of these should this app replace? | The Intelligence System and the Opportunities Radar at the very least. It’d be nice if the Side Quests Radar is possible, but the one we have is far from perfect, and it would need a lot of customisability. Claude’s morning brief: sure, but I think both will have their own place. Plan it so it does, but I don’t think it will. | R3, M8, M9 |
| Which FocusAnchor extras would I want in the new app? | Habits, study prompts, Pick for me, and goals with milestones. | H1, H2, H3, H4 |
| After three months, what would tell me it’s working? | I open it most days, and I feel up to date. | S1 |
| When would I like to be using it? | Within a month, but not at the cost of it being poorly executed. Taking too long to make it, and it being bad, will both make me abandon it entirely. | W3 |

## Round 3: what was still open

Answered in this document and in chat on 22 December 2026.

| Question | Answer | Shaped |
| --- | --- | --- |
| Can parts of the app arrive in stages, each one finished, with everything there by the end? | Plan for building it as you see fit. I will only test it when it’s done, and audits have passed. | W2 |
| Does the month start now, or once the PRD is done? | Truly, do not worry about the time limit. That’s for me to worry about. You focus on details and getting it right. | W3 |
| How much of the work should go into planning and design? | Planning and designing will need a lot of focus. But the scope has expanded considerably, and planning for those will need to expand by a lot too. | W1 |
| What should the first screen show? | I’ll leave it up to you. | S4 |
| How should it look and feel? | I’ll leave it up to you. | S5 |
| Which topics are sensitive? | Not sure. The app should be able to decide, or I should be able to tag; either works. Assume nothing is until I tag it. Not sure how that will change things either. | C3 |
| Does it need a lock, since it holds all my notes? | No. | C3 |
| Is this a new app, or FocusAnchor rebuilt? | If rebuilding is helpful, we do that. If taking parts from it and building in a new repo is better, we do that. If building from scratch is better, we do that. | B2 |
| Which tools will build it, and how much can the building cost? | Claude Code, most likely. Focus on detailing the intent document first. We’ll deal with the rest later. | W3 |
| How much of the outside research has to happen before the PRD? | You tell me. For now this is an intent document, not the full PRD. Just add “research needed here”. | E1, E2, E3 |

## Added in chat: posts, newsletters and channels

Sent on 22 December 2026, while the PRD was being drafted. It shaped A1, A2, I7, I8 and N2.

> I work on a wide variety of projects. On most days, I work on multiple things in multiple domains.
>
> I’d like for the in-app AI to be able to come up with ideas for social media posts. Substack, Medium, Short-form video (Instagram Reels/TikTok/YouTube Shorts), Tweets/Twitter threads (same can go on Meta’s Threads), Instagram carousel posts, and at the very end LinkedIn posts. Maybe even a newsletter. Ideas only, not creating. It would sort/tag which idea can go where and in what format (multiple are possible too, in a similar angle or different).
>
> I also want to set up an email inbox or any way I can sign up for newsletters that the app can scan.
>
> I’d like the app to be able to track YouTube pages, blogs, Spotify releases (podcasts only), along with the other forum related things mentioned earlier.

## Round 4: what the PRD needed

Answered on 22 December 2026.

| Question | Answer | Shaped |
| --- | --- | --- |
| Which phone will the app run on? | Samsung S23 but make this agnostic of device. | B1 |
| About how many things should the app follow at the same time? | 50 to 100 | I5, C1 |
| Where should the app keep its automatic backup? | Local only. GitHub is only short term storage, holds only encrypted data, and only for syncing to a desktop. | N2, N3, B1, C3 |
| How should ideas for posts reach me? | Ask, plus a section in the daily digest. Ideas to be analysed on how quickly they might lose relevance, or might need a change in angle/research to make them work with a delay. The app doesn’t need to do the research or prep, only for tagging based on urgency and relevant platform. | A1, A2 |

## Filled in by Claude while drafting the PRD

Writing the PRD showed where the intent document was thin. These points were added there under **Suggested**, so I strike any I don’t want.

| Idea | What was added |
| --- | --- |
| N1 | I can edit a note, and add a line of my own to anything else |
| N3 | Projects can be downloaded too |
| R1 | One-off questions, sources in other languages, and only quick looks while I’m away |
| R3 | Every fact leads to its source, and a card I report as wrong gets redone |
| R4 | What happens with articles behind a paywall |
| I5 | What comes across from the radars |
| I6 | Being away never pauses a topic |
| O2 | Pay, fees and prices in rupees, and deadlines in my own time |
| D5, T3 | A first time for the digest, first quiet hours, and what shows on the first screen instead of notifying me |
| L1 | How it sorts before it has learned anything |
| U1 | Things I delete myself can be brought back for a while |
| S1 | Questions I don’t answer fade away |
| S3 | What counts as a wrong move, answers that are kept, and outside text that can’t give orders |
| C1 | The monthly limit covers everything |
| C3 | What a reminder says when it’s about something sensitive |
| B3 | A new idea: the app looks after itself |
| M10, M11 | Two more pairs that could be one thing |

## Filled in by Claude while checking both documents

Reading both documents as an outsider would showed where another AI would have had to ask me something. These points settle that. They sit under **Suggested** in the main tab, so I strike any I don’t want. The three choices that are really mine are in Handover.

| Idea | What was added |
| --- | --- |
| N1, T1 | A task found in a note is offered, not added. Adding tasks by itself is off until I switch it on for a project |
| N2 | The desktop gets a copy to read, and one folder there feeds the app. GitHub is cleared after a month |
| P1, P2 | My projects arrive asleep and without their old tasks. The tools behind a sleeping project’s decisions are checked about once a month |
| R1, B1 | The phone does the searching itself, with one proper dig a day at most. The first start asks for what that takes |
| R2, I1, I5 | Searches run anywhere from daily to monthly. A plan comes with every new project, and the areas I’ve named are there from the start |
| I4 | Reddit only counts through web searches, since it closed its feeds |
| I6 | A topic paused for lack of news comes back by itself |
| A1, A2 | Three ideas on top each day, and room for several accounts in one place |
| D1, D3 | What counts as read, and what counts as a finding |
| D5 | What the digest needs to do the morning brief’s job |
| T3 | When a deadline is announced |
| H1 to H4 | They work as in FocusAnchor unless something else is said |
| U1 | 30 days to bring something back, including a note’s earlier wording |
| S1 | When the catch-up takes over, and how many things may wait for a yes |
| S4 | The box shows what it takes a line for. The first line opens the log and the settings |
| C1, W3 | The limit is set at each service too, and shared out by day. Fees, tax, building and testing all count |
| C3 | What may leave the phone, where the keys are kept, and how a note gets its tag before any AI sees it |
| M8 | The Side Quests Radar keeps doing Mumbai’s weekly events for now |

# What exists today

What this app replaces, reuses or learns from, as it stood on 22 December 2026. The codes match the main tab.

## Area by area

**Notes.** FocusAnchor takes typed notes and brain dumps, and tags them with AI. Its backup file holds every note with its tags, which makes it the easier place to start from. Its sync only brought text to the phone, though, so pictures from Google Keep have to come from the Google Takeout file.

**Projects.** A FocusAnchor project has a title, life area, status, target date, tasks and notes. Its “Where you left off” line shows the latest breadcrumb, a short note typed by hand, so it only helps if those notes were kept up. The AI chat can be asked about a project, but nothing writes a return summary by itself.

**Background research.** FocusAnchor’s research feature, Intel, only searches while the app is open, so a month away means a month with nothing searched. Adding an interest by hand is a 13-field form, though the AI chat can draft one from a sentence. The Intelligence System in Notion searches more thoroughly, but it hasn’t kept to its schedule. The one comment left on its reports doubted their depth and novelty, and its minimum search effort was doubled on 6 December in response.

**What to follow.** The Intelligence System has eleven active interests, nearly all aimed at reports and research papers: AI economy and governance, AI research papers, AI and the open web, technology and digital infrastructure, global economics, employment, finance and financial stability, quant finance, the Indian economy, cognitive science, and Bayesian statistics. None is set up for repositories, apps, phones, gold, Japan, US individual debt, private equity or hedge funds. An earlier design for watching about 100 to 120 financial institutions’ research pages might be reusable.

**Channels, podcasts and newsletters.** Nothing follows these yet. FocusAnchor looks up the title of a YouTube or Spotify link in a note, which helps it tag the note, but it doesn’t watch the channel or the podcast.

**Opportunities.** The Opportunities Radar in Notion checks finds against a personal profile, searches in several languages, and sorts results into act now, prepare, interesting and watch. It works from a fixed list of interests, so a single idea or project can’t start a search. It has written one weekly digest, on 6 December, and its schedules are paused. FocusAnchor has nothing for opportunities.

**Ideas for posts.** Nothing suggests these yet, though some of my Google Keep notes already hold them. One is a series called [No Wrong Answers](https://app.notion.com/p/43256f47ecc38185b089fbf87debbcea), which shows one idea through several lenses. Another asks [how long to wait before repeating a subject](https://app.notion.com/p/43256f47ecc38144ad97db56b723e224). A third describes [a newsletter written only to gather my own thoughts](https://app.notion.com/p/43256f47ecc381739d13c2c93c802e60).

**Digests and unread results.** Unread alerts in FocusAnchor stay in a list, newest first, until each one is acted on or skipped. Nothing is condensed. The Intelligence System writes full reports and only knows they were read if a survey is filled in.

**Learning from use.** FocusAnchor logs what gets opened, acted on, skipped or rated. A weekly review then suggests scanning a topic more, less or not at all. It needs 14 days and 20 shown alerts per topic first, and every change waits for approval. The Intelligence System relies on its survey, and all 25 ratings so far are the same: medium engagement, somewhat useful. That leaves it little to learn from.

**Finding, filtering and sorting.** FocusAnchor counts its saved findings but has no screen to browse, filter or sort them. Some appear as alerts on Today; the rest can only be reached by asking the AI chat.

**Research shared between projects.** A FocusAnchor finding belongs to one interest and can’t be attached to a project. The nearest thing is the daily suggestions, which read the last three days of findings next to open tasks and recent notes. Links made by hand can stall: eight literature topics for the book project have been waiting since at least mid-November to be added to the Intelligence System.

**Tasks and timers.** FocusAnchor’s Today screen already puts tasks from every project in one list, with due items on top. It has one focus timer, which keeps running when its screen is closed. The app sends no notifications, so nothing can alert once it’s shut.

**Acting by itself.** FocusAnchor has a history of AI changes that can be undone, though a few actions are marked as permanent. Its AI only applies small changes by itself if a setting is switched on.

**Simplicity.** FocusAnchor has five main tabs, 12 switches that hide features, hold-for-help tips, and an AI chat that proposes changes to accept or undo. It hasn’t been used yet, partly for want of getting round to it and partly because it looks like too much. A design check on 11 December logged 124 interface problems, 15 of them serious, and by 13 December only one serious one was left. So what’s left to solve is less about faults and more about how much the app shows and asks.

**Cost and privacy.** FocusAnchor already rotates between chosen providers through OpenRouter, and only uses their ZDR endpoints. The exception is Intel: its searches go straight to DeepSeek whenever a DeepSeek key is saved. In late October, more than 20 providers on OpenRouter offered DeepSeek Flash with ZDR, before the November removals.

## FocusAnchor’s parts

FocusAnchor is a phone-first task app with notes, an AI chat and a small research feature. Every part is open: keep, change or drop.

| Part | What it does | Closest idea |
| --- | --- | --- |
| Quick capture | Turns a typed line into a task or note, and reads dates, lengths, repeats and tags. An AI option splits a brain dump into tasks. | N1, P3 |
| Inbox | Holds new tasks until they’re sorted, with swipes and bulk actions. | None yet |
| Today | Shows due items, alerts, habits and the current task list on one screen. | S4, T1 |
| Tasks | Steps, a planned day, a hard deadline, energy, length, blockers and repeats, plus a plain reason for each task’s place in the list. | T1 |
| Pick for me, other views | Random pickers, an urgent and important grid, and an energy filter. | H4 |
| Super Focus | A full-screen timer with a “Stuck?” helper. | T2 |
| Projects | Grouped by life area, each with a status, tasks, notes and a “Where you left off” line. | P1, P2 |
| Goals | Long-term goals with milestones, linked to projects. | H1, O1 |
| Notes library | Notes synced with the Obsidian vault through a private, encrypted GitHub repository and a laptop script. | N1 |
| Habits | Targets over a rolling window, so one missed day doesn’t break a streak. | H2 |
| Study | Topic plans, daily prompts and recall questions, timed to when studying really happens. | H3 |
| Intel | Scheduled searches on interests at three depths, within a daily budget. Topics can be paused. | R1, R2, I6 |
| Alerts | A strip on Today for reminders, findings, study prompts, suggestions and reviews. | D1, T3 |
| Weekly reviews | One sums up the week’s tasks. Another suggests what to scan or show more or less. | L1, L2 |
| AI chat | Answers questions about tasks, notes, projects and findings, proposes changes, and shows what was sent and what it cost. | S3 |
| Notion intake | Sends notes, links and images to Notion after a check. | Not needed |
| Switches, tips and guide | Hide whole features, hold a button to see what it does, or read the built-in guide. | S1, S2 |
| Backup, undo and spending limits | A backup file, undo for AI changes, and daily caps on AI spending. | N3, U1, C1 |
| Points and themes | Points for finished tasks, and colour themes. | S5, without the points |

## The existing radars

Three radars exist outside FocusAnchor, and each has parts worth carrying over.

| Radar | Worth carrying over | What gets in the way |
| --- | --- | --- |
| Intelligence System (Notion and Claude) | Checks who funded a source and how the work was done. Keeps searching until nothing new turns up. Says what’s new since last time. | Ran on seven days between 6 October and 6 December, with a six-week gap. 19 of 52 entries found nothing worth reporting. |
| Opportunities Radar (Notion and Claude) | Checks fit and deadlines. Sorts by what to do next. Asks before changing its own scope. | Works from a fixed list of interests. One digest so far. |
| Side Quests Radar (Mumbai events, moved to Google AI Studio) | Its topic list only changes with approval. Learns which sources are worth checking. Favours small organisers over widely advertised events. Rejected topics stay rejected. | Covers local events only. Its rules have grown to 15 sections. |

Three patterns run through them:

- **Keeping to a schedule is the weak point.** The Intelligence System has no runs logged after 6 December, the Opportunities schedules are paused, and the migration research’s last scheduled run failed on a usage limit.
- **Forms give poor feedback.** Every survey rating so far is identical. The useful part was one written comment about depth and novelty.
- **Each radar rebuilds the same parts.** Every one keeps its own interests, search plan, run history, digest and rules.

Other pieces to check for reuse: Fathom, whose strength is niche sources; the financial institutions watcher; and the step-by-step research pipelines for Indian cities and migration.

## Sources

- [FocusAnchor user guide](https://github.com/rasuah55/ADHD-tracker-try-one/blob/main/src/content/userGuide.ts), version of 15 December 2026, plus the app’s code for Intel, alerts, weekly learning and AI routing, which the guide barely covers
- [FocusAnchor design check](https://github.com/rasuah55/ADHD-tracker-try-one/blob/main/docs/audit-cline-pass.md), 11 to 13 December 2026
- [Intelligence System](https://app.notion.com/p/3df56f47ecc38109b362eaa318e017db): instructions, interests and run log, read on 22 December 2026
- [Opportunities Radar](https://app.notion.com/p/42456f47ecc38141b362fc8bffa1135e) and its [6 December digest](https://app.notion.com/p/42e56f47ecc38173ac96de3f28a5eb50)
- [Side Quests Radar instructions](https://app.notion.com/p/3e956f47ecc38158a899e075a025087b)
- Claude’s list of scheduled tasks, read on 22 December 2026
- OpenRouter’s [list of qualifying ZDR endpoints](https://openrouter.ai/api/v1/endpoints/zdr), as it stood on 27 October 2026

# Research so far

What’s been looked up by 22 December 2026, for the table under “Research needed” in the main tab. The first part is answered. The second is a head start, read that day from each project’s own code or documents, with nothing tried out.

## Answered

### Searching from the phone (R1, B1)

It can be done, once the app has been let off the phone’s battery saving.

- Android lets such an app [use the network while the phone sleeps](https://developer.android.com/training/monitoring-device-state/doze-standby). An exact alarm can wake it, though not more than once every nine minutes.
- A background job that moves data may run for [six hours a day](https://developer.android.com/develop/background-work/services/fgs/timeout), far more than the searches need.
- Samsung can limit an app after about three days unopened, and [stops it in the background after about 16](https://developer.samsung.com/mobile/app-management.html). Its “Never sleeping apps” list is the only exception it names, and the app can open that page for me.
- Other makers have rules of their own, gathered at [Don’t kill my app](https://dontkillmyapp.com/samsung).

What no page can tell is whether it really keeps time for weeks. That takes a trial on a real phone.

### Installing it (B1)

- Google now checks who made an app, even outside the Play Store. That began in four countries in September 2026 and [goes worldwide in 2027](https://developer.android.com/developer-verification).
- [A free account for hobbyists](https://developer.android.com/blog/posts/android-developer-verification-building-a-safer-ecosystem-together) covers it, for up to 20 devices, without a fee or an ID.

### What it costs to run (C1)

An estimate, worked out from assumed amounts of searching and reading.

| Pace | Searches a month | Cost a month |
| --- | --- | --- |
| **Light.** 30 topics searched every other day, and a proper dig every other day | 1,080 | ₹80 to ₹450 |
| **Normal.** 40 topics searched every other day, one dig a day, and the rest followed through feeds | 2,400 | ₹400 to ₹1,300 |
| **Busy.** 60 topics searched every day, two digs a day, and long texts read in full | 6,900 | ₹2,800 to ₹4,500 |

- The low end uses [DeepSeek V4 Flash](https://openrouter.ai/models/deepseek/deepseek-v4-flash-0731), and the high end the newer [V4.1 Flash](https://openrouter.ai/models/deepseek/deepseek-v4.1-flash). Both are on OpenRouter, where prices change often.
- Searches are counted at $5 per 1,000, after 2,000 free ones a month. Tavily gives [1,000 of those](https://dupple.com/learn/best-search-apis-for-ai-agents), and Brave gives [a $5 credit](https://parallel.ai/ai/articles/best-free-web-search-api), which covers another 1,000. These come from comparisons, so the sellers’ own pages need a look before signing up.
- So the limit holds at a normal pace, as long as free searches go first and long texts are only read when they look worth it.

### YouTube, podcasts and Reddit (I4, I7)

- **YouTube.** Every channel has a feed that needs no account. [Miniflux](https://github.com/miniflux/v2), [NewsBlur](https://github.com/samuelclay/NewsBlur) and [Glance](https://github.com/glanceapp/glance) all follow channels that way.
- **Transcripts.** YouTube’s own service [doesn’t give them for other people’s videos](https://dev.to/devil_scrapes/youtube-transcript-scraper-bulk-download-captions-for-rag-ai-and-show-notes-721). Reading them another way is [blocked from cloud servers but works from an ordinary connection](https://github.com/jdepoix/youtube-transcript-api/issues/593), which is one more reason to search from the phone. Some videos refuse even that.
- **Podcasts.** Most have an open feed. For one that’s only on Spotify, Spotify’s own service has [asked for a Premium account](https://developer.spotify.com/blog/2026-02-06-update-on-developer-access-and-platform-security) since February 2026. Whether its new personal tier still does isn’t clear.
- **Reddit.** Its feeds [ended on 13 November 2026, and the rest of its free access ends in March 2027](https://www.techrepublic.com/article/news-reddit-rss-public-api-shutdown/). There’s no replacement for reading it from an app.

### Newsletters (I8)

- Another app can read a new Gmail account through [an app password](https://support.google.com/mail/answer/185833), once two-step sign-in is on. Google recommends against them, but names no end date.
- [NewsBlur](https://github.com/samuelclay/NewsBlur) takes newsletters by mail. [AI News Radar](https://github.com/LearnPrompt/ai-news-radar) reads them from a mailbox of their own, with a list of senders it accepts. It prefers a newsletter’s public page or feed when there is one.

## A head start

Licences matter where code gets copied. LifeOS, Super Productivity, AI News Radar, arxiv-sanity-lite, Horizon, last30days and career-ops are MIT, so their code can be reused. World Monitor, Karakeep and zotero-arxiv-daily are AGPL and TrendRadar is GPL, so take their ideas rather than their code. The others weren’t checked.

### Coming back after a break, and why people stop (E1, P2, S1)

- [LifeOS](https://github.com/danielmiessler/LifeOS). Whatever is captured goes into a permanent record before any sorting, so a failed AI call loses nothing. Setting it up takes three questions. Each page shows how old its data is. It’s for the desktop only, with dozens of modules.
- [lifeos-template](https://github.com/seandavi/lifeos-template). Its author says most of these systems look great at launch and decay within two or three months, because nothing checks for stale goals, loose notes or old decisions. His weekly review asks one question.
- [ai-chief-of-staff](https://github.com/jdpolasky/ai-chief-of-staff). Each session ends with a one-paragraph recap and a list of open threads, and the next one starts from it. Rules that never get used are dropped.
- [My Brain Is Full Crew](https://github.com/gnekt/My-Brain-Is-Full-Crew). Built because every earlier setup felt like a second job. A filed note carries a confidence mark and its previous place, so any move can be rolled back.
- [Super Productivity](https://github.com/super-productivity/super-productivity). One log of every change powers undo, sync and restore. Its web version only tracks time while it’s open and can’t back itself up to files, while the Android version can.

### How far plain rules go (C4, E3)

- **The same story from several sources.** [AI News Radar](https://github.com/LearnPrompt/ai-news-radar) compares cleaned links and title wording, and refuses to merge when the named companies or models differ. It also runs without AI, on scores made by rules.
- **Ranking.** It weighs editorial strength 0.30, source level 0.22, relevance 0.20, freshness 0.18 and number of sources 0.10.
- **How often to check.** [Miniflux](https://github.com/miniflux/v2) divides a week by the number of new items, between a shortest and a longest gap.
- **Learning from use.** [arxiv-sanity-lite](https://github.com/karpathy/arxiv-sanity-lite) learns from tagged papers with simple word counts, and can show which words pushed something up or down. [zotero-arxiv-daily](https://github.com/TideDra/zotero-arxiv-daily) ranks by likeness to my own library, with newer items counting more.
- **Likes and dislikes.** In [NewsBlur](https://github.com/samuelclay/NewsBlur), hiding something by hand beats everything. Then comes the strongest like, the strongest dislike, and the source’s own score.
- **Following chosen words.** [TrendRadar](https://github.com/sansan0/TrendRadar) has words that must appear, words that rule something out, and a mode that only shows what’s new.
- **Rules I could set.** [Karakeep](https://github.com/karakeep-app/karakeep) uses “when this is added, if it matches, then tag or file it”.
- **Ready-made parts.** chrono-node reads dates, MiniSearch searches full text on the phone, and ts-fsrs decides when to ask a study question again. In Loop Habit Tracker, a missed day makes the score dip instead of resetting it.

### Big news, and keeping one topic from taking over (T3, D3)

- [World Monitor](https://github.com/koala73/worldmonitor) calls something a spike when it has more than five mentions, more than three times the normal for that week, and at least two separate sources. An alert is held back if it’s old, repeated, or from a weak source that nobody confirms.
- [Horizon](https://github.com/Thysrael/Horizon) limits each category’s share of the digest. It writes why something matters for news, and what I could use for a technical post.

### Judging sources (R4, E2)

- The Admiralty scale from intelligence work, listed in [MISP’s taxonomies](https://github.com/MISP/misp-taxonomies), scores the source and the claim separately. “Can’t be judged” is a grade of its own, not a bad one.
- World Monitor keeps credibility apart from importance, and marks state-run sources.
- [SpiderFoot](https://github.com/smicallef/spiderfoot) links related findings with small written rules: collect, group by something shared, test, then give a plain headline.
- AI News Radar gives a new source a trial week before trusting it.

### Discussions and opinions (I4)

- [last30days](https://github.com/mvanhorn/last30days-skill) reads Reddit, Hacker News, GitHub and prediction markets without keys, and ranks by what people engaged with. Popularity can’t rescue something off topic. Reddit’s closing may have broken part of it.
- TrendRadar’s scheduled searches use DeepSeek’s own search service, which scores how authoritative each site is.

### Checking whether I qualify (O2)

- [career-ops](https://github.com/career-ops-hq/career-ops) first checks by script that a listing is still open, then applies hard rules, then looks at fit. A missing detail never counts against a listing. It names up to three things to check that could change the answer.

### FocusAnchor, for reuse (B2, N2)

- The version of 15 December 2026 has about 90,000 lines without its tests, and about a fifth of them serve Notion. Its main tests passed, and so did the ones for ranking tasks, which the main run leaves out.
- The four parts to take first are quickCaptureParser (dates from a typed line), scoring (ranking tasks), usagePatterns (study timing) and openRouterProviderRouter (rotating providers). The rules for habits sit inside the main storage file, so they’re harder to lift out.
- Its file docs/PKM\_SYNC\_SPEC.md describes the sync to a desktop: a private repository that carries only encrypted files, with a key made from a passphrase typed once. A script on the computer applies them, replies, empties the repository and rewrites its history.

## Not looked at yet

- Where each interest, and each kind of opportunity, can be found. These are the two biggest gaps.
- What works on each platform for posts.
- Which apps get the look right.
- How well a phone reads the text in photos, and how the Google Takeout file ties a photo to its note.
