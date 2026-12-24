/**
 * Purely local usage-pattern analysis for study subjects.
 *
 * `computeUsagePatterns` reads nothing and writes nothing: it only looks at the
 * activity log it is handed plus "today" and returns structured numbers with
 * plain-language reasons. No storage, no network, no AI.
 */
import type { StudySubjectId } from '../types/vault';
import type { ActivityLogEvent, ActivityLogKind } from '../services/activityLog';

/** Local clock buckets used for "usual time of day". */
export const TIME_OF_DAY_VALUES = ['morning', 'afternoon', 'evening', 'night'] as const;
export type TimeOfDay = (typeof TIME_OF_DAY_VALUES)[number];

export type UsageConfidence = 'none' | 'low' | 'ok';

/** Default subject set used when a caller does not pass `options.subjects`. */
export const USAGE_SUBJECT_IDS: readonly StudySubjectId[] = ['probability', 'cfa_l1'];

/** Days/week is measured across the last 3 weeks and weighted toward the recent week. */
export const USAGE_WEEK_WINDOW_DAYS = 21;
/** Week 0 = last 7 days, week 1 = 8-14 days ago, week 2 = 15-21 days ago. Weights sum to 1. */
export const USAGE_WEEK_WEIGHTS = [0.5, 0.3, 0.2] as const;

/** Skip rate only looks at the last two weeks. */
export const USAGE_SKIP_WINDOW_DAYS = 14;

/** At least this many activity events are needed before naming a usual time of day. */
export const USAGE_MIN_EVENTS_FOR_TIME = 5;
/** Under this many events the pattern is "none". */
export const USAGE_MIN_EVENTS = 5;
/** This many events AND USAGE_OK_ACTIVE_DAYS active days upgrade confidence to "ok". */
export const USAGE_OK_EVENTS = 15;
export const USAGE_OK_ACTIVE_DAYS = 5;

const DAY_MS = 24 * 60 * 60 * 1000;

/** Kinds that prove the user actually studied. A skipped prompt is a decline, handled separately. */
const STUDY_ACTIVITY_KINDS: ReadonlySet<ActivityLogKind> = new Set<ActivityLogKind>([
  'study_opened',
  'study_answered',
  'focus_finished',
  'focus_abandoned',
]);

/** Study-prompt kinds; these all carry a `subject` when logged. */
const STUDY_PROMPT_KINDS: ReadonlySet<ActivityLogKind> = new Set<ActivityLogKind>([
  'study_opened',
  'study_answered',
  'study_skipped',
]);

const SUBJECT_LABELS: Record<StudySubjectId | 'overall', string> = {
  probability: 'Probability',
  cfa_l1: 'CFA Level 1',
  overall: 'study',
};

export interface SubjectUsagePattern {
  subject: StudySubjectId | 'overall';
  /** Study activity events attributed to this subject (opened, answered, focus finished/abandoned). */
  eventCount: number;
  /** Distinct local days with study activity in the last 3 weeks. */
  activeDays: number;
  /** Days per week, weighted toward the most recent week. Null when nothing happened recently. */
  daysPerWeek: number | null;
  /**
   * Real weekdays (0 = Sunday .. 6 = Saturday) with the most study activity in
   * the last 3 weeks, ordered by count (most active first). Empty when the log
   * has no study days yet.
   */
  usualWeekdays: number[];
  /** Most common clock bucket when at least 5 events exist, otherwise null. */
  usualTimeOfDay: TimeOfDay | null;
  /** Median minutes of finished focus sessions on this subject's tasks. */
  typicalSessionMinutes: number | null;
  /** Share of study prompts skipped in the last 14 days (0..1), or null when none were shown. */
  skipRate: number | null;
  skippedCount: number;
  shownCount: number;
  confidence: UsageConfidence;
  /** Plain-language summary, e.g. "You usually study in the evening, about 25 minutes, 3 days a week." */
  reason: string;
}

export interface UsagePatternsResult {
  /** Local YYYY-MM-DD of the `today` that was analyzed. */
  today: string;
  bySubject: Record<StudySubjectId, SubjectUsagePattern>;
  overall: SubjectUsagePattern;
}

export interface UsagePatternOptions {
  /** Optional explicit task_id -> subject lookup (pure data, e.g. derived from tasks/projects). */
  subjectByTaskId?: Readonly<Record<string, StudySubjectId>>;
  /** Subjects to analyze. Defaults to the two built-in subjects for backward compatibility. */
  subjects?: readonly StudySubjectId[];
  /** Optional display labels per subject, used to build plain-language reasons. */
  subjectLabels?: Readonly<Record<string, string>>;
}

export function isStudySubject(value: unknown): value is StudySubjectId {
  return typeof value === 'string' && value.trim().length > 0;
}

/** Deterministic weekday slots (0 = Sunday .. 6 = Saturday) for a days/week figure. */
export function usualStudyWeekdays(daysPerWeek: number): number[] {
  const count = Math.max(0, Math.min(7, Math.round(daysPerWeek)));
  if (count === 0) return [];
  if (count === 7) return [0, 1, 2, 3, 4, 5, 6];
  const slots: number[] = [];
  for (let i = 0; i < count; i += 1) {
    slots.push(Math.floor((i * 7) / count));
  }
  return slots;
}

/**
 * Whether `weekday` (0 = Sunday .. 6 = Saturday) is a "usual study day" for a
 * subject whose real active weekdays are `usualWeekdays`, optionally trimmed by
 * `dayDelta` (a negative number from the "Less often" action). The usual days
 * are the top `round(daysPerWeek + dayDelta)` weekdays by activity count.
 */
export function isUsualStudyDay(params: {
  daysPerWeek: number | null;
  usualWeekdays: number[];
  weekday: number;
  dayDelta?: number;
}): boolean {
  const raw = params.daysPerWeek ?? 0;
  const delta = Number.isFinite(params.dayDelta) ? (params.dayDelta as number) : 0;
  const effective = Math.max(0, Math.min(7, Math.round(raw + delta)));
  if (effective <= 0) return false;
  if (effective >= 7) return true;
  const weekdays = Array.isArray(params.usualWeekdays) ? params.usualWeekdays : [];
  return weekdays.slice(0, effective).includes(params.weekday);
}

export function timeOfDayForHour(hour: number): TimeOfDay {
  const h = ((Math.floor(hour) % 24) + 24) % 24;
  if (h >= 5 && h < 12) return 'morning';
  if (h >= 12 && h < 17) return 'afternoon';
  if (h >= 17 && h < 22) return 'evening';
  return 'night';
}

export function timeOfDayForDate(date: Date): TimeOfDay {
  return timeOfDayForHour(date.getHours());
}

/** Median of the given numbers, or null for an empty list (even counts average the middle two). */
export function median(values: number[]): number | null {
  if (values.length === 0) return null;
  const sorted = [...values].sort((a, b) => a - b);
  const mid = Math.floor(sorted.length / 2);
  if (sorted.length % 2 === 1) return sorted[mid];
  return (sorted[mid - 1] + sorted[mid]) / 2;
}

function toLocalDateKey(date: Date): string {
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, '0');
  const d = String(date.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

function localMidnightMs(date: Date): number {
  return new Date(date.getFullYear(), date.getMonth(), date.getDate()).getTime();
}

/** Whole local calendar days from `date` to `today` (0 = today, 1 = yesterday). */
function daysBetween(date: Date, today: Date): number {
  return Math.round((localMidnightMs(today) - localMidnightMs(date)) / DAY_MS);
}

function formatDaysPerWeek(value: number): string {
  return String(Math.round(value));
}

/** Seed a task_id -> subject lookup from any study event that already carries both. */
function buildTaskSubjectMap(events: ActivityLogEvent[]): Map<string, StudySubjectId> {
  const map = new Map<string, StudySubjectId>();
  for (const event of events) {
    if (!event.task_id || !isStudySubject(event.subject)) continue;
    if (!map.has(event.task_id)) map.set(event.task_id, event.subject);
  }
  return map;
}

function resolveEventSubject(
  event: ActivityLogEvent,
  derived: Map<string, StudySubjectId>,
  override?: Readonly<Record<string, StudySubjectId>>
): StudySubjectId | null {
  if (isStudySubject(event.subject)) return event.subject;
  if (event.task_id) {
    const explicit = override?.[event.task_id];
    if (isStudySubject(explicit)) return explicit;
    const fromLog = derived.get(event.task_id);
    if (fromLog) return fromLog;
  }
  return null;
}

function collectActiveDayMids(activityEvents: ActivityLogEvent[], today: Date): number[] {
  const seen = new Set<string>();
  const mids: number[] = [];
  for (const event of activityEvents) {
    const date = new Date(event.at);
    if (Number.isNaN(date.getTime())) continue;
    const ago = daysBetween(date, today);
    if (ago < 0 || ago >= USAGE_WEEK_WINDOW_DAYS) continue;
    const key = toLocalDateKey(date);
    if (seen.has(key)) continue;
    seen.add(key);
    mids.push(localMidnightMs(date));
  }
  return mids;
}

function computeDaysPerWeek(activeDayMids: number[], today: Date): number | null {
  if (activeDayMids.length === 0) return null;
  const todayMid = localMidnightMs(today);
  const weekCounts = USAGE_WEEK_WEIGHTS.map(() => 0);
  let oldestAgo = 0;
  for (const mid of activeDayMids) {
    const ago = Math.round((todayMid - mid) / DAY_MS);
    if (ago < 0 || ago >= USAGE_WEEK_WINDOW_DAYS) continue;
    const weekIndex = Math.floor(ago / 7);
    if (weekIndex >= 0 && weekIndex < weekCounts.length) weekCounts[weekIndex] += 1;
    if (ago > oldestAgo) oldestAgo = ago;
  }
  let weighted = 0;
  for (let i = 0; i < weekCounts.length; i += 1) {
    weighted += weekCounts[i] * USAGE_WEEK_WEIGHTS[i];
  }
  // A young log only has data for the weeks that have actually elapsed since its
  // first (oldest) event. Divide by just those weights so a 1-week-old log isn't
  // diluted by the empty 2nd/3rd weeks it never had.
  const elapsedWeeks = Math.min(
    USAGE_WEEK_WEIGHTS.length,
    Math.floor(oldestAgo / 7) + 1
  );
  const denom = USAGE_WEEK_WEIGHTS.slice(0, elapsedWeeks).reduce(
    (sum, weight) => sum + weight,
    0
  );
  if (denom <= 0) return null;
  return Math.round((weighted / denom) * 10) / 10;
}

/** Count distinct active study days per real weekday (0 = Sunday .. 6 = Saturday). */
function collectWeekdayCounts(
  activityEvents: ActivityLogEvent[],
  today: Date
): number[] {
  const counts = [0, 0, 0, 0, 0, 0, 0];
  const seen = new Set<string>();
  for (const event of activityEvents) {
    const date = new Date(event.at);
    if (Number.isNaN(date.getTime())) continue;
    const ago = daysBetween(date, today);
    if (ago < 0 || ago >= USAGE_WEEK_WINDOW_DAYS) continue;
    const key = toLocalDateKey(date);
    if (seen.has(key)) continue;
    seen.add(key);
    counts[date.getDay()] += 1;
  }
  return counts;
}

/** Top `round(daysPerWeek)` weekdays by activity count, ordered most-active first. */
function computeUsualWeekdays(
  weekdayCounts: number[],
  daysPerWeek: number | null
): number[] {
  if (daysPerWeek === null) return [];
  const n = Math.max(0, Math.min(7, Math.round(daysPerWeek)));
  if (n === 0) return [];
  const ranked = [0, 1, 2, 3, 4, 5, 6]
    .filter((weekday) => (weekdayCounts[weekday] ?? 0) > 0)
    .sort((a, b) => {
      const diff = (weekdayCounts[b] ?? 0) - (weekdayCounts[a] ?? 0);
      return diff !== 0 ? diff : a - b;
    });
  return ranked.slice(0, n);
}

function computeUsualTimeOfDay(activityEvents: ActivityLogEvent[]): TimeOfDay | null {
  const counts: Record<TimeOfDay, number> = { morning: 0, afternoon: 0, evening: 0, night: 0 };
  let total = 0;
  for (const event of activityEvents) {
    const date = new Date(event.at);
    if (Number.isNaN(date.getTime())) continue;
    counts[timeOfDayForDate(date)] += 1;
    total += 1;
  }
  if (total === 0) return null;
  let best: TimeOfDay = TIME_OF_DAY_VALUES[0];
  let bestCount = 0;
  for (const tod of TIME_OF_DAY_VALUES) {
    if (counts[tod] > bestCount) {
      best = tod;
      bestCount = counts[tod];
    }
  }
  return bestCount > 0 ? best : null;
}

function computeTypicalSessionMinutes(finishedEvents: ActivityLogEvent[]): number | null {
  const minutes = finishedEvents
    .map((event) => event.minutes)
    .filter(
      (value): value is number =>
        typeof value === 'number' && Number.isFinite(value) && value >= 0
    );
  const mid = median(minutes);
  return mid === null ? null : Math.round(mid);
}

function computeSkipRate(
  openedEvents: ActivityLogEvent[],
  skippedEvents: ActivityLogEvent[],
  today: Date
): { skipRate: number | null; skippedCount: number; shownCount: number } {
  const inWindow = (event: ActivityLogEvent): boolean => {
    const date = new Date(event.at);
    if (Number.isNaN(date.getTime())) return false;
    const ago = daysBetween(date, today);
    return ago >= 0 && ago < USAGE_SKIP_WINDOW_DAYS;
  };
  const opened = openedEvents.filter(inWindow).length;
  const skipped = skippedEvents.filter(inWindow).length;
  const shown = opened + skipped;
  return {
    skipRate: shown > 0 ? skipped / shown : null,
    skippedCount: skipped,
    shownCount: shown,
  };
}

function computeConfidence(eventCount: number, activeDays: number): UsageConfidence {
  if (eventCount < USAGE_MIN_EVENTS) return 'none';
  if (eventCount >= USAGE_OK_EVENTS && activeDays >= USAGE_OK_ACTIVE_DAYS) return 'ok';
  return 'low';
}

function buildReason(pattern: Omit<SubjectUsagePattern, 'reason'>, label: string): string {
  if (pattern.confidence === 'none') {
    const noun = pattern.subject === 'overall' ? 'study' : label;
    return `Not enough ${noun} activity yet to spot a pattern.`;
  }

  const clauses: string[] = [];
  if (pattern.usualTimeOfDay) clauses.push(`in the ${pattern.usualTimeOfDay}`);
  if (pattern.typicalSessionMinutes !== null) {
    clauses.push(`about ${pattern.typicalSessionMinutes} minutes`);
  }
  if (pattern.daysPerWeek !== null) {
    clauses.push(`${formatDaysPerWeek(pattern.daysPerWeek)} days a week`);
  }

  const prefix =
    pattern.subject === 'overall' ? 'You usually study' : `For ${label}, you usually study`;
  return clauses.length > 0
    ? `${prefix} ${clauses.join(', ')}.`
    : `${prefix} a fairly regular amount.`;
}

function computePattern(
  subject: StudySubjectId | 'overall',
  subjectEvents: ActivityLogEvent[],
  today: Date,
  label: string
): SubjectUsagePattern {
  const activityEvents = subjectEvents.filter((event) => STUDY_ACTIVITY_KINDS.has(event.kind));
  const openedEvents = subjectEvents.filter((event) => event.kind === 'study_opened');
  const skippedEvents = subjectEvents.filter((event) => event.kind === 'study_skipped');
  const finishedEvents = subjectEvents.filter((event) => event.kind === 'focus_finished');

  const activeDayMids = collectActiveDayMids(activityEvents, today);
  const eventCount = activityEvents.length;
  const daysPerWeek = computeDaysPerWeek(activeDayMids, today);
  const usualWeekdays = computeUsualWeekdays(
    collectWeekdayCounts(activityEvents, today),
    daysPerWeek
  );
  const usualTimeOfDay =
    eventCount >= USAGE_MIN_EVENTS_FOR_TIME ? computeUsualTimeOfDay(activityEvents) : null;
  const typicalSessionMinutes = computeTypicalSessionMinutes(finishedEvents);
  const { skipRate, skippedCount, shownCount } = computeSkipRate(openedEvents, skippedEvents, today);
  const confidence = computeConfidence(eventCount, activeDayMids.length);

  const base: Omit<SubjectUsagePattern, 'reason'> = {
    subject,
    eventCount,
    activeDays: activeDayMids.length,
    daysPerWeek,
    usualWeekdays,
    usualTimeOfDay,
    typicalSessionMinutes,
    skipRate,
    skippedCount,
    shownCount,
    confidence,
  };

  return { ...base, reason: buildReason(base, label) };
}

/**
 * Analyze a study-activity log and return per-subject + overall usage patterns.
 *
 * Pure: reads no storage and calls no AI. Session minutes come from
 * `focus_finished` events, attributed to a subject via the event's own `subject`
 * field, an explicit `options.subjectByTaskId` lookup, or a task_id -> subject
 * map derived from the study events already present in the log.
 */
export function computeUsagePatterns(
  events: ActivityLogEvent[],
  today: Date = new Date(),
  options: UsagePatternOptions = {}
): UsagePatternsResult {
  const safeEvents = Array.isArray(events) ? events : [];
  const derived = buildTaskSubjectMap(safeEvents);
  const subjects = options.subjects ?? USAGE_SUBJECT_IDS;
  const labels: Record<string, string> = {
    ...SUBJECT_LABELS,
    ...(options.subjectLabels ?? {}),
  };

  const bySubject = {} as Record<StudySubjectId, SubjectUsagePattern>;
  for (const subject of subjects) {
    const subjectEvents = safeEvents.filter(
      (event) => resolveEventSubject(event, derived, options.subjectByTaskId) === subject
    );
    bySubject[subject] = computePattern(
      subject,
      subjectEvents,
      today,
      labels[subject] ?? subject
    );
  }

  // Overall includes every study-prompt event plus focus sessions tied to a study subject.
  const overallEvents = safeEvents.filter((event) => {
    if (STUDY_PROMPT_KINDS.has(event.kind)) return true;
    if (event.kind === 'focus_finished' || event.kind === 'focus_abandoned') {
      return resolveEventSubject(event, derived, options.subjectByTaskId) !== null;
    }
    return false;
  });
  const overall = computePattern('overall', overallEvents, today, SUBJECT_LABELS.overall ?? 'study');

  return { today: toLocalDateKey(today), bySubject, overall };
}

/**
 * Split activity events into those attributed to `subject` and the rest.
 *
 * Pure: mirrors the attribution used by `computeUsagePatterns`, so a per-subject
 * reset removes exactly the events that shaped that subject's learned pattern
 * (including focus sessions attributed through their task_id).
 */
export function filterActivityEventsBySubject(
  events: ActivityLogEvent[],
  subject: StudySubjectId,
  options: UsagePatternOptions = {}
): { kept: ActivityLogEvent[]; removed: ActivityLogEvent[] } {
  const safeEvents = Array.isArray(events) ? events : [];
  const derived = buildTaskSubjectMap(safeEvents);
  const kept: ActivityLogEvent[] = [];
  const removed: ActivityLogEvent[] = [];
  for (const event of safeEvents) {
    if (resolveEventSubject(event, derived, options.subjectByTaskId) === subject) {
      removed.push(event);
    } else {
      kept.push(event);
    }
  }
  return { kept, removed };
}
