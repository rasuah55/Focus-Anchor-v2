# Coverage

Every point of the intent document has a number (`reference/intent-points.md`), and every number is covered by a requirement. `python tools/check_prd.py` fails when one isn't.

## The points about the process

E and W are about how the app comes about, not about what it does.

| Point | Where it is taken care of |
| --- | --- |
| E1-01 Projects that run a whole life | `research/returning-and-look.md`, `research/rules-from-projects.md`: what was worth taking went into the areas |
| E2-01 Open-source intelligence | `research/rules-from-projects.md`: judging claims apart from sources, same-owner sites count once (`05-rules.md`, 4) |
| E3-01 Public projects that lean on rules | `research/rules-from-projects.md`: the shared rules in `05-rules.md` |
| W1-01 Back and forth | `00-START-HERE.md`: a package that doesn't work out goes back; the higher document gets fixed first |
| W1-02, W1-03 Planning grows; research, PRD, areas, build | This folder: research, shared documents, 14 areas, build plan |
| W1-04 Design as carefully as features | `07-screens.md`, the drawings, and pictures of every screen in every state as part of its package |
| W2-01 Built in stages; I test once, at the end | `10-build-plan.md` |
| W2-02 Every idea is in, or its change has a reason | This page and `11-decisions.md` |
| W2-03 A reviewer gets through the seven moments without help | `09-tests.md`, the seven moments: a walk-through each |
| W2-04 Works without AI, internet and money | Two labels in every requirement; `09-tests.md`, pretend months |
| W2-05 Everything it did by itself can be undone | `03-data.md`, Undo; U1.1, U1.2 |
| W2-06 All notes arrive; a backup restores | N4.1, N3.2, N2.6 |
| W2-07 Three pretend months stay calm | `09-tests.md`, pretend months |
| W2-08 A normal month under ₹2,000 | C1.1; `06-ai.md`, Money; `09-tests.md` |
| W3-01, W3-02 The first version does all of it; detail comes first | Nothing is put off to a later version; the few bonuses are named in `01-product.md` |
| W3-03 Claude Code builds it | `00-START-HERE.md`, `10-build-plan.md` |
| W3-04 The frame gets filled once research is done | Done on 22 December 2026 |
| W3-05 New ideas wait for the next version | `01-product.md`, Scope |
| W3-06 Building and testing within ₹2,000; months are played back; other phones remotely | `09-tests.md`: `Play`, saved answers, remote phones |

<!-- From here on written by tools/make_lists.py -->

## Every point and the requirements that cover it

| Idea | Points → requirements |
| --- | --- |
| **N1** One place for every note | 01 → N1.1 · 02 → N1.1 · 03 → N1.3 · 04 → N1.1 · 05 → N1.2 · 06 → N1.3 · 07 → N1.4 · 08 → N1.2 · 09 → N1.5 · 10 → N1.5, S3.2, S3.5 · 11 → N1.6 · 12 → N1.1, N1.7 |
| **N2** Syncing to my desktop through GitHub | 01 → N2.1 · 02 → N2.1 · 03 → N2.1, N2.6 · 04 → N2.4 · 05 → N2.3, N2.5 · 06 → N2.7 · 07 → N2.2 |
| **N3** Getting notes back out | 01 → N3.1 · 02 → N3.2 · 03 → N3.1 · 04 → N3.2 · 05 → N3.2, N2.6 · 06 → N3.1 |
| **N4** Bringing in my Google Keep notes | 01 → N4.1 · 02 → N4.1 · 03 → N4.1 · 04 → N4.1 |
| **P1** Projects that keep growing | 01 → P1.1 · 02 → P1.1 · 03 → P1.1, P1.2 · 04 → P1.2 · 05 → P1.3 · 06 → P1.3 · 07 → P1.3 · 08 → P1.4 · 09 → B3.4 |
| **P2** Picking one up months later | 01 → P2.1 · 02 → P2.2 · 03 → P2.1 · 04 → P2.1 · 05 → P2.2 · 06 → P2.1 · 07 → P2.1 · 08 → P2.3 · 09 → P2.2 |
| **P3** Adding to a project, wherever its work happens | 01 → P3.1 · 02 → P3.1 · 03 → P3.1 · 04 → P3.1 |
| **R1** Searches that run in the background | 01 → R1.1 · 02 → R1.2 · 03 → R1.1 · 04 → R1.2 · 05 → R1.3 · 06 → R1.1 · 07 → R1.2 · 08 → R1.4 · 09 → R1.2 |
| **R2** Very little input from me | 01 → R2.1 · 02 → R2.1 · 03 → R2.2 · 04 → R2.1 · 05 → R2.1 · 06 → R2.2 · 07 → R2.2 · 08 → R2.1 |
| **R3** Much better than the current radar | 01 → R3.1 · 02 → R3.1 · 03 → R3.1 · 04 → R3.1 · 05 → R3.1 · 06 → R1.1 · 07 → R3.1 · 08 → R3.1 · 09 → R3.1 · 10 → R3.2 |
| **R4** Trusted sources first | 01 → R4.1 · 02 → R4.1 · 03 → R4.2 · 04 → R4.1 · 05 → R4.2 · 06 → R4.1 |
| **I1** New GitHub repositories | 01 → I1.1 · 02 → I1.1 · 03 → I1.1 · 04 → I1.1 · 05 → I1.2 |
| **I2** New apps, on Android or iOS | 01 → I2.1 · 02 → I2.1 · 03 → I2.1 · 04 → I2.1 |
| **I3** Finance | 01 → I3.1 · 02 → I3.1 · 03 → I3.1 · 04 → I3.1 · 05 → I3.1 |
| **I4** Tech and AI | 01 → I4.1 · 02 → I4.2 · 03 → I4.1 · 04 → I4.1 · 05 → I4.1 · 06 → I4.2 |
| **I5** Everything else I want to keep up with | 01 → I5.1 · 02 → I5.1 · 03 → I5.1 · 04 → I5.2 · 05 → I5.1 · 06 → I5.3, B3.4 |
| **I6** For a while, paused, or stopped | 01 → I6.1 · 02 → I6.2 · 03 → I6.1 · 04 → I6.1 · 05 → I6.1 · 06 → I6.2 · 07 → I6.2 |
| **I7** Channels, blogs, podcasts and forums I pick | 01 → I7.1 · 02 → I7.1 · 03 → I7.1 · 04 → I7.2 · 05 → I7.2 · 06 → I7.2 · 07 → I7.3 |
| **I8** Newsletters | 01 → I8.1 · 02 → I8.1 · 03 → I8.3 · 04 → I8.2 · 05 → I8.1 · 06 → I8.3 · 07 → I8.1 |
| **O1** Starting from anything | 01 → O1.1 · 02 → O1.2 · 03 → O1.2 · 04 → O1.2 · 05 → O1.2 · 06 → O1.2 · 07 → O1.2 · 08 → O1.1 · 09 → O1.1 |
| **O2** Judging what fits me | 01 → O2.1 · 02 → O2.1 · 03 → O2.4, B3.4 · 04 → O2.1 · 05 → O2.2 · 06 → O2.1 · 07 → O2.2 · 08 → O2.3 · 09 → O2.4 · 10 → O2.3 · 11 → O2.5 |
| **A1** Ideas from what I’m doing | 01 → A1.1 · 02 → A1.1 · 03 → A1.4 · 04 → A1.1 · 05 → A1.1, A1.2 · 06 → A1.1 · 07 → A1.3 · 08 → A1.3 · 09 → A1.2 · 10 → A1.3 · 11 → A1.1 · 12 → A1.4 |
| **A2** Where each idea can go | 01 → A2.1 · 02 → A2.1, A2.2 · 03 → A2.3 · 04 → A2.1 · 05 → A2.1 · 06 → A2.3 · 07 → A2.2 · 08 → A1.3 · 09 → A2.2 |
| **D1** Unread results get shorter | 01 → D1.1 · 02 → D1.1 · 03 → D1.1 · 04 → D1.1 · 05 → D1.1 · 06 → D1.1 |
| **D2** Important things come back | 01 → D2.1 · 02 → D2.1 · 03 → D2.1 · 04 → D2.1 |
| **D3** Nothing left out, nearly everything folded | 01 → D3.1 · 02 → D3.1 · 03 → D3.3 · 04 → D3.1 · 05 → D3.1 · 06 → D3.2 · 07 → D3.1 · 08 → D3.1 · 09 → D3.3 · 10 → D3.1 |
| **D4** Older digests and full versions | 01 → D4.1 · 02 → D4.1 · 03 → D4.1 |
| **D5** Daily, with exceptions | 01 → D5.1 · 02 → D5.2 · 03 → D5.1 · 04 → D5.1 · 05 → D5.1 · 06 → D5.2 |
| **L1** Noticing what I engage with | 01 → L1.1 · 02 → L1.1 · 03 → L1.2 · 04 → L1.1, L1.2 · 05 → L1.1 |
| **L2** Showing more of one thing and less of another | 01 → L2.1 · 02 → L2.1 · 03 → L2.1 · 04 → L2.3 · 05 → L2.2 · 06 → L2.1 |
| **F1** Filter | 01 → F1.1 · 02 → F1.1 · 03 → F1.1 |
| **F2** Sort | 01 → F2.1 · 02 → F2.1 · 03 → F2.1 |
| **F3** Jump to a section | 01 → F3.1 · 02 → F3.1 · 03 → F3.1, S3.5 |
| **X1** A finding can help several projects | 01 → X1.1 · 02 → X1.1, X1.2 · 03 → X1.1 · 04 → X1.1 |
| **X2** One project’s results can help others | 01 → X2.1 · 02 → X2.1 · 03 → X2.1 |
| **X3** Research for one project feeds the rest | 01 → X3.1 · 02 → X3.1 · 03 → X1.2, X3.1 |
| **T1** Several things at once | 01 → T1.1 · 02 → T1.2 · 03 → T1.1 · 04 → T1.2 · 05 → T1.3 · 06 → T1.1, T1.3 |
| **T2** Timers | 01 → T2.1, T2.2 · 02 → T2.1 · 03 → T2.1 · 04 → T2.1 · 05 → T2.2 |
| **T3** Notifications | 01 → T3.1 · 02 → T3.1 · 03 → T3.2 · 04 → T3.3 · 05 → T3.1 · 06 → T3.4 · 07 → T3.1 |
| **H1** Goals with milestones | 01 → H1.1 · 02 → H1.1 |
| **H2** Habits | 01 → H2.1 · 02 → H2.1 |
| **H3** Study prompts | 01 → H3.1 · 02 → H3.1 |
| **H4** Pick for me | 01 → H4.1 · 02 → H4.1 |
| **U1** A log where everything can be undone | 01 → U1.1 · 02 → U1.1 · 03 → U1.1 · 04 → U1.3 · 05 → U1.3 · 06 → U1.1 · 07 → U1.2 |
| **S1** Simple enough to keep using | 01 → S1.3, S1.4 · 02 → S1.4 · 03 → S1.5, S1.4 · 04 → S1.1 · 05 → S1.4 · 06 → S1.2, S4.1 · 07 → S1.4 · 08 → S1.5, S1.4 |
| **S2** Layers, designed with care | 01 → S2.1 · 02 → S2.1 · 03 → S2.1 · 04 → S2.1 · 05 → S5.1 · 06 → S3.5, S2.1 |
| **S3** An in-app AI that can do everything the app can | 01 → S3.1 · 02 → S3.1 · 03 → S3.1 · 04 → S3.1 · 05 → S3.1 · 06 → S3.1 · 07 → S3.2 · 08 → S3.2 · 09 → S3.2 · 10 → S3.1 · 11 → S3.1 · 12 → S3.2 · 13 → S3.3 · 14 → S3.4 |
| **S4** The first screen | 01 → S4.1 · 02 → S4.1 · 03 → S4.1 · 04 → S4.1 · 05 → S3.1, S4.1 |
| **S5** Look and feel | 01 → S5.1 · 02 → S5.1 · 03 → S5.1 · 04 → S5.1 · 05 → S5.1 · 06 → S5.1 · 07 → S5.1 |
| **C1** At most ₹2,000 a month | 01 → C1.1 · 02 → C1.2 · 03 → C1.2 · 04 → C1.2 · 05 → C1.1 · 06 → C1.1 · 07 → C1.1 · 08 → C1.1 · 09 → C1.1 |
| **C2** Still useful when money is tight | 01 → C2.1 · 02 → C2.1 · 03 → C2.1 · 04 → C2.1 · 05 → C2.2 |
| **C3** Private by design | 01 → C3.1 · 02 → C3.2 · 03 → C3.3 · 04 → C3.2 · 05 → C3.2 · 06 → C3.2 · 07 → C3.2 · 08 → C3.2 · 09 → C3.4 · 10 → C3.1, C3.4 · 11 → C3.4 · 12 → C3.4 · 13 → C3.1, C3.4 · 14 → C3.1, C3.4 · 15 → C3.1 · 16 → C3.1, C3.3 |
| **C4** Plain rules before AI | 01 → C4.1 · 02 → C4.1 · 03 → C4.1 · 04 → C4.1 |
| **B1** A phone app | 01 → B1.1 · 02 → B1.1 · 03 → B1.1 · 04 → B1.1 · 05 → B1.1 · 06 → B1.2 |
| **B2** A new app, with FocusAnchor’s best parts | 01 → B2.1 · 02 → B2.1 · 03 → B2.1 · 04 → B2.1 · 05 → B2.1 · 06 → B2.1 |
| **B3** Looking after itself | 01 → B3.1 · 02 → B3.1 · 03 → B3.2 · 04 → B3.3 |

## Every requirement

| Requirement | | Area |
| --- | --- | --- |
| N1.1 Takes in text, links and photos in one step, from inside the app or by sharing to it | Must | `areas/notes.md` |
| N1.2 Saves each one word for word before anything else happens, with or without internet | Must | `areas/notes.md` |
| N1.3 Files it by itself, and picks out tasks and dates | Must | `areas/notes.md` |
| N1.4 Shows where it went, marks the ones it's unsure of, and learns from a one-tap fix | Must | `areas/notes.md` |
| N1.5 Keeps the text of a linked page, and makes the words in photos searchable | Should | `areas/notes.md` |
| N1.6 Lets me edit a note, and keeps simple formatting and checklists | Must | `areas/notes.md` |
| N1.7 Lets me add a line of my own to anything | Should | `areas/notes.md` |
| N2.1 Syncs to my desktop through a private repository that holds only encrypted data, and only until the desktop has it | Must | `areas/desktop.md` |
| N2.2 Reads what changed last in the repositories tied to my projects, without ever changing them | Bonus | `areas/desktop.md` |
| N2.3 A small program on my desktop, installed once, that runs by itself | Must | `areas/desktop.md` |
| N2.4 One folder on the desktop feeds the app | Must | `areas/desktop.md` |
| N2.5 Clears GitHub, and copes with a computer that's off for weeks | Must | `areas/desktop.md` |
| N2.6 The desktop's folder brings back a lost phone | Must | `areas/desktop.md` |
| N2.7 Shows when the desktop last got a copy, and says so when that was too long ago | Must | `areas/desktop.md` |
| N3.1 Lets me download every note, photo and project as ordinary files | Must | `areas/notes.md` |
| N3.2 Backs itself up on the phone, outside the app, and restores from that copy or the one on my desktop | Must | `areas/notes.md` |
| N4.1 Brings in my Google Keep notes with their tags and photos, and lists anything that didn't arrive | Must | `areas/notes.md` |
| P1.1 Holds 25 to 50 projects or more, each with everything in it | Must | `areas/projects.md` |
| P1.2 Lets a quiet project fall asleep, and wakes it when I come back | Should | `areas/projects.md` |
| P1.3 Copes with growth: a side branch, a changed purpose | Should | `areas/projects.md` |
| P1.4 Finishes or drops a project properly | Should | `areas/projects.md` |
| P2.1 Opens on where I left off, then the next step | Must | `areas/projects.md` |
| P2.2 Lets me trace decisions, with what changed since inside them | Must | `areas/projects.md` |
| P2.3 Says more the longer I've been away | Should | `areas/projects.md` |
| P3.1 Takes a one-line update and works out project and kind | Must | `areas/projects.md` |
| R1.1 Searches on every active topic by itself, while the app is closed | Must | `areas/research.md` |
| R1.2 Chooses a quick look or a proper dig, and digs when I ask | Must | `areas/research.md` |
| R1.3 Tries again when a search fails, and tells me only what stays broken | Should | `areas/research.md` |
| R1.4 Reads sources in other languages, and reports in English | Should | `areas/research.md` |
| R2.1 Turns one sentence into a filled-in plan that one tap approves | Must | `areas/topics.md` |
| R2.2 Sets how often and how deep to search by itself, and takes a correction | Must | `areas/topics.md` |
| R3.1 Reports what's new, why it matters to me and what's still unclear | Must | `areas/research.md` |
| R3.2 Ties every fact to its source, marks guesses, and redoes a card I report | Must | `areas/research.md` |
| R4.1 Puts trusted sources first and highlights the rest | Must | `areas/research.md` |
| R4.2 Judges trust topic by topic, and lets me trust or block a source | Should | `areas/research.md` |
| I1.1 Finds GitHub repositories that suit my projects and interests | Must | `areas/topics.md` |
| I1.2 Watches the ones I rely on for big releases or signs of being abandoned | Should | `areas/topics.md` |
| I2.1 Finds new apps tied to what I follow or a project's problem | Must | `areas/topics.md` |
| I3.1 Follows each finance subset as its own topic, with its own rhythm | Must | `areas/topics.md` |
| I4.1 Follows tech and AI: research, releases, techniques, projects and phones | Must | `areas/topics.md` |
| I4.2 Follows discussions, and how opinions are shifting | Must | `areas/topics.md` |
| I5.1 Adds any new area from one sentence, and now and then suggests one | Must | `areas/topics.md` |
| I5.2 Lets a big area hold smaller topics, opened up one at a time | Should | `areas/topics.md` |
| I5.3 Brings across the radars' interests and my profile as a start | Should | `areas/topics.md` |
| I6.1 Follows a topic for a while, pauses or stops it, and catches me up | Must | `areas/topics.md` |
| I6.2 Pauses a topic by itself, but rarely, and says so | Must | `areas/topics.md` |
| I7.1 Follows the channels, blogs, podcasts and forums I pick, from a link or a name | Must | `areas/channels.md` |
| I7.2 Says what a video or episode covers and whether it's worth my time | Should | `areas/channels.md` |
| I7.3 Suggests a source that keeps turning up in what I read | Should | `areas/channels.md` |
| I8.1 Takes in newsletters, through an address of its own | Must | `areas/channels.md` |
| I8.2 Splits an issue into its items, and keeps the whole issue readable | Should | `areas/channels.md` |
| I8.3 Shows a sign-up to confirm on Today, and stops a newsletter in one tap | Should | `areas/channels.md` |
| O1.1 Starts a search from any idea, project, interest or goal | Must | `areas/opportunities.md` |
| O1.2 Looks for all four kinds, each in its own way | Must | `areas/opportunities.md` |
| O2.1 Checks each one against my profile: whether I qualify, what's needed and by when | Must | `areas/opportunities.md` |
| O2.2 Says what it couldn't find out, and checks that it's still open | Should | `areas/opportunities.md` |
| O2.3 Keeps track of the ones I'm interested in, moves them up as a deadline nears, and learns from "not for me" | Should | `areas/opportunities.md` |
| O2.4 Shows me my profile, and suggests changes for me to approve | Should | `areas/opportunities.md` |
| O2.5 Shows pay, fees and prices in rupees with the original beside them, and deadlines in my own time | Should | `areas/opportunities.md` |
| A1.1 Comes up with ideas from my projects, notes and findings, and leaves the writing to me | Must | `areas/posts.md` |
| A1.2 Shows what each idea is based on, and never uses anything tagged sensitive | Must | `areas/posts.md` |
| A1.3 Keeps the ideas I like with my notes, learns from the ones I use, and lets the rest fade | Should | `areas/posts.md` |
| A1.4 Brings ideas when I ask, and in a section of the daily digest | Must | `areas/posts.md` |
| A2.1 Tags each idea with every place and format it suits | Must | `areas/posts.md` |
| A2.2 Lets me change the list of places and formats, and filter ideas by them | Should | `areas/posts.md` |
| A2.3 Tags how urgent each idea is, and what would have to change to use it later | Must | `areas/posts.md` |
| D1.1 Shortens what I didn't read, keeps its deadline and key facts, and adds it to the next digest | Must | `areas/digest.md` |
| D2.1 Brings back important things I skipped, and says why | Must | `areas/digest.md` |
| D3.1 Leaves nothing out: the top items first, the rest folded into sections and cards | Must | `areas/digest.md` |
| D3.2 Merges the same news from several places into one card | Should | `areas/digest.md` |
| D3.3 Lets me change the order, the folding and when it arrives | Must | `areas/digest.md` |
| D4.1 Keeps older digests, and the full version of everything with its sources | Must | `areas/digest.md` |
| D5.1 Arrives every day by the set time, with a slower rhythm for items that suit one | Must | `areas/digest.md` |
| D5.2 Covers enough to stand in for Claude's morning brief, apart from mail and calendar | Must | `areas/digest.md` |
| L1.1 Ranks by what I engage with, without ratings or surveys | Must | `areas/digest.md` |
| L1.2 Tells "no time" from "not interested", and acts at once when I ask for more or less | Should | `areas/digest.md` |
| L2.1 Shows more or less of a topic by itself, gradually, without hiding important news | Must | `areas/digest.md` |
| L2.2 Shows me what it thinks I care about, and lets me correct it | Should | `areas/digest.md` |
| L2.3 Keeps a little room for things outside my usual reading, marked as such | Should | `areas/digest.md` |
| F1.1 Filters everything by topic, project, kind, source, date, deadline, and read or unread | Must | `areas/digest.md` |
| F2.1 Sorts by relevance, importance, engagement or date, with a blend as the normal order | Must | `areas/digest.md` |
| F3.1 Jumps to any section, and searches the whole app from one box | Must | `areas/digest.md` |
| X1.1 Suggests links, and lets me approve several at once | Must | `areas/projects.md` |
| X1.2 Lets an ignored suggestion fade | Should | `areas/projects.md` |
| X2.1 Brings up what other projects taught me | Must | `areas/projects.md` |
| X3.1 Checks what it knows before searching, and keeps findings for later | Must | `areas/projects.md` |
| T1.1 Shows what needs doing across all projects in one short list | Must | `areas/tasks.md` |
| T1.2 Adds tasks alone only where I've allowed it, or when a deadline or opportunity calls for one | Must | `areas/tasks.md` |
| T1.3 Takes a task as one typed line, and offers to shrink, move or drop one that keeps slipping | Should | `areas/tasks.md` |
| T2.1 Runs countdowns, reminders and "check back" timers, several at once, while the app is closed | Must | `areas/tasks.md` |
| T2.2 Counts time spent on each project, and lets me add or correct it afterwards | Must | `areas/tasks.md` |
| T3.1 Notifies me only about deadlines, the digest, big news, and timers and reminders | Must | `areas/tasks.md` |
| T3.2 Works out what counts as big news for each topic | Must | `areas/tasks.md` |
| T3.3 Keeps quiet hours, and lets me switch each kind off by itself | Should | `areas/tasks.md` |
| T3.4 Shows problems and money warnings on Today, never as a notification | Should | `areas/tasks.md` |
| H1.1 Holds goals with milestones, with projects and topics under them | Must | `areas/growth.md` |
| H2.1 Tracks habits so that one missed day breaks nothing | Must | `areas/growth.md` |
| H3.1 Sends short study prompts, timed to when I really study | Must | `areas/growth.md` |
| H4.1 Picks one thing for me to do, with a reason | Must | `areas/tasks.md` |
| U1.1 A diary of everything, with undo | Must | `areas/assistant.md` |
| U1.2 What I delete comes back | Should | `areas/assistant.md` |
| U1.3 How much it does alone | Should | `areas/assistant.md` |
| S1.1 Is useful on the first day | Must | `areas/app.md` |
| S1.2 Shows one short catch-up after weeks away | Must | `areas/digest.md` |
| S1.3 Keeps parts I don't use out of sight | Should | `areas/app.md` |
| S1.4 Needs no upkeep, asks one thing at a time | Must | `areas/app.md` |
| S1.5 Nothing piles up waiting for a yes | Must | `areas/assistant.md` |
| S2.1 Three layers, settings on the thing itself | Must | `areas/app.md` |
| S3.1 One box that can do what I can | Must | `areas/assistant.md` |
| S3.2 Answers from my own things first | Should | `areas/assistant.md` |
| S3.3 Answers are kept | Should | `areas/assistant.md` |
| S3.4 What it reads is never an instruction | Must | `areas/assistant.md` |
| S3.5 Finds anything from the same box | Must | `areas/assistant.md` |
| S4.1 Opens on where things stand | Must | `areas/app.md` |
| S5.1 Calm, readable, one-handed | Must | `areas/app.md` |
| C1.1 Never over the month's limit | Must | `areas/money-privacy.md` |
| C1.2 What was spent, and the knobs | Must | `areas/money-privacy.md` |
| C2.1 Keeps working with little or no money | Must | `areas/money-privacy.md` |
| C2.2 Catches up when there's money again | Should | `areas/money-privacy.md` |
| C3.1 Only providers that keep nothing, in rotation | Must | `areas/money-privacy.md` |
| C3.2 Sensitive only when I tag it, then kept apart | Must | `areas/money-privacy.md` |
| C3.3 Similar queries to one provider | Bonus | `areas/money-privacy.md` |
| C3.4 What may leave the phone; keys stay | Must | `areas/money-privacy.md` |
| C4.1 Every job works without AI | Must | `areas/money-privacy.md` |
| B1.1 Any recent phone, works closed and offline, takes shares | Must | `areas/app.md` |
| B1.2 First start asks one thing at a time | Must | `areas/app.md` |
| B2.1 New repository, FocusAnchor's best parts | Should | `areas/app.md` |
| B3.1 Switches by itself, reports what it can't fix | Must | `areas/app.md` |
| B3.2 Updates keep my notes safe | Must | `areas/app.md` |
| B3.3 Shows whether everything is running | Must | `areas/app.md` |
| B3.4 Brings my lists in from files | Must | `areas/app.md` |
