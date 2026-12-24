import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import type { ActivityLogEvent } from '../services/activityLog';
import {
  computeUsagePatterns,
  filterActivityEventsBySubject,
  isUsualStudyDay,
  median,
  timeOfDayForHour,
  usualStudyWeekdays,
} from './usagePatterns';

// Fixed "today" in local time so day bucketing is deterministic on any machine.
const TODAY = new Date(2026, 11, 12, 10, 0, 0);

/** ISO timestamp for `daysAgo` days before TODAY at the given local hour. */
function atLocal(daysAgo: number, hour: number): string {
  return new Date(
    TODAY.getFullYear(),
    TODAY.getMonth(),
    TODAY.getDate() - daysAgo,
    hour,
    0,
    0,
    0
  ).toISOString();
}

function ev(
  at: string,
  kind: ActivityLogEvent['kind'],
  extra: Omit<Partial<ActivityLogEvent>, 'at' | 'kind'> = {}
): ActivityLogEvent {
  return { at, kind, ...extra };
}

describe('timeOfDayForHour', () => {
  it('maps local hours to morning / afternoon / evening / night', () => {
    assert.equal(timeOfDayForHour(5), 'morning');
    assert.equal(timeOfDayForHour(11), 'morning');
    assert.equal(timeOfDayForHour(12), 'afternoon');
    assert.equal(timeOfDayForHour(16), 'afternoon');
    assert.equal(timeOfDayForHour(17), 'evening');
    assert.equal(timeOfDayForHour(21), 'evening');
    assert.equal(timeOfDayForHour(22), 'night');
    assert.equal(timeOfDayForHour(4), 'night');
    assert.equal(timeOfDayForHour(0), 'night');
  });
});

describe('median', () => {
  it('returns null for an empty list', () => {
    assert.equal(median([]), null);
  });
  it('returns the middle value for an odd count', () => {
    assert.equal(median([30, 10, 20]), 20);
  });
  it('averages the two middle values for an even count', () => {
    assert.equal(median([10, 20, 30, 40]), 25);
  });
});

describe('usualStudyWeekdays / isUsualStudyDay', () => {
  it('spreads the weekday slots deterministically', () => {
    assert.deepEqual(usualStudyWeekdays(0), []);
    assert.deepEqual(usualStudyWeekdays(7), [0, 1, 2, 3, 4, 5, 6]);
    assert.deepEqual(usualStudyWeekdays(3), [0, 2, 4]);
    assert.deepEqual(usualStudyWeekdays(2), [0, 3]);
  });

  it('is usual only when the weekday is in the learned usualWeekdays', () => {
    const usualWeekdays = [1, 3, 6];
    for (let w = 0; w < 7; w++) {
      assert.equal(
        isUsualStudyDay({ daysPerWeek: 3, usualWeekdays, weekday: w }),
        usualWeekdays.includes(w)
      );
    }
  });

  it('treats 0 or null days per week as never usual', () => {
    for (let w = 0; w < 7; w++) {
      assert.equal(
        isUsualStudyDay({ daysPerWeek: null, usualWeekdays: [], weekday: w }),
        false
      );
      assert.equal(
        isUsualStudyDay({ daysPerWeek: 0, usualWeekdays: [], weekday: w }),
        false
      );
    }
  });

  it('is always usual when studying 7 days a week', () => {
    for (let w = 0; w < 7; w++) {
      assert.equal(
        isUsualStudyDay({
          daysPerWeek: 7,
          usualWeekdays: [0, 1, 2, 3, 4, 5, 6],
          weekday: w,
        }),
        true
      );
    }
  });

  it('applies a negative "less often" delta by trimming the least-active days', () => {
    const usualWeekdays = [0, 2, 4]; // Sunday, Tuesday, Thursday (most active first)
    assert.equal(
      isUsualStudyDay({ daysPerWeek: 3, usualWeekdays, weekday: 0 }),
      true
    );
    // -2 delta keeps only the top 1 weekday (Sunday).
    assert.equal(
      isUsualStudyDay({ daysPerWeek: 3, usualWeekdays, weekday: 0, dayDelta: -2 }),
      true
    );
    assert.equal(
      isUsualStudyDay({ daysPerWeek: 3, usualWeekdays, weekday: 2, dayDelta: -2 }),
      false
    );
  });
});

describe('computeUsagePatterns', () => {
  it('handles an empty log', () => {
    const result = computeUsagePatterns([], TODAY);
    assert.equal(result.today, '2026-12-12');
    for (const subject of ['probability', 'cfa_l1'] as const) {
      const pattern = result.bySubject[subject];
      assert.equal(pattern.eventCount, 0);
      assert.equal(pattern.confidence, 'none');
      assert.equal(pattern.usualTimeOfDay, null);
      assert.equal(pattern.typicalSessionMinutes, null);
      assert.equal(pattern.skipRate, null);
      assert.equal(pattern.daysPerWeek, null);
      assert.deepEqual(pattern.usualWeekdays, []);
      assert.match(pattern.reason, /Not enough/);
    }
    assert.equal(result.overall.subject, 'overall');
    assert.equal(result.overall.confidence, 'none');
    assert.equal(result.overall.eventCount, 0);
  });

  it('reports none and no time-of-day under 5 events', () => {
    const events = [0, 1, 2].map((d) =>
      ev(atLocal(d, 20), 'study_opened', { task_id: 'p1', subject: 'probability' })
    );
    const pattern = computeUsagePatterns(events, TODAY).bySubject.probability;
    assert.equal(pattern.eventCount, 3);
    assert.equal(pattern.confidence, 'none');
    assert.equal(pattern.usualTimeOfDay, null);
    assert.match(pattern.reason, /Not enough Probability activity/);
  });

  it('names an evening pattern and a days-per-week on a young log at 5 events', () => {
    const events = [0, 1, 2, 3, 4].map((d) =>
      ev(atLocal(d, 19), 'study_opened', { task_id: 'p1', subject: 'probability' })
    );
    const pattern = computeUsagePatterns(events, TODAY).bySubject.probability;
    assert.equal(pattern.eventCount, 5);
    assert.equal(pattern.usualTimeOfDay, 'evening');
    assert.equal(pattern.confidence, 'low');
    // A 5-active-day log that is only a week old is not diluted by empty weeks.
    assert.equal(pattern.daysPerWeek, 5);
    assert.match(pattern.reason, /evening/);
    assert.match(pattern.reason, /5 days a week/);
  });

  it('uses the median of focus_finished minutes for a subject', () => {
    const events = [
      ev(atLocal(1, 19), 'study_opened', { task_id: 'pt1', subject: 'probability' }),
      ev(atLocal(1, 19), 'focus_finished', { task_id: 'pt1', minutes: 30 }),
      ev(atLocal(2, 19), 'focus_finished', { task_id: 'pt1', minutes: 20 }),
      ev(atLocal(3, 19), 'focus_finished', { task_id: 'pt1', minutes: 25 }),
    ];
    const pattern = computeUsagePatterns(events, TODAY).bySubject.probability;
    assert.equal(pattern.typicalSessionMinutes, 25);
  });

  it('attributes focus sessions via an explicit subjectByTaskId override', () => {
    const events = [
      ev(atLocal(1, 19), 'focus_finished', { task_id: 'c1', minutes: 20 }),
      ev(atLocal(2, 19), 'focus_finished', { task_id: 'c1', minutes: 30 }),
      ev(atLocal(3, 19), 'focus_finished', { task_id: 'c1', minutes: 40 }),
      ev(atLocal(4, 19), 'focus_finished', { task_id: 'c1', minutes: 50 }),
    ];
    const result = computeUsagePatterns(events, TODAY, { subjectByTaskId: { c1: 'cfa_l1' } });
    assert.equal(result.bySubject.cfa_l1.typicalSessionMinutes, 35);
    assert.equal(result.bySubject.cfa_l1.eventCount, 4);
    assert.equal(result.bySubject.probability.eventCount, 0);
  });

  it('computes the study-prompt skip rate over the last 14 days only', () => {
    const events = [
      ev(atLocal(1, 19), 'study_opened', { task_id: 'p1', subject: 'probability' }),
      ev(atLocal(2, 19), 'study_opened', { task_id: 'p1', subject: 'probability' }),
      ev(atLocal(3, 19), 'study_skipped', { task_id: 'p1', subject: 'probability' }),
      ev(atLocal(4, 19), 'study_skipped', { task_id: 'p1', subject: 'probability' }),
      // Outside the 14-day window; must be ignored by the skip rate.
      ev(atLocal(20, 19), 'study_opened', { task_id: 'p1', subject: 'probability' }),
      ev(atLocal(20, 19), 'study_skipped', { task_id: 'p1', subject: 'probability' }),
    ];
    const pattern = computeUsagePatterns(events, TODAY).bySubject.probability;
    assert.equal(pattern.shownCount, 4);
    assert.equal(pattern.skippedCount, 2);
    assert.equal(pattern.skipRate, 0.5);
  });

  it('weights days per week toward the most recent week', () => {
    const recent = [0, 1, 2, 3, 4].map((d) =>
      ev(atLocal(d, 19), 'study_opened', { task_id: 'p1', subject: 'probability' })
    );
    const older = [14, 15, 16, 17, 18].map((d) =>
      ev(atLocal(d, 19), 'study_opened', { task_id: 'p1', subject: 'probability' })
    );
    const recentRate = computeUsagePatterns(recent, TODAY).bySubject.probability.daysPerWeek;
    const olderRate = computeUsagePatterns(older, TODAY).bySubject.probability.daysPerWeek;
    // 5 active days in a one-week-old log; the same 5 staler days dilute to ~1/week.
    assert.equal(recentRate, 5);
    assert.equal(olderRate, 1);
  });

  it('learns the real weekdays from a Monday/Wednesday/Saturday log', () => {
    // TODAY is Saturday 2026-12-12. These offsets cover the last 3 weeks of
    // Saturdays (0, 7, 14), Wednesdays (3, 10, 17) and Mondays (5, 12, 19).
    const studyDays = [0, 3, 5, 7, 10, 12, 14, 17, 19];
    const events = studyDays.map((d) =>
      ev(atLocal(d, 19), 'study_opened', { task_id: 'p1', subject: 'probability' })
    );
    const pattern = computeUsagePatterns(events, TODAY).bySubject.probability;

    // Real weekdays only: Monday (1), Wednesday (3), Saturday (6).
    assert.equal(pattern.daysPerWeek, 3);
    assert.deepEqual(pattern.usualWeekdays, [1, 3, 6]);

    // Suggestions may only land on the learned weekdays.
    for (const weekday of [1, 3, 6]) {
      assert.equal(
        isUsualStudyDay({
          daysPerWeek: pattern.daysPerWeek,
          usualWeekdays: pattern.usualWeekdays,
          weekday,
        }),
        true
      );
    }
    for (const weekday of [0, 2, 4, 5]) {
      assert.equal(
        isUsualStudyDay({
          daysPerWeek: pattern.daysPerWeek,
          usualWeekdays: pattern.usualWeekdays,
          weekday,
        }),
        false
      );
    }
  });

  it('aggregates an overall pattern across subjects', () => {
    const events = [
      ev(atLocal(0, 19), 'study_opened', { task_id: 'p1', subject: 'probability' }),
      ev(atLocal(1, 19), 'study_answered', { task_id: 'p1', subject: 'probability' }),
      ev(atLocal(2, 19), 'study_opened', { task_id: 'c1', subject: 'cfa_l1' }),
      ev(atLocal(3, 19), 'study_answered', { task_id: 'c1', subject: 'cfa_l1' }),
      ev(atLocal(4, 19), 'study_opened', { task_id: 'c1', subject: 'cfa_l1' }),
    ];
    const result = computeUsagePatterns(events, TODAY);
    assert.equal(result.bySubject.probability.eventCount, 2);
    assert.equal(result.bySubject.cfa_l1.eventCount, 3);
    assert.equal(result.overall.eventCount, 5);
    assert.equal(result.overall.usualTimeOfDay, 'evening');
    assert.equal(result.overall.confidence, 'low');
  });

  it('builds a plain-language reason sentence', () => {
    const events = [
      ...[0, 1, 2, 3, 4].map((d) =>
        ev(atLocal(d, 19), 'study_opened', { task_id: 'p1', subject: 'probability' })
      ),
      ev(atLocal(0, 19), 'focus_finished', { task_id: 'p1', minutes: 20 }),
      ev(atLocal(1, 19), 'focus_finished', { task_id: 'p1', minutes: 25 }),
      ev(atLocal(2, 19), 'focus_finished', { task_id: 'p1', minutes: 30 }),
    ];
    const result = computeUsagePatterns(events, TODAY);
    assert.equal(
      result.overall.reason,
      'You usually study in the evening, about 25 minutes, 5 days a week.'
    );
    assert.match(
      result.bySubject.probability.reason,
      /^For Probability, you usually study in the evening/
    );
  });

  it('analyzes a custom subject list with custom labels', () => {
    const events = [0, 1, 2, 3, 4].map((d) =>
      ev(atLocal(d, 19), 'study_opened', { task_id: 's1', subject: 'statistics' })
    );
    const result = computeUsagePatterns(events, TODAY, {
      subjects: ['statistics'],
      subjectLabels: { statistics: 'Statistics' },
    });
    assert.equal(result.bySubject.statistics.subject, 'statistics');
    assert.equal(result.bySubject.statistics.eventCount, 5);
    assert.match(result.bySubject.statistics.reason, /^For Statistics, /);
    assert.equal(result.bySubject.probability, undefined);
  });
});

describe('filterActivityEventsBySubject', () => {
  it('removes a subject\u2019s direct events and task-attributed sessions', () => {
    const events = [
      ev(atLocal(1, 19), 'study_opened', { task_id: 'p1', subject: 'probability' }),
      ev(atLocal(1, 19), 'focus_finished', { task_id: 'p1', minutes: 25 }),
      ev(atLocal(2, 19), 'study_opened', { task_id: 'c1', subject: 'cfa_l1' }),
      ev(atLocal(2, 19), 'focus_finished', { task_id: 'c1', minutes: 30 }),
      ev(atLocal(3, 19), 'task_done', { task_id: 'p1' }),
    ];
    const { kept, removed } = filterActivityEventsBySubject(events, 'probability');
    assert.equal(removed.length, 3);
    assert.equal(kept.length, 2);
    assert.ok(kept.every((event) => event.task_id === 'c1'));
  });

  it('honors an explicit subjectByTaskId override', () => {
    const events = [
      ev(atLocal(1, 19), 'focus_finished', { task_id: 'x1', minutes: 20 }),
      ev(atLocal(2, 19), 'focus_finished', { task_id: 'x2', minutes: 30 }),
    ];
    const { kept, removed } = filterActivityEventsBySubject(events, 'cfa_l1', {
      subjectByTaskId: { x1: 'cfa_l1' },
    });
    assert.equal(removed.length, 1);
    assert.equal(removed[0].task_id, 'x1');
    assert.equal(kept.length, 1);
  });
});

describe('usage pattern reason copy', () => {
  it('describes an empty subject without an event count', () => {
    const pattern = computeUsagePatterns([], TODAY).bySubject.probability;
    assert.equal(
      pattern.reason,
      'Not enough Probability activity yet to spot a pattern.'
    );
  });

  it('avoids percentages and event counts (minutes and days only)', () => {
    const events = [
      ...[0, 1, 2, 3, 4].map((d) =>
        ev(atLocal(d, 19), 'study_opened', { task_id: 'p1', subject: 'probability' })
      ),
      ev(atLocal(1, 19), 'study_skipped', { task_id: 'p1', subject: 'probability' }),
      ev(atLocal(2, 19), 'study_skipped', { task_id: 'p1', subject: 'probability' }),
    ];
    const pattern = computeUsagePatterns(events, TODAY).bySubject.probability;
    assert.ok(!pattern.reason.includes('%'));
    assert.ok(!pattern.reason.includes(' events'));
    assert.ok(pattern.reason.includes('5 days a week'));
    // Days are always whole numbers, never decimals.
    assert.ok(!/\d\.\d days a week/.test(pattern.reason));
  });
});