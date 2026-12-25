# Ideas for posts

Ideas for what to post, from what I really did or read. Each shows what it's based on, where it could go and how urgent it is. The writing and research stay mine.

**How it fits together**

- `:core` `posts/`: `Places`, `Urgent`, `PostLikes`, `Allowed`, `Ideas` (by rules), `Section`. All pure.
- `:data`: `query/PostMaterial.kt`, `query/PostQueries.kt`, `work/PostMaker.kt`, `work/PostGuard.kt`, `action/PostActions.kt`, night step `posts`.
- `:app` `ui/posts/`: `PostIdeasList`, `PostIdeaCard`, the sheet "Places and formats".

## Requirements

### A1.1 · Comes up with ideas from my projects, notes and findings, and leaves the writing to me
Must · covers A1-01, A1-02, A1-04, A1-05, A1-06, A1-11

**What happens.** `PostMaker` gathers material, makes ideas by rules, lets AI (`post_ideas`) improve on them, and saves at most 8. It runs in the night step `posts` on Tuesday and Friday, and the morning after a project was finished, a milestone ticked, or a note said "finished", "shipped", "published" or "launched". It never writes a post or looks anything up.

**Material**, from the last 7 days: progress, problem and decision notes; decisions; finished tasks; findings I opened, saved or linked. Projects finished and milestones ticked in the last 14 days count like progress. A note that says something was "shipped", "launched", "released", "published", "solved", "fixed", "figured out", "works now" or "finally works" is progress; "never shipped", "not solved yet" or a question is not. A finding I only opened is "read", not "saved": "You read this on Friday." Plus up to 2 old notes, over 30 days old, tagged or worded as content ideas ("post idea", "content idea", "series", "thread about", "write about", "video about", "essay on", "blog about"), none used by an idea in 90 days.

**By rules**, in this order, each with its `type`:

| Type | When | Point |
| --- | --- | --- |
| `decision` | a decision with a reason | "You decided {choice} instead of {first rejected} because {reason}. Someone choosing between them would like to know." (nothing rejected: leave "instead of …" out) |
| `solved` | a problem note, then progress with "fixed", "solved", "figured out" or "works now" in the same project | "You got past this: {problem}. How you did it could save someone an evening." |
| `finished` | a finished task or progress with "finished", "shipped", "published", "built" or "launched" | "You finished {text}. What it took, and what you'd do differently." |
| `number` | a finding with a percentage, "times", or a number with lakh, crore, million or billion | "{number}: {title}. Why it's surprising, and what it changes." |
| `old` | an old idea note | "You wrote this in {month year}: “{first line}”. Is it time?" |
| `join` | two items of different fields share a word | "“{word}” came up in both {A} and {B}. What each taught you about it." |
| `plain` | a saved finding, or a project's newest progress, not used above | "You saved {title}. What you make of it." / "Where {project} stands: {text}." |

A field is the project's `field`, else its title; for a finding, its topic's parent or topic.

**What I see.** Closed: the point, then one muted line with its best place, format and urgency: "X · thread · Soon". Open: why now ("You did this on Tuesday.", from the seventh day on "You did this on 29 December.", "You saved this on Friday.", "Closes on Friday.", "In the news this week.", "From an old note."); "Still missing: …" when a fact is missing, such as "Only one source so far: check the number."

**Limits.** Point 30 words, why 15. Old notes in Hindi or Japanese are quoted as written.

**Without AI.** The table.

**Without internet or money.** The table. At `Level.TIGHT` the night asks no AI.

**Log and undo.** "Came up with 6 ideas for posts". Undo bins them.

**Costs.** One request a run, about ₹0.2.

**It passes when**
1. a made-up week (2 decisions with reasons, 1 solved problem, 2 finished tasks, 1 saved finding saying "40%") gives at least 5 ideas by rules, each with a source, a place and an urgency;
2. a decision in Photo book "Printly instead of Inkhouse", reason "matte paper is cheaper", gives the `decision` sentence with those words;
3. an empty week gives no ideas and no log line;
4. running twice adds nothing;
5. "Shipped the invoice tool" gives an idea that night; "I never shipped it" isn't progress;
6. a finished project gives an idea with its name.

**For the builder.** `Ideas.kt`: `fun byRules(material: List<Material>, today: LocalDate): List<Draft>`. `Material(kind, id, type, text, day, field, projectId, reason, rejected, problem, sources: Int, photos: Boolean, deadline, publishedAt)`, `type` one of NOTE_PROGRESS, NOTE_PROBLEM, DECISION, TASK_DONE, FINDING, OLD_IDEA. `Draft` is defined in `Allowed.kt`: `Draft(type, point, whyNow, missing, basedOn: List<Pair<Kind, String>>, fields, subject)`. `missing` is set for a number from one source. `subject` = the 2 longest words of `Words.of(point's material)`. A row's id is `"post:{type}:" + Ids.from(sorted basedOn ids)`. AI follows `06-ai.md`: `MATERIAL` numbered (findings through `AiRequest.outside`), `PLACES` (those on), `USED` (subjects used within `posts.subjectDays`); group "posts". An AI idea (type `ai`) replaces rule ideas that share a source; the other rule ideas stay, up to 8. Drop one with no valid `basedOn` or a number that isn't in its sources.

### A1.2 · Shows what each idea is based on, and never uses anything tagged sensitive
Must · covers A1-05, A1-09

**What happens.** `Sensitivity.of` is asked for every single thing before it becomes material. Also left out: a note about a sensitive thing, and a decision or task made from a sensitive note. If a source is tagged or deleted later, a new idea goes to the bin at once. A kept one's note gets the sensitive tag too; deleting a source leaves a kept idea, and the idea is binned.

**What I see.** "Based on" with a row per source: a note's first line and date ("Compared two printers · 3 January"), a decision, task or finding by its title and date. A tap opens it.

**Limits.** Sensitive means only what `03-data.md` says, plus the cases above.

**Without AI.** The same.

**Without internet or money.** The same.

**Log and undo.** Not logged: the bin keeps the idea.

**Costs.** Nothing.

**It passes when**
1. a tagged note, a note in a tagged project, a decision and a task of a tagged project, a finding of a tagged topic and one that `HELPS` a tagged project: none reaches the material or the AI input;
2. after a source note is tagged and `PostGuard.check()` has run, its idea is in the bin.

**For the builder.** `PostMaterial.gather(since: Long, about: String?): List<Material>`; the filter is its last step, so nothing gets round it. `PostGuard` follows `store.changed` for note, project, topic, link, task and decision, and runs again at the start of step `posts`. It bins with `store.quiet`.

### A1.3 · Keeps the ideas I like with my notes, learns from the ones I use, and lets the rest fade
Should · covers A1-07, A1-08, A1-10, A2-08

**What happens.** **Keep** makes a note (origin `POST_IDEA`) with the point, why now and the places. **Used it** and **Not this one** close the idea. A new idea fades after `posts.fadeDays`; it never comes back shorter. A used one never comes again; its subject may after `posts.subjectDays` (90 days to start: my old note asked how long).

**What I see.** **Keep**, **Used it**, **Not this one**. Under **More**: **Make it a task**, **Make it a project**. Kept ones are under Notes, chip **Ideas for posts**.

**Limits.** One note per idea.

**Without AI.** The same.

**Without internet or money.** The same.

**Log and undo.** "Kept an idea for a post", "Marked as used", "Turned down an idea". Undo restores the state and bins the note.

**Costs.** Nothing.

**It passes when**
1. **Keep** twice gives one note, origin `POST_IDEA`;
2. a new idea 8 days old is `FADED` with `posts.fadeDays` = 7; a kept one stays;
3. after **Used it**, a draft from the same source is refused for good; one on the same subject is refused on day 89 and allowed on day 91;
4. two used ideas on X and one turned down on Medium put X above Medium at equal fit.

**For the builder.** Note id `Ids.from("postnote|$ideaId")`, `filing = BY_ME`, link `MADE_FROM` to the idea. **Make it a task** = `AddTask("Write: {point}", fromKind = POST_IDEA, fromId)`; **Make it a project** = `AddProject(point, madeFromKind = POST_IDEA, madeFromId)`, title cut to 60. `PostLikes.kt`: `fun of(ideas: List<PostIdea>, now: Long): Likes` gives a weight −1 to 1 for each subject, first place and first shape: used +6, kept +3, turned down −3, faded −0.4; each halves every 45 days; `sum ÷ (|sum| + 8)`. `Allowed.kt`: `fun ok(draft: Draft, past: List<Past>, today: LocalDate, subjectDays: Int): Boolean` (`Past` = a `PostIdea` with its basedOn ids). Refused: same id; a source of a used or turned-down idea; all sources equal to an open one; a subject sharing half its words with one used within the days.

### A1.4 · Brings ideas when I ask, and in a section of the daily digest
Must · covers A1-03, A1-12

**What happens.** "Give me ideas for posts", "What could I post", "what can I post", "post ideas" or "ideas for a post", each also with "… about the photo book", runs `SuggestPosts(about)`, and so does **Ideas for posts** under a project's More. With `about`, material is that project's or topic's from the last 90 days, or else things whose words match. The digest's section "Ideas for posts" holds only good ideas that are new since the last digest, or urgent now.

**What I see.** While working: "Looking through what you did." Then the cards: asked in the box or on a project, the best three right there, then **See all**, which opens the list. **Give me ideas** stays under More on the list when there are ideas. None: "Nothing new worth posting about this week." or "Nothing on {about} to build an idea on yet." The section shows `posts.open` cards, then "4 more ideas". No good one: no section.

In today's digest each idea is its point with its best place and how soon under it ("X · thread · Soon"), and one I kept, used or turned down leaves the section.

**Limits.** Good = strength 0.5 or more: `decision`, `solved` 0.8; `finished`, `number`, `ai` 0.7; `join` 0.6; `old` 0.5; `plain` 0.3; plus 0.2 × the subject's weight. Best first, `NOW` before the rest.

**Without AI.** The same.

**Without internet or money.** By rules. Asked by me, AI is used unless `Level.NONE`.

**Log and undo.** As A1.1.

**Costs.** As A1.1.

**It passes when**
1. 7 good new ideas give a section of 7 entries (the screen shows `posts.open`); a day with only `plain` ones gives none;
2. a `SOON` idea that was in yesterday's digest is not in today's; a `NOW` one is;
3. "what could I post about photo printing?" shows cards in the box, with no key;
4. seven ideas in the digest show three and "4 more ideas".

**For the builder.** `Section.kt`: `fun of(open: List<PostIdea>, lastDigestAt: Long, likes: Likes): DigestPart?` with key "posts", entries `DigestEntry(POST_IDEA, id, FULL, point, whyNow)`. Type is read from the id. `SuggestPosts` calls `PostMaker.make(about, by)`, which asks AI first and writes once. `Outcome.ids` = the new ideas and open ones that match.

### A2.1 · Tags each idea with every place and format it suits
Must · covers A2-01, A2-02, A2-04, A2-05

**What happens.** Each idea gets up to 4 places, best first, each with an angle, a format and a rough length.

| Place | Format · length | Suits (first counts 2) | Angle by rules |
| --- | --- | --- | --- |
| Substack | essay, 800 to 1,500 words | steps, story, opinion | "The whole argument, starting with why it matters to you." |
| Medium | story, about 1,600 words | story, steps, opinion | "Name the problem in the headline." |
| Short video | Reels, TikTok, Shorts, 20 to 60 seconds | number, picture, story | "Open on {number}." else "Open on the question." |
| X | tweet, under 280 characters | opinion, number | "The one claim, on its own." |
| X | thread, 4 to 10 posts | steps, number | "Go through the steps, one per post." |
| Threads | post, under 500 characters | opinion, picture | "Say it casually and end with a question." |
| Instagram | carousel, 4 to 10 slides | picture, steps, number | "One step per slide, the takeaway last." |
| Newsletter (off) | private issue, a point and two links | story, opinion | "What you're turning over this week." |
| LinkedIn | post, under 3,000 characters | story, opinion | "The lesson for work." |

**An idea has:** *number* (`Facts.numbers` finds one); *steps* (2 numbered lines, "first … then", or a decision with a rejected choice); *story* (`solved`, `finished`, or "mistake"); *picture* (a source note has photos); *opinion* (`decision`, `old`, or "I think", "better", "worse", "should", "because").

**Score:** 2 for the place's first trait, 1 for each other it has; plus the place's like weight. Below 1 it isn't listed. Equal scores keep the table's order, so LinkedIn is last. Nothing fits: the tweet.

*Example.* A finding with a surprising number and steps gets: thread (3), essay, short video "Open on 40%.", carousel.

**What I see.** One line each: "X thread · 4 to 10 posts: Go through the steps, one per post."

**Limits.** 4 places.

**Without AI.** The table. With AI, its angle and shape replace these.

**Without internet or money.** The table.

**Log and undo.** Nothing to log.

**Costs.** Nothing.

**It passes when**
1. number and steps give thread, essay, video, carousel in that order;
2. opinion alone gives tweet, Threads, essay, Medium, and never LinkedIn.

**For the builder.** `Places.kt`: the starting rows (`id = "place-substack"` and so on, `position` = table order, `needs` = the traits) and `fun fit(traits: Set<String>, number: String?, subjectWords: Set<String>, places: List<PostPlace>, likes: Likes): List<PostFit>`. A place with `subjects` is skipped unless one is in the idea's words or fields, and gets 1 more when it is.

### A2.2 · Lets me change the list of places and formats, and filter ideas by them
Should · covers A2-02, A2-07, A2-09

**What happens.** The list starts as above, the private newsletter switched off. I can add, edit, switch off and remove places, and have one twice for two accounts with their own subjects. Changes apply to ideas made from then on.

**What I see.** **More** on the list: **Places and formats**. A row: "X · thread · balcony account". The sheet: **Place**, **Format**, **Account** (optional), **Only these subjects** (optional), **Usual length**, a switch **Use it**, then **Save**, **Remove**; **Add a place**. Above the ideas, **Filter**: **Place**, **Format**, **Project**, **Field**. Nothing matches: "No ideas match." Empty list: "Ideas for posts will show up here." **Give me ideas**.

**Limits.** Names 40 letters. Place and format are required: "Give it a name and a format."

**Without AI.** The same.

**Without internet or money.** The same.

**Log and undo.** "Added a place for posts", "Changed a place for posts". Undo.

**Costs.** Nothing.

**It passes when**
1. a second X thread with subjects "plants" takes a balcony idea and not a tax one;
2. a removed starting place doesn't come back at the next run;
3. filtering by project "Photo book" shows only ideas with a source in it.

**For the builder.** `PostActions.SetPostPlace`: new id when `placeId` is null; `needs` comes from a starting row with the same format, else opinion and story; `position` goes before LinkedIn. **Remove** is `Delete(POST_PLACE, id)`. Seeding: only when `post_place` has no row at all, binned ones counted; one `store.write(By.APP, SuggestPosts())` with `Undo.NEVER`, "Added the usual places for posts". Place filter = any `fits.placeId`; format = that place's `format`.

### A2.3 · Tags how urgent each idea is, and what would have to change to use it later
Must · covers A2-03, A2-06

**What happens.** Rules tag **Now**, **Soon** or **Any time**. The first that holds counts.

| Urgency | When | Line `toWait` |
| --- | --- | --- |
| `NOW` | a date or deadline within 7 days | "After {date} it needs a new angle." |
| `NOW` | news or a release published under 7 days ago | "Later it needs a new angle: this won't be news." |
| `SOON` | a date within 30 days | "After {date} it needs a new angle." |
| `SOON` | Diwali, monsoon, budget, new year, summer, winter or exam season in the text | "It will work again next time {word} comes round." |
| `SOON` | a number from a finding | "The figure will be old: check it again." |
| `ANY_TIME` | anything else | none |

**What I see.** A tag **Now**, **Soon** or **Any time**, and the line under it.

**Limits.** No research and no rewrite for later.

**Without AI.** The table.

**Without internet or money.** The same.

**Log and undo.** Nothing to log.

**Costs.** Nothing.

**It passes when**
1. a finding published 6 days ago is `NOW`; 8 days ago with no number, `ANY_TIME`;
2. a deadline 20 days off gives `SOON` with the date in the line.

**For the builder.** `Urgent.kt`: `fun of(text: String, dates: List<LocalDate>, newsAt: Long?, findingNumber: Boolean, now: Long, today: LocalDate): Pair<Urgency, String?>`. Dates from `Facts.dates` plus deadlines; past ones ignored. With AI, the more urgent of the two wins.

## Actions

| Action | What it changes | The line | Undo |
| --- | --- | --- | --- |
| `SuggestPosts` | new `post_idea` rows and `BASED_ON` links | "Came up with 6 ideas for posts" | Yes |
| `SetPostIdea` | `post_idea.state`; **Keep** adds a note | "Kept an idea for a post" | Yes |
| `SetPostPlace` | one `post_place` | "Added a place for posts" | Yes |

## Decided here

| Decision | Why |
| --- | --- |
| Short video is one place for Reels, TikTok and Shorts; it can be split by adding places | Asks less of me |
| Open ideas are listed under Notes, chip "Ideas for posts", above the kept ones | Simpler: no new screen |
| Rule ideas stay beside AI ones, so a full week never gives fewer | Asks less of me |
| Likes are worked out from the ideas themselves, not stored | Simpler |

## Packages

### PK-PO1 · Places and fit
S · first · covers A2.1
- **Read:** this file A2.1, A2.2, A1.3; starter `digest/Shorten.kt` with its test
- **Write:** `core/.../posts/Places.kt`, `PostLikes.kt`, `PlacesTest.kt`
- **Do:** the starting rows, `fit`, and `PostLikes.of`.
- **Passes when:** A2.1, 1 and 2; A1.3, 4; A2.2, 1.
- **Check:** `./gradlew :core:test --tests "dev.oneapp.core.posts.PlacesTest"`

### PK-PO2 · Urgency and repeats
S · first · covers A2.3, A1.3
- **Read:** this file A2.3, A1.3; `text/Facts.kt`
- **Write:** `core/.../posts/Urgent.kt`, `Allowed.kt`, `UrgentTest.kt`
- **Do:** both functions, and the `Draft` and `Past` data classes (A1.1, A1.3).
- **Passes when:** A2.3, 1 and 2; A1.3, 3.
- **Check:** `./gradlew :core:test --tests "dev.oneapp.core.posts.UrgentTest"`

### PK-PO3 · Ideas by rules, and the digest's section
M · after PK-PO1, PK-PO2 · covers A1.1, A1.4
- **Read:** this file A1.1, A1.4; `text/Words.kt`; `text/Facts.kt`
- **Write:** `core/.../posts/Ideas.kt`, `Section.kt`, `IdeasTest.kt`
- **Do:** the table, `join`, `missing`, subject; the section.
- **Passes when:** A1.1, 1 to 3; A1.4, 1 and 2.
- **Check:** `./gradlew :core:test --tests "dev.oneapp.core.posts.IdeasTest"`

### PK-PO4 · Gathering material safely
M · after PK-PO3, PK-M4 · covers A1.1, A1.2
- **Read:** this file A1.1, A1.2; `03-data.md`; `data/query/NoteQueries.kt`
- **Write:** `data/.../query/PostMaterial.kt`, `PostQueries.kt`, `PostMaterialTest.kt`
- **Do:** `gather`, and the queries: open and kept ideas with their sources, places.
- **Passes when:** A1.2, 1 (every kind).
- **Check:** `./gradlew :data:testDebugUnitTest --tests "dev.oneapp.data.query.PostMaterialTest"`

### PK-PO5 · Keeping, turning down, places
M · after PK-PO1 · covers A1.3, A2.2
- **Read:** this file A1.3, A2.2; `action/NoteActions.kt` with its test
- **Write:** `data/.../action/PostActions.kt`, `PostActionsTest.kt`
- **Do:** `SetPostIdea`, `SetPostPlace`; `SuggestPosts` calls a `maker` passed in, so PK-PO6 only plugs it in.
- **Passes when:** A1.3, 1; A2.2, 2; undo restores each.
- **Check:** `./gradlew :data:testDebugUnitTest --tests "dev.oneapp.data.action.PostActionsTest"`

### PK-PO6 · Making ideas
M · after PK-PO2, PK-PO4, PK-PO5, PK-M3 · covers A1.1, A1.4, A2.1, A2.3
- **Read:** this file A1.1, A1.4; `06-ai.md`; `core/.../ai/Jobs.kt` (`postIdeas`); `data/.../query/PostMaterial.kt`
- **Write:** `data/.../work/PostMaker.kt`, `PostMakerTest.kt`, `app/AppGraph.kt`
- **Do:** `suspend fun make(about: String?, by: By): List<String>`: seed places, gather, rules, AI, `Allowed`, fit, urgency, one write with links; plug into `AppGraph`.
- **Passes when:** A1.1, 4; AI off and AI on (fake answers) both pass; a sensitive thing is never in the fake's input.
- **Check:** `./gradlew :data:testDebugUnitTest --tests "dev.oneapp.data.work.PostMakerTest"`

### PK-PO7 · Night, fading and the guard
L · after PK-PO6, PK-R4 · covers A1.1, A1.2, A1.3
- **Read:** this file A1.1 to A1.3; `data/.../work/TidyStep.kt`; `data/.../work/PostMaker.kt`
- **Write:** `data/.../work/PostsStep.kt`, `PostGuard.kt`, `PostsStepTest.kt`, `app/AppGraph.kt` (posts' section)
- **Do:** step `posts`: guard, fade, then make on the days of A1.1 (once a day at most); `PostGuard` started by `AppGraph`; `ideasPart` in the posts' section of `AppGraph` (`Section.of` with the open ideas) for the digest.
- **Passes when:** A1.2, 2; A1.3, 2; with `TestClock` it makes ideas on Tuesday and Friday and not on Monday with nothing finished.
- **Check:** `./gradlew :data:testDebugUnitTest --tests "dev.oneapp.data.work.PostsStepTest"`

### PK-PO8 · The list and the card
M · after PK-PO4, PK-PO5, PK-AP2, PK-AP7, PK-D2 · covers A1.3, A1.4, A2.2
- **Read:** this file A1.2 to A2.3; `app/ui/notes/NotesScreen.kt` with `NotesModel.kt`
- **Write:** `app/ui/posts/PostIdeasList.kt`, `PostIdeaCard.kt`, `PostIdeasModel.kt`, `PostIdeasTest.kt`, `ui/Screens.kt`
- **Do:** cards with sources, places and urgency, buttons, filters, empty state; the same card as the post idea's line in `OneThing` (`ui/Screens.kt`); **More** on the list: **Places and formats**, `posts.open`, `posts.subjectDays` (`SettingRows`). PK-N21 puts the list under Notes.
- **Passes when:** A2.2, 3; the picture shows a full card as worded here.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "dev.oneapp.app.ui.posts.PostIdeasTest"`

### PK-PO9 · Places and formats
S · after PK-PO8 · covers A2.2
- **Read:** this file A2.2; `app/ui/notes/NotesScreen.kt`
- **Write:** `app/ui/posts/PlacesSheet.kt`, `PlacesSheetTest.kt`
- **Do:** the list and the sheet.
- **Passes when:** saving without a format shows the line; the picture shows two X rows.
- **Check:** `./gradlew :app:testDebugUnitTest --tests "dev.oneapp.app.ui.posts.PlacesSheetTest"`
