# Blind testers

Three AI personas (newcomer, returning, hurried) try 13 everyday tasks on an emulator with made-up data. They see a picture of the screen and the words on it, never the code; a symbol without words is told as just that. Whether a task succeeded is read from the app's own data, not from what the tester says.

- **Start:** Actions → UX test → Run workflow. On a branch `claude/…`, a push that changes `start` does the same. It needs the secret `DEEPSEEK_API_KEY`. Each persona stops at $0.70.
- **Results:** a table on the run's page, and the files `ux-…`: every step with its picture, what the tester expected, how lost they felt (0 to 3) and what slowed them.
- **How to read it:** steps and wrong turns against the shortest way in `To try/Guide.md`. Testers find what is hard to find; they can't judge taste.
- **So far:** `2026-12-26.md`.
- **Measure again** after a change with the same tasks. New tasks go into `TASKS` in `walk.py`.

# Every screen and every feature

`look.py` finds problems in two ways, both with made-up data, both only to fill `To try/Problems.md`:
- **screens**: each screen is opened and every control on it tried; a list of what was seen and not yet tried is kept, and what is left over is reported. Then the screen in the dark and with large letters.
- **features**: each line of `To try/Current features.md` (made into `cases.json` by `cases.py`) is really tried, and gets a verdict: works, poor, broken, not found, can't be tried. What the app stored is compared after each step, so "Saved" is not simply believed. After five steps without finding it the tester is told the way from the owner's handbook (`handbook.json`), and that counts as hard to find. `left-out.json` holds what no emulator can show, with the reason.

Each fault is checked again on its picture by fresh eyes. Start with "pilot" (a small try) or "all" as the first word of `start`.
