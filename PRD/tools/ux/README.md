# Blind testers

Three AI personas (newcomer, returning, hurried) try 13 everyday tasks on an emulator with made-up data. They see a picture of the screen and the words on it, never the code; a symbol without words is told as just that. Whether a task succeeded is read from the app's own data, not from what the tester says.

- **Start:** Actions → UX test → Run workflow. On a branch `claude/…`, a push that changes `start` does the same. It needs the secret `DEEPSEEK_API_KEY`. Each persona stops at $0.70.
- **Results:** a table on the run's page, and the files `ux-…`: every step with its picture, what the tester expected, how lost they felt (0 to 3) and what slowed them.
- **How to read it:** steps and wrong turns against the shortest way in `To try/Guide.md`. Testers find what is hard to find; they can't judge taste.
- **So far:** `2026-12-26.md`.
- **Measure again** after a change with the same tasks. New tasks go into `TASKS` in `walk.py`.

# Every screen, one by one

`look.py` is a second kind of tester: it opens each of 37 screens with made-up data, tries what the owner's handbook (`handbook.json`) says is there, hidden gestures too, and writes down each fault; then looks at each screen in the dark and with large letters. Fresh eyes check each fault on its picture. Four phones share the work, each stopping at $0.40. Start it with "look" as the first word of `start`. What it finds goes, checked by hand, into `To try/Problems.md`.
