import * as chrono from 'chrono-node';
import { Domain, Project, RecurrenceRule } from '../types/schema';

export const MAX_CHRONO_INPUT_LENGTH = 500;

export type QuickCaptureMode = 'task' | 'note';

export type QuickCaptureChipKind =
  | 'date'
  | 'domain'
  | 'project'
  | 'duration'
  | 'recurrence';

export interface QuickCaptureChip {
  key: string;
  kind: QuickCaptureChipKind;
  label: string;
  rawText: string;
}

export interface QuickCaptureParseOptions {
  domains: Domain[];
  projects: Project[];
  referenceDate?: Date;
  dismissedKeys?: ReadonlySet<string>;
}

export interface ParsedQuickCapture {
  cleanedTitle: string;
  doDate: string | null;
  dueDate: string | null;
  dateField: 'do_date' | 'due_date' | null;
  dateSummary: string | null;
  timeNote: string | null;
  durationMins: number | null;
  domainId: string | null;
  projectId: string | null;
  recurrenceRule: RecurrenceRule;
  chips: QuickCaptureChip[];
}

interface TextSpan {
  start: number;
  end: number;
}

const SHORT_WEEKDAYS = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'] as const;
const SHORT_MONTHS = [
  'Jan',
  'Feb',
  'Mar',
  'Apr',
  'May',
  'Jun',
  'Jul',
  'Aug',
  'Sep',
  'Oct',
  'Nov',
  'Dec',
] as const;

const WEEKDAY_ALIASES: Record<string, { index: number; label: string }> = {
  sun: { index: 0, label: 'Sunday' },
  sunday: { index: 0, label: 'Sunday' },
  mon: { index: 1, label: 'Monday' },
  monday: { index: 1, label: 'Monday' },
  tue: { index: 2, label: 'Tuesday' },
  tues: { index: 2, label: 'Tuesday' },
  tuesday: { index: 2, label: 'Tuesday' },
  wed: { index: 3, label: 'Wednesday' },
  wednesday: { index: 3, label: 'Wednesday' },
  thu: { index: 4, label: 'Thursday' },
  thur: { index: 4, label: 'Thursday' },
  thurs: { index: 4, label: 'Thursday' },
  thursday: { index: 4, label: 'Thursday' },
  fri: { index: 5, label: 'Friday' },
  friday: { index: 5, label: 'Friday' },
  sat: { index: 6, label: 'Saturday' },
  saturday: { index: 6, label: 'Saturday' },
};

export function resolveQuickCaptureMode(
  rawText: string,
  toggleMode: QuickCaptureMode
): {
  effectiveMode: QuickCaptureMode;
  triggeredByPrefix: boolean;
  noteBody: string;
} {
  if (toggleMode === 'note') {
    return {
      effectiveMode: 'note',
      triggeredByPrefix: false,
      noteBody: rawText.trim(),
    };
  }
  const trimmedStart = rawText.trimStart();
  if (/^n\s+/i.test(trimmedStart)) {
    return {
      effectiveMode: 'note',
      triggeredByPrefix: true,
      noteBody: trimmedStart.replace(/^n\s+/i, '').trim(),
    };
  }
  return {
    effectiveMode: 'task',
    triggeredByPrefix: false,
    noteBody: '',
  };
}

export function formatLocalDateStr(date: Date): string {
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, '0');
  const d = String(date.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

function formatDomainKey(name: string): string {
  const upper = name.trim().toUpperCase();
  if (upper.startsWith('SIDE')) return 'SIDE';
  if (upper.startsWith('HOBB')) return 'HOBBY';
  return upper;
}

function slugify(value: string): string {
  return value.toLowerCase().replace(/[^a-z0-9]+/g, '');
}

function kebabify(value: string): string {
  return value
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '');
}

function formatTimeShort(date: Date): string {
  const hours24 = date.getHours();
  const mins = date.getMinutes();
  const suffix = hours24 >= 12 ? 'pm' : 'am';
  const hours12 = hours24 % 12 || 12;
  if (mins === 0) return `${hours12}${suffix}`;
  return `${hours12}:${String(mins).padStart(2, '0')}${suffix}`;
}

function formatTimeNote(date: Date): string {
  const hours24 = date.getHours();
  const mins = date.getMinutes();
  const suffix = hours24 >= 12 ? 'PM' : 'AM';
  const hours12 = hours24 % 12 || 12;
  return `Time: ${hours12}:${String(mins).padStart(2, '0')} ${suffix}`;
}

function diffCalendarDays(target: Date, ref: Date): number {
  const tMid = new Date(
    target.getFullYear(),
    target.getMonth(),
    target.getDate()
  ).getTime();
  const rMid = new Date(
    ref.getFullYear(),
    ref.getMonth(),
    ref.getDate()
  ).getTime();
  return Math.round((tMid - rMid) / (24 * 60 * 60 * 1000));
}

function formatDateDisplay(
  date: Date,
  refDate: Date,
  hasTime: boolean,
  isDue: boolean
): { chipLabel: string; summary: string } {
  const diff = diffCalendarDays(date, refDate);
  let baseChip: string;
  let baseSummary: string;
  if (diff === 0) {
    baseChip = 'Today';
    baseSummary = 'today';
  } else if (diff === 1) {
    baseChip = 'Tomorrow';
    baseSummary = 'tomorrow';
  } else {
    const formatted = `${SHORT_WEEKDAYS[date.getDay()]} ${date.getDate()} ${SHORT_MONTHS[date.getMonth()]}`;
    baseChip = formatted;
    baseSummary = formatted;
  }

  const timeSuffix = hasTime ? ` ${formatTimeShort(date)}` : '';
  const chipLabel = `${isDue ? 'Due ' : ''}${baseChip}${timeSuffix}`;
  const summary = `${isDue ? 'due ' : ''}${baseSummary}${timeSuffix}`;
  return { chipLabel, summary };
}

function formatDurationChipLabel(mins: number): string {
  if (mins < 60) return `${mins} min`;
  const hours = Math.floor(mins / 60);
  const rem = mins % 60;
  if (rem === 0) return `${hours} hr`;
  return `${hours}h ${rem}m`;
}

function nextWeekdayDate(refDate: Date, weekdayIndex: number): Date {
  const base = new Date(
    refDate.getFullYear(),
    refDate.getMonth(),
    refDate.getDate()
  );
  const current = base.getDay();
  let delta = (weekdayIndex - current + 7) % 7;
  if (delta === 0) delta = 7;
  base.setDate(base.getDate() + delta);
  return base;
}

function overlapsAny(span: TextSpan, occupied: TextSpan[]): boolean {
  return occupied.some((o) => span.start < o.end && span.end > o.start);
}

function maskSpans(text: string, spans: TextSpan[]): string {
  const chars = text.split('');
  for (const span of spans) {
    const start = Math.max(0, span.start);
    const end = Math.min(chars.length, span.end);
    for (let i = start; i < end; i++) {
      chars[i] = ' ';
    }
  }
  return chars.join('');
}

function matchDomainTag(word: string, domains: Domain[]): Domain | null {
  const lower = word.toLowerCase();
  const wordSlug = slugify(word);
  const active = domains.filter((d) => d.status === 'active');

  for (const dom of active) {
    const nameLower = dom.name.trim().toLowerCase();
    const keyLower = formatDomainKey(dom.name).toLowerCase();
    const nameSlug = slugify(dom.name);
    const nameKebab = kebabify(dom.name);
    const firstWord = nameLower.split(/\s+/)[0] ?? '';

    if (
      lower === nameLower ||
      lower === keyLower ||
      lower === nameKebab ||
      (wordSlug && wordSlug === nameSlug) ||
      (firstWord && lower === firstWord)
    ) {
      return dom;
    }
  }
  return null;
}

function matchProjectTag(word: string, projects: Project[]): Project | null {
  const lower = word.toLowerCase();
  const wordSlug = slugify(word);
  const active = projects.filter(
    (p) => p.status !== 'done' && p.status !== 'archived'
  );

  // Pass 1: exact title, kebab, or compact slug match
  for (const proj of active) {
    const titleLower = proj.title.trim().toLowerCase();
    if (
      lower === titleLower ||
      lower === kebabify(proj.title) ||
      (wordSlug && wordSlug === slugify(proj.title))
    ) {
      return proj;
    }
  }

  // Pass 2: whole-word match inside project title (min 3 chars to avoid noise)
  if (lower.length >= 3) {
    for (const proj of active) {
      const words = proj.title
        .toLowerCase()
        .split(/[^a-z0-9]+/)
        .filter(Boolean);
      if (words.includes(lower)) {
        return proj;
      }
    }
  }

  return null;
}

export function parseQuickCapture(
  rawText: string,
  options: QuickCaptureParseOptions
): ParsedQuickCapture {
  const refDate = options.referenceDate ?? new Date();
  const dismissed = options.dismissedKeys ?? new Set<string>();
  const parseSlice = rawText.slice(0, MAX_CHRONO_INPUT_LENGTH);

  const removalSpans: TextSpan[] = [];
  const chronoMaskSpans: TextSpan[] = [];
  const chips: QuickCaptureChip[] = [];

  let domainId: string | null = null;
  let projectId: string | null = null;
  let durationMins: number | null = null;
  let recurrenceRule: RecurrenceRule = 'none';
  let impliedRecurrenceWeekday: number | null = null;
  let doDate: string | null = null;
  let dueDate: string | null = null;
  let dateField: 'do_date' | 'due_date' | null = null;
  let dateSummary: string | null = null;
  let timeNote: string | null = null;

  // 1. Parse #word tags (domains and projects)
  const tagRegex = /(^|\s)(#([A-Za-z0-9_-]+))/g;
  let tagMatch: RegExpExecArray | null;
  while ((tagMatch = tagRegex.exec(parseSlice)) !== null) {
    const leadLen = tagMatch[1].length;
    const rawToken = tagMatch[2];
    const word = tagMatch[3];
    const start = tagMatch.index + leadLen;
    const end = start + rawToken.length;
    const span: TextSpan = { start, end };

    const matchedDomain = matchDomainTag(word, options.domains);
    if (matchedDomain) {
      chronoMaskSpans.push(span);
      const key = `tag:${word.toLowerCase()}`;
      if (!dismissed.has(key) && domainId === null && projectId === null) {
        domainId = matchedDomain.id;
        removalSpans.push(span);
        chips.push({
          key,
          kind: 'domain',
          label: formatDomainKey(matchedDomain.name),
          rawText: rawToken,
        });
      }
      continue;
    }

    const matchedProject = matchProjectTag(word, options.projects);
    if (matchedProject) {
      chronoMaskSpans.push(span);
      const key = `tag:${word.toLowerCase()}`;
      if (!dismissed.has(key) && projectId === null) {
        projectId = matchedProject.id;
        domainId = matchedProject.domain_id;
        removalSpans.push(span);
        chips.push({
          key,
          kind: 'project',
          label: matchedProject.title,
          rawText: rawToken,
        });
      }
    }
  }

  // 2. Parse recurrence ("every day", "every week", "every month", "every monday")
  const recurrenceRegex =
    /\bevery\s+(day|week|month|monday|tuesday|wednesday|thursday|friday|saturday|sunday|mon|tues|tue|wed|thurs|thur|thu|fri|sat|sun)\b/gi;
  let recMatch: RegExpExecArray | null;
  while ((recMatch = recurrenceRegex.exec(parseSlice)) !== null) {
    const span: TextSpan = {
      start: recMatch.index,
      end: recMatch.index + recMatch[0].length,
    };
    if (overlapsAny(span, chronoMaskSpans)) continue;

    // Always mask from chrono so "every monday" doesn't also spawn a "Monday" date chip
    chronoMaskSpans.push(span);

    const token = recMatch[1].toLowerCase();
    const rawToken = recMatch[0];
    const key = `recurrence:${rawToken.toLowerCase()}`;

    if (dismissed.has(key) || recurrenceRule !== 'none') continue;

    let label = '';
    if (token === 'day') {
      recurrenceRule = 'daily';
      label = 'Every day';
    } else if (token === 'week') {
      recurrenceRule = 'weekly';
      label = 'Every week';
    } else if (token === 'month') {
      recurrenceRule = 'monthly';
      label = 'Every month';
    } else {
      const weekday = WEEKDAY_ALIASES[token];
      if (!weekday) continue;
      recurrenceRule = 'weekly';
      impliedRecurrenceWeekday = weekday.index;
      label = `Every ${weekday.label}`;
    }

    removalSpans.push(span);
    chips.push({
      key,
      kind: 'recurrence',
      label,
      rawText: rawToken,
    });
    break;
  }

  // 3. Parse duration ("15m", "1h", "1h30", "1h 30m", "45 min")
  const durationRegex =
    /\b(?:(\d{1,2})\s*(?:h|hr|hrs|hour|hours)\s*(\d{1,2})\s*(?:m|min|mins|minute|minutes)?|(\d{1,2}(?:\.\d+)?)\s*(?:h|hr|hrs|hour|hours)|(\d{1,3})\s*(?:m|min|mins|minute|minutes))\b/gi;
  let durMatch: RegExpExecArray | null;
  while ((durMatch = durationRegex.exec(parseSlice)) !== null) {
    const span: TextSpan = {
      start: durMatch.index,
      end: durMatch.index + durMatch[0].length,
    };
    if (overlapsAny(span, chronoMaskSpans)) continue;

    let mins = 0;
    if (durMatch[1] !== undefined && durMatch[2] !== undefined) {
      const h = Number(durMatch[1]);
      const m = Number(durMatch[2]);
      if (m < 60) mins = h * 60 + m;
    } else if (durMatch[3] !== undefined) {
      mins = Math.round(Number(durMatch[3]) * 60);
    } else if (durMatch[4] !== undefined) {
      mins = Number(durMatch[4]);
    }

    if (mins <= 0 || mins > 1440) continue;

    chronoMaskSpans.push(span);
    const rawToken = durMatch[0];
    const key = `duration:${rawToken.toLowerCase()}`;

    if (dismissed.has(key) || durationMins !== null) continue;

    durationMins = mins;
    removalSpans.push(span);
    chips.push({
      key,
      kind: 'duration',
      label: formatDurationChipLabel(mins),
      rawText: rawToken,
    });
    break;
  }

  // 4. Parse natural-language date/time via chrono-node (capped at first 500 chars)
  const maskedForChrono = maskSpans(parseSlice, chronoMaskSpans);
  const chronoResults = chrono.parse(maskedForChrono, refDate, {
    forwardDate: true,
  });

  if (chronoResults.length > 0) {
    const match = chronoResults[0];
    let spanStart = match.index;
    const spanEnd = match.index + match.text.length;

    const beforeText = parseSlice.slice(0, spanStart);
    const prefixDueBy = /(?:^|\s)(due|by)\s+$/i.exec(beforeText);
    const matchStartsWithBy = /^(due|by)\s+/i.test(match.text);
    const isDue = Boolean(prefixDueBy) || matchStartsWithBy;

    if (prefixDueBy) {
      const keywordStart = beforeText.length - prefixDueBy[0].length + (prefixDueBy[0].startsWith(' ') || prefixDueBy[0].startsWith('\t') ? 1 : 0);
      spanStart = keywordStart;
    }

    const fullRawDateText = parseSlice.slice(spanStart, spanEnd);
    const key = `date:${fullRawDateText.toLowerCase().trim()}`;

    if (!dismissed.has(key)) {
      const parsedDate = match.start.date();
      const dateStr = formatLocalDateStr(parsedDate);
      const hasTime = match.start.isCertain('hour');
      const { chipLabel, summary } = formatDateDisplay(
        parsedDate,
        refDate,
        hasTime,
        isDue
      );

      if (isDue) {
        dueDate = dateStr;
        dateField = 'due_date';
      } else {
        doDate = dateStr;
        dateField = 'do_date';
      }
      dateSummary = summary;
      if (hasTime) {
        timeNote = formatTimeNote(parsedDate);
      }

      removalSpans.push({ start: spanStart, end: spanEnd });
      chips.unshift({
        key,
        kind: 'date',
        label: chipLabel,
        rawText: fullRawDateText,
      });
    }
  } else if (impliedRecurrenceWeekday !== null) {
    const nextDate = nextWeekdayDate(refDate, impliedRecurrenceWeekday);
    doDate = formatLocalDateStr(nextDate);
    dateField = 'do_date';
  }

  // 5. Remove active matched spans from rawText to form cleanedTitle
  const sortedSpans = [...removalSpans].sort((a, b) => b.start - a.start);
  let cleaned = rawText;
  for (const span of sortedSpans) {
    cleaned = cleaned.slice(0, span.start) + ' ' + cleaned.slice(span.end);
  }
  cleaned = cleaned.replace(/\s{2,}/g, ' ').trim();

  if (!cleaned) {
    cleaned = rawText.trim();
  }

  return {
    cleanedTitle: cleaned,
    doDate,
    dueDate,
    dateField,
    dateSummary,
    timeNote,
    durationMins,
    domainId,
    projectId,
    recurrenceRule,
    chips,
  };
}
