# Posts lot (PK-PO1,3,4,6 / PO2,5,8). Builders all stopped; everything committed.
- PO1: in main.
- PO2: not in main. Reviewed, green. Commit 98192a4 (branch pk-po2); also inside pk-po3.
- PO3: w23, pk-po3 (includes PO2). Reviewed; my fixes committed "Unfinished:", tests NOT run. Run `g.sh :core:test --tests "dev.oneapp.core.posts.*"`, then putin.sh (brings PO2 too).
- PO5: w22, pk-po5 (cc1c681). 24 tests green. Not reviewed. Then putin.
- Not started: PO4, PO6, PO8. All deps otherwise in main. PO4 (safety) I meant to build myself. PostGuard, fading are PO7's (not my lot).

Decisions/traps:
- Places score "first counts 2", so opinion alone ranks tweet, Threads first.
- Likes = posts.Likes(subjects, places, shapes), not digest.Likes.
- Material got `project` (title) for "Where {project} stands"; no project: no plain idea. PO4 gather fills it; traits() and MaterialType are in Ideas.kt.
- FINDING text: title line, then summary. DECISION: text = choice, rejected = first.
- PO5: PostActions(maker), seedPlaces(store); PO6 maker writes rows and log.
- PO8: screens pad own sides with Look.space.side (main 53c435f); check Card, Line at 200%.

PRD (areas/posts.md, A2.1 check 2): old "opinion alone gives essay, Medium, tweet, Threads, and never LinkedIn ahead of them" -> new "opinion alone gives tweet, Threads, essay, Medium, and never LinkedIn".
