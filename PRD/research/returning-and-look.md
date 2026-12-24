# Coming back to a project, and look and feel

Researched 22 Dec 2026. Deciding rule used: take what 2+ sources do well; where they disagree, the way that asks less of the person wins. `UNVERIFIED` = not confirmed in this session.

---

## A1. What the six projects really do

| Project | Return handling | How stale data shows | Asks of the person | Why people stop / author's words |
|---|---|---|---|---|
| danielmiessler/LifeOS | Session-start hook loads "active work" from the **last 48 h only**; older work is not summarised there | `last_updated` kept apart from `last_reviewed`; only a human review resets the clock; A–F grade from age ÷ threshold; work digest older than 26 h is flagged stale | Interview and check-ins to review files | No stated reason found. Issue #224 "Fresh setup and nothing works"; #2725 docs no longer match code |
| seandavi/lifeos-template | None special; `now.md` must answer "could you open this after two weeks away and know what to do on day one?" | "If it hasn't been touched in 10 days, it's lying." Audit: `now.md` warn 10 d / flag 14 d, `goals.md` 30/60 d, project silent 14+ d = drift | `/morning`, `/end-of-day`, Friday review ending in **one forced decision**, monthly audit, quarterly rewrite | Author: similar templates "rot within 2-3 months" without a feedback layer |
| jdpolasky/ai-chief-of-staff (+ chief-of-staff-2) | `/start` reads the gap: today = continue; 1–2 d = mention in passing; **3+ d = shorter briefing, lead with what is still in place, one easy entry point, "No guilt about the gap"** | Date of last session in a file header | `/wrap` at end of every session (recap + open threads) | Author on v2: private build reached ~5,000 files, jobs "broke quietly", too much time maintaining it. v1 is now unmaintained |
| gnekt/My-Brain-Is-Full-Crew | None found in README, deadline-radar, weekly-agenda (other agent files not read) | deadline-radar lists **Overdue**, 48 h, 7 d, distant | Chat only; agents file and link | Author: other Obsidian setups "felt like a second job" (folders, tags by hand) |
| khoj-ai/khoj | None found in README, automations doc, prompts | Not found | Set up automations; results arrive by email; a second model decides whether to notify (yes/no + reason) | README: now in maintenance mode. No stop-reason issues found |
| super-productivity | Missed recurring dates can be skipped ("Don't let overdue instances pile up"); idle dialog on return asks what the idle time was | Section label "From previous days"; "Past deadline!" for real deadlines | Classify idle time; move old tasks to Today | #4405 "Make 'Overdue' optional" (10 reactions, 15 comments, open); #4660: overdue section broke the user's ordering and added daily clicks |

Take from these: scale the summary with the gap (chief-of-staff, intent P2); "reviewed/checked" date separate from "edited" (LifeOS); no rituals required (gnekt, chief-of-staff-2 cut its own machinery); never turn old scheduled items into overdue (super-productivity). Reject: forced decisions, weekly reviews, grades, mandatory wrap-up (all ask more).

## A2. Research on resuming: what helps in practice

| Finding | Source | Use in app |
|---|---|---|
| Only 10% of 10,000 programming sessions started editing within 1 min; about 30% took over 30 min | Parnin & Rugaber (85–86 programmers) | Returning is slow by default; the summary must give a place to start |
| Jumping from the last edit worked well (35% resumed under 1 min) but applied in only 17% of sessions | same | "Where you left off" is needed but not enough; also show next step |
| Cues built from your own activity gave about 2× the success rate of notes alone; people preferred the **chronological** one with real snippets | Parnin & DeLine, CHI 2010 (MSR page) | Quote the person's own words with dates; time order; no abstract summary first |
| A short "ready-to-resume" note (about 1 min: where to resume, what is left) reduced attention residue. It did **not** measure later resumption | Leroy & Glomb, Organization Science 2018 | Optional one-line "Next time, start with…" when a timer stops. Never required, never blocks |
| Writing a specific plan for an unfinished goal removed its intrusive effects | Masicampo & Baumeister, JPSP 2011 | Same line helps the person let go; "Put to sleep" is a safe act |
| People prepare by noting goals for later (forward) and rehearsing where they are (backward) | Trafton et al., IJHCS 2003 (search summary only; PDF not read) | Show both: state and next action |
| Lapsed trackers with less data preferred aggregated views, those with long history preferred timelines; positive framing judged more appropriate and less judgmental than negative; encouragement to return pleased the guilty and felt presumptuous to others | Epstein et al., UbiComp 2016 (141 lapsed Fitbit users) | Summary depends on how much data exists; neutral facts; no "welcome back, keep going" |

## A3. Recommended return summary

### Definitions (plain rules)
- `lastWork` = latest of: note added or edited by the person, task created or done, decision saved, timer session ended. **Not** counted: opening the project, background findings, auto-filing, sync.
- `gap` = days between `lastWork` and now.
- Tier: `gap < 3` → no summary (normal project screen). `3–13` → **SHORT**. `14–59` → **MEDIUM**. `≥ 60` → **LONG**.
- The summary stays until the person makes a work event or taps "Start". Opening alone never resets it.
- Asks nothing. No question, dialog or required field on return.
- Dates: ≤13 days "3 days ago"; older "12 Jul"; other year "12 Jul 2025".

### What each tier shows, in order

| # | Line | SHORT (3 d) | MEDIUM (3 w) | LONG (5 mo) | Max characters |
|---|---|---|---|---|---|
| 0 | Caption: last here | yes | yes | yes | 40 |
| 1 | Where you left off | no | yes | yes | 90 (2 lines) |
| 2 | Next step | **yes** | yes | yes | 80 |
| 3 | What it is for | no | no | yes | 90 |
| 4 | Changed outside | only if it hits the next step | if any | if any, else "checked" line | 90 |
| 5 | Decided | no | no | up to 2 | 110 each |
| 6 | Coming up (real deadline) | if ≤7 d | if ≤14 d | if ≤30 d | 70 |
| 7 | Still open | no | yes | yes | 40 |
| — | Folded: "History", "All decisions", "Notes", "Time spent" | yes | yes | yes | — |

Line 4 moves above line 2 when it makes the next step wrong (same tool or source). Longer than the limit: cut at a word boundary, add "…", tap opens the full item.

### Fill rules

| Line | Rule | Template |
|---|---|---|
| 0 | from `lastWork` | `Last here 3 days ago` / `Last here 12 Jul, 5 months ago` |
| 1 | Newest work day; within that day pick: decision > task done > person's own note > shared link > task added > timer only. Quote its first sentence | `You decided: "…"` / `You finished: "…"` / `You wrote: "…"` / `You saved: <title>` / `You worked on it for 1 h 20 m` |
| 2 | See next-step ladder | |
| 3 | `project.purpose` if set; else first sentence (≥ 4 words) of the earliest note written by the person; else omit | `For: …` |
| 4 | Findings with a change flag linked to a decision, tool or source of this project, dated after `lastWork`. Order: discontinued, link gone, price changed, new version, other. Show 1 + `2 more` | `Changed since: Acme API was discontinued (3 Oct, <source>)`. None but checked: `Nothing you rely on changed. Checked 20 Dec.` Not checked in 45 d: `Outside changes not checked since 3 Oct.` |
| 5 | 2 newest decisions; a decision hit by line 4 goes first and carries a "changed" mark | `Chose X over Y: reason (12 Aug)`; no rejected: `Chose X (12 Aug)`; no reason: add `No reason written.` |
| 6 | Nearest future deadline on an open task or linked opportunity. A passed one: `"<task>" was for 4 Aug. Keep or drop?` in the folded list only | `Closes 2 Jan: <name>` |
| 7 | counts only | `4 open tasks, 11 done` |

### Next-step ladder (first hit wins)

| Order | Source | Shown as |
|---|---|---|
| 1 | Written next step, not marked done, no later decision or done task that contains it | `Next: <text>`; if older than 30 d add `written 12 Jul` |
| 2 | Open task with a future deadline ≤ 30 d (nearest) | `Maybe next: <task>` + tag `Guess, from your tasks` |
| 3 | Open task most recently created or touched | same tag |
| 4 | First unticked checkbox in the newest note | tag `Guess, from your note of 12 Jul` |
| 5 | Newest note line starting (ignore case) with `next`, `todo`, `to do`, `need to`, `try`, `check`, `ask` | tag as 4 |
| 6 | A line-4 change hits a decision | `Maybe next: recheck your choice of X` + tag `Guess, from an outside change` |
| 7 | Nothing | `No next step written.` + button `Read your last note` |

Wording a guess: start with "Maybe next:", show the tag with its source, offer two taps: `Yes, that's it` (saves as written step) and `Not this` (next rung). Ignoring it is fine. Never phrase a guess as an order. Never infer progress ("you were nearly done").

AI polish (optional): may rephrase lines 1, 3, 5 only; receives the rule output; must keep names, numbers and dates unchanged; on failure, timeout or a number not present in the input, show the rule text. AI text for line 2 keeps the Guess tag.

### Examples

```
3 days
  Last here 3 days ago
  Next: email the printer about paper weight

3 weeks
  Last here 1 Dec, 3 weeks ago
  You finished: "Compare two hosting plans"
  Maybe next: Set up the test site      [Guess, from your tasks]
  4 open tasks, 11 done

5 months
  Last here 24 Jul, 5 months ago
  You wrote: "Parser works on 8 of 10 files; scanned ones fail"
  Next: try a second OCR library · written 24 Jul
  For: turning old bank PDFs into one clean sheet
  Changed since: the OCR library you chose stopped updates (3 Oct, GitHub)
  Chose Library A over B: ran offline (2 Jun)
  3 open tasks, 9 done
```

### When almost nothing is known
(Fewer than 2 work events, or only a title.)
```
Last here 24 Jul, 5 months ago
All I have: the name and one link saved 24 Jul.
No next step or decisions written.
[Open the link]   [Add a line]
```
Only true items are named. No invented purpose. An imported, never-worked project: `Added from your list on 2 Jan. Nothing else yet.`

Buttons (all tiers): `Start` (starts timer on the shown step), `Show everything`, `Put to sleep`.

## A4. Why people stop, and the counter-measure

| Cause | Evidence | Build in |
|---|---|---|
| Entry and upkeep cost ("got behind… couldn't find the time to start back up") | Epstein CHI 2016 (193 people) | One-step capture, auto-filing, no required fields, nothing to review to stay usable |
| Backlog on return | super-productivity #4405, #4660 | Nothing piles up: missed recurring items are replaced, digest catch-up is one short page, unread collapses to a line per topic |
| Guilt and self-blame | Epstein (both papers) | No streaks, overdue, missed-day counts or red for age; gap stated once, neutrally |
| Being judged by the data ("felt guilty every time I tracked…") | Epstein CHI 2016 | Time spent is folded, never scored |
| System becomes its own project | chief-of-staff-2 ("Keep the system boring"; 5,000 files) | Few settings, no user-built schemas, no plugins |
| Rituals lapse, then content goes stale | lifeos-template; chief-of-staff `/wrap` | Everything derived from normal use; optional line only |
| Silent failure of background jobs ("Nothing scheduled dies quietly") | chief-of-staff-2 laws | Show "Last checked 06:10 today"; one plain notice after 48 h without a run |
| Data not trusted | Epstein CHI 2016 (data quality) | Every outside fact has source + date; guesses tagged; unknown said |
| Organising burden | gnekt README | No folders or tags required |
| Setup fails | LifeOS #224 | Works on first open without keys (rules only) |
| Value fades / no effect seen | Epstein "no major effect" | Digest has something useful on day 1; offer to sleep projects and quiet topics |

---

## B1. Three apps to borrow from

### Things 3 (Cultured Code features page; MacStories review)
| Area | Borrow |
|---|---|
| Card anatomy | A tapped row opens **in place** into "a clear white piece of paper"; rest of list fades back |
| Folded depth | Optional fields (tags, checklist, dates, deadline) "tucked away in the corner until you need them"; notes and checklist shown in full on the open card |
| Spacing | Dominated by white space; bold titles; colour used sparingly |
| Structure | Headings inside long lists instead of nested screens |
| Navigation | One add button, bottom; pull down anywhere to search |
| Numbers | None published |

### NetNewsWire (source code in Ranchero-Software/NetNewsWire; Brent Simmons, 2018)
| Area | Borrow (numbers from code) |
|---|---|
| Reading text | body line-height **1.6**; line length **36 em ≈ 75 characters** max; article title **1.5×** body |
| Row | padding top 12, left 8, bottom 12, right 20 (iOS points); title = headline style, source and date = footnote style |
| Scanning | Title strongest, preview lighter; date and source small; fixed cell height; ellipsis when cut |
| Separation | Spacing instead of grid lines ("publication-like") |
| Dark | Separate values for light and dark via system setting |

### Readwise Reader (official appearance docs)
| Area | Borrow |
|---|---|
| Type | Default font size **20 px**, range 14–80; line spacing default **1.4** |
| Fonts | Serif and sans choices including Atkinson Hyperlegible |
| Themes | Light / Auto / Dark switch next to the text settings |
| Controls | All text settings behind one "Aa"/Appearance entry |

Empty states: none of the three sources documents them (`UNVERIFIED`). Rule for this app: one plain sentence saying what is true + at most one button; no illustration. E.g. `Nothing new since this morning.`

Resulting choices: cards expand in place (no new screen for reading a card); separation by spacing, not borders; 2 type weights; reading size default 18 sp, line height 1.55; a text-size setting with 4 steps.

## B2. Android and Material 3 values

| Item | Value | Source |
|---|---|---|
| Touch target | ≥ **48 × 48 dp**, even if larger than the icon | developer.android.com accessibility |
| Text contrast | ≥ **4.5:1**; large text and non-text ≥ **3:1** | same |
| Smallest text | never body below 12 sp | design/ui/mobile accessibility |
| M3 type (size/line, sp) | bodySmall 12/16, bodyMedium 14/20, **bodyLarge 16/24**, titleMedium 16/24, titleLarge 22/28, headlineSmall 24/32, labelLarge 14/20, labelMedium 12/16 | androidx `TypeScaleTokens.kt` |
| Long reading | M3 gives bodyLarge 16/24 (1.5×). This app: 18/28 (design choice) | |
| Corners (dp) | 4, 8, 12, 16, 20, 28, 32, 48, full | `ShapeTokens.kt` |
| Navigation bar height | **64 dp** flexible, **80 dp** tall | `NavigationBarTokens.kt` |
| Durations (ms) | short 50–200, medium 250–400, long 450–600, extra long 700–1000 | `MotionTokens.kt` |
| Easing | emphasized (0.2,0,0,1); emphasized decelerate (0.05,0.7,0.1,1); emphasized accelerate (0.3,0,0.8,0.15); standard (0.2,0,0,1) | same |
| Edge-to-edge | Enforced for target SDK 35+ on Android 15+; on Android 16 the opt-out is disabled. Call `enableEdgeToEdge()`; pad with `WindowInsets.safeDrawing` / Scaffold padding | developer.android.com |
| Predictive back | Target 36 on Android 16: system animations on by default; `onBackPressed` not called. Use `BackHandler` / `PredictiveBackHandler` | behavior-changes-16 |
| One-handed | Hoober 2013, 1,333 people: one-handed 49%, cradled 36%, two hands 15%; bottom easiest, top hardest (secondary summaries, not an Android guideline) | A List Apart / Smashing |
| Bottom bar | App rule: bottom input box and bar **stay visible** (no hide-on-scroll); apply navigation-bar and IME insets; no primary action in the top corners | design choice |

## B3. Design tokens (Compose)

### Colour (ratios computed with a script, WCAG formula, sRGB)

| Token | Light | on bg / surface / surfaceAlt | Dark | on bg / surface / surfaceAlt |
|---|---|---|---|---|
| bg | `#FAF8F4` | — | `#141311` | — |
| surface (card) | `#FFFFFF` | — | `#1D1C19` | — |
| surfaceAlt (input, folded) | `#F1EEE7` | — | `#282622` | — |
| ink | `#1F1D1A` | 15.85 / 16.81 / 14.51 | `#E6E2DA` | 14.37 / 13.19 / 11.69 |
| inkMuted | `#5C5850` | 6.67 / 7.08 / 6.11 | `#ADA89E` | 7.84 / 7.20 / 6.38 |
| accent (**tap here**, only) | `#1F5FAD` | 6.00 / 6.37 / 5.49 | `#8AB8F0` | 9.01 / 8.27 / 7.33 |
| deadline (red) | `#B3261E` | 6.16 / 6.54 / 5.64 | `#FF9C91` | 9.21 / 8.45 / 7.49 |
| outline (non-text) | `#878278` | 3.60 / 3.82 / 3.30 | `#7D786F` | 4.23 / 3.89 / 3.44 |
| divider (decorative only) | `#E4E0D8` | — | `#34322D` | — |
| onAccent on accent | `#FFFFFF` | 6.37 | `#0B2545` | 7.47 |
| onDeadline on deadline | `#FFFFFF` | 6.54 | `#450A05` | 8.02 |

Rules:
- Accent only on tappable things. Accent is close in lightness to ink (2.64 light, 1.59 dark), so tappable text also gets an underline (inline links) or a button shape.
- `deadline` only when a real external deadline is ≤ **3 days** away and the item is open; with the words "Closes Friday", never colour alone. After it passes: no red.
- Material `error` colour is not used for app errors: map `error` to `ink` and show errors as plain text with an icon. Red is the separate `deadline` token only. `dynamicColor = false` (wallpaper colours would break the accent rule).

### Fonts (all OFL 1.1; SIL Open Font License, free to bundle; include the licence text in the app)

| Use | Font | Scripts (google/fonts METADATA.pb) |
|---|---|---|
| UI and labels | Noto Sans (variable) | latin, latin-ext, devanagari |
| Reading (notes, digest, summaries) | Noto Serif (variable) + Noto Serif Devanagari (variable) as fallback | Noto Serif: latin, latin-ext; Devanagari from the second file |
| Fallback option if size matters | Noto Sans only | |

₹ (U+20B9): inside the served ranges of Noto Sans (devanagari and latin-ext), Noto Serif (latin-ext) and Noto Serif Devanagari (devanagari), checked via Google Fonts CSS. Build test still required: `Paint.hasGlyph("₹")` for each bundled file. Do not subset away U+0900–097F or U+20B9. Mukta (OFL, latin + devanagari + ₹) is an alternative.

### Type (sp: size / line / weight)
| Token | Value | Family |
|---|---|---|
| display (project name) | 26/34/600 | Serif |
| title (card title) | 20/28/600 | Serif |
| reading | **18/28/400** | Serif |
| body | 16/24/400 | Sans |
| label (buttons) | 15/20/600 | Sans |
| caption (dates, sources, Guess tag) | 13/18/400 | Sans |

Text-size setting multiplies reading and title by 0.9, 1.0, 1.15, 1.3, on top of system font scale. Layouts must work at font scale 2.0. Reading column max width 600 dp. Devanagari: do not set fixed line-box heights that clip matras (use `LineHeightStyle` trim = None).

### Spacing, shape, size (dp)
| Token | dp |
|---|---|
| space | 4, 8, 12, 16, 24, 32, 48 |
| screen side margin | 20 |
| card padding | 16 (top/bottom 16) |
| gap between cards | 12; between sections 32 |
| corners | chip 8, card 16, sheet 28 (top), button full |
| min row height | 56; touch target 48 |
| card elevation | 0 (colour difference only) |

### Motion
| Use | ms / easing |
|---|---|
| press, toggle | 100 / standard |
| fade of content inside a card | 150 / standard |
| card open in place | 300 / emphasized (0.2,0,0,1) |
| card close | 250 / emphasized accelerate |
| sheet enter / exit | 350 decelerate / 200 accelerate |

If the system animator duration scale is 0, no motion. Nothing loops or bounces. System back closes the open card first, with predictive back progress.

## B4. Wording rules

| # | Rule | Before | After |
|---|---|---|---|
| 1 | Never "overdue" | Overdue by 12 days | Was for 10 Dec. Keep or drop? |
| 2 | No scolding or gap-shaming | You haven't opened this in 5 months! | Last here 24 Jul. |
| 3 | No exclamation marks | Note saved! | Saved to Garden project. |
| 4 | Say gaps out loud | (blank section) | No decisions written yet. |
| 5 | Mark guesses, with the source | Next: set up the site | Maybe next: set up the site · Guess, from your tasks |
| 6 | Date every outside fact | This tool is discontinued. | The maker stopped updates on 3 Oct (their site). |
| 7 | Plain words, no system terms | Sync failed: 401 unauthorized | Your PC copy stopped. GitHub needs a new key. |
| 8 | Say what was done, where it went | Success | Filed under Parser project. Undo |
| 9 | Say what is safe after a failure | Something went wrong | Couldn't read that page. The link is saved. |
| 10 | No urgency unless a real date | Don't miss out! Act now | Closes 2 Jan. |
| 11 | No praise, streaks or cheerleading | Amazing, 5-day streak! | 3 tasks done this week. |
| 12 | Counts that don't pile up | 147 unread | A short catch-up is ready. |
| 13 | Buttons are verbs that say the result | OK / Submit | Put to sleep / Keep it |
| 14 | Admit limits and money calmly, once | Budget exceeded!! | Money for this month is nearly used. Cards will be plainer until 1 Jan. |
| 15 | One idea per sentence, ≤ 15 words, "you" for the person, rare "I" for the app | The system was unable to ascertain whether any modifications had occurred. | I haven't checked for changes since 3 Oct. |

---

## Sources
- https://github.com/danielmiessler/LifeOS (`LifeOS/install/LIFEOS/DOCUMENTATION/Freshness/FreshnessSystem.md`, `hooks/LoadContext.hook.ts`; issues #224, #2725)
- https://github.com/seandavi/lifeos-template (README, CLAUDE.md, now.md, weekly-review and audit skills)
- https://github.com/jdpolasky/ai-chief-of-staff (`.claude/skills/start`, `wrap`) and https://github.com/jdpolasky/chief-of-staff-2 (README, ARCHITECTURE.md, docs/laws.md)
- https://github.com/gnekt/My-Brain-Is-Full-Crew
- https://github.com/khoj-ai/khoj (README, `documentation/docs/features/automations.md`, `prompts.py`)
- https://github.com/super-productivity/super-productivity (issues 4405, 4660; `src/assets/i18n/en.json`; `docs/wiki/4.17-Idle-Time.md`)
- https://sites.cc.gatech.edu/reverse/repository/resumptionstrategies.pdf
- https://www.microsoft.com/en-us/research/publication/evaluating-cues-for-resuming-interrupted-programming-tasks/
- https://www.washington.edu/news/2018/01/16/task-interrupted-a-plan-for-returning-helps-you-move-on/
- https://pubmed.ncbi.nlm.nih.gov/21688924/
- https://interruptions.net/literature/Trafton-IJHCS03.pdf (summary only)
- https://homes.cs.washington.edu/~jfogarty/publications/ubicomp2016.pdf
- https://www.ebi.ac.uk/europepmc/webservices/rest/PMC5428074/fullTextXML
- https://culturedcode.com/things/features/ · https://www.macstories.net/reviews/things-3-beauty-and-delight-in-a-task-manager/
- https://github.com/Ranchero-Software/NetNewsWire · https://inessential.com/2018/10/09/the_design_of_netnewswires_timeline.html
- https://docs.readwise.io/reader/docs/faqs/appearance
- https://developer.android.com/guide/topics/ui/accessibility/apps · https://developer.android.com/design/ui/mobile/guides/foundations/accessibility · https://developer.android.com/develop/ui/views/layout/edge-to-edge · https://developer.android.com/about/versions/16/behavior-changes-16 · https://developer.android.com/develop/ui/compose/system/predictive-back
- https://github.com/androidx/androidx (`compose/material3/.../tokens/`)
- https://github.com/google/fonts (`ofl/*/METADATA.pb`) · https://fonts.googleapis.com/css2
- https://alistapart.com/ · https://smashingmagazine.com/2016/09/the-thumb-zone-designing-for-mobile-users (via search summary)

## Not settled
- Tier limits (3, 14, 60 days), red at ≤ 3 days, character limits and reading size 18 sp are design choices; try them on the real phone.
- Whether the optional "Next time, start with…" line gets used. No study shows it speeds resumption.
- How "outside change" is detected (belongs to the research-pipeline work); this file assumes findings carry a change flag, a type and a date.
- The data list has no project purpose field; recommend adding `purpose` (optional, never asked).
- khoj and gnekt: "no return handling" covers only the files read.
- Trafton 2003 and the Hoober figures were not read at source. Empty states of the three apps are unsourced.
- Bundled font size and glyph rendering of ₹ and Devanagari conjuncts need a device test.
