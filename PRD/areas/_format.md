# How an area file is written

Every file in `areas/` has the same five parts, in this order. `tools/check_prd.py` reads them, so keep the headings and the small markers exactly as shown.

1. `# <Area>` and two or three sentences on what this area is for me, then **How it fits together**: the few functions, handlers, queries and screens of this area by name, and which module each is in.
2. `## Requirements`: one entry per requirement, in the form below.
3. `## Actions`: a table of every action this area handles.
4. `## Decided here`: a table of what was settled without me.
5. `## Packages`: the work packages that build the area.

## A requirement

> ### D2.1 · Brings back important things I skipped, and says why
> Must · covers D2-01, D2-02, D2-03, D2-04
>
> **What happens.** At each digest's build, `returns()` goes through findings I skipped in the last `digest.skippedLookbackDays` days and brings back the ones that meet a reason in `05-rules.md`, 11. The first reason that holds is the one shown. If something new has happened, the card leads with that.
>
> **What I see.** The normal card, in full, with the tag "Back again" and one line on top: "Back because it closes on Friday. You skipped it on 3 December." Under **More**: **Don't bring this back**.
>
> **Limits.** At most `digest.returnsMax` times for one finding. Never one I dismissed or reported.
>
> **Without AI.** Exactly the same: the reasons are fixed sentences with the date or number filled in.
>
> **Without internet or money.** Works from what is on the phone.
>
> **Log and undo.** One line per digest: "Brought back 2 things I'd skipped", with their names inside. Undo puts them back to rest. "Don't bring this back" runs `DismissFinding` and can be undone.
>
> **Costs.** Nothing.
>
> **It passes when**
> 1. a skipped finding with a deadline in 6 days is in the next digest with the first sentence above, dates filled in;
> 2. one that came back twice never comes back a third time, even with a deadline tomorrow;
> 3. a dismissed one never comes back in 90 pretend days;
> 4. over a pretend month, everything skipped with a deadline is back at least once before it.
>
> **For the builder.** `:core` `digest/Returns.kt`: `fun returns(skipped: List<Finding>, facts: ReturnFacts, today: LocalDate): List<Return>`; pure. `ReturnFacts` holds new links, source counts and how busy each topic is. The night's step `digest` writes `cameBack` and `form` with `Store.write(By.APP, BuildDigest(day))`.

- First line under the heading: `Must`, `Should` or `Bonus`, then ` · covers ` and the points from `reference/intent-points.md` it fulfils. Points that are only background or research ("Research needed here", choices already made) are covered by naming them where they had an effect.
- All nine bold labels are there, in this order. A label with nothing to say gets a short honest line: "Nothing to log."
- **What I see** gives every sentence, button and empty state word for word, in quotes or bold. Small models copy these.
- **It passes when** has at least two numbered checks a machine can make: what goes in, what comes out, with real values. No "works well", "quickly", "properly".
- **For the builder** names files, functions with their signature, tables, states, and the edge cases that go wrong. It never repeats a contract; it names it.
- Name settings by key in backticks, never their number. Name actions, tables and fields as in the contracts.
- No number in square brackets, no "TBD", "maybe", "e.g. later".

## The actions table

| Action | What it changes | The line | Undo |
| --- | --- | --- | --- |
| `SetNextStep` | `project.nextStep`, `nextStepAt`; counts as work | "Next step for Photo book: order paper" | Yes |

Every action the area handles, once. `The line` is `did` in the log and the message with Undo. "Not logged" is a valid entry for `OpenFinding`.

## Decided here

| Decision | Why |
| --- | --- |
| A finding that came back counts as new for its form | Asks less of me: it isn't hidden in a folded line again |

Only real choices that my words left open, with the first of the five reasons that settles it (my data is safe; costs less; asks less of me; can be undone; simpler). One line each.

## A package

> ### PK-D3 · Bringing skipped things back
> S · after PK-D1 · covers D2.1
> - **Read:** `areas/digest.md` D2.1; `05-rules.md` 11; starter `digest/Shorten.kt` and its test as the example
> - **Write:** `core/.../digest/Returns.kt`, `core/.../digest/ReturnsTest.kt`
> - **Do:** the function above. Reasons in the order of the table; the sentence is built with `Shorten.dayWords`.
> - **Passes when:** D2.1, 1 to 3.
> - **Check:** `./gradlew :core:test`

- A package is one sitting for a small model: at most 5 files to write and about 300 lines of code, at most 4 things to read, and one kind of work (a pure function, a handler, a query, a screen, a worker). Split anything bigger.
- **S**: one file and its test, from a finished example. **M**: several files that fit together. **L**: background work, sync, restore, or anything where order and timing matter.
- Order inside an area: pure functions, handlers and queries, screens, background work.
- `after` names packages of any area it needs. Every requirement of the area is covered by at least one package.
