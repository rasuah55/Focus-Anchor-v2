# Lot: PK-Q3, Q13, Q4 (lane one, w18); PK-AP10, AP11, AP13 (lane two, w19)

Nothing of this lot is in main. Nothing reviewed by the lead. Both copies committed and clean; no builder running.

- Q3: w18, branch pk-q3 (b512c0e). MadeFeedsTest 4/4 green. Next: review, putin.sh at once (others wait for Q).
- Q13, Q4: not started.
- AP10 (48f6206), AP11 (65f96bb), AP13 (625fed6): w19, branch pk-ap10. Own tests green per builder. To do: merge main, review, check screens, putin.
  - main since 53c435f: shell has no side margin; screens pad with Look.space.side (as NotesScreen). Card, Line, switch labels changed too.
  - AP10 gaps to check: "Opened", "Digests read", "Missed", "Back into a project" show "Not counted yet" (nothing writes `opened`); health `GoingFacts` may need real sources. Phone group shows raw "Skipped: <page id>": needs words. Six groups not pictured. No key rows under Services and keys (may belong elsewhere).
  - AP11: MainActivity.kt changed (shows until `first:end`). Pictures maker, notes, follow not compared with drawings.
  - AP13: unset build unsigned, throwaway-key build signed (not apksigner-checked). Needs -x lintVital* offline here. No real key exists.

Trap: AP builder wrote and deleted E:\Temp\placeholder by mistake; folder E:\Temp was left alone.
FeedReader leaves FeedItem.site null for RSS `<source>` (PK-Q3 finding; feeds owner).

PRD changes: none yet.
