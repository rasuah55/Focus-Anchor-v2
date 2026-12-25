package dev.oneapp.core.model

import kotlinx.serialization.Serializable

/** What a row, a link or a log entry points at. */
@Serializable enum class Kind { NOTE, PHOTO, PAGE, PROJECT, DECISION, TASK, TIMER, TIME_ENTRY, GOAL, MILESTONE, HABIT, STUDY_SUBJECT, STUDY_CARD, TOPIC, SOURCE, FINDING, DIGEST, POST_IDEA, POST_PLACE, PROFILE_FACT, CHAT_TURN, ASK, SETTING, LOG }

/** Who did it. ME = my own tap. APP = a rule, unasked. AI = the in-app AI, because I asked it to. */
@Serializable enum class By { ME, APP, AI }

/** Whether plain rules or an AI model wrote a text. Shown small on the thing itself. */
@Serializable enum class WroteBy { RULES, AI }

/** State of a small background job on one row. NONE = looked, nothing there. */
@Serializable enum class JobState { WAITING, DONE, NONE, FAILED }

// Notes
@Serializable enum class NoteOrigin { TYPED, SHARED, KEEP, FOCUSANCHOR, FILE, DESKTOP, ANSWER, FINDING, POST_IDEA }
/** WAITING = not looked at yet. NOWHERE = looked, belongs to nothing. BY_ME = I put it there, so the app never moves it. */
@Serializable enum class Filing { WAITING, SURE, UNSURE, BY_ME, NOWHERE }
/** What a line added to a project is. */
@Serializable enum class UpdateKind { NONE, PROGRESS, PROBLEM, DECISION, TASK, NEXT_STEP }
@Serializable enum class PageState { WAITING, OK, PAYWALL, FAILED, GONE }

// Links between any two things
/** IN: note in a project or topic. HELPS: finding helps a project. CHANGES: finding affects a decision. UNDER: belongs to a goal; a habit may also be under a project.
 *  HAS_PAGE: note or finding and its saved page. LOOKS_IN: topic looks in a source. FOR: topic was started for a project, goal or idea.
 *  MADE_FROM: made from an idea, without typing again. BASED_ON: what a post idea draws on. SPLIT_FROM: project split off another.
 *  TEACHES: a result of one project helps another. */
@Serializable enum class LinkRole { IN, HELPS, CHANGES, UNDER, HAS_PAGE, LOOKS_IN, FOR, MADE_FROM, BASED_ON, SPLIT_FROM, TEACHES }
@Serializable enum class LinkState { SUGGESTED, ACTIVE, DECLINED, FADED }

// Projects, tasks, timers
@Serializable enum class ProjectState { ACTIVE, ASLEEP, FINISHED, DROPPED }
@Serializable enum class ChangeKind { PURPOSE, SPLIT, ENDED, REOPENED }
@Serializable enum class DecisionState { STANDS, REPLACED, WITHDRAWN }
@Serializable enum class TaskState { OPEN, STARTED, DONE, DROPPED }
@Serializable enum class Energy { LOW, MEDIUM, HIGH }
@Serializable enum class Repeat { NONE, DAILY, WEEKLY, MONTHLY }
/** COUNTDOWN runs down while I work. REMINDER rings at a set time. CHECK_BACK shows on Today on a day. WORK counts up on a project. */
@Serializable enum class TimerKind { COUNTDOWN, REMINDER, CHECK_BACK, WORK }
@Serializable enum class TimerState { WAITING, RUNNING, PAUSED, RANG, DONE, CANCELLED }

// Goals, study
@Serializable enum class GoalState { ACTIVE, REACHED, DROPPED }
@Serializable enum class CardState { NEW, LEARNING, REVIEW, RELEARNING, SUSPENDED }

// Following
/** AREA only holds smaller topics and is never searched itself. PROJECT_WATCH comes with a project. QUESTION is looked up once. */
@Serializable enum class TopicKind { AREA, INTEREST, OPPORTUNITY, PROJECT_WATCH, QUESTION }
@Serializable enum class TopicState { PLANNED, ACTIVE, PAUSED, STOPPED, ENDED }
@Serializable enum class Depth { AUTO, QUICK, DIG }
/** Where a planned search is sent. */
@Serializable enum class Place { NEWS, WEB, PAPERS, REPOS, APPS, FORUMS, VIDEOS, PODCASTS, JOBS, FUNDING, EVENTS }
/** SITE is a domain only known from search results; it exists to hold a trust grade. */
@Serializable enum class SourceKind { FEED, YOUTUBE, PODCAST, FORUM, NEWSLETTER, PAGE_LIST, API, SITE }
@Serializable enum class SourceState { ACTIVE, STOPPED, BROKEN }
@Serializable enum class SourceRule { NONE, TRUST, BLOCK }
@Serializable enum class ItemState { NEW, KEPT, DROPPED }
@Serializable enum class DropReason { OFF_TOPIC, OLD, REPEAT, BLOCKED, CLOSED, EMPTY }

// Findings and digests
@Serializable enum class FindingKind { NEWS, RELEASE, PAPER, REPO, APP, PHONE, DISCUSSION, VIDEO, EPISODE, ISSUE_ITEM, OPPORTUNITY, SHIFT, ACCOUNT, ANSWER }
@Serializable enum class FindingState { NEW, READ, USED, DISMISSED }
/** How much of an unread finding is shown. RESTED = no longer in digests, still in older digests and in search. */
@Serializable enum class Form { FULL, TWO_LINES, ONE_LINE, RESTED }
@Serializable enum class SourceRole { MAIN, CONFIRMS, DISCUSSION }
@Serializable enum class DigestKind { DAILY, CATCH_UP }

// Opportunities and my profile
@Serializable enum class OppKind { WORK, FUNDING, GAP, EVENT }
@Serializable enum class OppState { NEW, INTERESTED, IN_PROGRESS, DONE, NOT_FOR_ME, CLOSED }
@Serializable enum class Verdict { MET, SHORT, UNKNOWN }
@Serializable enum class FactState { ACTIVE, SUGGESTED, DECLINED }

// Ideas for posts
@Serializable enum class Urgency { NOW, SOON, ANY_TIME }
@Serializable enum class PostIdeaState { NEW, KEPT, USED, TURNED_DOWN, FADED }

// Learning, asking, logging, running
@Serializable enum class SignalKind { OPENED, LINKED, SAVED, MADE_TASK, ADDED_LINE, DISMISSED, MORE, LESS, LEFT_CLOSED, REPORTED }
@Serializable enum class AskKind { LINK, START_TOPIC, KEEP_TOPIC, FOLLOW_SOURCE, PROFILE, SPLIT_PROJECT, SLEEP_PROJECT, ADD_TASK, SLIPPING_TASK, TASTE, REPEATED_UNDO, AI_CHECK, FROM_NOTE }
/** HELD = belongs to a sleeping project and waits there; it does not fade. */
@Serializable enum class AskState { WAITING, YES, NO, FADED, HELD }
/** Whether a log entry can be undone. NEVER = can't be taken back, such as a search already sent. */
@Serializable enum class Undo { CAN, NEVER, DONE }
@Serializable enum class RunKind { NIGHT, FEEDS, DIG, ONCE, SYNC, BACKUP, IMPORT }
@Serializable enum class RunState { RUNNING, OK, PARTIAL, FAILED, SKIPPED }
