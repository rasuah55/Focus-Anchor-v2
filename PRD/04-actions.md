# Actions

Everything that can be done to my data, one line each. The classes with their fields are in `starter/core/…/action/Action.kt`; in an `Edit…` action, null means "leave it as it is". Buttons, the app's own rules and the in-app AI all go through one door: `runner.run(action, by, why)`.

- **The line** goes into the log, and onto the screen with **Undo**. **Undo** says whether it can be taken back.
- **Who:** *me* = a button, or something I typed in the box. *The app* = also by itself, within "What the app may do alone" in `01-product.md` and my `alone.*` settings, always with a reason in the log. *The in-app AI* = when I ask it to, in words. It checks with me first in the four cases of `06-ai.md`. It never answers a question that waits for my yes, and never runs what only makes sense from a screen or the night (`NOT_FOR_AI`).
- What isn't in this list can't be done by anyone: signing up, applying, buying, posting, sending, or going over the monthly limit.

<!-- From here on written by tools/make_lists.py -->

## Notes

| Action | What it changes | The line | Undo | Who |
| --- | --- | --- | --- | --- |
| `AddNote` | `note`, `photo`, `page`, links, a `signal` | "Saved a note" | Yes | me, the in-app AI |
| `EditNote` | `note.text` | "Edited a note" | Yes | me, the in-app AI |
| `FileNote` | `note.filing`, `IN` links | "Filed under Photo book" | Yes | me, the app, the in-app AI |
| `BackUp` | files in the backup folder | "Backed up 812 notes and 240 photos" | Never | me, the app, the in-app AI |

## Desktop

| Action | What it changes | The line | Undo | Who |
| --- | --- | --- | --- | --- |
| `SendToDesktop` | files on GitHub, counters | "Sent. Your desktop takes it from here." Not logged | None | me, the app, the in-app AI |

## Projects

| Action | What it changes | The line | Undo | Who |
| --- | --- | --- | --- | --- |
| `AddProject` | Project, `MADE_FROM` | "Started Photo book" | Yes | me, the in-app AI |
| `EditProject` | Fields, `project_change` | "Changed Photo book" | Yes | me, the in-app AI |
| `SetProjectState` | State | "Put Photo book to sleep", "Woke Photo book", "Finished Photo book", "Dropped Photo book", "Opened Photo book again" | Yes | me, the app, the in-app AI |
| `SetNextStep` | `nextStep`, work ("" empties) | "Next step for Photo book: order paper" | Yes | me, the in-app AI |
| `SplitProject` | P1.3 | "Made Drip irrigation from Balcony garden" | Yes | me, the in-app AI |
| `AddDecision` | Decision, work | "Decided: Clay pots" | Yes | me, the in-app AI |
| `EditDecision` | Fields, state; `REPLACED` + choice | "Changed a decision", "Replaced a decision" | Yes | me, the in-app AI |
| `LinkFinding` | `HELPS`, `CHANGES` | "Linked a finding to Photo book" | Yes | me, the in-app AI |
| `UnlinkFinding` | `DECLINED` or unlinked | "Didn't link a finding to Photo book" | Yes | me, the in-app AI |
| `LinkProjects` | `TEACHES`, on or off | "Linked Photo book to Balcony garden" | Yes | me, the in-app AI |

## Tasks, timers and notifications

| Action | What it changes | The line | Undo | Who |
| --- | --- | --- | --- | --- |
| `AddTask` | tasks | "Added a task" (by app: ": Send the form") | Yes | me, the app, the in-app AI |
| `EditTask` | fields, `putOff` | "Changed a task", "Moved: X" | Yes | me, the in-app AI |
| `SetTaskState` | state | "Done: X", "Started: X", "Let go: X", "Opened again: X" | Yes | me, the in-app AI |
| `SplitTask` | child tasks | "Added 3 smaller steps" | Yes | me, the in-app AI |
| `StartCountdown` | timer, task | "Started 25 minutes on X" | Yes | me, the in-app AI |
| `StartWork` | timer | "Started timing Photo book" | Yes | me, the in-app AI |
| `SetReminder` | timer | "Reminder set for Friday, 14:00" | Yes | me, the in-app AI |
| `MoveReminder` | timer | "Reminder moved to Saturday, 10:00" | Yes | me, the in-app AI |
| `CheckBack` | timer | "Check back on 18 January" | Yes | me, the in-app AI |
| `PauseTimer` | timer | "Paused" | Yes | me, the in-app AI |
| `ResumeTimer` | timer | "Going again" | Yes | me, the app, the in-app AI |
| `StopTimer` | timer, time | "Stopped. 25 minutes on Photo book", "Stopped" | Yes, unless it ended itself | me, the in-app AI |
| `AddTime` | time | "Added 25 minutes to Photo book" | Yes | me, the in-app AI |
| `EditTime` | time | "Changed time to 40 minutes" | Yes | me, the in-app AI |

## Research

| Action | What it changes | The line | Undo | Who |
| --- | --- | --- | --- | --- |
| `DigDeeper` | A dig, `lastDigAt` | "Started digging into gold" | No | me, the app, the in-app AI |
| `LookUpOnce` | `QUESTION` topic, id from its words | "Looking up: Are clay pots frost safe" | No | me, the in-app AI |
| `CheckNow` | A look | "Looking for news about gold" | No | me, the app, the in-app AI |
| `ReportFinding` | `reportedAt`, rewrite | "You reported a card" | No | me, the in-app AI |
| `JudgeSource` | `myRule`, unread findings | "Blocked Printly blog" | Yes | me, the app, the in-app AI |

## Topics

| Action | What it changes | The line | Undo | Who |
| --- | --- | --- | --- | --- |
| `PlanTopic` | new topic, `FOR` link | "Planned What moves gold" | Yes | me, the in-app AI |
| `StartTopic` | state, plan, sources, area | "Following What moves gold" | Yes | me, the in-app AI |
| `EditTopic` | title, plan, `parentId`, `everyDays` (both) | "Changed What moves gold" | Yes | me, the app, the in-app AI |
| `CorrectTopic` | plan | R2.2 | Yes | me, the in-app AI |
| `PauseTopic` | state, `resumeOn`, why | "Paused phones" | Yes | me, the app, the in-app AI |
| `ResumeTopic` | state, next look | "Following phones again" | Yes | me, the app, the in-app AI |
| `StopTopic` | state, asks | "Stopped following phones" | Yes | me, the app, the in-app AI |

## Channels

| Action | What it changes | The line | Undo | Who |
| --- | --- | --- | --- | --- |
| `FollowSource` | new or revived source, `LOOKS_IN` link | "Following Fireship" | Yes | me, the in-app AI |
| `StopSource` | `state = STOPPED` | "Stopped Fireship" | Yes, apart from an unsubscribe | me, the in-app AI |

## Digest

| Action | What it changes | The line | Undo | Who |
| --- | --- | --- | --- | --- |
| `OpenFinding` | `openedAt`, `READ`, `OPENED`; drops `LEFT_CLOSED` | Not logged | No | me, the in-app AI |
| `DismissFinding` | `DISMISSED`, signal | "Won't show “Fellowship for climate writers” again" | Yes | me, the in-app AI |
| `SaveFinding` | note, `USED`, signal | "Saved “…” as a note" | Yes | me, the in-app AI |
| `MoreLikeThis` | signal, weights, rhythm | "More like this from now on" | Yes | me, the in-app AI |
| `LessLikeThis` | the same | "Less of this from now on" | Yes | me, the in-app AI |
| `SetTaste` | one `taste` row | "Set gold to More" | Yes | me, the app, the in-app AI |
| `BuildDigest` | digest, forms, returns | "Brought back 2 things I'd skipped" | Returns | me, the app, the in-app AI |
| `ClearDigests` | bins digests | "Cleared 212 old digests" | Yes | me, the in-app AI |

## Opportunities

| Action | What it changes | The line | Undo | Who |
| --- | --- | --- | --- | --- |
| `SetOpportunity` | `opportunity.state`; task and signal as in O2.3 | "Interested in Small Grants Fund" | Yes | me, the in-app AI |
| `SetProfile` | one `profile_fact` | "Saved to your profile: Skills" | Yes | me, the in-app AI |

## Ideas for posts

| Action | What it changes | The line | Undo | Who |
| --- | --- | --- | --- | --- |
| `SuggestPosts` | new `post_idea` rows and `BASED_ON` links | "Came up with 6 ideas for posts" | Yes | me, the app, the in-app AI |
| `SetPostIdea` | `post_idea.state`; **Keep** adds a note | "Kept an idea for a post" | Yes | me, the in-app AI |
| `SetPostPlace` | one `post_place` | "Added a place for posts" | Yes | me, the in-app AI |

## Goals, habits and study

| Action | What it changes | The line | Undo | Who |
| --- | --- | --- | --- | --- |
| `AddGoal` | goal, milestones | "Added a goal: X" | Yes | me, the in-app AI |
| `EditGoal` | title, why, date, state | "Changed a goal" | Yes | me, the in-app AI |
| `AddMilestone` | milestone, last place | "Added a milestone" | Yes | me, the in-app AI |
| `TickMilestone` | `doneAt` | "Done: X" / "Not done yet: X" | Yes | me, the in-app AI |
| `PutUnderGoal` | `UNDER` link | "Put X under Y" / "Took X out of Y" | Yes | me, the in-app AI |
| `AddHabit` | habit, links | "Added a habit: X" | Yes | me, the in-app AI |
| `EditHabit` | habit | "Changed a habit" | Yes | me, the in-app AI |
| `TickHabit` | habit day | "Ticked X" / "Unticked X" | Yes | me, the in-app AI |
| `BreakHabit` | habit break | "Break until 25 December" | Yes | me, the in-app AI |
| `AddStudy` | subject | "Added a study subject: X" | Yes | me, the in-app AI |
| `EditStudy` | subject | "Changed a study subject" | Yes | me, the in-app AI |
| `AnswerCard` | card, review | "Answered a study question" | Yes | me, the in-app AI |

## In-app AI, the box and the log

| Action | What it changes | The line | Undo | Who |
| --- | --- | --- | --- | --- |
| `Delete` | sets `deletedAt` (starter) | "Deleted a note" | Yes | me, the in-app AI |
| `BringBack` | clears `deletedAt` (starter) | "Brought back a note" | Yes | me, the in-app AI |
| `UndoEntry` | restores (starter), then `afterUndo` | "Undone" | No | me, the in-app AI |
| `AnswerAsk` | `ask` or `link` state; yes runs the action | "Said no: Link this to Photo book?" | Yes | me, the in-app AI |
| `SaveAnswer` | new `note`, `chatTurn.noteId` | "Saved an answer as a note" | Yes | me, the in-app AI |

## Money and privacy

| Action | What it changes | The line | Undo | Who |
| --- | --- | --- | --- | --- |
| `TagSensitive` | `sensitive` on a note, project or topic (starter) | "Marked as sensitive" / "No longer sensitive" | Yes | me, the in-app AI |

## The app itself

| Action | What it changes | The line | Undo | Who |
| --- | --- | --- | --- | --- |
| `ChangeSetting` | a `setting` row (`CommonActions`) | "Changed: When the digest is ready" | Yes | me, the in-app AI |
| `BringIn` | a file's rows (B3.4; notes N4.1 uses it too) | "Brought in 12 projects" | Yes | me, the in-app AI |
