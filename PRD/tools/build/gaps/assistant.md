# Gaps: assistant (U1, S1 to S5)

Paths under work/w13/app. D = data/src/main/kotlin/dev/oneapp/data, A = app/src/main/kotlin/dev/oneapp/app/ui, C = core/src/main/kotlin/dev/oneapp/core. Read from code; nothing was built or run.

### 1. "Recently deleted" and the diary don't say what was deleted
Kind: broken      Size: S      Sure: shown in the code
Words: "Anything I delete myself can be brought back for 30 days"; U1.2 "Row: name, Deleted yesterday, Bring back"; "search covers it"
Now: Delete logs only "Deleted a note" / "a task" / "a project" (D/action/CommonActions.kt:49). The bin row's name is that line (A/log/LogModel.kt:186), so every row reads "Deleted a note · Deleted yesterday · Bring back". "bring back balcony" filters on that name (A/box/BoxHome.kt, Deleted()), so it always shows "Nothing deleted lately." Same for "Saved a note" (D/action/NoteActions.kt:29), "Edited a note", "Changed a goal", "Added a milestone": the log can't be searched by name.
Should: Each line names the thing ("Deleted the note 'Paper for the photo book'"), the bin row shows its title or first line, and "bring back {words}" matches it. A thing erased for good must still lose its words from the log.

### 2. In Log and status a waiting link is only "A suggested link"
Kind: broken      Size: S      Sure: shown in the code
Words: "Link a finding to a project: Asks first"
Now: Suggested links are Link rows, not asks, so waitingOf makes WaitingItem(id, "A suggested link", null, "Link"/"Not this") (A/log/LogModel.kt:195). I can't tell what or which project I say yes to; one link reads "One link is waiting for a yes" with nothing else. "Yes to all" links them blind. Today shows the same links properly (SuggestionGroups). Those of finished or dropped projects are also listed and counted here, though hidden everywhere else (D/query/ProjectQueries.kt:135 against D/query/Waiting.kt).
Should: Project name, finding title and why, as on Today; the same filter.

### 3. "Yes to all" on Today lets every slipping task go
Kind: broken      Size: S      Sure: shown in the code
Words: "A wrong move matters when it would ... change many things at once"
Now: With two or more SLIPPING_TASK questions Today shows "Two questions are waiting for a yes" and "Yes to all" (A/today/TodayModel.kt:328 excludes only AI_CHECK; TodayQuestion.kt:78). The stored yes of that kind is SetTaskState(DROPPED) (D/action/TaskActions.kt:80-82), shown per item as "Let it go". Log and status excludes it for this reason (LogModel.kt:207).
Should: No "Yes to all" for slipping tasks on Today either.

### 4. A task typed on a project's page is not put in the project, although the chip says it is
Kind: broken      Size: S      Sure: shown in the code
Words: "knows what I'm looking at"
Now: On a project the field reads "Add to Photo book, or ask anything" and the chips show "Photo book" for a task (A/box/BoxModel.kt:165). The route builds AddTask with QuickLine's projectId only and never reads ctx.here (C/assistant/Router.kt:111-117). "call the printer tomorrow" lands in no project.
Should: With no project named in the line, the task takes the project on screen (and no place chip on a topic for a task).

### 5. Ordinary phrases silently do the wrong thing (reminders and timers lost)
Kind: broken      Size: M      Sure: shown in the code
Words: S3 "does anything else the app can"; S4 "When it isn't sure, it's a note"
Now (rules alone, at once, by C/assistant/Commands.kt and Router.kt):
"remind me tomorrow at 5 call mum", "remind me about the dentist on Friday": saved as a note, no reminder (reminder() needs "to", Commands.kt:83).
"start a timer for 10 minutes" (Commands.kt:128 reads "for 10 minutes" as a project name), "10 min timer", "timer 10": a note.
"follow up with Asha tomorrow", "track my expenses": a research topic is planned (FOLLOW_START beats the task rule, Router.kt:46,79).
"cancel the reminder": a new task "cancel the reminder" ("cancel" is a doing word, C/notes/Update.kt:28).
"undo it", "undo the last one": a note (Commands.kt:185 knows only "undo", "undo that").
"study for exam tomorrow": a study subject "for exam tomorrow" (Commands.kt:157).
Should: These give a reminder, a countdown, a task, a reminder removed (or a question), an undo and a task. A line starting "remind me" or holding "timer" must never end as a quiet note.

### 6. "What did I decide about this?" does not find the decisions
Kind: broken      Size: M      Sure: shown in the code
Words: "what did I decide about this?"; "It answers from my own notes and findings first"
Now: The line goes to Answers.answer (D/Answers.kt:36), a word search. Its only real word is "decide"; a decision's entry is choice, reason, rejected and leansOn (C/search/SearchText.kt:11), with neither "decide" nor the project name. ordered() only re-sorts decisions already found. On Photo book the answer rests on the project's own entry, and passages can say "No decisions written yet." while there are some. "what did I decide about paper?" works only through the one-word fallback when "paper" is in the decision.
Should: A decision question takes the decisions of the thing on screen (or of the project or topic words) straight from the table, standing first, with and without AI.

### 7. "What should I do?" and "what's due today?" are not answered from my tasks
Kind: missing      Size: M      Sure: shown in the code
Words: "tells me what I need to do or could do next"; S3.1 "questions answered from Next"
Now: Both go to the same word search (D/Answers.kt:36; Next, deadlines and reminders are never read). All words are stop words, so it searches "what, should, do": random notes or "Nothing of yours answers this." The AI gets only those hits, so it can't answer either. "show my tasks" is saved as a note.
Should: "what should I do", "what's next", "what's due (today, this week)", "what did I miss" answer from Next, deadlines, reminders and the digest, each row tappable, AI or not.

### 8. The AI cannot see or touch half of my things
Kind: missing      Size: M      Sure: shown in the code
Words: "An in-app AI that can do everything the app can"
Now: Its list of things holds only projects, topics, open tasks and goals (D/Assistant.kt:167), plus typed notes when the line says "note" (:217). read() drops any id not in the list. So "tick my sketch habit", "I did the gym today", "stop following The Verge", "trust this site less", "change the paper decision to matte", "move my reminder to 6", "tick the first milestone", "pause statistics study", "keep that post idea", "I applied for the fellowship" get "I couldn't do that part." or a note. Rules have no habit tick, milestone, reminder change or source command either.
Should: Habits, study subjects, milestones, sources, decisions, reminders and timers, post ideas and places, opportunities and sleeping projects are offered when the line's words match them, under the same sensitive and outside-text rules.

### 9. Without the AI, and for the AI's gate, many plain requests are not understood
Kind: weak      Size: M      Sure: shown in the code
Words: "When it isn't available, everything can still be done by hand"; the box should take what a person types on a phone
Now: Only lines starting with a fixed list (Router.kt:49) reach the AI; the rest are saved as notes: "dentist friday 3pm", "pick up parcel tomorrow", "get milk" (verb list, Update.kt:28), "new project: Audio diary", "new task: x", "open photo book", "give me post ideas", "unfollow gold", "snooze the report", "I finished the sketch task", "back up now", "send to desktop". "add a task to buy milk", "set a timer for 10 minutes", "stop the timer please", "pause gold till March / for two weeks" work only with AI. S3.1 promises a "plain command" for back up, send to desktop and clearing digests; none exists.
Should: Rules for add task / new task / new project / open X / timer phrasings / till and for / trailing "please"; a line with a day or time and no other match is offered as a task.

### 10. "This" does not mean the card I have open, and a note has no box at all
Kind: weak      Size: M      Sure: shown in the code
Words: "within reach on every screen and knows what I'm looking at, so 'this' is enough"; "dig deeper into this one"
Now: "this" is only the route under the box (app MainActivity.kt:114). Cards open in place on Today, the digest, findings lists, Tasks and opportunities, so "save this", "dig deeper into this one", "link this to X", "not interested", "done with this" find nothing there and become notes. A note's page hides the box (A/Shell.kt:75): no asking about that note.
Should: The open card is "this"; a note's page gets a way to ask ("Ask about this").

### 11. How often a topic is searched changes silently, and the switch for it does nothing
Kind: broken      Size: M      Sure: shown in the code
Words: "Every action the app takes is logged, and I can undo any of them"; "How much it may do alone can be changed for each kind of action"
Now: After each look the app sets everyDays itself inside store.quiet (D/work/LookStep.kt:123-136): no log line, no undo. It never reads alone.rhythm; the only reader is the project-watch refresh (D/work/TopicCare.kt:208). "Set how often and how deep to search: Off" leaves the rhythm adapting. "More like this" also shifts it (D/action/TasteWrites.kt:54) without saying so.
Should: "Off" keeps my rhythm; a real change writes one undoable line ("Now looking at Gold every 4 days: little news").

### 12. The diary and the waiting questions sit under every setting
Kind: hard to find      Size: S      Sure: shown in the code
Words: "Tapping the first line opens the log, the status and the few settings"; "There's a log where anything can be undone"
Now: Log and status draws health, six setting groups, Fine tuning, profile, likes, Make a report, then "Waiting for a yes", the diary and "Recently deleted" (A/status/StatusScreen.kt:135-152). Nothing jumps there. "Nothing urgent. Three things are waiting for a yes." opens a page whose answer is several screens down; Today shows only the first group. Typing "log", "what did you do" or "recently deleted" in the box opens nothing.
Should: Questions and "What was done" near the top (or two lines that jump), and the first line opens at the questions when it counts some.

### 13. A line in the diary cannot be tapped
Kind: missing      Size: S      Sure: shown in the code
Words: S2 "Search or the in-app AI reaches anything directly"; A/Nav.kt:54 says "a line in the log" opens the thing
Now: DiaryRowView has only Undo (A/log/LogSection.kt:38); DiaryLine carries no kind or id. After "Added a task" or "Filed under Photo book" I can't go and see it. Groups can't be opened into rows either (U1.1 "open for rows"): only "Undo all".
Should: A tap opens the thing; a group folds open with Undo per row.

### 14. Typed commands delete and spend without asking
Kind: weak      Size: S      Sure: shown in the code
Words: "It asks first where a wrong move would matter"; "Before a long dig, it says roughly what that will cost"; U1.2 "every screen that deletes a project uses it"
Now: Rules run at once (D/Assistant.kt:113). "delete photo book" deletes the whole project (Commands.kt:179) with no sheet and no "Delete the notes too"; "drop photo book" and "finish photo book" change its state on the same word match. "dig deeper" shows no price; only AI-proposed actions are priced.
Should: "Delete Photo book?" (the same sheet) for a project, topic or goal; the price before a dig above money.askAboveInr.

### 15. Habits, study subjects, milestones and settings can't be found from the box
Kind: missing      Size: M      Sure: shown in the code
Words: "Search or the in-app AI reaches anything directly, so I never have to remember where it is"
Now: searchEntryOf returns null for Habit, StudySubject, Milestone, Goal steps (C/search/SearchText.kt:21). "Settings", "quiet hours", "money limit", "back up", "my profile" search only my content and find nothing.
Should: Those things are searchable, and setting and screen names give a row that opens the right place.

### 16. No help when the app feels like too much, and it can't answer about itself
Kind: missing      Size: M      Sure: shown in the code
Words: "It's also there to help when the rest of the app feels like too much"
Now: "help", "how do I pause a topic?", "what can you do", "this is too much" go to the search of my notes ("Nothing of yours answers this.") or become notes. Neither the answer job nor the rules know anything about the app.
Should: A short fixed answer (no AI needed): what the box takes with tappable examples; "too much" offers a few one-tap reliefs (pause topics, fewer items on Today, fold questions), each undoable.

### 17. More than five things can wait at once
Kind: weak      Size: M      Sure: shown in the code
Words: "Nothing piles up waiting for a yes. Five things show at most, and the rest stay folded"
Now: The cap is five groups, not five things (C/asks/Waiting.kt): an opened group or "Yes to all" holds any number. Today also stacks, uncapped, the question, sign-up card, every rung reminder, every check-back, still-working (A/today/TodayScreen.kt:86-92) and every habit due (:108). The first line counts all waiting ("Forty things are waiting for a yes."). After a few days with ten reminders and check-backs, Next and the digest are screens down.
Should: Five rows at most in a list, the rest under "N more"; rung reminders, check-backs and habits show a few and fold.

### 18. What the app writes from my notes has no "alone" switch and never learns from undo
Kind: weak      Size: S      Sure: shown in the code
Words: "When I undo the same kind of thing more than once, the app asks before doing it again"
Now: aloneKey covers six kinds (D/action/AfterUndo.kt:11). Decisions added or rewritten and next steps set by the app from a note (D/action/UpdateEffects.kt), and topics resumed or sources judged by it, have no setting and no REPEATED_UNDO question.
Should: One more switch, "Write decisions and next steps from my notes", with Alone / Ask first / Off.

### 19. Today's habits and study line can't be moved or hidden
Kind: weak      Size: S      Sure: shown in the code
Words: "I can reorder or hide its blocks"
Now: TODAY_BLOCKS is next, digest, resume (A/today/TodayModel.kt:65); habits() and the study line are always drawn last (TodayScreen.kt:108-109).
Should: "Habits and study" is a fourth block in "Blocks on Today".

### 20. A follow-up question starts from nothing
Kind: idea      Size: S      Sure: shown in the code
Words: "digs deeper"; "Its answers are kept"
Now: answer() sends the line, the screen and search hits only (D/Answers.kt:36); "and the cover?" or "why?" right after an answer finds nothing.
Should: While an answer is on screen, it is "this": its question, answer and sources go with the next line.
