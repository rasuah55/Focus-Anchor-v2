# Audit: nothing lost, all undoable

Branch `audit-safe`, copy `build/w25`, committed. Reviewed (by me), 170 targeted tests green. In main: see last line.

**Put right:** partial undo said "can't be undone" (Store.kt); app re-filed a note after I undid its filing (FileJob); photos lost on BringBack after undo (CommonActions); typed text lost leaving a note while the database is busy (NoteModel); photo files never removed after 7 days (TidyStep, AppGraph); children of erased rows stayed undoable (TidyStep); row read before the write could overwrite a newer edit (NoteActions, ProjectActions, SourceActions; no failing test possible in memory db).

**Found, not fixed:**
- log.action keeps an erased note's full text for good, also in backups (TidyStep.erase). Needs a decision.
- FileJob.run: killed after FileNote, before applyUpdate → decision/next step never made.
- UpdateEffects: an undone next step returns when the note is filed again by hand.
- U1.3 "undone twice → ask first": no `afterUndo` in main (A-log teams?).
- Auto-sleep undone is probably redone next night (projects teams).
- Undoing StopTimer after a new work timer started gives two running.

**Not looked at:** BeforeUpdate only read (seemed right, no tests added); Room schema/migrations; DigestBook, TimerWork undo only by reading; packages being built.

**Trap:** memory db makes reads wait for writes; hold `store.quiet` open to force leave-screen races.
In main at e90a15f (full run 1405 tests, 0 failed). w25 is free.
