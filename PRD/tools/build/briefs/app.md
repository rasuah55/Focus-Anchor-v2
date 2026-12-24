# The app itself (`areas/app.md`, letters AP): ideas S1, S2, S4, S5, B1, B2, B3

Also read: `research/android-platform.md`, `research/returning-and-look.md` part B, `starter/app/src/main` and `starter/app/build.gradle.kts`.
Action: ChangeSetting.
Size: up to 24 KB.

- **S1.1 Must: Is useful on the first day, with nothing to set up but the notes and a few interests.** From install to the first digest, hour by hour. The ready plans (`08-first-topics.md`) and **Follow all of these**. The first digest is there the next morning; if set up in the morning, a first small one within 30 minutes on **Look now**. What each screen shows on day one.
- **S1.3 Should: Keeps parts I don't use out of sight.** Goals, habits, study, ideas for posts, opportunities: where each first appears, and what makes it appear (only my own doing).
- **S1.4 Must: Needs no tidying, no upkeep, and no more than one question at a time.** (S1-01 to S1-03, S1-05, S1-07) The rules every screen is checked against, as a list an automatic test can count: main buttons per screen, questions, text length, layers.
- **S2.1 Must: Keeps to three layers, with each thing's settings on the thing itself.** Which setting (all of `Settings.kt` with their `where`) shows on which screen, as a table. Fine tuning: a folded list, each with a plain sentence, its value and "Back to normal". Back always goes one layer up.
- **S4.1 Must: Opens on where things stand, one next thing, the top of the digest and a project to pick up again.** Today, in full: which query fills each block, the order of the first line's sentences, what each block shows in 6 situations (first day, normal, busy, digest late, nothing at all, back after weeks). Opens in under a second.
- **S5.1 Must: Looks calm and readable in light and dark, and works with one hand.** `07-screens.md` made testable: contrast, 200% text, tap sizes, reach, no motion, TalkBack order.
- **B1.1 Must: Runs on any recent Android phone, alerts me while closed, takes shares from other apps, and works without internet.** Android 13 and up. What happens in flight mode, per screen.
- **B1.2 Must: The first start asks for what the phone has to allow, one thing at a time.** (B1-06) Seven pages with exact words, a reason, what happens without it, and **Skip**: what this is (one sentence, **Start**, **I have a copy**); notifications; working in the background (Android's own question); the maker's list (Samsung "Never sleeping apps" with the way there; other makers by a small table; skipped on phones that need nothing); the backup folder; bring notes in; pick things to follow. Can be left and taken up again; what was skipped shows in Log and status with **Set it up**, never as a nag.
- **B2.1 Should: Is built in a new repository, reusing FocusAnchor's date reading, task ranking, study timing and provider rotation.** Where each went, what was changed, and that its old tests are fixtures. Folder layout, version numbers, signing key kept outside the repository, how to make an installable file.
- **B3.1 Must: Switches to another model, provider or source when one stops working, and puts what it can't fix into one report for Claude Code.** The report: a text I can copy or share, made only when I tap **Make a report**; exact template: versions, phone, what failed since when, last 20 faults with code places, never my words, keys, addresses or titles; a test puts secrets everywhere and looks for them in the report.
- **B3.2 Must: Updates without effort, backs up first, and never touches my notes.** Install over the old one; the database is copied before it's opened (`03-data.md`); a failed upgrade goes back by itself. How I get the new file (from the desktop's folder or a private release) and what I tap.
- **B3.3 Must: Shows in one place whether everything is running.** Log and status, part 1: each line, what's good, what's late, the exact words, and what a tap does. `status` ids used by all areas, as one list.
- **B3.4 Must: Brings in my list of projects, and the radars' interests, profile and open opportunities, from two files.** (P1-09, I5-06, O2-03) One screen "Bring things in" that takes any file and knows what it is. The two shapes, exactly as below, documented so that another AI can make the files from Notion, with every field explained and a full made-up example of each. Unknown fields are skipped, a bad line is listed and the rest comes in, twice adds nothing.

```json
{"format": "one-projects", "version": 1, "projects": [
  {"key": "notion:abc", "title": "Photo book", "purpose": "…", "names": ["…"], "field": "design", "repo": "https://github.com/…", "createdOn": "2026-03-01", "lastWorkedOn": "2026-11-02",
   "leftOff": "…", "nextStep": "…", "decisions": [{"choice": "…", "rejected": ["…"], "reason": "…", "on": "2026-08-01", "leansOn": ["…"]}]}]}
```
Projects arrive asleep, without tasks. `leftOff` becomes a note (origin `FILE`) dated `lastWorkedOn`.

```json
{"format": "one-interests", "version": 1,
 "topics": [{"key": "…", "sentence": "…", "title": "…", "area": "Finance", "lookFor": ["…"], "queries": [{"text": "…", "place": "NEWS", "language": "en"}], "must": [], "may": [], "not": [], "everyDays": 2}],
 "sources": [{"address": "…", "kind": "FEED", "title": "…", "trust": 4, "topic": "key"}],
 "profile": [{"key": "education", "label": "Education", "value": "…", "words": ["…"]}],
 "opportunities": [{"key": "…", "title": "…", "url": "…", "kind": "FUNDING", "deadline": "2027-02-01", "state": "INTERESTED", "note": "…"}]}
```
Topics arrive as `PLANNED` with **Follow all of these**.

You make the shell and routes (PK-AP1) and the remaining parts (PK-AP2). Packages for Today, Log and status, settings rows, first start, the report, updating, the two files.
