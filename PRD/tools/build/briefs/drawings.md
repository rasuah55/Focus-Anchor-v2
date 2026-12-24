# Brief: draw every screen

You draw all screens of a phone app as one web page and turn it into pictures. The drawings show the person what they will get, let a reviewer walk through the app before it exists, and give the builders something to look at.

**Folder:** `E:\Focus Anchor v2\PRD`. You write only `drawings/` in it: `screens.html`, `draw.py`, `moments.md` and the pictures. Another helper is editing `areas/*.md` right now; only read them.

**Read:** `01-product.md`, `07-screens.md` whole. From `areas/*.md` (not `_format.md`) only what is on screen: write a small script that prints, for every requirement, its heading and its "What I see" part, and read that. Look into a requirement as a whole when you need more. `05-rules.md` 10 to 12 has the standing line, the digest's order and the words for things that come back. `starter/app/src/main/kotlin/dev/oneapp/app/ui/` has the finished look and parts in code (`theme/Look.kt`, `parts/*.kt`, `notes/NotesScreen.kt`): the drawings must look like those.

## The page

- One file, `drawings/screens.html`, no outside resources (no web fonts, no pictures from elsewhere). Colours, sizes and spaces of `07-screens.md` as CSS variables, light and dark. Serif: `"Noto Serif", Georgia, serif`. Sans: `Roboto, "Segoe UI", sans-serif`.
- Each screen is a `<section class="phone" id="today-morning" data-title="Today, in the morning">`, 360 × 780, cut off at the bottom like a real phone. With status bar (time 8:04), the box and the four places at the bottom where they belong. Shared parts (card, line, section, chip, sheet, question, undo line, box, places) once in CSS, used everywhere.
- Icons: simple inline SVG lines, few. No emoji, no illustrations, no shadows, no gradients.
- Everything on it is what the app would really say: exact words and buttons from the documents, made-up content from the areas' examples (Photo book, Balcony garden, Printly, What moves gold, Japanese policy, The Browser …). Dates around Tuesday, 5 January 2027. No filler text, nothing about a real person.
- Calm: at most one filled button on a screen, much empty space, long lists folded. If a screen gets crowded, something is wrong: look again at what the documents fold away.

## The screens (one phone each, id first)

Today: `today-morning`, `today-timer` (a timer running, a newsletter to confirm), `today-first-day` (empty), `today-back` (catch-up after two weeks), `today-question` (one question open)
Digest: `digest`, `digest-card-open` (a finding opened: facts, sources, buttons, More), `digest-section-open`, `digests-older`
Tasks: `tasks`, `task-open`, `task-smaller` (sheet), `task-slipping` (question with three buttons)
Projects: `projects`, `projects-empty`, `project-two-days`, `project-five-months` (the return summary), `project-more` (sheet), `project-sleep-question`, `goal`
Following: `following`, `following-empty`, `topic`, `topic-plan` (what it looks for, left out, where it looks), `follow-new` (the plan it proposes, as a sheet), `source`, `newsletter-signup`, `opportunities`, `opportunity-open`
Notes: `notes`, `notes-ideas`, `note`, `note-more`, `notes-import` (Keep import running), `idea-open` (an idea for a post)
The box: `box-typing` (a task being typed, with its chip), `box-search`, `box-answer` (an answer from my own things with what it is based on), `box-command` (what it did, with Undo), `share` (the sheet when something is shared from another app)
Log and status: `status`, `status-trouble` (money used up and no internet), `settings-money`, `settings-alone`, `log`, `profile`, `likes`
First start: `first-1` to `first-7` (one page each, in the order of B1.2), `restore`
Outside the app: `notifications` (the lock screen with one of each kind), `desktop` (Windows tray menu and its window; as wide as it needs)
Study and habits: `study`, `habits-on-today`
Then `today-large` (Today at 200% text) and `today-dark`, `digest-dark`, `project-five-months-dark`, `status-dark`.

## Pictures

`drawings/draw.py`: runs Microsoft Edge headless with a profile folder of its own in the temp folder, makes `drawings/<id>.png` for each phone (twice the size: 720 × 1560), and contact sheets `drawings/sheet-1.png` … with 4 phones side by side and their titles below, grouped as above. Standard library plus Pillow if it's installed (`python -c "import PIL"`); otherwise let the page lay out the sheets itself. Take one long screenshot and cut it, or one per phone, whatever is quicker. Close every browser you start, and only those (by its process id). The computer has little free memory: one browser at a time.

**Look at every contact sheet yourself** and fix what is wrong: text cut off or overlapping, crowded screens, two filled buttons, a button in one place on one screen and elsewhere on the next, words that differ from the documents, a sentence a stranger wouldn't understand. Then look at the pictures again. Two or three rounds.

## `moments.md`

For each of the seven moments in `01-product.md`: the starting situation in two sentences, then 3 to 7 steps as a table: picture (`today-back.png`), what I do there, what comes next. If a step isn't possible with the screens as the documents describe them, say so under "Doesn't work yet".

## Report (under 250 words)

Which screens you drew; what in the documents was missing, contradictory or crowded, with your suggestion for each (exact place); anything in the seven moments that doesn't work yet.
