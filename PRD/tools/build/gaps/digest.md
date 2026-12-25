# Gaps: digests, learning, finding and sorting, ideas for posts

Paths: A = app/app/src/main/kotlin/dev/oneapp/app, C = app/core/src/main/kotlin/dev/oneapp/core, D = app/data/src/main/kotlin/dev/oneapp/data.

### 1. There is no list of everything found
Kind: hard to find   Size: S   Sure: shown in the code
Words: "I can filter through everything the app finds." / "I can sort by relevance, importance, what I engage with, or what's latest."
Now: A/ui/digest/FindingsModel.kt handles scope "" with section "" ("All findings"), but nothing navigates there. The only Route.Findings calls are a digest section's See all (A/ui/digest/DigestModel.kt:210-211), a catch-up topic line (A/ui/digest/CatchUpView.kt:92) and a topic's "Older", shown only past the newest few (A/ui/topic/TopicScreen.kt:98). Nobody can filter or sort across topics.
Should: An "All findings" line under More on the digest and on Following, opening Route.Findings("").

### 2. Topic, project and source filters on findings and older digests offer only what has opportunities
Kind: broken   Size: S   Sure: shown in the code
Words: "Filters cover topic, project, kind, source, date, deadline, and read or unread… The same filters work on… older digests."
Now: FindingsModel.build() and DigestsModel.build() (A/ui/digest/) fill the chips from opportunityQueries().places(), whose SQL (D/query/OpportunityQueries.kt, places()) returns only topics, projects and sources joined to an opportunity. An ordinary topic, a linked project or a newsletter can't be picked; with no opportunities the sheets are empty.
Should: A places query over findings (their topics, HELPS projects and sources), used by both screens.

### 3. Asking for post ideas in the box shows none of them, and there is no button once some exist
Kind: broken   Size: M   Sure: shown in the code
Words: "They come when I ask" / "I ask what I could post. It comes back with a handful of ideas."
Now: the box runs SuggestPosts (C/assistant/Commands.kt:139, :113-114) and shows only "Came up with 5 ideas for posts" with Undo (A/ui/box/BoxModel.kt did(), BoxCards.kt:91-98); the ids are dropped and nothing opens them. "Give me ideas" exists only while no idea is open (A/ui/posts/PostIdeasList.kt: !state.any). No project page offers it. Without AI only "(give me) ideas for posts (about X)" is understood, not "what could I post?".
Should: The box's answer shows the idea cards (or a line "See them" opening Notes, Ideas for posts); "Give me ideas" stays under More on the list; the pattern also takes "what could/can I post (about X)".

### 4. Much of what I did never becomes an idea
Kind: broken   Size: M   Sure: shown in the code
Words: "Ideas come from what I've really done or read, such as progress, decisions, mistakes and findings."
Now: D/query/PostMaterial.kt notes() takes only PROGRESS, PROBLEM, DECISION notes. The rules that set the kind (C/notes/Update.kt, PROGRESS_WORDS) lack "shipped", "launched", "solved", "figured out", "works now", so "Shipped the invoice tool" is NONE and left out. The night runs because of that note (D/work/PostsStep.kt SHIPPED) and C/posts/Ideas.kt's "solved" rule looks for those words in PROGRESS notes it rarely gets. A finished project and a ticked milestone also trigger the night (finishedSomething) but gather() reads neither.
Should: Add the words to PROGRESS_WORDS (or let gather() take notes matching them), and gather finished projects and done milestones as material.

### 5. "Six more on gold" doesn't unfold into the six
Kind: weak   Size: S   Sure: shown in the code
Words: "Cards inside cards and lists that fold open keep it clean" (D3.1: "A group opens to each one's line, with its number.")
Now: the group is a plain line (A/ui/digest/DigestModel.kt row(): groupIds -> DigestRow.Plain(seeAll)); a tap leaves the digest for every finding the topic ever had, 50 a page. I have to work out which six were meant.
Should: A tap unfolds the group in place, one card or line per finding.

### 6. A deleted or stopped topic stays in the digest, a deleted one under its raw id
Kind: broken   Size: S   Sure: shown in the code
Words: "Sections follow what I follow. They appear when I add an area and go when I stop it."
Now: Delete bins only the topic row (D/action/CommonActions.kt move()). gather() (D/DigestGather.kt) keeps all its NEW findings and reads topics with deletedAt IS NULL, so sectionKey is the topic id and sectionName falls back to the id (C/digest/BuildDigest.kt, `?: key`; CatchUp.topicLines the same). Stopped topics aren't filtered either, so their findings still show and can "come back".
Should: gather() leaves out findings whose topic is binned or stopped (unless saved or linked).

### 7. The digest's post ideas don't open on the best three
Kind: broken   Size: M   Sure: shown in the code
Words: "Their section in the digest opens on the best three, with the rest folded under them." / "tagged with where it can go"
Now: DigestModel.section() lists every entry of "posts"; posts.open is a setting shown under More (PostIdeasModel.kt:81) that nothing reads. Each row is the bare point: no why, place or urgency (row(), Plain). An idea I turned down or used stays in today's digest, since only dismissed findings are filtered.
Should: Three rows then "4 more ideas"; under each "X · thread · Soon"; answered ideas leave today's section.

### 8. "Your day" on Today is only a count, and on the digest it is frozen at 8 am
Kind: weak   Size: M   Sure: shown in the code
Words: "To do the morning brief's job, it also shows the day itself: what's due, what's next and which reminders are set."
Now: A/ui/today/TodayModel.kt digestView() turns every part but "top" into a title with a count, so due tasks and reminders read "Your day · 3" and need two taps. The lines are written when the digest is built (C/digest/BuildDigest.kt dayPart): a reminder set later is missing and a finished task still reads "Due today:". A live version exists (D/DigestGather.kt Store.yourDay(), used by the widget).
Should: Today's digest and Today show yourDay() lines, live, unfolded.

### 9. The first line never says how much is worth a look
Kind: weak   Size: S   Sure: shown in the code
Words: "One line tells me nothing is urgent and three things are worth a look."
Now: C/digest/Carry.kt standing() has only urgent, deadlines and waiting-for-a-yes; an ordinary morning reads "Nothing urgent." alone.
Should: Add "Three things are worth a look." (the number on top, without the urgent ones).

### 10. A finding I only opened is called one I saved
Kind: broken   Size: S   Sure: shown in the code
Words: "Each one is a few lines: the point, why it's worth saying now, and what it's based on"
Now: PostMaterial.findings() takes opened OR saved/linked; C/posts/Ideas.kt writes "You saved {title}. What you make of it." and "You saved this on Friday." for both.
Should: Carry which it was and write "You read …" for an opened one (or make "plain" ideas only from saved and linked).

### 11. After weeks away, old reminders and check-backs pile up above the catch-up
Kind: weak   Size: S   Sure: likely
Words: "Nothing is red and nothing has piled up. One short catch-up…"
Now: A/ui/today/TodayScreen.kt draws one card for every rung reminder and every due check-back (state.rung / state.checkBacks, uncapped) before the catch-up; I found nothing that retires a RANG timer.
Should: In a catch-up, one folded line "Five reminders rang while you were away", opening them.

### 12. Opening a match in filtered older digests shows the whole day, unfiltered
Kind: weak   Size: M   Sure: shown in the code
Words: "The same filters work on notes, projects, opportunities and older digests."
Now: DigestsScreen.kt:56 goes to Route.DigestOf(day) without the filter; with sections folded I have to hunt for the item that matched among perhaps 140.
Should: Show the matching findings under the day's line, each opening its card.

### 13. Changing "How many on top" changes nothing I can see
Kind: weak   Size: S   Sure: shown in the code
Words: "I can customise it, on top of what the app works out by itself."
Now: digest.top is read only at build time (D/DigestBook.kt save()), and the digest I'm changing is already opened, so it is never rebuilt. The sheet (ChangeSheet.kt) says nothing; order and "Starts open" apply at once, this doesn't. Today's count is another setting (today.top).
Should: Under the stepper: "From tomorrow's digest."

### 14. A catch-up can't be found again the next day
Kind: missing   Size: S   Sure: shown in the code
Words: "Older digests stay within reach"
Now: DigestsModel.build() keeps kind == DAILY only; Today shows the catch-up only while it is the newest digest.
Should: List it in Older digests as "Catch-up · 27 January".

### 15. "What it thinks I like" is only behind Log and status
Kind: hard to find   Size: S   Sure: shown in the code
Words: "I can see in plain words what it thinks I care about, and correct it."
Now: the single way in is A/ui/status/StatusScreen.kt:133; the digest's More sheet, where the order is felt, has Change this digest, Older digests, Search.
Should: Add "What it thinks I like" to the digest's More sheet.

### 16. A Sunday "Your week" in the digest
Kind: idea   Size: M   Sure: shown in the code (nothing like it exists)
Words: "I've spent the week on three projects in three different fields" / "It's working if I open it most days and feel up to date."
Now: no part of BuildDigest looks back; finished tasks, decisions, milestones and time entries are stored but never summed up in the digest.
Should: On Sunday only, one folded section by rules: "Your week · 3 projects, 7 things finished, 1 decision", a line per project, and "Ideas for posts from this week". No new screen, no scolding, absent when the week was empty.
