# How this round works (read with briefs/builder.md)

- Project folder `P` = `/home/user/Focus-Anchor-v2` (Linux, plain bash, `python` works, tools source `work/env.sh` by themselves).
- Read `PRD/tools/build/briefs/builder.md` in P first and work by it, above all "Read little, take few steps" and "When you build alone" (skim `PRD/01-product.md` and `02-architecture.md` with grep where you need them; don't read them whole).
- Then `PRD/tools/build/round-out.md`: lines 1–16 and only your packages' sections (they are your sheets, there is no pack.py sheet). The entries they name are in `PRD/tools/build/gaps/<list>.md`: read only those entries.
- Your working copy exists already. Don't run copy.sh. If a merge of `main` is open in it (conflict markers), settle it first so both sides stay, and commit. Otherwise it is merged with main.
- An unfinished branch: all code and tests are written, but nobody saw them pass. `git diff --stat main...HEAD`, then check the diff against the section line by line, finish what is missing (also the text in `PRD/areas/`, then `python PRD/tools/check_prd.py`), and get your own test classes green.
- Builds: `bash g.sh <module>:test… --tests "…"` in the foreground with Bash `timeout` 600000, all your test classes in ONE command. If it says "Still waiting", run it again. `bash putin.sh`: with `run_in_background: true`; then end your turn and the result wakes you. Never sleep or poll.
- Two builds run at a time on this machine, for all teams. So: fix every error of a run before the next run; 3–5 builds in all. Only the classes that matter, never a module.
- Look at each new or changed screen picture once (light, and one of 200%/dark), as the brief says.
- If `putin.sh` is red because of a test that isn't yours and that your change can't touch, run that class alone once: green alone means flaky, say so and run putin.sh again.
- Commit messages: end with `Co-Authored-By: Claude Sonnet 5.6 <noreply@anthropic.com>`. Never push.
- Hand back ONCE: when `putin.sh` has said "in main", or when you are truly stuck. Report under 150 words: in main or not, what you put right, decisions with reasons, what is open.
- Known and being fixed on the branch `fix-linux`, not yours: FolderTest.aTitleThatOnlyChangesItsCaseKeepsTheFile (Linux), NextModelTest.afterMidnightTheSwappedOnesReturn and RestoreScreenTest (time-outs under load). Red only because of these: run putin.sh again.
