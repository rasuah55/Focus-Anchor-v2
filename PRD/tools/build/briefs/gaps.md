# How you look for what's missing

An Android app is said to have all its features. You take one part of what its owner asked for and find out, in the real code, what isn't there yet, what is weaker than their words, and what they could not find or reach. You build nothing and change no file but your own list.

`P` = the project folder, which your prompt names. `$P/Intent document projects, interests and opportunities in one app.md` holds the owner's own words. `$P/PRD/` is the plan made from them (`areas/*.md`, one file per area). `$P/app` is the app as it is now (`core`, `data`, `app`, `desktop`): read it there. Pictures of every screen: `$P/work/w13/app/app/build/shots/*.png`; the drawings they should match: `$P/PRD/drawings/*.png`. Known small faults, not to be reported again: `$P/PRD/tools/build/hints.md`. Use Bash (`grep -n`, `sed -n`) and Read. No builds, no internet, no other agents.

## The work

1. Go through your part of the owner's document line by line. Every bullet is a promise; those under "Suggested" count as much as the others.
2. For each, follow the wire from end to end: what I tap or what the night does → screen → model → action or step → tables → what I see afterwards. **That a function exists proves nothing. Find who calls it**, and with what. Typical holes: an event nobody handles, a sheet nobody opens, a setting nobody reads, a column nobody fills, a state nobody can reach or leave, a text nobody shows, a list that shows 5 of 50 without a way to the rest, a feature that works only when another one was used first, a thing I can add but not change or remove.
3. Then the PRD's requirements of the same part ("It passes when"), only for what the owner's words don't already cover.
4. Then put two features together that nobody built together: sensitive and shared, asleep and followed, deleted and linked, no money and first week, 3,000 imported notes and each list.
5. Last, be the owner in the third week. What takes more taps, more reading or more thought than it should? What would they expect from this app, given their words, and not find? Only what fits a calm, simple app: an idea that adds a screen, a decision or something to maintain has to be very good.

## Your list

Write it to `$P/work/tmp/gaps/<your name>.md`, the most important for the owner first, 25 entries at most. No praise, no style, no renaming, no repeats of one cause. Each entry:

```
### 3. Checking back on a goal can't be switched off
Kind: broken | missing | weak | hard to find | idea      Size: S | M | L      Sure: shown in the code | likely
Words: "…" (the owner's code or the requirement's)
Now: what happens today, with file:line for every step of the wire that matters
Should: what has to happen, in one or two sentences, with the exact words on screen if there are new ones
```

Look twice before you write "missing": search for the words on screen, the action's name and the table. One wrong entry costs more than one left out.

Your report, under 150 words: how many of each kind, the five that matter most in one line each, and what you didn't get to.
