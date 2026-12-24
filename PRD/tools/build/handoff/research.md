# Research chain (working copies w1, w2). Nothing put in main.

- PK-R13: branch pk-r13 (w2). Built by Haiku, reviewed against sheet. My review fixes (openedShare null while away; items and topic saved in one transaction) are in an "Unfinished:" commit. Not green: last run failed to compile LookStepTest line 174 (trust is Int); fixed, not rerun. Left: run data `work.LookStepTest`, then putin.sh.
- PK-T3 (mine, L): branch pk-t3 (w1). Only work/AlarmPlanner.kt, never compiled (needs AlarmReceiver). Missing:
  - work/AlarmReceiver.kt: AlarmCalls (per moment + restart) registered by OneApp; boot receiver (BOOT, PACKAGE_REPLACED, TIME_SET, TIMEZONE); plan() first except RING; nothing if updateFailed
  - work/DueWork.kt: ring (<1h ringing, <=24h missed, then StopTimer By.APP), deadlines, digestReady (status mark once; DAILY digest only, so away is silent), habit, study
  - Notifier.digest must return Boolean (quiet hours: retry at QUIET_END)
  - AppGraph tasks section (NightStep alarm, notify), manifest, AlarmPlannerTest
- Not started: PK-R14, R15, R16, R21, R17.

Traps: Feeds already shares Night.lock, no new mutex needed. RingService is another package. R14 makes `due`/`picked` judge, card, then AfterLook.
Decision: LookStep computes "away" with awaySince + away().
PRD: none.
For R17: register the NIGHT alarm via AlarmCalls.
