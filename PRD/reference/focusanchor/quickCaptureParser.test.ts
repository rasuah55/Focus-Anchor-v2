import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import {
  parseQuickCapture,
  resolveQuickCaptureMode,
} from './quickCaptureParser';
import { Domain, Project } from '../types/schema';

const TEST_DOMAINS: Domain[] = [
  {
    id: 'dom-work',
    name: 'Work',
    domain_type: 'area',
    status: 'active',
    description: 'Day job',
    color: '#1C1C1A',
  },
  {
    id: 'dom-life',
    name: 'Life',
    domain_type: 'area',
    status: 'active',
    description: 'Home and health',
    color: '#2B7A4B',
  },
  {
    id: 'dom-side',
    name: 'Side Projects',
    domain_type: 'area',
    status: 'active',
    description: 'Tinkering',
    color: '#EA4E1B',
  },
];

const TEST_PROJECTS: Project[] = [
  {
    id: 'proj-apollo',
    title: 'Apollo Migration',
    domain_id: 'dom-work',
    goal_id: null,
    status: 'doing',
    target_date: null,
    last_activity_at: '2026-12-10T00:00:00.000Z',
  },
];

// Saturday 12 Dec 2026, 09:00 local time
const REF_DATE = new Date(2026, 11, 12, 9, 0, 0);

describe('quickCaptureParser', () => {
  it('parses "call dentist tomorrow 3pm #life 15m"', () => {
    const result = parseQuickCapture('call dentist tomorrow 3pm #life 15m', {
      domains: TEST_DOMAINS,
      projects: TEST_PROJECTS,
      referenceDate: REF_DATE,
    });

    assert.equal(result.cleanedTitle, 'call dentist');
    assert.equal(result.doDate, '2026-12-13');
    assert.equal(result.dueDate, null);
    assert.equal(result.dateField, 'do_date');
    assert.equal(result.dateSummary, 'tomorrow 3pm');
    assert.equal(result.timeNote, 'Time: 3:00 PM');
    assert.equal(result.domainId, 'dom-life');
    assert.equal(result.projectId, null);
    assert.equal(result.durationMins, 15);
    assert.equal(result.recurrenceRule, 'none');
    assert.deepEqual(
      result.chips.map((c) => c.label),
      ['Tomorrow 3pm', 'LIFE', '15 min']
    );
  });

  it('parses "buy milk" without extra fields', () => {
    const result = parseQuickCapture('buy milk', {
      domains: TEST_DOMAINS,
      projects: TEST_PROJECTS,
      referenceDate: REF_DATE,
    });

    assert.equal(result.cleanedTitle, 'buy milk');
    assert.equal(result.doDate, null);
    assert.equal(result.dueDate, null);
    assert.equal(result.dateSummary, null);
    assert.equal(result.timeNote, null);
    assert.equal(result.domainId, null);
    assert.equal(result.projectId, null);
    assert.equal(result.durationMins, null);
    assert.equal(result.recurrenceRule, 'none');
    assert.equal(result.chips.length, 0);
  });

  it('parses "review deck next week"', () => {
    const result = parseQuickCapture('review deck next week', {
      domains: TEST_DOMAINS,
      projects: TEST_PROJECTS,
      referenceDate: REF_DATE,
    });

    assert.equal(result.cleanedTitle, 'review deck');
    assert.equal(result.doDate, '2026-12-19');
    assert.equal(result.dueDate, null);
    assert.equal(result.dateField, 'do_date');
    assert.equal(result.timeNote, null);
    assert.equal(result.chips.length, 1);
    assert.equal(result.chips[0].kind, 'date');
  });

  it('parses "plan week #work"', () => {
    const result = parseQuickCapture('plan week #work', {
      domains: TEST_DOMAINS,
      projects: TEST_PROJECTS,
      referenceDate: REF_DATE,
    });

    assert.equal(result.cleanedTitle, 'plan week');
    assert.equal(result.domainId, 'dom-work');
    assert.equal(result.doDate, null);
    assert.equal(result.dueDate, null);
    assert.deepEqual(
      result.chips.map((c) => c.label),
      ['WORK']
    );
  });

  it('sets due_date when date is preceded by "due" or "by"', () => {
    const byRes = parseQuickCapture('submit taxes by Friday', {
      domains: TEST_DOMAINS,
      projects: TEST_PROJECTS,
      referenceDate: REF_DATE,
    });
    assert.equal(byRes.cleanedTitle, 'submit taxes');
    assert.equal(byRes.doDate, null);
    assert.equal(byRes.dueDate, '2026-12-18');
    assert.equal(byRes.dateField, 'due_date');
    assert.ok(byRes.chips[0].label.startsWith('Due '));

    const dueRes = parseQuickCapture('file paperwork due tomorrow', {
      domains: TEST_DOMAINS,
      projects: TEST_PROJECTS,
      referenceDate: REF_DATE,
    });
    assert.equal(dueRes.cleanedTitle, 'file paperwork');
    assert.equal(dueRes.doDate, null);
    assert.equal(dueRes.dueDate, '2026-12-13');
    assert.equal(dueRes.dateField, 'due_date');
  });

  it('parses compound durations (1h, 1h30) and project tags', () => {
    const res1 = parseQuickCapture('deep work 1h30 #apollo', {
      domains: TEST_DOMAINS,
      projects: TEST_PROJECTS,
      referenceDate: REF_DATE,
    });
    assert.equal(res1.cleanedTitle, 'deep work');
    assert.equal(res1.durationMins, 90);
    assert.equal(res1.projectId, 'proj-apollo');
    assert.equal(res1.domainId, 'dom-work');
    assert.deepEqual(
      res1.chips.map((c) => c.label),
      ['Apollo Migration', '1h 30m']
    );

    const res2 = parseQuickCapture('read docs 1h #side', {
      domains: TEST_DOMAINS,
      projects: TEST_PROJECTS,
      referenceDate: REF_DATE,
    });
    assert.equal(res2.cleanedTitle, 'read docs');
    assert.equal(res2.durationMins, 60);
    assert.equal(res2.domainId, 'dom-side');
  });

  it('parses recurrence phrases ("every day", "every week", "every monday")', () => {
    const daily = parseQuickCapture('take vitamins every day', {
      domains: TEST_DOMAINS,
      projects: TEST_PROJECTS,
      referenceDate: REF_DATE,
    });
    assert.equal(daily.cleanedTitle, 'take vitamins');
    assert.equal(daily.recurrenceRule, 'daily');

    const weekly = parseQuickCapture('inbox zero every week', {
      domains: TEST_DOMAINS,
      projects: TEST_PROJECTS,
      referenceDate: REF_DATE,
    });
    assert.equal(weekly.cleanedTitle, 'inbox zero');
    assert.equal(weekly.recurrenceRule, 'weekly');

    const monday = parseQuickCapture('team sync every monday', {
      domains: TEST_DOMAINS,
      projects: TEST_PROJECTS,
      referenceDate: REF_DATE,
    });
    assert.equal(monday.cleanedTitle, 'team sync');
    assert.equal(monday.recurrenceRule, 'weekly');
    assert.equal(monday.doDate, '2026-12-14');
    assert.deepEqual(
      monday.chips.map((c) => c.label),
      ['Every Monday']
    );
  });

  it('restores words into title when a chip is dismissed', () => {
    const initial = parseQuickCapture('call dentist tomorrow 3pm #life 15m', {
      domains: TEST_DOMAINS,
      projects: TEST_PROJECTS,
      referenceDate: REF_DATE,
    });
    const dateChip = initial.chips.find((c) => c.kind === 'date');
    assert.ok(dateChip);

    const afterDismiss = parseQuickCapture(
      'call dentist tomorrow 3pm #life 15m',
      {
        domains: TEST_DOMAINS,
        projects: TEST_PROJECTS,
        referenceDate: REF_DATE,
        dismissedKeys: new Set([dateChip.key]),
      }
    );

    assert.equal(afterDismiss.cleanedTitle, 'call dentist tomorrow 3pm');
    assert.equal(afterDismiss.doDate, null);
    assert.equal(afterDismiss.timeNote, null);
    assert.equal(afterDismiss.domainId, 'dom-life');
    assert.equal(afterDismiss.durationMins, 15);
  });

  it('caps chrono parsing to the first 500 characters', () => {
    const longPrefix = 'a'.repeat(510);
    const result = parseQuickCapture(`${longPrefix} tomorrow`, {
      domains: TEST_DOMAINS,
      projects: TEST_PROJECTS,
      referenceDate: REF_DATE,
    });

    assert.equal(result.doDate, null);
    assert.equal(result.dueDate, null);
    assert.equal(result.cleanedTitle, `${longPrefix} tomorrow`);
  });

  it('detects "n " note prefix without flipping toggle mode', () => {
    assert.deepEqual(resolveQuickCaptureMode('n rough idea', 'task'), {
      effectiveMode: 'note',
      triggeredByPrefix: true,
      noteBody: 'rough idea',
    });
    assert.deepEqual(resolveQuickCaptureMode('new shoes', 'task'), {
      effectiveMode: 'task',
      triggeredByPrefix: false,
      noteBody: '',
    });
    assert.deepEqual(resolveQuickCaptureMode('any note text', 'note'), {
      effectiveMode: 'note',
      triggeredByPrefix: false,
      noteBody: 'any note text',
    });
  });
});
