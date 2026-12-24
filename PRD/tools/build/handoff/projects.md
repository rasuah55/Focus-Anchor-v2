# Projects lot (working copies w3, w4). Paused; nothing uncommitted, no builder running.

**In main:** none of mine.

**PK-P7** w3, branch pk-p7, db2e1c4. Builder says green (ProjectStateTest 16, plus 17 older). Not reviewed, not put in. Others wait: review, then putin first.
Check: builder skips only ACTIVE links in LinkFinding (sheet: "Skip a pair whose linkId any() finds"); its invented messages ("Linked a finding to a decision", "Choose a project or a decision.", "A project can't learn from itself.", "Unlinked X from Y"); watch is TopicState.ENDED.

**PK-P10** w4, pk-p10, 41e70d9. Builder says green (app 16, data 16). Not reviewed, not put in. Also wrote Screens.kt and ProjectQueries.kt (filteredList).
Check/fix: "New project" is in the header, sheet says end of the first group; no "Bring in my list" button (sheet has it; look for the Import route); no grey loading lines; Topic/Project/Source chips missing or empty; filter use stored as "filter:<key>:<day>" rows (compare Filters.kt and other screens; may show in Log and status); look at dark and nothing-matches pictures.

**Not started:** PK-P11 (after P7, P10), PK-P12 (after P11), PK-P15 (can start now), PK-P14 (L, lead builds; after P7). If PK-T11 isn't in main at P11, leave its place empty.

**PRD changes:** none yet.
