# Build plan

The app is built in eight stages. Each stage is a few waves, each wave a few packages. A package is one sitting for a small model; what it has to do is written in its area file, under "Packages".

| Package | Is described in | Package | Is described in |
| --- | --- | --- | --- |
| PK-N… | `areas/notes.md` | PK-D… | `areas/digest.md` |
| PK-DK… | `areas/desktop.md` | PK-O… | `areas/opportunities.md` |
| PK-P… | `areas/projects.md` | PK-PO… | `areas/posts.md` |
| PK-T… | `areas/tasks.md` | PK-G… | `areas/growth.md` |
| PK-R… | `areas/research.md` | PK-A… | `areas/assistant.md` |
| PK-TP… | `areas/topics.md` | PK-M… | `areas/money-privacy.md` |
| PK-CH… | `areas/channels.md` | PK-AP… | `areas/app.md` |
| PK-Q… | `09-tests.md` | PK-K… | `areas/comforts.md` |

## The stages

I test the app once, when all stages have passed. Each stage is finished and audited before the next one starts.

| Stage | What it adds | It passes when |
| --- | --- | --- |
| 1. Look and shell | The look, the shared parts, the four places, and a drawing of every screen (`drawings/`) | A fresh reviewer gets through the seven moments on the drawings alone |
| 2. Notes and safety | Adding, filing and finding notes, the Keep and FocusAnchor imports, backup, the copy on my desktop, the log with undo | Every made-up old note has arrived, and the desktop's copy restores onto an empty phone |
| 3. Projects and tasks | Projects, the return summary, decisions, tasks, timers, reminders, Today | A project left alone for five pretend months opens on where it was left |
| 4. Research by rules | Topics, the channels, podcasts and newsletters I pick, trust, a daily digest made without AI | It runs for 14 pretend nights with the phone on and the app never opened, on time and from free sources |
| 5. AI on top | Better filing, summaries and wording, the in-app AI, the spending limit, provider rotation | It still works with AI switched off, and a pretend month costs under ₹2,000 |
| 6. Learning, opportunities and ideas for posts | Ranking by use, things that come back, links between projects, four kinds of opportunity, ideas for posts | Three pretend months stay calm, and nothing with a deadline is missed |
| 7. Goals, habits and study | What comes along from FocusAnchor; Today, Log and status and a project put together | Each part stays out of sight until it's used |
| 8. The whole app | Nothing new | It passes the seven moments, every target in `01-product.md`, and every audit under W2 in the intent document |

Rules come before AI on purpose, so every job has a version that works without it from the start. A shared part is built in the stage that first needs it: `AiDesk`, for example, comes early because filing a note may ask it, and answers "no" until there is a key.

What I hand over before a stage is in `00-START-HERE.md`. Nothing waits for it: until it arrives, build and test with the made-up files of `09-tests.md`.

## Package 0

Copy everything in `starter/` into the app's own folder and make that a new repository. Write `local.properties` with the path of the Android SDK. Run `./gradlew :core:test :data:testDebugUnitTest :app:testDebugUnitTest :app:assembleDebug :desktop:build`. Everything passes, or nothing starts.

## Building side by side

Packages in one wave don't need each other and don't write the same files. So several can be built at once, each in a working copy of its own (`git worktree`), and put together afterwards.

- **Stay in your own section** of `AppGraph.kt` and `AndroidManifest.xml`, and in your own paragraph of `ui/Screens.kt`. Leave the empty lines around it.
- **One build at a time** on a computer with 16 GB of memory. Gradle and the screen tests need about 5 GB together.
- Run only your own tests while you work, all tests of your module before you hand over.
- What a package has to change outside its own files is said in its report. Whoever puts the wave together looks at that first.

| After | Who | What |
| --- | --- | --- |
| Each package | Its builder | The commands under **Check**, then all tests of the module |
| Each M package | A larger model | Reads the change against the requirement: exact words, numbers from the settings, nothing added, nothing loosened |
| Each wave | Whoever leads the stage | Puts the working copies together, runs every test of every module and builds the app; looks at the new pictures in `app/build/shots` |
| Each stage | A fresh larger model that built none of it | The stage's own test above, the requirements of its packages one by one ("It passes when"), and the list "At the end of each stage" in `09-tests.md` |

**When a package doesn't work out:** two failed tries at the same error, and it goes to the next larger model with the report. If the PRD was wrong or unclear, the document gets fixed first (the higher one in `00-START-HERE.md`, "Which words win"), then the code.

**Short names under Check:** `core x.YTest` means `./gradlew :core:test --tests "dev.oneapp.core.x.YTest"`; `data …` means `:data:testDebugUnitTest --tests "dev.oneapp.data.…"`; `app …` means `:app:testDebugUnitTest --tests "dev.oneapp.app.…"`; `desktop …` means `:desktop:test --tests "dev.oneapp.desktop.…"`.

<!-- From here on written by tools/make_lists.py -->

## The packages: 206

| Stage | Packages | S | M | L |
| --- | --- | --- | --- | --- |
| 1. Look and shell | 4 | 2 | 2 | 0 |
| 2. Notes and safety | 77 | 15 | 51 | 11 |
| 3. Projects and tasks | 19 | 1 | 15 | 3 |
| 4. Research by rules | 55 | 10 | 38 | 7 |
| 5. AI on top | 13 | 5 | 6 | 2 |
| 6. Learning, opportunities and ideas for posts | 22 | 6 | 12 | 4 |
| 7. Goals, habits and study | 15 | 4 | 10 | 1 |
| 8. The whole app | 1 | 0 | 1 | 0 |

## Stage 1: Look and shell

**Wave 1.1**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-AP1 | Shell and routes | M | – | S2.1, B1.1 |
| PK-AP2 | Four parts | S | – | S5.1 |
| PK-Q14 | Does my phone wake on time? | M | – | R1.1 |

**Wave 1.2**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-AP3 | Screen and look checks | S | AP1, AP2 | S1.4, S5.1 |

## Stage 2: Notes and safety

**Wave 2.1**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-N1 | Export, one format | M | – | N3.1, N3.2 |
| PK-N2 | Filing by rules | S | – | N1.3, N1.4 |
| PK-N4 | Note handler | S | – | N1.2, N1.7 |
| PK-N7 | Photo files and words | M | – | N1.2, N1.5 |
| PK-N16 | Reading a Keep export | M | – | N4.1 |
| PK-P1 | Kinds of a line | S | – | P3.1 |
| PK-T1 | Reading dates | M | – | T1.3 |
| PK-T5 | What to do next | M | – | T1.1, H4.1, T2.2 |
| PK-T6 | Rules for notices | M | – | T1.2, T3.2, T3.3 |
| PK-R1 | Out to the network | M | – | R1.3 |
| PK-R2 | Main text of a page | M | – | R1.4, R4.1 |
| PK-R8 | What is due, and trust | M | – | R1.1, R1.2, R1.3, R4.1, R4.2 |
| PK-CH1 | Reading feeds | M | – | I7.1 |
| PK-A1 | Questions waiting for a yes | M | AP2 | S1.5 |
| PK-A2 | Search over everything | M | – | S3.5 |
| PK-M1 | The money book | M | – | C1.1, C2.1 |
| PK-M2 | Keys | S | – | C3.4 |
| PK-M4 | What is sensitive, and what may be searched | M | – | C3.2, C3.4 |
| PK-AP4 | Notice, hidden parts, health | M | – | S1.3, S4.1, B3.3 |
| PK-AP5 | Today's queries | M | – | S4.1, S1.3 |
| PK-AP7 | Setting rows, Fine tuning | M | AP2, AP1 | S2.1 |
| PK-AP8 | Report | S | – | B3.1 |
| PK-AP9 | Noting faults | M | – | B3.1 |
| PK-AP11 | First start | M | AP1 | B1.2, S1.1 |
| PK-AP13 | Signing and releasing | S | – | B2.1, B3.2 |
| PK-AP14 | Reading the two files | M | – | B3.4 |
| PK-Q1 | Made-up data | M | – | S1.1 |

**Wave 2.2**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-N3 | Task lines, source links, Markdown | S | P1 | N1.3, N1.6 |
| PK-N6 | Page text | M | R1, R2 | N1.5 |
| PK-N12 | Making a backup | L | N1 | N3.2 |
| PK-N17 | Reading FocusAnchor's notes | M | N16 | N4.1 |
| PK-DK1 | Release files | M | R1 | N2.1 |
| PK-DK2 | What is in the files | S | N1 | N2.1, N2.4 |
| PK-P4 | Outside queries, what is known | S | M4 | P2.2, X3.1 |
| PK-P6 | Adding and editing | M | P1 | P1.1, P1.3, P2.2 |
| PK-T2 | The typed line | M | T1 | T1.3 |
| PK-R5 | News and paper searches | M | R1 | R1.1, R1.4 |
| PK-R4 | Running night and feeds | L | R8 | R1.1 |
| PK-R22 | The network in the app | S | R1 | R1.3 |
| PK-AP10 | Log and status, top | M | AP4, AP7, AP8, AP9, M1, AP1 | B3.3, S2.1, B3.1 |
| PK-AP12 | Safe updating | L | AP9 | B3.2 |
| PK-AP15 | Bringing rows in | L | AP14 | B3.4, I5.3 |
| PK-Q2 | Made-up lists and imports | S | Q1, AP14 | B3.4, N4.1 |
| PK-Q4 | Scenes, and filling a database | M | Q1 | S1.1, P2.3 |

**Wave 2.3**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-N13 | Folder, night step, downloads | M | N12, R4 | N3.1, N3.2 |
| PK-N14 | Restoring | L | N12 | N3.2 |
| PK-N18 | Reading FocusAnchor's other records | M | N17 | N4.1 |
| PK-DK3 | The phone sends | L | DK1, DK2, M2 | N2.1, N2.5, N2.7 |
| PK-DK6 | The desktop writes the folder | L | DK2, N1 | N2.6 |
| PK-DK7 | The inbox folder | S | DK2 | N2.4 |
| PK-DK9 | Settings on the desktop | M | DK1, DK2 | N2.3 |
| PK-P8 | What a line sets off | S | P6 | P3.1 |
| PK-T7 | Task actions | M | T2 | T1.1, T1.3 |
| PK-R6 | Code, forum, app, podcast searches | M | R5 | R3.1 |
| PK-R7 | Paid searches | M | R5 | R1.3 |
| PK-M3 | Asking AI | L | M1, M2, R1, R22 | C3.1, C3.3 |
| PK-AP16 | Bring things in screen | M | AP1, AP15 | B3.4 |

**Wave 2.4**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-N15 | Restore screen | M | N13, N14, AP1 | N3.2 |
| PK-N19 | Bringing them in | L | N4, N18 | N4.1 |
| PK-DK4 | The phone receives, and when it runs | M | DK3, N4, R4, R22 | N2.1, N2.4, N2.5 |
| PK-DK8 | The desktop's loop | L | DK1, DK6, DK7 | N2.3, N2.4, N2.5 |
| PK-T9 | Task queries and tasks from notes | M | T5, T6, T7 | T1.1, T1.2 |
| PK-R3 | SearchDesk | M | R6, R7 | R1.2, R1.3 |
| PK-A6 | Answers, kept | M | A1, A2, M3, M4, P4 | S3.2, S3.3 |

**Wave 2.5**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-N5 | The filing job | M | N2, N3, N4, M3, M4, P8, T9 | N1.3, N1.4, N1.7 |
| PK-N20 | Import screen | M | N7, N19, AP16 | N4.1 |
| PK-DK5 | Phone rows for the desktop | S | DK4, AP7 | N2.1, N2.7 |
| PK-DK10 | Tray and packaging | M | DK8, DK9 | N2.3, N2.6 |
| PK-R23 | Searching in the app | S | R3, R22, M1 | R1.3 |
| PK-CH2 | From what I typed to a feed | M | CH1, R1, R3 | I7.1 |
| PK-A7 | The log, grouped, and after an undo | M | A1, A6 | U1.1, U1.2, U1.3 |

**Wave 2.6**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-N8 | Small jobs | M | N5, N6, N7, AP12, R22 | N1.2, N1.3, N1.5 |
| PK-N10 | Note screen and filing sheet | M | N3, N5, AP2, AP1, P8 | N1.4, N1.5, N1.7 |
| PK-CH4 | Follow and stop | M | CH2, R23 | I7.1, I8.3 |
| PK-A9 | Log, deleted things and questions on screen | M | A1, A7 | U1.1, U1.2, U1.3, S1.5 |

**Wave 2.7**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-N9 | Sharing in | L | N3, N8, AP2, CH4, P8 | N1.1 |
| PK-N11 | Editing and earlier wording | M | N10 | N1.6 |

## Stage 3: Projects and tasks

**Wave 3.1**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-P2 | The return summary | M | – | P2.1, P2.3 |
| PK-P3 | Quiet and side branches | S | – | P1.2, P1.3 |
| PK-T8 | Timer and time actions | M | T7 | T2.1, T2.2 |
| PK-T4 | Notifications | M | T6, AP1, M4 | T3.1, T3.3, T3.4 |
| PK-D1 | The finding card | M | AP2 | D3.1, D3.2 |
| PK-D2 | Filters and sorting | M | AP2 | F1.1, F2.1 |
| PK-D5 | Shrinking, lines and catch-up | M | – | D1.1, S1.2 |

**Wave 3.2**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-P7 | State, split, links | M | P6, T8 | P1.3, P1.4, X1.1, X2.1 |
| PK-P9 | Project queries | M | P2 | P1.1 |
| PK-T10 | Tasks screen | M | T9, AP1, AP2, M3, AP7, D2 | T1.1, T1.3 |
| PK-T3 | Alarms | L | T4, T8 | T2.1, T3.1 |
| PK-AP6 | Today | M | AP1, AP2, AP4, AP5, D1, D5 | S4.1, S1.1 |

**Wave 3.3**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-P10 | The Projects list | M | P9, AP1, AP2, AP7, D2 | P1.1 |
| PK-P14 | Night: sleep, fade, split | L | P3, P7, R4 | P1.2, P1.3, X1.2 |
| PK-T11 | Next card and time section | M | T8, T10 | H4.1, T2.1, T2.2 |
| PK-T12 | Ringing and running timers | L | T3 | T2.1 |

**Wave 3.4**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-P11 | One project | M | P7, P8, P10, AP1 | P1.2, P2.1, P2.3, P3.1 |

**Wave 3.5**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-P12 | Decision cards and sheets | M | P11 | P1.3, P1.4, P2.2 |

**Wave 3.6**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-Q6 | Moments: sharing and coming back | M | Q4, N9, N10, P11, P12 | N1.1, P2.1 |

## Stage 4: Research by rules

**Wave 4.1**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-P5 | Link guesses and lessons | S | P2 | X1.1, X2.1 |
| PK-R10 | Items into findings | M | R8 | R3.1, R1.4 |
| PK-R12 | Dig rules | S | – | R1.2 |
| PK-TP1 | A plan from a sentence | M | – | R2.1 |
| PK-TP2 | Corrections and plain words | M | T1 | R2.2 |
| PK-TP4 | Repository facts and lines by kind | M | CH1 | I1.1, I1.2, I2.1, I3.1, I4.1 |
| PK-TP5 | Shifts, accounts and opinion | M | – | I3.1, I4.2, I6.1 |
| PK-CH3 | Forums and what counts as new | S | CH1 | I7.1 |
| PK-CH5 | Videos and transcripts | M | R1 | I7.2 |
| PK-CH7 | Confirm and unsubscribe rules | S | – | I8.3 |
| PK-CH8 | Splitting an issue | M | – | I8.2 |
| PK-CH9 | The mailbox | M | – | I8.1 |
| PK-CH11 | Adding and listing sources | M | CH4, AP2, AP1 | I7.1, I7.2 |
| PK-R24 | Lists that aren't feeds | M | CH1 | R1.1 |
| PK-D3 | Bringing skipped things back | S | – | D2.1 |
| PK-D4 | Likes and left closed | S | – | L1.1, L1.2, L2.1 |
| PK-D8 | Opening, saving, dismissing | M | – | L1.1, D4.1 |
| PK-D10 | What the screens watch | M | D2 | D4.1, F1.1, F3.1 |
| PK-O2 | Plan and fit score | S | – | O1.1, O2.1 |
| PK-Q3 | Made-up feeds | S | CH1 | I7.1 |

**Wave 4.2**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-P15 | Night: suggest links | M | P5, P9, R4 | X1.1 |
| PK-R11 | The card | M | R10, TP4 | R3.1, R3.2, R1.4 |
| PK-R20 | Sources I picked | M | R4, R8, CH1, CH3, R24, R22 | R1.1, R1.3 |
| PK-TP3 | Topic actions | M | TP1, TP2, M3, M4, O2 | R2.1, R2.2, I6.1 |
| PK-TP6 | Pausing, ending, suggesting, watching | M | TP1 | R2.2, I1.1, I3.1, I5.1, I6.2 |
| PK-TP8 | After a look | L | TP4, TP5, R1, R4, M3, R22 | I1.2, I3.1, I4.2 |
| PK-CH6 | Reading a long one | M | CH5, M3 | I7.2 |
| PK-CH10 | Mail into items | L | CH4, CH7, CH8, CH9, R4, M2, M3, R22 | I7.3, I8.1, I8.2, I8.3 |
| PK-D6 | Arranging a digest | M | D3, D5 | D3.1, D3.3, D5.1, D5.2, L2.3 |
| PK-D9 | More, less, corrections | M | D4, D8 | L1.2, L2.2 |
| PK-Q13 | Made-up newsletters | S | CH8 | I8.2 |

**Wave 4.3**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-R13 | Looking | M | R3, R4, R23, TP6, M1 | R1.1, R1.3 |
| PK-TP7 | The nightly care of topics | L | TP3, TP6, R4 | I5.1, I6.1, I6.2 |
| PK-TP9 | The plan sheet | M | TP3, AP2, AP1 | R2.1 |
| PK-CH12 | Newsletters on screen | M | CH10, CH11, D1 | I8.1, I8.2, I8.3 |
| PK-D11 | Building and saving | L | D6, D8, D9, D10, T9 | D1.1, D2.1, D5.1, S1.2 |

**Wave 4.4**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-P13 | Suggestions and offers | M | P5, P11, TP7, TP9, D1 | P1.1, X1.1, X2.1 |
| PK-R14 | Judge, read, cards | M | R2, R11, R13, R20, TP4, TP8, CH6, CH10, P5 | R3.1, R4.1 |
| PK-TP10 | Following | M | TP9, AP1, A1 | I5.1, I5.2, I5.3 |
| PK-D12 | Opened and left | M | D4, D11 | L1.2, S1.2 |
| PK-D17 | The night's two steps | L | D11, R4 | D5.1, L2.1 |

**Wave 4.5**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-T13 | Big news every two hours | M | T4, T6, R14, M4 | T3.2 |
| PK-R15 | Running a dig | M | R12, R14, P4 | R1.2 |
| PK-R17 | The night on the phone | L | R4, T3, R14 | R1.1 |

**Wave 4.6**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-R16 | The five actions | M | R15 | R1.2, R1.3, R3.2, R4.2 |

**Wave 4.7**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-R21 | What a card's taps do | S | D1, R16, CH6, T8 | R2.1 |
| PK-R18 | Digs and looks I start | M | R16, R17, TP8, D11 | R1.2, R1.3, R3.2 |

**Wave 4.8**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-D13 | The digest screen | M | D1, D10, D12, AP1, R21 | D3.1, D3.3, F3.1 |
| PK-D15 | All findings | M | D1, D10, R21, AP1 | F1.1, F2.1 |

**Wave 4.9**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-R19 | A source's page | M | R16, AP2, D10, D13, CH4 | R4.2 |
| PK-TP11 | A topic's screen | M | TP3, D1, TP9, AP1, D13, R21 | R2.2, I5.2, I6.1 |
| PK-D14 | Older digests, catch-up view | M | D13, D15 | D4.1, S1.2 |
| PK-Q5 | Play | L | Q2, Q3, Q4, Q13, R4, M2, M3, CH9, AP6, D13 | R1.1 |

**Wave 4.10**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-Q7 | Moments: research | M | Q5, Q6, R14, D14, D17, TP9, P13, P15 | D5.1, R2.1, S1.2, X1.1 |
| PK-Q10 | Fourteen nights | M | Q5, R14, CH10, D17, TP7 | R1.1, D1.1 |

## Stage 5: AI on top

**Wave 5.1**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-P16 | The outside check | L | P4, P11, R3, R4, R14, R23 | P2.2 |
| PK-A3 | What a line is | M | T1, T2 | S3.1 |
| PK-A4 | Guarding what AI asks to do | S | – | S3.1 |
| PK-A10 | The night's waiting step | S | A1, M3, R4 | S1.5 |
| PK-M5 | Money figures and the AI and money page | M | M1, M3 | C1.2 |
| PK-M7 | Low-money line and catching up | S | M1, M3, R4, D1, AP4 | C2.1, C2.2 |

**Wave 5.2**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-P17 | In short, by AI | S | P11, M3, M4, P16 | P2.1 |
| PK-A5 | Running a typed line | M | A2, A3, A4, M3, M4, O2, TP3, T7 | S3.1, S3.4 |
| PK-M6 | Keys for AI and search page | M | M2, M5 | C1.2, C3.4 |

**Wave 5.3**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-DK11 | What changed in my repositories | M | R1, R4, P11, P17, R22 | N2.2 |
| PK-A8 | The box screen | M | A5, A6, AP1, AP2, D1, D15, N7, TP9 | S3.1, S3.3, S3.5 |
| PK-M8 | No keys in files, no job without rules | S | M2, M3, M4, N1, A5 | C4.1, C3.2, C3.4 |
| PK-Q9 | Hostile texts | L | Q5, CH6, CH10, A5, N8, DK4, D17 | S3.4 |

## Stage 6: Learning, opportunities and ideas for posts

**Wave 6.1**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-D16 | What it thinks I like | S | D9, AP1 | L2.2 |
| PK-O1 | Profile keys, conditions and hints | M | – | O2.1, O2.4 |
| PK-O3 | Rupees, deadlines, still open | M | M1, R2 | O2.2, O2.5 |
| PK-O5 | Gaps from complaints | S | – | O1.2 |
| PK-PO1 | Places and fit | S | – | A2.1 |
| PK-PO2 | Urgency and repeats | S | – | A2.3, A1.3 |

**Wave 6.2**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-O4 | Readers for lists and pages | M | CH1, R2, O3 | O1.2 |
| PK-O6 | The two actions | M | O1 | O2.3, O2.4 |
| PK-PO3 | Ideas by rules, and the digest's section | M | PO1, PO2 | A1.1, A1.4 |
| PK-PO5 | Keeping, turning down, places | M | PO1 | A1.3, A2.2 |

**Wave 6.3**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-O7 | The list and the card | M | O6, D1, AP1, D2 | O2.1, O2.3 |
| PK-O8 | My profile | S | O6, AP1 | O2.4 |
| PK-O9 | The hunt in the night | L | O2, O4, O5, R1, R3, R4, R23 | O1.2 |
| PK-PO4 | Gathering material safely | M | PO3, M4 | A1.1, A1.2 |

**Wave 6.4**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-O10 | Checks, AI and suggestions | L | O3, O9, M3, M4 | O2.1, O2.2, O2.4 |
| PK-PO6 | Making ideas | M | PO2, PO4, PO5, M3 | A1.1, A1.4, A2.1, A2.3 |
| PK-PO8 | The list and the card | M | PO4, PO5, AP2, AP7, D2 | A1.3, A1.4, A2.2 |

**Wave 6.5**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-N21 | The notes list, and the rest of More | M | N10, N20, PO8, D2, TP9 | N1.4 |
| PK-PO7 | Night, fading and the guard | L | PO6, R4 | A1.1, A1.2, A1.3 |
| PK-PO9 | Places and formats | S | PO8 | A2.2 |

**Wave 6.6**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-Q8 | Moments: money and posts | M | Q7, M7, T3, PO7, PO8 | C2.1, A1.1, A1.2 |
| PK-Q11 | The longer runs | L | Q10, D12, P14, O10, PO7, M7 | S1.4, C1.1, C4.1, R3.2 |

## Stage 7: Goals, habits and study

**Wave 7.1**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-G1 | Habit sums | S | – | H2.1 |
| PK-G2 | FSRS | S | – | H3.1 |
| PK-G3 | Study time and fill the gap | M | – | H3.1 |
| PK-AP19 | How it's going | S | AP5, AP1 | B3.3 |

**Wave 7.2**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-G4 | Goal and habit actions | M | G1 | H1.1, H2.1 |
| PK-AP18 | Log and status, put together | M | AP10, AP19, A9, M5, M6, N13, DK5, O8, D16 | B3.3, S2.1 |

**Wave 7.3**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-G5 | Study actions | M | G2, G4 | H3.1 |

**Wave 7.4**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-G6 | Growth queries | M | G3, G5 | H1.1, H2.1, H3.1 |

**Wave 7.5**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-G7 | Goal screens | M | G6, AP1, AP2, TP9 | H1.1 |
| PK-G10 | Making questions at night | L | G3, G6, M3, M4, R4 | H3.1 |

**Wave 7.6**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-G8 | Habits sheet | M | G7 | H2.1 |

**Wave 7.7**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-G9 | Study screen | M | G6, AP1, AP7, G8 | H3.1 |
| PK-AP17 | Today, put together | M | AP6, AP19, T11, CH12, G8, P13, D12, D14, A1 | S4.1, S1.4 |

**Wave 7.8**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-P18 | One project, put together | M | P12, P13, P17, T11, G8, G9, N13, TP9, A9 | P1.1 |
| PK-TP12 | Following, put together | S | TP10, CH11, CH12, O7, R16, AP7, TP11, G9 | I5.1 |

**Wave 7.9: small comforts.** They hang on nothing else in this stage and can be built any time after the packages they name.

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-K1 | Selected text, and nothing twice | M | N9 | K1.1 |
| PK-K2 | What to do with it | S | K1, T1 | K1.2 |
| PK-K3 | A new note from anywhere | M | K2, AP10 | K1.3 |
| PK-K4 | Buttons on notifications | M | T3 | K2.1 |
| PK-K5 | My day on the home screen | M | K3, K4, AP6 | K2.2 |
| PK-K6 | Pull a task aside, pass things on | M | T10, N10, P11, D1 | K2.3, K2.4 |
| PK-K7 | Back to where I was | S | AP6 | K2.5 |

## Stage 8: The whole app

**Wave 8.1**

| Package | What | Size | After | Covers |
| --- | --- | --- | --- | --- |
| PK-Q12 | Speed | M | Q4, Q5, A2, D10, P9, TP10, N12 | F3.1 |
