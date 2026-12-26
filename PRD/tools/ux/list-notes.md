## Crash, confirmed in the code

- [ ] **One closes itself when it starts looking for opportunities** (grants, jobs, calls). `OppSources.kt:69` holds the text pattern `\{(\w+)}`. Android refuses it because the last `}` has no `\` before it; the Java that the app's own tests run on accepts it, so no test noticed. It should happen on every phone. No other pattern in the app has the same mistake.

## Seen by the build, not by the testers

- [ ] When a repeating task is ticked off, its next one gets no reminder.
- [ ] The sheet for something shared from another app closes by itself after 4 seconds without a touch. That is short for reading it.

## How the rest was found, and how to read it

On 26 December 2026 testers run by DeepSeek used the app on an emulator, with made-up data and without keys, in two ways: every control on every screen, and every feature of `Current features.md`. {screens} of {allscreens} screens and {feats} of {allfeats} features were reached; {left} more features can't be tried on an emulator.

- **{yes} problems are below. Each was looked at a second time on its picture and confirmed**, by DeepSeek again, not by a person. {no} more that weren't confirmed are in `Problems, not confirmed.md`.
- **Repeats are kept on purpose.** The same problem can stand here many times, so the number of different problems is far smaller.
- **Of the features:** {works} work, {poor} work poorly, {broken} don't work, {nf} weren't found, {cannot} couldn't be tried. `Feature results.md` has each with its reason.
- Each line ends with its kind and how bad the tester found it: *small*, *bothers* or *stops you*. The worst stand first.
- **Take with care:** lines about odd names, repeated headlines or empty photos (the made-up data); that a camera, browser or folder chooser is odd (the emulator); that something isn't on a screen (it can be further down); that a whole feature "doesn't exist" (it may need data or a key that wasn't there).
