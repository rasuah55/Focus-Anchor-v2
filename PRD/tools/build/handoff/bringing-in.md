# Bringing in (AP14-16, N19, Q2, N20)

- PK-AP14, PK-Q2: in main, green.
- PK-AP15: branch pk-ap15, w10, commit 430a84e. Code and tests written, never compiled or run. Missing: run `:data:testDebugUnitTest --tests dev.oneapp.data.action.BringInTest`, fix, review, put in.
- PK-N19: branch pk-n19, w11, 9c965a3. `core.notes.*` green (110). `:data` never compiled after the last fix (`inZips`); run `work.ImporterTest`, fix, review, put in. Importer.kt + ImportFiles.kt.
- Not started: PK-AP16 (needs AP15), PK-N20 (needs N19, AP16). No builder is running.

For N20: `Importer(store, status, keepPhoto)`; keepPhoto wraps PhotoFiles.keep (CantDo -> null). First `run(withProjects=false)`, on yes again with true. Screens pad their own sides (`Look.space.side`).

Decisions (nothing lost): binned rows come back as they were; an unnamed photo gets its own note; two Keep notes of one microsecond stay two; a decision without a date gets the import time (column can't be empty); a topic without queries searches its own sentence; a source without a kind is FEED; report counts the files' notes now in the app.

Traps: `:data` tests need `@Config(sdk = [35])`. Likely bug in main, untested: TopicActions gives ready-plan sources random ids, SourceActions "source|address"; following one by hand may break the unique address.

PRD changes: none yet.
