# Handoff: where the build stands and how to go on

**Paused on 23 December 2026, about 1:10 pm India time, because the user asked for it ("Pause soon, save the progress and a handoff"). Nothing goes on until they say so.**

**To go on, also from another account or after a restart:** open `E:\Focus Anchor v2` in a new session and say: *Read PRD\tools\build\HANDOFF.md and carry on with the build.* That session then:
1. reads this file, `state.md` from "THE USER SAID" of 06:37 UTC on, and every note in `handoff/` (one per team: what is in, what waits on which branch, what is missing, traps, decisions);
2. sets the working copies up again: the old temp folder (`…\Temp\claude\s\234289800523`) was cleared on 23 December 2026 at the user's word (see below). The Android SDK was moved to `E:\Android\Sdk` first; `app\local.properties` names it, `main` builds with it, and every new working copy needs that same `sdk.dir` line. The scripts and briefs still name the old scratchpad path (`S=`, `B=`), so change that first;
3. **first finishes what waits on a branch**, in this order: `audit-private` and `audit-digest` (faults already put right, only their last test run is missing), `pk-r13` and then the chain R14 R15 R16 R21 (nearly everything left hangs on it), `pk-ap6` (Today, Tasks), then the others;
4. then the packages nobody has started, as many teams side by side as the open packages allow. The user's words: "use as many parallel teams of agents as you can", "don't worry about usage at all. I'll let you know when to pause, and at that point, you can save the progress and a handoff";
5. when all are in: the stage tests of `09-tests.md`, a last look by fresh eyes, and what only the user can do (at the end of this file).

Teams without a note in `handoff/` were cut off by the usage limit. Their work is on their branch as it stood; `git log` and `git diff main...unfinished/<branch>` show it, and nobody has reviewed it.

This file and the folder it is in are a copy of the build's running notes, brought up to date every ten minutes while the teams work.

- **The app so far:** `E:\Focus Anchor v2\app`, a local repository without a remote. Branch `main` holds only what was reviewed and passed every test. Branches `unfinished/…` hold every team's work as it last stood, also what it hadn't committed.
- **What is done and what isn't:** `done.txt` (packages in main), `doing.txt` (being built), and the last entries of `state.md` (who does what, open points, hints for the packages still to come). `python tools/next.py` lists what can be built next, `python tools/path.py` the longest chains.
- **What has to be built:** the PRD, from `00-START-HERE.md` on; `10-build-plan.md` has the order, `09-tests.md` the test at the end of each stage.
- **How it is built:** `briefs/lead.md`, `briefs/builder.md` and `briefs/audit.md`. A Sonnet lead for each part, two Haiku builders each, every team in working copies of its own, one way into main (`tools/putin.sh`: every test, once).
- **If the working folder is gone** (it lies in a temp folder): clone `app`, make `git worktree` copies `w1` … again, put the tools and briefs back at the paths they name, take up each `unfinished/…` branch with `git merge main`, a review and `putin.sh`.
- **What still needs the user:** their keys (typed into the app, never here), a private repository for the desktop copy, their export files, a real newsletter mailbox, and trying the app on their phone in the last stage. Nothing may be published or pushed without their word.
