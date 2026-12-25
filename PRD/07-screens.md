# Screens

Calm and easy to read, closer to a good reading app than to a dashboard. This page has the look, the shared parts, the map, and each screen's blocks and words. What a sheet or a card says inside an area is in that area's file.

## Look

All values live in `app/ui/theme/Look.kt` as `Look.colors`, `Look.type`, `Look.space`. Screens never use a number or a colour of their own.

| Colour | Light | Dark | Only for |
| --- | --- | --- | --- |
| `bg` | `#FAF8F4` | `#141311` | Behind everything |
| `surface` | `#FFFFFF` | `#1D1C19` | Cards |
| `surfaceAlt` | `#F1EEE7` | `#282622` | The box, folded lines, chips |
| `ink` | `#1F1D1A` | `#E6E2DA` | Text |
| `inkMuted` | `#5C5850` | `#ADA89E` | Dates, sources, reasons |
| `accent` | `#1F5FAD` | `#8AB8F0` | "Tap here", and nothing else |
| `onAccent` | `#FFFFFF` | `#0B2545` | Text on an accent button |
| `deadline` | `#B3261E` | `#FF9C91` | A real deadline 3 days away or less, always with words |
| `outline` | `#878278` | `#7D786F` | Edges of fields and switches |
| `divider` | `#E4E0D8` | `#34322D` | Thin lines |

| Text (size/line/weight, sp) | Value | Font |
| --- | --- | --- |
| `display` | 26/34/600 | Serif |
| `title` | 20/28/600 | Serif |
| `reading` | 18/28/400 | Serif |
| `body` | 16/24/400 | Sans |
| `label` | 15/20/600 | Sans |
| `chip` | 14/20/400, chosen 600 | Sans |
| `caption` | 13/18/400 | Sans |

- Fonts are the phone's own serif and sans families, which cover Latin, Devanagari and ₹.
- Spaces: 4, 8, 12, 16, 24, 32, 48. Side margin 20. Card padding 16. Between cards 12, between sections 32.
- Corners: chip 8, card 16, sheet 28 on top, button fully round. No shadows.
- Every tap area is at least 48 × 48, every row at least 56 high. What I use most sits in the lower half.
- Follows the phone's light or dark setting and its text size, up to 200%. At 200% rows wrap; nothing is cut off and nothing scrolls sideways. Only the names of the four places stop growing at 130%.
- A card opens where it is in 300 ms, closes in 250 ms. With animations off in the phone, there are none. Back closes the open card first.
- Red is never used for faults, counts or anything late.

## Words

- Short sentences of 15 words at most, "you" for me, "I" for the app only when it did or didn't do something.
- No exclamation marks, praise, streaks or urgency. Never "overdue", "failed", "error", "sync", "unread", "backlog", "oops".
- Buttons are verbs that say what happens: **Put to sleep**, **Keep it**, not OK or Submit.
- After a fault: what is safe first. "Couldn't read that page. The link is saved."
- A guess is marked: "Maybe next: …" with "a guess" after it. A gap is said: "No decisions written yet."
- Ages: "just now", "20 minutes ago", "this morning", "yesterday", "on Friday", "3 weeks ago", "in July". Dates: "12 March", with the year only when it isn't this one. Money: "₹1,200", "about ₹42,000 a month (USD 450)".

## Shared parts

In `app/ui/parts/`, one file each. Every screen is made of these.

| Part | What it is | How it behaves |
| --- | --- | --- |
| `Box` | "Add, find or ask anything", with a **+** for a photo. On a project or a topic: "Add to Photo book, or ask anything" | On every screen above the four places; hidden only while reading a note's text or in the first start. Tapping it opens `BoxScreen` |
| `Places` | Today · Projects · Following · Notes | Always there at the bottom. No counts, no dots |
| `Card` | Title, one or two lines, a muted line (source, age, why it's here) | Tap: opens in place with the body, facts, sources and up to 3 buttons; the rest behind **More**. Tap again: closes. The same for findings, opportunities, tasks, notes and ideas for posts |
| `Line` | One row: text, a muted end such as "7 more", a chevron | Folds something open below it |
| `Section` | A `Line` with its cards | Folded unless set otherwise. Its first line counts everything inside |
| `Chip` | A small choice, filled in already; drawn 34 high, and tapped anywhere in 48 | Tap to change |
| `Sheet` | Slides up to at most 90% of the screen | One question or one group of settings. Swiping it away means "not now" and changes nothing |
| `Question` | One sentence, one reason, two buttons (three only when a task keeps slipping), the likelier filled in accent | At most one on a screen at a time. Several of the same kind are one question: "Two links are waiting for a yes" → list with **Yes to all**, and each on its own |
| `Undo` | A line above the box: "Filed under Photo book" **Undo** | 6 seconds, or until the next one. TalkBack reads it out |
| `Age` | "Checked this morning" | On every topic, source, project and copy |
| `Tag` | "Discussion", "Not judged yet", "A guess", "Back again", "Written by AI" | Small, muted, tap for one sentence on why |
| `Empty` | One sentence on what will be here, and one button at most | Never an illustration |
| `Notice` | One muted line on Today from the table in `01-product.md` | Tap opens the matching part of Log and status |

## The map

Three layers: what matters now; the places things live; the one thing I opened.

```
Today ──── first line ──> Log and status ──> My profile · What it thinks I like · Fine tuning
  │  ├─── All tasks ────> Tasks
  │  ├─── digest ───────> Digest ──> Older digests
  │  └─── Pick up again > A project
Projects ───────────────> A project · A goal
Following ──────────────> A topic · Opportunities (list)
Notes ──────────────────> A note
Box (everywhere) ───────> results, answers ──> any of the things above
A notification or a search result ──> the one thing, opened (OneThing)
```

Routes, in `app/ui/Routes.kt`: `Today, Projects, Following, Notes, Tasks, DigestOf(day), Digests, ProjectOf(id), GoalOf(id), TopicOf(id), SourceOf(id), Findings(topicId, section), Opportunities, NoteOf(id), OneThing(kind, id), LogStatus(part), Profile, Likes, FineTuning, Study(subjectId), BoxScreen(line), FirstStart, Restore, Import`.

`OneThing` shows a single card, already open, for anything without a screen of its own: a finding, an opportunity, a decision, an answer, an idea for a post.

## Every screen has four states

| State | What shows |
| --- | --- |
| Loading | Nothing for 200 ms, then grey lines in the shape of the content. Never a spinner over the whole screen |
| Empty | `Empty` with the words below |
| No internet | The same content as always. Only a button that needs a connection changes to "Needs a connection" |
| After weeks away | The same calm order. Nothing marked, nothing counted up |

## The screens

### Today: what matters right now?

1. **Where things stand**, `title`, from the digest's standing line (`05-rules.md`, 10). Under it `Notice`, if there is one. A muted arrow at the end of the line shows that a tap opens Log and status, on the first day too.
2. **Next**: one `Card` with a task or step, its project and length. Buttons **Start** and **Something else**; chips for time and energy only after **Something else**. A question, if one waits, stands above this card, and then **Start** isn't filled. A running timer takes this place: what I'm doing ("Choose 12 photos"), below it "Photo book · 12 minutes left", **Pause**, **Stop**. Below that a muted line, **All tasks**, opens `Tasks`. A newsletter sign-up to confirm shows above Next: "Confirm your sign-up for The Browser. Nothing arrives until you do." **Open**, **Not mine**. While a timer runs it comes first: a question or a sign-up waits below it, without a filled button.
3. **Today's digest**: the first `today.top` cards, then one `Line` per section with its count. Last line: "Open the digest".
4. **Pick up again**: the project I last worked on that isn't in Next: name, "Left off: …", "Next: …".
5. Habits due today and "3 study questions", one line each, only once I use them.

After days away (`catchUp.afterDays`) the catch-up takes the place of 1 to 4: "Welcome back. Here's what mattered.", then its parts. Its last line: "That's all. Today's digest will be here tomorrow morning."

- Empty (first day): "Your first digest will be here tomorrow morning." and **Add something to follow**.
- Before the digest is ready: yesterday's stays, with "Today's will be ready in a few minutes."
- Blocks 2 to 5 can be reordered and hidden by holding one: a `Sheet` with the blocks, up and down buttons and switches (`today.blocks`).

### Digest: what's new?

`display`: "Tuesday, 5 January". Then the standing line, "Most important", "Your day", the sections, and the end line. A `Chip` row on top once I scroll: the sections, to jump to. **More**: "Change this digest" (`Sheet`: order and folding of sections, when it's ready, how many on top), "Older digests", "Search in digests".

- Empty: "A quiet day. Nothing new worth your time."
- All findings, empty: "Nothing from here yet."

### Older digests

One `Line` per day, newest first: "Monday, 4 January · 14 things · A fellowship closed". By month, three years back without slowing down.

### Tasks: what needs doing?

Running timers first, as on Today, then "Soon" (due within 7 days), "Started", "Next steps" (one per active project). At most `task.shortList` rows, then "18 more". Checkbox on the left; tap the row to open it in place. A line at the bottom: **Add a task**.

- Empty: "Nothing to do right now."

### Projects: which one am I looking for?

Goals (once there are any), "Working on", then folded: "Asleep · 31", "Finished · 4", "Dropped · 2". Each row: name, next step or last thing done, "Last worked on 3 weeks ago". The filter row appears from 15 projects on. **New project** at the end of the first group.

- Empty: "No projects yet." **Start one**, **Bring in my list**.

### A project: where was I?

`display` name. What shows first depends on how long I've been away (`areas/projects.md`, P2.3): "Left off", "Next" with **Start** and **Change**, open problems, what changed outside, what it's for. Then `Section`s: Decisions, Tasks, Notes, Findings, Time. After **Start** the Next card becomes the running timer. On this page the box says "Add to Photo book, or ask anything", and what I add belongs to the project. **More**: rename, what it's for, look for opportunities, download, put to sleep, finish, drop, delete; folded "Add to it" (new goal, new habit, new study subject, check back) and "Settings of this project" (add tasks by itself, sensitive, other names, field, repository, goal).

- Empty: "Nothing here yet. Add a line about where it stands."

### A goal

Name, why, milestones with checkboxes, "3 of 5 done", its projects, topics and habits, target date in plain words.

### Following: what is the app looking for?

A question first, if one waits ("You read The Hindu Business Line often. Follow it?"). Then areas with their topics, "Sources you picked", "Newsletters" with the app's address and **Copy**, "Opportunities" (with those I'm interested in on top), folded: "Answers · 4" (what I had it look up once), "Paused · 3", "Ended · 5". Each row: name and `Age`. **Follow something new** at the top right of the first group and in the box.

- Empty: "Tell me what you want to keep up with." and the ready plans as chips, eight at first, then "19 more"; **Follow all of these**.

### A topic: what has it found?

Name, `Age`, the newest findings, "Older", then "What it looks for" (the plan in plain words, each line a chip), "Left out · 12" (what wasn't a finding, with the reason), "Where it looks". Buttons: **Look now**, **Change**; **More**: look for opportunities, check back, pause, follow again, stop, sensitive, move under an area. A line such as "less about mining companies" can be typed in the box here.

- Empty: "Nothing yet. The first look is tonight."

### Opportunities

Filter chips: Interested, Work, Funding, To build for, Events. Cards sorted by deadline when within 30 days, then by fit. Done and closed ones folded at the end.

- Empty: "Nothing yet that fits you." and **Look for opportunities**. With a search running: "The first look is tonight."

### Notes: where did I put that?

Every note, newest first, by month. Chips: All, Not sure where, Ideas for posts, With photos, Sensitive; **Filter** for project, topic, kind, date. Row: first line, where it's filed, age; a small picture if it has one; a tap opens the note. **Ideas for posts** shows the open ideas first, then the notes I kept from them.

- Empty: "Everything you add lands here." **Bring in my Keep notes**.
- A chip without notes: "Notes with a photo show up here.", "Notes you mark sensitive show up here." The ideas I kept stand under "Kept"; such a note has a line "The idea for a post" that opens its card.

### A note

The text, editable by tapping it. What I type is kept on the phone after 800 ms and saved as one change when I leave the note. Above: where it's filed as chips (tap to change). Below: photos, the saved page, summary ("Short version", folded), tasks found in it, lines about it. **More**: sensitive, earlier wording, make it a task, a project, a topic or a goal, look for opportunities, delete.

### The box

A text field at the bottom, the keyboard open, the line I'm typing, and a chip saying what it takes it for: **Note**, **Link**, **Task**, **Search**, **Question**, **Follow**, **Command**. Results appear above it as I type, best nearest to the thumb. **Save** or **Go** does what the chip says. How it decides is in `areas/assistant.md`.

### Log and status: what has it done, and is it working?

0. Its title on the screen is "Settings". A gear beside the box opens it from every screen, and the first line of Today still does. The box finds it, its groups and each setting while I type, by many words ("key", "deepseek", "notifications"). The settings stand above what is folded.
1. What isn't running, one line each, and the money line. Everything that is, folded under "Everything is running.": last search, last digest, last backup, last copy on my desktop, AI, battery setting of the phone. Folded below: "How it's going", the four counts of `01-product.md` ("Opened on 24 of the last 30 days").
2. Settings for the whole app, folded into six groups: Keys for AI and search; Digest and notifications; What it may do alone; AI and money; Backup and desktop; Phone. Below them "Fine tuning".
3. The log, by day: "Filed 3 notes", "Paused phones: nothing new for six weeks" with **Undo**. Search and filter on top.

### First start

One question per page, each with **Skip** apart from the first: what the app is, or **I have a copy**; notifications; working in the background; the phone maker's list; the backup folder; bring notes in; pick two or three things to follow. Words and order in `areas/app.md` (B1.2).

## For every screen

- One `XScreen(state: XState, on: (XEvent) -> Unit)` without any logic, one `XModel : ViewModel` with a `StateFlow<XState>`. Tests draw the first one.
- Screenshots of each screen in light, dark and at 200% text, empty and full, 360 × 780 dp: `app/build/shots/<screen>-<state>.png`.
- TalkBack: every tap area has words; a card reads title, line, why; open and closed are announced.
- Nothing on a screen starts, stops or deletes anything without a word on the button that says so.
