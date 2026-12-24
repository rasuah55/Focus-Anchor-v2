# Handoff: following lot

**In main:** nothing from this lot.

**w6, branch pk-ch11** (clean): CH11 (6afba34), CH12 (10d1b8e), built by Haiku. Own tests green per builder (9 + 12); NOT reviewed, no putin. Missing:
- review against sheets; look at pictures issue-light, issue-200, confirm-card, mail-setup-refused, newsletters-setup (nobody has).
- after merging main (53c435f: screens pad own sides with `Look.space.side`), recheck pictures.
- CH12 is only composables plus `mailReadDue`. Not wired: "Check it" (locked key store, status `mail` ok/bad, result text), mail read on app open, Copy, Open link, unsubscribe on Stop. Check which the sheet makes CH12's; TP12/AP17 only place blocks.
- CH11: host must map Open(id) to `Route.SourceOf`, Add to the sheet; nothing calls `addSourceState` yet. Reddit message detected from typed text.

**w5, branch pk-tp7:** clean at old main (90a02dc), no code.

**Not started:** TP7 (L, lead builds it; sheet via `tools/pack.py PK-TP7`), TP10, P13 (needs P11 in main).

Others wait for TP7 and CH12: put each in alone when right.

**PRD changes:** none found.
