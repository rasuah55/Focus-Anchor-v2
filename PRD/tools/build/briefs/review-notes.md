# Built by Haiku without a lead: what the builders said (for whoever reviews)

## w2, branch pk-tp1: PK-TP1, PK-TP2, PK-O2 (392 core tests pass)
- TP1: the sheet's `ReadyPlan` differs from the code's (`First.kt`); the code's was used, `Planned.preset` holds the key. A word with two meanings (gold): the rules run with the first answer joined, ready plans aren't matched then. `PlanByRules.answered(sentence, choice, today)`. Extra-place lines are its own words: "Papers and studies.", "Code and projects on GitHub.", "Apps and releases.", "Discussions on forums.", "Pages on the web."
- TP2: `Corrections.read` returns null when no row fits. `PlanWords.of` gives five strings.
- O2: changed `kindOf`, `termsOf` in PlanByRules.kt from private to internal. A missing part of the score counts 0.5. `FitInput` carries the profile map. AI's mean isn't built; `Conditions.kt` is named in the area file but not under Write of this package.

## w1, branch pk-r12: PK-R12, PK-CH3, PK-CH7, PK-D3, PK-D4 (418 core tests pass)
- R12: `byItself` returns a Finding only; a topic with `Depth.DIG` (05-rules 8) isn't covered there: who does it? Its gates (away, Level.NORMAL, digsPerDay) are left to the caller. Account text: "# subject" and paragraphs.
- CH3: Discourse points = like_count, comments = reply_count; Stack Exchange comments = answer_count; undated entries count as new when unseen.
- CH7: a link counts only if its text has confirm, verify, activate or "yes, subscribe". A mailto-only header gives `Way.None`.
- D3: the sheet's example was wrong and is corrected now (found 9 December, last shown 10 December). Take the test's impossible date (found 5 Dec, shown 3 Dec) out.
- D4: "fewer than 5 signals in all" must be applied by the caller, `of` can't (Passes-when 1 needs 0.11 from one OPENED). L2.1 item 1 (the month table) isn't tested.

## w3, branch pk-p3: PK-P3, PK-P2, PK-P8 (395 core, 144 data tests pass)
- P3: `Branch.phrase` is stemmed lower-case words, so the question can't show the words as I wrote them: it should hold my own wording as well. "Never the same phrase after a no" has no parameter in `branch()`: check who enforces it (the caller needs a list of refused phrases).
- P2: a due date is hidden when it names the step already shown. "2 more" = beyond the first change. Left out: open problems and "Solved", the lines "You saved …" and "worked on it for …", "Closes" (opportunity link). Check against P2.x which of these belong to PK-P2 and which to PK-P5/P9.
- P8: imports (KEEP, FOCUSANCHOR, FILE) and notes older than 2 days set nothing off. An AI decision replaces the rules' one. AppGraph must make `UpdateEffects(store, runner, clock)`. "Solved: <part>" is only a filter on open problems here.

## w4, branch pk-n18: PK-N18, PK-Q1 (391 core tests pass)
- N18: `tag_registry`, `meta.vault_tag_registry` and `link_previews` aren't imported (the sheet doesn't name them): fine if nothing of mine is lost with them: say in the report what they hold. A project's old status is kept in its note. `noteKey` copies AnchorReader's private rule: share it instead. Attachments come back decoded.
- Q1: `MadeUp.file`, `MadeUp.keepZip` belong to PK-Q2 (`MadeFiles.kt`). Is `MadeUp.kt` kept out of the release app (it's in core/src/main)? The starter keeps `made/**` out of release builds; classes are small, R8 removes them.
