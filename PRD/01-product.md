# The product

## What it's for

One phone app for one person. It holds every note, makes growing projects easy to return to, follows interests in the background, finds opportunities that fit, and comes up with ideas for what to post. It has to stay simple enough that I keep using it.

**It works when** (the app counts these itself and shows them in Log and status, folded under "How it's going"; nobody is ever asked):

| It's working when | What is counted | Target |
| --- | --- | --- |
| I open it most days | Days it was opened, out of the last 30 | 20 or more |
| I feel up to date | Digests opened out of the last 30; important findings (importance 0.6 or more) whose deadline passed before I had seen them in any digest or catch-up | 20 or more; none |
| Projects are easy to return to | Time from opening a project that slept to the first thing done in it, middle value of the last ten | 5 minutes or less |
| It never becomes a chore | Things waiting for a yes, shown at one time | 5 or fewer |

## Scope

**In the first version:** everything in `areas/`, done well.

**Bonus, only if it's easy** (needs no new account, no extra money and no new screen):

- reading what changed last in the GitHub repositories tied to my projects (N2.2);
- sending each group of similar queries to its own AI provider (C3.3);
- the Side Quests Radar's rules as one more topic (R2.1, since any plan can hold them).

**Left out on purpose:**

- voice notes, and files other than photos;
- connections to anything but GitHub and one mailbox for newsletters, so not to my own mail or calendar;
- a laptop or web version, accounts for other people, an app lock. The desktop's small program (N2) isn't a laptop version: it has no screens beyond a tray icon, and only keeps a copy and watches one folder;
- points, streaks and other game features;
- applying, buying or messaging anyone, and any advice to buy or sell;
- writing, researching or publishing posts;
- music;
- backups kept online. GitHub only passes encrypted data on.

A new idea after this PRD goes on a list for the next version, unless it fixes something that doesn't work.

## The twelve rules

Every requirement respects these, so they aren't repeated.

1. **Save first.** Whatever I add is stored on the phone before anything else happens to it.
2. **Rules before AI.** Every job has a version that works without AI. AI only makes it better.
3. **One thing to decide.** A screen asks for one thing at most, with an answer already filled in. Skipping it is always fine.
4. **Small things alone.** The app acts alone on small things, and asks before starting or linking anything.
5. **Everything can be undone,** apart from what can't be taken back, such as a search already sent.
6. **Nothing hides its age.** Topics, projects and backups always show when they were last updated.
7. **Gaps are said out loud.** When the app doesn't know, it says so. A guess is always marked as one.
8. **The spending limit holds.** The app does less before it spends more.
9. **No scolding.** No backlog, no red counter, no word like "overdue".
10. **Nothing to maintain.** Nothing needs running, tidying or updating by hand, and anything worth tuning is in the app's settings.
11. **Reading isn't obeying.** Nothing the app reads outside can make it do something.
12. **My data stays with me.** Everything is kept on my phone and my desktop. As little as possible goes online, for as short as possible.

## Words with one meaning

Use these words, and only these, on screen, in the log and in the code's comments.

| Word | What it means |
| --- | --- |
| Note | Text, a link or a photo I added. Kept word for word |
| Idea | Any thought I note down. It can become a topic, a goal or a project |
| Idea for a post | Something I could publish. One that I keep is a note |
| Topic (interest) | One thing I follow, with its own plan |
| Area | A big topic that only holds smaller ones |
| Source | A site, a channel, a blog, a podcast, a forum or a newsletter |
| Finding | One new thing the research brought back |
| Card | How anything is shown |
| Quick look, proper dig | A few searches; a search that goes on until nothing new turns up |
| Read | I opened it. Scrolling past isn't reading |
| Used | I linked it, saved it or made something from it |
| Dismissed | I said I don't want it |
| Opened (a digest) | Its screen was open, a card or section of it was tapped on Today, or Today showed it for 5 seconds. The same goes for a catch-up |
| Asleep; paused; stopped | Projects fall asleep. Topics get paused or stopped |
| Backup; desktop copy | The backup is on the phone, outside the app. The desktop copy is on my computer |
| Month | A calendar month in my own time zone |
| Sensitive | Something I tagged, or something inside a project or topic I tagged. Nothing else |
| Important | Importance 0.6 or more (`Weigh.IMPORTANT`), or named so by a requirement |

## The seven moments

The app isn't done until all seven pass. `09-tests.md` turns each into an automatic test plus a short walk-through for a reviewer who has never seen the app.

| Moment | It passes when |
| --- | --- |
| A normal morning | The digest is ready by 08:00 after a night when the phone was on and connected. The first line says what matters before I scroll. Linking a finding to a project takes one tap on a suggestion. |
| Something catches my eye | Sharing from another app takes two taps (Share, then the app) and works without internet. It turns up under the right project or topic, and one tap puts it right if not. |
| A new interest | One sentence gives a filled-in plan within 10 seconds, also without AI. One tap starts it. Its first results are in the next digest. |
| Back to a project after five months | It opens on where I left off and the next step. Past decisions show what has changed since. I can carry on without typing anything, and do something in it within 5 minutes. |
| Three weeks away | One catch-up covers it all in no more than two phone screens (360 × 780 dp at normal text size). Whatever is about to expire is at the top. Nothing is red apart from a deadline within three days, and nothing is marked as late. |
| A tight month | With no money left, a digest still comes every day. Notes, projects, tasks and timers work as before. The app says so once. |
| Something to post about | A week of work gives at least five ideas, each based on something I did or read. Each has places, formats and an urgency. None uses anything sensitive. |

## What the app may do alone

All of it goes in the log with its reason.

| Action | Who decides | Can it be undone? |
| --- | --- | --- |
| Search, sort, and set how often and how deep to look | The app | Yes, apart from a search already sent |
| File a note | The app | Yes |
| Show more or less of a topic | The app, a little at a time | Yes |
| Let a quiet project fall asleep | The app | Yes, by opening it |
| Pause a topic | The app, but rarely, and never because I was away | Yes |
| Add a task | The app, in projects where I've allowed it, or when a deadline in a note or a step for an opportunity I said yes to calls for one | Yes |
| Do something I ask the in-app AI for | The app. It checks with me first if that would delete something, change more than 5 things at once, cost more than ₹20, or use something sensitive | Yes, apart from money already spent |
| Start following a topic or a source | Me, with one tap on a filled-in plan | Yes |
| Link a finding to a project | Me | Yes |
| Change my profile, or split a project in two | Me | Yes |
| Delete a note, a project or a topic | Only me, or the in-app AI after I said yes to exactly that | Yes, for 30 days |
| Go over the monthly limit, or sign up, apply, buy, post or send anything | Nobody. There is no code for it | It never happens |

The first six have a setting (`alone.*`): "alone", "ask first" or "off"; filing a note and slowing a topic down only "alone" or "off", because asking each time would be more work than doing it myself. What waits for a yes fades after 14 days, except a suggestion for a sleeping project, which waits there.

## When something is missing

It says what's going on in one line on Today, never in a notification.

| What happens | What still works | What changes | The line on Today |
| --- | --- | --- | --- |
| No internet | Everything already on the phone: notes, projects, tasks, timers, old digests, search | New findings and AI answers wait for a connection | "No internet. New results will come once you're connected." (only after 12 hours) |
| AI doesn't answer | Everything | Another provider, then another model, then rules. A question gets search results instead of a written answer | "AI isn't answering. Plain rules are doing its work." (only after 24 hours) |
| No money left this month | Everything rules can do, and a digest every day from free sources | Digs, written answers and polished wording stop | "This month's money is used up. The digest keeps coming, in plainer words." (once) |
| A source or search service stops working | The others | Tries again, then switches. The topic shows when it was last checked | "Three sources have been quiet for a week. Have a look." (only for what stays broken 7 days) |
| I'm away for weeks | Quick looks go on | Digs wait. No topic is paused for it. One catch-up is ready | "Welcome back. Here's what mattered." |
| The phone was off at night | Everything | The night's work runs as soon as the phone is on and connected | "Your digest will be ready in a few minutes." |
| A backup didn't work | Everything | It tries again every night, and as soon as the folder is there again | "No backup since Monday." (only after 48 hours) |
| My desktop got no copy | Everything | Copies wait, encrypted, for up to 30 days | "No copy on your desktop for 4 days." (only after `desktop.lateDays`) |
| The phone is lost | The desktop's copy | Everything up to the last sync comes back | (on the new phone) "Bring everything back from my desktop" |

## How good it has to be

`09-tests.md` says how each is measured.

| Quality | Target |
| --- | --- |
| Quick | Today opens within 2 seconds, a note is saved within 1 second, search answers within 1 second |
| On time | Of 30 nights with the phone on and connected, at least 29 digests are ready by 08:00 |
| Safe | No note is ever lost while I have the phone. A backup runs every day. A new phone is ready within 30 minutes |
| True | Every fact on a card is in its source: 50 random cards, none wrong |
| Room to grow | As quick with 100 projects, 10,000 notes, 100 topics and sources, and 3 years of digests |
| Cheap | A normal month under ₹1,300 and no month over ₹2,000, fees and tax included |
| Light on the phone | At most 3% of the battery in a day. Photos and copies for the desktop wait for Wi-Fi |
| Private | AI requests only to providers that keep nothing. Anything sensitive on its own. Searches carry no more than a subject, a country and, for events, a city, all of it in a plan I've seen |
| Easy to read | Follows the phone's text size up to 200%. Everything works with one thumb |
| Any phone | The same on my Samsung S23 (Android 13 and later) and on phones from two other makers |
