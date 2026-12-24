# FocusAnchor carry-over: exact behaviour for the Kotlin app

Source: `E:\GitHub\ADHD-tracker-try-one` (read-only, head `9a8cb46`). Keep import: `E:\Downloads\notion_obsidian_backup` (`keep_export.py`, `keep_common.py`, `vault_index.py`).
Tags used below: **CODE** = what the old code does. **NEW** = a proposed change, not in the old code. **UNVERIFIED** = not checked.

Unchanged source copies in `reference/focusanchor/` (no keys, tokens or personal data found):
`quickCaptureParser(.test).ts`, `scoring(.test).ts`, `usagePatterns(.test).ts`, `openRouterProviderRouter(.test).ts`, `dropboxCrypto.ts`, `focusSessionService.ts`, `schema.ts`, `vault.ts`, `alignmentEngine.ts` (habits, goal progress).
Not copied, because not small or self-contained: `studyService.ts` (2516 lines), `BoundedRandomizers.tsx` (UI mixed with logic). Their rules are written out in §3 and §4.

---

## 1. Backup file (`exportFullBackup`, `backup_version: 2`)

One pretty-printed UTF-8 JSON object. API keys, tokens and crypto keys are excluded (meta keys matching `api[_-]?key|token|secret|crypto_key|password|passphrase|proxy_key|auth_key`). Old importer requires `domains`, `projects`, `tasks` to be arrays.

### 1.1 Top-level keys

| Key | Type | New app |
|---|---|---|
| `backup_version` | int = 2 | Require 2. Reject others with a message |
| `exported_at` | ISO UTC string | Show "backup made on" |
| `version` | int (schema) | Ignore |
| `domains` | array | Import (areas) |
| `goals`, `projects`, `tasks`, `habits` | array (`habits` may be `[]`) | Import, §1.4 |
| `notes` | array (legacy project notes + breadcrumbs) | Import with dedupe, §1.4 |
| `vault_notes` | array | **Main note source**, §1.2 |
| `interests` | array | Import as topics, §1.5 |
| `developments` | array (research findings) | Import as past findings (also seeds dedupe), §1.5 |
| `activity_log` | array, last 120 days; may be absent | Import: study timing, §3 |
| `alerts`, `events` | array | Only `source=="study"` alerts and their events (history) |
| `meta` | object | Read `focus_anchor_study_state_v1` (subjects, schedules), `vault_tag_registry`, `vault_approved_tags` |
| `tag_registry` | string[] | Import as allowed tags |
| `attachments` | `[{name, mime_type?, data(base64), size_bytes?, created_at}]` | Import any present. **Keep photos are not here** |
| `link_previews` | `[{url,status?,title?,description?,excerpt?,site?,author?,final_url?,fetched_at}]` | Title and text go into the `page` row of that link: a dead link keeps them |
| `ai_usage` | `[{id,at,feature,model,input_tokens,output_tokens,cost_usd,estimated}]` | Ignore (or show past spend) |
| `healthThresholds`, `featureFlags`, `aiSettings`, `kudosProfile`, `aiActivityLog`, `notion_ledger` | | Ignore |
| `chat_threads` | | My own messages become notes |

### 1.2 `vault_notes[]` record

| Field | Type | Meaning |
|---|---|---|
| `uid` | string, never empty | Permanent id. `keep-<createdTimestampUsec>` (Keep; `keep-file-<12 hex>` if no timestamp), `app-<uuid v4>` (made in app), `vault-<12 digit id>`, `path-<16 hex>`, also prefixes `notion-`, `gtasks-` |
| `origin` | `app` `keep` `vault` (also `notion`, `gtasks`) | Where the note came from |
| `path` | string, `""` for unsynced app notes | Path in the Obsidian vault, e.g. `Google Keep/<first label or Unlabelled>/<title>.md`, `Google Keep/_Archived/…`, `Google Keep/_Trashed/…` |
| `text` | string | **The whole Markdown file**: YAML frontmatter between `---` lines, then body. LF, one trailing newline. Source of truth |
| `fm` | object | Parsed copy of the frontmatter. Re-parse `text` instead of trusting it |
| `deleted` | bool | Soft-delete flag. The old app hard-deletes, so normally `false`. Skip if `true` |
| `updated_at` | ISO UTC | When the app last wrote the record (not the note's edit date; use `fm.updated`) |
| `sha`, `base_sha`, `last_sent_sha`, `dirty` | sync bookkeeping (`base_sha` null possible) | Ignore |

### 1.3 Frontmatter keys (every one may be absent)

| Key | Values |
|---|---|
| `id` | string of 12 digits `YYYYMMDDHHmm` (IST created time, bumped a minute if taken) |
| `uid`, `origin` | app notes only. **Keep notes have neither in `text`**; use the record fields |
| `title` | string |
| `aliases` | list (Keep: full title when the file name was cut) |
| `type` | `idea` `quote` `reference` `source` `moc` `log` |
| `status` | `🌱 Seedling` `🌿 Growing` `🌳 Evergreen` `📦 Archived` |
| `tags` | list of `topic/…`, `area/…`, `source/…` (§7). Keep notes always have `source/google-keep`; Tasks lists `source/google-tasks` |
| `summary` | string |
| `destination` | Notion destination label: drop |
| `actionable` | `true` or absent |
| `triage`, `triage_reason` | `keep` `review` `drop`; string. Drop as an inbox concept |
| `source_url` | first URL in the note |
| `created`, `updated` | `YYYY-MM-DDTHH:MM:SS`, local (IST), **no zone**. Written unquoted: a YAML 1.1 parser turns them into dates, so read them as strings |
| `project_id`, `domain_id`, `task_id`, `project` | links to §1.4 ids |
| `legacy_note_id` | this note was copied from `notes[].id` |
| `notion_url`, `notion_page_id`, `add_to_notion` | drop |
| `sample` | `true` = demo data: skip |

Keep-only keys (written only when set):

| Key | Meaning |
|---|---|
| `keep_id` | same as `uid` |
| `keep_labels` | list of label names |
| `keep_color` | Keep colour name, e.g. `RED`, `TEAL`; absent = default |
| `keep_pinned`, `keep_archived`, `keep_trashed`, `keep_shared`, `keep_rich_text` | `true` or absent. Trashed notes **are imported by default**. Archived and trashed both get status `📦 Archived`. Rich text = formatting was lost |
| `keep_file` | source JSON file name in Takeout |
| `title_source` | `keep` `ai` `derived` |

Keep body, blocks separated by one blank line, in this order:
1. Note text verbatim.
2. Checklist: `- [ ] item` / `- [x] item`.
3. Images: `![[_attachments/keep/<file name>]]`, one per line. A missing file appears as `> [!warning] Attachment missing from the Takeout: <name>`.
4. `## Links` then `- [title](url) — description`.

A `#` that starts a word is stored as `\#`; show it as `#`; escape again on write.
Images of app notes: `![[_attachments/app/<name>]]`.

**Photo matching:** `<file name>` = base name of `attachments[].filePath` in the Keep JSON, and the file sits in the Takeout `Keep/` folder. Match by exact base name (case-insensitive fallback). List unmatched names to the user. NEW, UNVERIFIED: some Takeouts reportedly differ only in extension (`.jpeg` vs `.jpg`); try same stem as a second fallback.

Invented example:
```json
{ "uid": "keep-1699999999000000", "origin": "keep",
  "path": "Google Keep/Recipes/Weekend soup.md",
  "text": "---\nid: \"202311150343\"\ntitle: \"Weekend soup\"\ntype: \"idea\"\nstatus: \"🌱 Seedling\"\ntags:\n  - \"source/google-keep\"\n  - \"area/life\"\ncreated: 2023-11-15T03:43:19\nupdated: 2023-11-16T10:00:00\nkeep_labels:\n  - \"Recipes\"\nkeep_color: \"TEAL\"\nkeep_pinned: true\nkeep_id: \"keep-1699999999000000\"\nkeep_file: \"Weekend soup.json\"\ntitle_source: \"keep\"\n---\nTry this on Sunday.\n\n- [x] buy lentils\n- [ ] buy lemons\n\n![[_attachments/keep/1699999999.abc.jpg]]\n",
  "sha": "0000000000000000000000000000000000000000", "base_sha": null,
  "dirty": false, "deleted": false, "updated_at": "2023-11-16T04:30:00.000Z",
  "fm": { "title": "Weekend soup", "tags": ["source/google-keep","area/life"] } }
```

### 1.4 Records → new app

`sample: true` on any record → skip. Unknown fields → ignore. `notion_*` → drop everywhere.

| Old | Fields (⚠ = may be null or missing) | New |
|---|---|---|
| `domains[]` | `id, name, domain_type: area\|resource, status: active\|archived, description, color` | area of goals/projects/habits |
| `projects[]` | `id, title, domain_id, goal_id⚠, status: planned\|doing\|ongoing\|on_hold\|backburner\|done\|archived, target_date⚠ (YYYY-MM-DD), last_activity_at (ISO)` | project; keep status and dates |
| `goals[]` | `id, title, domain_id, status: dream\|active\|achieved\|archived, target_date⚠, milestones[{id,title,done}], last_touched_at⚠` | goal + milestones, §5 |
| `tasks[]` | `id, title, notes_md (may be ""), state: inbox\|later\|now\|waiting\|backburner\|done\|archived, priority: none\|low\|med\|high, energy⚠: low\|med\|high, do_date⚠, due_date⚠, start_date⚠, duration_mins⚠, project_id⚠, domain_id⚠, parent_task_id⚠ (max 1 level), blocked_by_id⚠, is_started, delay_count, recurrence_rule: none\|daily\|weekly\|monthly, created_at, age_reset_at, last_touched_at, user_locked_fields[], note_uid⚠, note_line_text⚠, completed_at⚠, inbox_snooze_until⚠` | task. `inbox` → NEW: `later` (no inbox triage). Keep `note_uid` link |
| `habits[]` | `id, title, domain_id, target_reps, window_days, pause_ranges[{from,until}], logs[YYYY-MM-DD], ema_alpha` | habit, §2. No goal/project link exists; NEW optional `goalId`/`projectId` |
| `notes[]` | `id, title, body_md, note_type: note\|breadcrumb, project_id⚠, domain_id⚠, task_id⚠, created_at, updated_at` | `breadcrumb` → project breadcrumb (§6). `note` → import **only if** no vault note has `fm.legacy_note_id == id` (else duplicate) |
| `activity_log[]` | `at (ISO), kind, task_id⚠, project_id⚠, subject⚠, minutes⚠ (int ≥0)`; kind = `task_done, focus_finished, focus_abandoned, study_opened, study_answered, study_skipped, suggestion_accepted, suggestion_dismissed` | activity history |

`completed_at` can be missing on tasks finished long ago. Links may point at deleted ids: treat as null.

### 1.5 Interests and developments

- `interests[]`: `id, name, description, instructions, search_terms[], sources[], depth: headline|brief|deep, frequency_days, recency_days, priority: low|med|high|number, item_target, tags[], group, active, last_scanned_at⚠, created_at⚠, updated_at⚠`
- `developments[]`: `id, interest_id, title, summary, category, source_urls[], found_at, published_at⚠ (free string from the AI), importance: low|med|high|number`

---

## 2. Habits (`alignmentEngine.ts` `evaluateHabit`)

Defaults: `target_reps=4, window_days=7, ema_alpha=0.15`. Form limits: window 1–30, target 1–window. A log is a local date; tapping toggles it (stored sorted, no duplicates). A pause range is inclusive, needs `from <= until`, default form value today … today+2.

```
paused(d)  = any range: from <= d <= until            // ISO string compare
alpha      = 0<ema_alpha<=1 ? ema_alpha : 0.15
W          = max(1, window_days);  R = clamp(target_reps, 1, W)

window = [today-(W-1) .. today]
done       = count d in window where d in logs        // done counts even on a paused day
pausedDays = count d in window where d not in logs and paused(d)
active     = W - pausedDays
effTarget  = active==0 ? 0 : max(1, round(R*active/W))          // round half up
donePrior  = done, excluding today

conforming  = paused(today) or effTarget==0 or done >= effTarget
neededToday = !paused(today) and today∉logs and effTarget>0 and donePrior < effTarget

ema = (R/W)*0.5                                        // start value
for d in [today-34 .. today]:
    if paused(d) and d∉logs: continue                  // no decay
    ema = alpha*(d in logs ? 1 : 0) + (1-alpha)*ema
strength% = clamp(round(min(1, ema/(R/W))*100), 0, 100)
```

Shown:
- Management card status, first match: `Planned Break Today` · `On track (done/effTarget)` · `Due today (done/effTarget)`. Under it: `<area> · Goal: R per Wd`. Button `Done today` / `Done today ✓`. Strength = a bar with no number or label. A 21-day strip (today-20..today): cell = done, else paused, else idle; today outlined.
- Today screen strip: title + `Done` button, only when not paused, `effTarget>0`, and (`neededToday` or (done today and `done-1 < effTarget`)). Hidden if empty.
- Empty state: `No habits yet. Add one above to track steady progress.` Intro: `Flexible habits that stay steady across missed days and planned breaks.`

### Worked examples (run on the real code, today = 2026-12-22, alpha 0.15)

| # | R/W | logs | pauses | done/eff | needed | status | strength |
|---|---|---|---|---|---|---|---|
| 1 new | 4/7 | none | – | 0/4 | yes | Due today (0/4) | 0 |
| 2 met | 4/7 | 12-16, 18, 20, 22 | – | 4/4 | no | On track (4/4) | 69 |
| 3 one short | 4/7 | 12-17, 19, 21 | – | 3/4 | yes | Due today (3/4) | 50 |
| 3b after tapping today | 4/7 | …+12-22 | – | 4/4 | no | On track (4/4) | 76 |
| 4 break | 4/7 | 12-16, 17 | 12-18→12-21 | 2/2 (active 3, round 1.71) | no | On track (2/2) | 42 |
| 5 break includes today | 4/7 | 12-16 | 12-20→12-24 | 1/2 | no | Planned Break Today | 16 |
| 6 daily, yesterday missed | 7/7 | 11-18→12-20, and 12-22 | – | 6/7 | no | **Due today (6/7)** though done today | 87 |

Extra checks: daily 11-18→12-22 = 100. Daily 11-18→12-21, today not yet = 6/7, needed, 85. Whole window paused (12-16→12-22), logs 12-01, 12-02 = 0/0, Planned Break Today, 6.

**NEW for the calm app:** in example 6 show `Done today` rather than `Due today`. A new habit shows 0 strength and counts days before it existed as misses; NEW: start the loop at `max(today-34, createdDate)`.

---

## 3. Study prompts (`studyService.ts`, `usagePatterns.ts`)

### 3.1 State (`meta.focus_anchor_study_state_v1`)
```
{version:1, approved, paused, paused_at, resumed_at, pause_prompt_dismissed_after_date, default_domain_id,
 subject_meta{id:{id,projectTitle,shortLabel,description}},
 subjects{id:{subject,project_id,project_title,approved_at,current_topic_task_id,last_prompt_date,
              days_per_week_offset,days_per_week_offset_until}},
 concept_schedules{key:{concept_key,concept_title,subject,topic_task_id,topic_title,last_tested_at,
              next_due_date,interval_days,wrong_count,correct_streak,last_wrong_summary,last_wrong_alert_id}},
 draft_topics{id:[{id,title,notes,included}]}}
```
- Subject id = title lowercased, non-alphanumerics → `_`, max 48; duplicates get `_2`.
- Topics: typed, or proposed by AI (below), then **approved by the user**. Approval makes one project per subject (status `doing`) and one top-level task per included topic: state `later`, energy `med`, 25 min, priority `med` for the first and `low` for the rest, notes `Study topic #n (Subject)`.
- Current topic = saved `current_topic_task_id` if open; else first open topic that is started or `now`; else first open; if all done, the last one.

Syllabus prompt (temperature 0.25, max 900 tokens; keep title ≤90, notes ≤240 chars):
```
You are designing a crisp, ordered study syllabus for "<projectTitle>".
Return ONLY valid JSON of the form: {"topics": [{"title": "...", "notes": "..."}]}
Provide 8 to 12 self-contained top-level topics in logical learning order.
Each title must be concise (under 65 chars). Each notes string should list 3-5 core sub-concepts in one sentence.
```
User: `Subject: <title>\nReturn the standard ordered topics JSON for daily study.` or `Subject: <title>\nUser goal/focus: <goal>\nReturn the ordered topics JSON.`

### 3.2 Day and time (`usagePatterns.ts`, no AI)
Per subject, from the activity log. Study activity = `study_opened, study_answered, focus_finished, focus_abandoned` (subject from the event, or from its topic task id).
```
activeDays   = distinct local days with activity, age 0..20
daysPerWeek  = w=[0.5,0.3,0.2]; n[i]=active days with floor(age/7)==i
               k=min(3, floor(oldestActiveAge/7)+1)
               round1( Σ n[i]*w[i] / Σ w[0..k-1] );  null if no active days
usualWeekdays= weekdays with count>0, sort by count desc then Sun=0 first, take round(daysPerWeek)
timeOfDay    = needs >=5 events (ALL events, not only 21 days): morning 05–11, afternoon 12–16,
               evening 17–21, night else; most frequent, tie → earlier in that list
minutes      = round(median(minutes of focus_finished)) else null
skipRate     = skipped/(opened+skipped), last 14 days, null if 0   // computed, not used for scheduling
confidence   = events<5 none; events>=15 and activeDays>=5 ok; else low
reason       = none: "Not enough <Label> activity yet to spot a pattern."
               else: "For <Label>, you usually study in the <tod>, about <m> minutes, <round d> days a week."
                     (omit unknown parts)
```
### 3.3 Daily offer (local, no AI; at most one per subject per day)
```
if not approved or paused: nothing
if shouldPromptPause: create "Pause learning prompts?"; stop.   if an unresolved one exists: stop
if learningOff or confidence==none: eligible = never offered or today >= lastOffered+2
else: n = clamp(round(daysPerWeek + offset if offset_until>=today else daysPerWeek), 0, 7)
      eligible = n>=7 or today.weekday in usualWeekdays[0:n]
offer: title "<shortLabel> · Study now?", text = reason, minutes = typical ?: 25,
       due = today at morning 08:00 / afternoon 14:00 / evening 18:00 / night 21:00 / unknown: now
```
- **Accept:** log `suggestion_accepted`; topic → state `now`, started, `do_date` today, duration = minutes; then generate questions.
- **Not today:** log `study_skipped`.
- **Less often:** offset −1 for 14 days (stacks while unexpired).
- **Reset:** delete that subject's activity events.

### 3.4 `computeStudyAdaptation`
"Opened" = the alert has an event `opened`, `answered` or `acted`. History = study prompts and offers dated before today, and after `max(dismissed_after_date, date(resumed_at))`, newest first.
```
consecutiveUnopenedDays = leading days (with any prompt) where none opened   // over all subjects
shouldPromptPause = !paused and that >= 3 and no unresolved pause question
per subject: streak = leading unopened prompts;  length = 0→standard, 1→short, >=2→micro
dueMissed(subject) = schedules with wrong_count>0 and correct_streak==0 and next_due_date<=today,
                     earliest due, then most wrong
```
Pause message: `You haven't opened a learning prompt for N days in a row. Pause daily <A & B> prompts until you're ready?` Resume sets `paused=false, resumed_at=now, dismissed_after=today`. Dismiss ("keep going") sets `dismissed_after=yesterday`.

### 3.5 Making questions
Automatic generation skips a subject that already has a prompt today (or within `studyIntervalDays`, default 1). Topic = the due missed concept's topic, else current topic. Temperature 0.35, max tokens 480 (micro) / 760. Spending over the cap stops the loop.

System prompt (exact; `<…>` are filled):
```
You are FocusAnchor Daily Study Coach for <projectTitle>.
Generate ONE focused daily learning prompt from the current topic as strict JSON.
<LENGTH>
<REVIEW>
Return ONLY valid JSON with this exact shape:
{
  "concept_title": "Short concept name",
  "concept_summary": "Clear explanation matching brevity mode",
  "key_rule": "Optional 1-line formula or exam takeaway (or null)",
  "questions": [
    {
      "prompt": "Short concrete question",
      "choices": ["Option A", "Option B", "Option C"],
      "correct_index": 0,
      "answer": "Exact text of the correct option",
      "explanation": "1-sentence why this is right"
    }
  ]
}
Rules: correct_index MUST match the exact 0-based index in choices. Keep every choice concise (under 14 words). Never wrap in markdown.
```
LENGTH, one of:
- `BREVITY MODE = MICRO (previous prompts were unopened): Write an ultra-brief 1-2 sentence concept_summary (under 35 words) and EXACTLY 2 rapid-fire short questions (under 18 words each, 3 short choices each).`
- `BREVITY MODE = SHORT (last prompt was unopened): Write a crisp 2-3 sentence concept_summary (under 55 words) and EXACTLY 2 short questions (3 short choices each).`
- `BREVITY MODE = STANDARD: Write a clear 3-4 sentence concept_summary (under 90 words) and 2 or 3 short questions (3-4 short choices each).`

REVIEW, one of:
- `PRIORITY SPACED-REPETITION REVIEW: The user previously answered a question wrong on "<concept>". Bring this exact concept back now with fresh, crystal-clear explanation and new diagnostic questions. Earlier miss context: <last_wrong_summary>`
- `Pick ONE focused, high-yield concept inside the current topic "<topic>". Avoid repeating these recently mastered concepts: <up to 6 titles with correct_streak>0 and not yet due>.` (second sentence only if any)

User prompt lines: `Subject: <title>` · `Current topic: <topic>` · `Topic notes: <first 400 chars>` (if any) · `Date: YYYY-MM-DD`.

Validation: strip `<think>…</think>` and code fences, take outermost `{…}`. `concept_summary` required (≤700). `concept_title` ≤100, fallback missed concept/topic. `key_rule` ≤220 or null. Per question: non-empty prompt (≤260), 2–4 non-empty choices, answer ≤160, explanation ≤320 (default `Correct answer: <answer>.`); keep at most 3 (standard) or 2; **fewer than 2 valid → discard the prompt**.
**CODE bug:** bad `correct_index` silently becomes 0; a non-integer is rounded after the range check; dropping empty choices shifts the index. NEW: reject the question unless `correct_index` is an integer in range, choices are all non-empty, and `answer == choices[correct_index]`.

`concept_key` = the missed concept's key, else `<subject>:<title lowercased, non-alphanumerics → '-', max 64>`.

### 3.6 Answering (per question)
```
save event answered{correct, questionId, selectedIndex}; log study_answered
if wrong: next=today+1, interval=1, wrong_count+=1, streak=0, remember alert id and
          "Missed: \"<q>\" (Correct: <answer>)"
else if this same alert already had a wrong answer (and streak==0): keep the +1 day, only update last_tested_at
else: streak+=1; interval = 1→4, 2→7, 3→14, >=4→21 days; next=today+interval; clear miss text
```
A correct answer keeps `wrong_count`. A due concept with no miss is **not** re-asked by this code (only misses come back). Intent H3 asks for research on spacing; this ladder is the old baseline.

### Worked examples (examples 1, 2 and 3 run on the real code)
1. **Timing.** Today Tue 2026-12-22. Probability events: opened 12-08 19:00, 12-10 19:00, 12-15 20:00; focus 12-15 (20 min); answered 12-17 19:00; opened 12-19 09:00; focus 12-19 (31 min); skipped 12-20. → events 7, activeDays 5, daysPerWeek (2×0.5+2×0.3+1×0.2)=1.8, weekdays [Tue, Thu], evening, 26 min, skipRate 0.25, confidence low. Today is Tuesday → offer at 18:00: "For Probability, you usually study in the evening, about 26 minutes, 2 days a week."
2. **Too little data.** Only the first 3 events → confidence none, daysPerWeek 0.8, time null, reason "Not enough Probability activity yet to spot a pattern." → offered if not offered in the last 2 days, 25 min, due now.
3. **Adaptation.** Probability prompts 12-18 (opened), 12-19, 12-20, 12-21 (unopened); CFA prompt 12-21 unopened; missed "bayes" due 12-22. → unopened days 3 → pause question; Probability micro (streak 3), CFA short (streak 1); due miss = bayes.
4. **Schedule.** Concept answered correctly 12-22 (first time) → next 12-26. Correct 12-26 → 01-02. Wrong 01-02 → 01-03, wrong_count 1. On that same prompt a second question right → still 01-03. Correct on 01-03 (new prompt) → streak 1 → 01-07.

---

## 4. Pick for me (`BoundedRandomizers.tsx`, `scoring.ts`)

**CODE facts:** every random pick is **uniform, no weights**. No reason text is shown in any picker. **Time available is never used.** Energy acts only if the user is in the Energy view with a level selected (the list is filtered before the pool: `task.energy == level`).

### 4.1 Pool
```
hidden(t) = state in {waiting, backburner} or start_date > today
            or (state==later and (do_date==null or do_date > today))
pool = tasks where state∉{done,archived} and !hidden and !(due_date!=null and due_date-today <= 7 days)
order = score desc, then title           // Today: after domain filter, duplicate titles in one area collapsed
project screen: only that project's open top-level tasks, ordered by score
skipped ids leave the pool until the picker closes
```

### 4.2 Score (used for order; `computeTaskScore`)
urgency: due curve + 5 if do/start date ≤ today + 4 started + 8 if another open task is blocked by it + age `min(2, days/14*2)` from `age_reset_at` + 1.5 if 0<duration≤15 − 3 waiting − 5 blocked by an open task.
Due curve, x = days to due: x>14 `max(0.5, 2-(x-14)*0.05)`; 0..14 `2+10*((14-x)/14)^1.6`; −2..−1 `12`; −16..−3 linear 12→2; older `2`.
importance: high 6, med 3.9, low 1.8, none 0; +2 if project status `doing` or `ongoing`. score = urgency + importance (2 decimals).

### 4.3 Pickers
| Picker | Rule |
|---|---|
| Jar (default, key J) | uniform draw; a redraw excludes the last one if pool >1; header `1 of N` |
| Wheel | first 10 of pool; uniform winner; 2.8 s spin; `LANDED ON`; optional `Start Focus on land` |
| A/B | champion = pool[0], challengers in order; tap winner; `Round i of N-1`; end `YOUR PICK` |
| Cap 3 | first 3 of pool; `CAP 3 · K hidden`; `Top up` refills to 3; `Deal new 3` shuffles |

Each pick: `Start Focus` (task → `now`, started, close, open focus screen or task) and `Skip`. Shows title, `area · project · Nm`, notes. Empty: `Nothing left to pick from` — `Pick For Me leaves out waiting and backburner tasks, tasks you skipped this round, and deadlines within 7 days, so real deadlines stay in view.`

### 4.4 Reason wording (`formatTaskWhyReasons`, shown only in the task detail drawer), in this order
`Overdue by N day(s)` | `Due today` | `Due tomorrow` | `Due in N days` · `Scheduled for today` | `Scheduled from earlier` | `Ready to start` · `Already started` · `Unblocks another task` · `Quick win (15 min or less)` · `High/Medium/Low priority` · `Active project` · `Marked as waiting` · `Blocked by "X"` · `Waiting N day(s)` (age since `age_reset_at`; it means age, not the waiting state).

### Worked examples (scores and reasons run on the real code; today 2026-12-22; project P = doing)
| id | setup | in pool | score | reasons |
|---|---|---|---|---|
| t1 | now, high, 45m, P, age since 12-08 | yes | 10 | High priority, Active project, Waiting 14 days |
| t2 | now, low, 10m, do 12-22 | yes | 8.3 | Scheduled for today, Quick win (15 min or less), Low priority |
| t3 | due 12-27 | **no** (≤7 days) | 6.93 | Due in 5 days |
| t4 | waiting | no | −3 | Marked as waiting |
| t5 | later, no do date | no | 0 | – |
| t6 | later, do 12-20 | yes | 5 | Scheduled from earlier |
| t7 | med, due 01-05 (14 days) | yes | 5.9 | Due in 14 days, Medium priority |
| t8 | start 12-23 | no | 0 | – |

1. **Jar:** pool in order [t1, t2, t7, t6]; each has 1/4. After drawing t2, redraw chooses among t1, t7, t6 (1/3 each).
2. **Energy view = low:** tasks filtered to energy low → pool [t2, t6].
3. **Cap 3:** shows t1, t2, t7, "1 hidden". Skip t2 → t1, t7, t6, "0 hidden".
4. **A/B:** round 1 t1 vs t2 (pick t2); round 2 t2 vs t7 (pick t2); round 3 t2 vs t6 (pick t6) → `YOUR PICK` t6.

**NEW (intent H4: one thing, a reason, ask for another, honour stated time and energy):** pool as in 4.1; if minutes given, keep `duration_mins==null or <= minutes`; if energy given, keep `energy==null or <= stated`; take the highest score not yet skipped; reason = first two strings of 4.4, else `No deadline, ready whenever`; `Another` adds to skipped. Not in the old code; the PRD owner decides.

---

## 5. Goals and milestones

Fields: §1.4. New goal: status `active`, no date, no milestones. Milestone: title (trimmed, non-empty), `done` toggles. List shows only `active` and `dream`.
```
linked   = projects with goal_id==goal and status != archived
unit(p)  = 1 if p.status==done; else doneTasks/allTasks (non-archived; 0 if none)
total    = milestones + linked
progress = total>0 ? round(100*(doneMilestones + Σunit)/total) : (status==achieved ? 100 : 0)
```
Shown: title; `area · d/t milestones · n linked project(s) · Target YYYY-MM-DD`; percent + bar; milestone checklist (done = struck through); add-milestone field. Empty: `No active goals yet. Create one above to track milestone and project alignment.`
Example: 2 of 3 milestones done, one project with 1 of 4 tasks done → (2+0.25)/4 = 56%.
**Link:** `Project.goal_id` (one goal per project). No screen sets it (only the AI chat or sample data). NEW: a goal picker on the project. NEW (intent H1 "without scores"): show `2 of 3 milestones`, not a percent.

## 6. "Where you left off" and breadcrumbs

Project screen (`ProjectHomeBaseView`), top to bottom:
1. Back `Projects`, select toggle, status dropdown (Doing, Ongoing, Planned, On Hold, Backburner, Done, Archived).
2. Title; `area · target date (Tue 22 Dec)`.
3. **Where you left off** (only if ≥1 breadcrumb): one line = newest breadcrumb (body, else title; leading `HH:MM — ` removed, whitespace collapsed) + `Show N`/`Hide`. Expanded: all of that project's breadcrumbs, newest `created_at` first, full body, each deletable. Collapses when the project changes.
4. Tabs `Tasks (n)` | `Notes (n)`.
   - Tasks: add field (new task state `now`), `Pick for me`; open top-level tasks by score; row = check, title, one tag (due date, else `Nm`).
   - Notes: add form (title, type Note|Breadcrumb, body); vault notes with `fm.project_id` == project, newest `fm.created` first; title, date, body preview.

Breadcrumb = `notes[]` record `note_type:"breadcrumb"`. Body gets `HH:MM — ` unless it already starts with `HH:MM`. Title: `Breadcrumb · <task or project title>` (quick drawer, focus screen) or typed title / `Breadcrumb (HH:MM)` (project form). The global drawer defaults its target to the active task, else active project, else first started task, else first project; shows the last 4. A task link fills `project_id` from the task.
Project list row: title, `N task(s)`, next due = earliest open task `due_date`, else `target_date`; grouped by area.
`last_activity_at` is set to now on task add/update/delete and on `notes[]` add/delete (breadcrumbs included). Import it as "last touched".

Focus timer (`focusSessionService.ts`, copied): one session `{taskId, endsAt|pausedRemainingMs, durationMs}`, persisted; logs `focus_finished` / `focus_abandoned` with `round((duration-remaining)/60000)`.

---

## 7. Note tagging (`noteTaggingService.ts`)

Capture saves the note at once (status 🌱 Seedling, type `source` if the text is only a URL else `idea`, title = first non-empty line without leading `#`, ≤84 chars else 81 + `…`). Tagging runs after and **changes frontmatter only, never the body**.

Call: model `deepseek/deepseek-v4.1-flash-1017` (pinned), temperature 0.2, max 900 tokens, timeout 40 s, strict JSON schema `pkm_note_tagging_v1`, up to 3 link previews. 5 failed attempts → dropped from queue; offline or cap reached → stays queued, no attempt counted.

System prompt (exact):
```
You are the PKM metadata tagger for FocusAnchor + Obsidian Keep Vault.
Return ONLY a single strict JSON object with these exact keys:
title, summary, type, tags, new_tags, destination, actionable, triage, triage_reason, alerts.

CURRENT REFERENCE DATE: <YYYY-MM-DD> (<Weekday>, ISO <now ISO>).

RULES:
- NEVER rewrite or alter the note body; you produce metadata ONLY.
- title: crisp, specific human title. If a link preview provides the real video/article title, use or build on that real title.
- summary: 1-2 concise sentences summarizing the note and any readable link preview.
- type: one of idea | quote | reference | source | moc | log (use "source" for videos/articles/books/podcasts/links).
- tags: ONLY choose exact tags from the TAG REGISTRY below. Maximum 5 topic/ + area/ tags combined. You may also include matching source/ tags from the registry.
- new_tags: ONLY if a vital concept is missing from the registry, propose up to 3 new namespaced tags (topic/..., area/..., or source/...) in lowercase-hyphenated form.
- destination: MUST be the EXACT destination LABEL from ACTIVE DESTINATIONS below.
- actionable: true ONLY if the note contains a concrete task, reminder, or follow-up action the user needs to do; otherwise false.
- triage: "keep" (clear value), "review" (ambiguous/needs human check), or "drop" (empty/noise/duplicate/obsolete).
- triage_reason: brief 1-sentence justification for the triage and destination.
- alerts: array of basic alerts for deadlines, specific dates, or follow-ups mentioned in the note. Return [] if the note has NO date, deadline, or time-bound follow-up — never invent alerts for undated notes.
  Each alert object MUST have:
  - title: crisp short reminder title
  - due_at: strict ISO date ("YYYY-MM-DD") or ISO date-time ("YYYY-MM-DDTHH:mm:ssZ"), resolved relative to CURRENT REFERENCE DATE when the note says things like "tomorrow", "Friday", or "next week"
  - kind: "deadline" (hard due date), "date" (event/appointment/milestone date), or "follow_up" (check-in/follow-up date)
- If a link preview says "unreadable" (e.g. Instagram/Threads login wall), do NOT fail — tag and summarize from the note text and URL domain.

TAG REGISTRY (use ONLY these in `tags`):
<comma list>

ACTIVE DESTINATIONS (use exact label in `destination`):
- "<label>" — <hint>
```
User message: `{"current_date","current_weekday","note_text":<full body>,"labels":[…],"link_previews":[{url,title?,author?,site?,description?,excerpt?,unreadable?}]}`. **No body length cap** (NEW: cap it).

Reply schema (all required, no extra keys): `title, summary` string; `type` enum; `tags, new_tags` string[]; `destination` string; `actionable` bool; `triage` enum keep|review|drop; `triage_reason` string; `alerts[{title, due_at, kind: deadline|date|follow_up}]`.

**NEW:** drop `destination`, `triage`, `triage_reason` and the Notion wording from prompt and schema.

Validation: title ≤160 (fallback preview title, old title, `Captured Note`); summary ≤500; unknown type → `idea`; `triage_reason` ≤240; alerts ≤10, title ≤160, real calendar date, deduped. Tags: registry matches from `tags` and `new_tags` are accepted; unknown `topic/ area/ source/` ones become proposals (≤5 per note, 100 kept) that the user approves; then ≤5 `topic/`+`area/` (source/ unlimited).

Tag normalise (same in Keep import): `trim, lowercase, spaces→'-', remove [^a-z0-9/_-], collapse '//', strip leading/trailing '/'`.
Registry = union of the vault package list, Notion options and approved tags (NEW: backup `tag_registry` ∪ `vault_approved_tags`); if empty: `area/projects, area/learning, area/life, topic/notes`.
`topic/` = subject, `area/` = part of life, `source/` = where it came from (added by code for Keep: `source/google-keep` + link-domain tags).

---

## 8. Research scans (`intelligenceScanService.ts`)

Calls a model with a web-search tool (`openrouter:web_search` or DeepSeek's), JSON mode, temperature 0.2.

| Depth | Guidance in prompt | Item target | Max rounds | Max tokens |
|---|---|---|---|---|
| headline | one search, at most 1 development or none | 1 | 1 | 900 |
| brief | 2–3 searches, up to N (2..6) | clamp(item_target‖5, 3, 8) | 2 | 2200 |
| deep | round r, widen to institutions, papers, forums, filings; up to N (4..10) | max(8, item_target‖15) | 4 | 2200 |
| AI research (group or id special) | forced deep, 6 fixed angles (labs+papers; methods/quirks; use cases/tools; policy; niche sweep; gap fill), 5 fixed categories | max(20, item_target‖30) | 6 | 4000 |

**Main prompt** (standard scan, exact):
```
You are FocusAnchor Intelligence Scanner. You search the live web and return strictly valid JSON.
Today's date is <date>. Focus strictly on developments from the last <recency_days> days.
<depth guidance>
Never fabricate URLs, dates, or statistics. Every item MUST include at least one verified URL returned by web search when available.
Skip any item already listed in titles_already_found or previously covered.
Return ONLY a single valid JSON object with this exact shape:
{"queries_used": ["..."], "items": [{"title": "...", "summary": "...", "why_it_matters": "...", "category": "...", "source_urls": ["https://..."], "published_date": "YYYY-MM-DD", "importance": "high" | "med" | "low"}]}
```
plus, if set, `\n--- GLOBAL INTELLIGENCE INSTRUCTIONS ---\n<user text, first 5500 chars>`.
Depth guidance, exact:
- `Run ONE focused web search. Return AT MOST 1 concise, genuinely new, consequential development (or an empty items array if nothing noteworthy happened).`
- `Run 2–3 targeted web searches across primary sources. Return up to <n> concise, verified new developments with primary source URLs.`
- `This is deep research round <r>. Expand beyond prior queries to cover primary institutions, papers, forums, and regulatory filings. Return up to <n> distinct new developments not already listed.`

User JSON: `{interest, group, depth, round, recency_days (= recency_days‖frequency_days‖7), description, interest_instructions, search_terms, preferred_sources, queries_already_tried, titles_already_found (last 60), instruction: "Use fresh web search queries that do not repeat queries_already_tried. Respond with valid JSON."}`.
AI research prompt: same idea, fixed 7 days, the interest's instructions pasted as "follow exactly", 100 prior titles.

Item parsing: title ≥4 chars; summary falls back to why_it_matters/title; only `http(s)` URLs (**an item with no URL is still accepted**; NEW: reject it); importance default med.

**Stop** after a round when: headline; or target reached; or 0 new items; or round ≥2 and ≤1 new; or max rounds; or budget error.

**Dedupe** (against all stored findings, all topics):
```
normTitle: lowercase, NFKD, strip accents, punctuation [—–-:|/\.,;!?'"`()[]{}] → space, collapse
normUrl: host without www + path without trailing '/' + sorted query minus
         utm_*, ref, ref_src, fbclid, gclid, mc_cid, mc_eid, s, si ; lowercase all
duplicate if normTitle equal, or any normUrl equal, or (words len>=4: new has >=4) overlap/min(sizes) >= 0.82
```
**Due:** active and (saved partial run, or never scanned, or now − last ≥ max(1, frequency_days‖7) days). Order: headline, brief, deep; then priority high 80, med 50, low 20 (or the number) descending.
**Budget:** research cap **US$0.50/day**, other AI **US$0.25/day**. Checked **before** each call (`spent < cap`), so one call can overshoot. Background cap hit → stop, run = `partial`, deep scans keep a checkpoint after every round (queries, last 120 titles, items, cost) and resume; no further topics that pass. Interactive → ask before going over. `last_scanned_at` updates only on a clean finish.
Alerts: non-AI-research topics raise one per finding when headline, or importance high, or brief (first 2). AI research raises one grouped brief.

**NEW:** the new app's budget is under ₹2000/month for everything; a US$0.75/day ceiling (≈US$22/month) breaks it. A failing non-deep scan stays due and retries at every open: add backoff.

---

## 9. What not to carry over

| Item | Reason |
|---|---|
| Notion (planner, executor, ledger, `notion_*`, `destination`) | Second home for the same data; heavy, approval-laden |
| Points, random bonus drops, theme unlocks, check-off effects (`kudosProfile`) | Gamification; random rewards work against calm |
| Cosmetic themes, hardware-console styling, mono labels | Noise; plain Material theme |
| Inbox triage (`inbox` state, snooze, bulk sheets, `triage`/`triage_reason`) | A queue to clear creates guilt |
| Alignment health dashboard (overflow, stale, dormant, procrastination badges, `delay_count` "!") | Nags about failure |
| Eisenhower grid, several view modes | Choice overload |
| Four picker games (wheel spin, A/B, jar, cap 3) | Keep one "Pick for me" with a reason (intent H4) |
| Habit EMA bar + 21-day strip on every card | Keep one simple view |
| Alert feed for everything | Intent: problems and money first, the rest in the digest |
| Laptop vault sync, `sha/dirty/outbox` | New backup and desktop copy replace it (keep `dropboxCrypto.ts` format if wanted) |
| AI chat that edits data through 20+ proposal kinds | 6000-line surface, too much for small builders |
| Weekly self-tuning review | Changes behaviour invisibly |
| Weak filling defaults (`correct_index`→0, items without URL) | Wrong data shown as fact |
| Recurrence field as is | **CODE:** completing a recurring task creates no next one. NEW: build real repeat or drop the field |
| Two note stores (`notes` and `vault_notes`) | One note table, breadcrumb is a note kind |
| Hard delete of notes | NEW: soft delete with undo |

## Sources
`src/services/{storageAdapter,studyService,studyLearning,activityLog,focusSessionService,noteTaggingService,noteMarkdown,thinkingDocService,intelligenceScanService,intelligenceImportService,deepseekClient,legacyNotesMigration}.ts`, `src/engine/{alignmentEngine,scoring,usagePatterns}.ts`, `src/components/{BoundedRandomizers,RollingHabitsComponents,SettingsHabitsSection,DailyExecutionView,ProjectHomeBaseView,InterstitialBreadcrumbDrawer,AlignmentHealthView}.tsx`, `src/App.tsx`, `src/types/{schema,vault}.ts`, `docs/PKM_SYNC_SPEC.md`; Keep import scripts above; the intent document (H1–H4, N4).

## Not settled
- No real backup file or Takeout was opened. Keep shapes come from the import scripts, so counts, colour names in use and attachment extension quirks are UNVERIFIED. Test the importer on the real files and report mismatches.
- Whether the backup's Keep notes were written by the current `keep_export.py` version (older runs may differ).
- Pick for me with time and energy (§4 NEW) and the study spacing ladder need the PRD owner's decision.
