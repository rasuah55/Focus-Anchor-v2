import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import { formatTaskWhyReasons, getProjectNextDueDate } from './scoring';
import { Project, Task } from '../types/schema';

function makeTask(id: string, overrides: Partial<Task> = {}): Task {
  return {
    id,
    title: `Task ${id}`,
    notes_md: '',
    state: 'now',
    priority: 'none',
    energy: null,
    do_date: null,
    due_date: null,
    start_date: null,
    duration_mins: null,
    project_id: null,
    domain_id: null,
    parent_task_id: null,
    blocked_by_id: null,
    is_started: false,
    delay_count: 0,
    recurrence_rule: 'none',
    created_at: '2026-12-12T10:00:00.000Z',
    age_reset_at: '2026-12-12',
    last_touched_at: '2026-12-12T10:00:00.000Z',
    user_locked_fields: [],
    ...overrides,
  };
}

describe('formatTaskWhyReasons', () => {
  const todayStr = '2026-12-12';
  const activeProject: Project = {
    id: 'proj-1',
    title: 'Auth Gateway',
    domain_id: 'dom-work',
    goal_id: null,
    status: 'doing',
    target_date: null,
    last_activity_at: '2026-12-12T00:00:00.000Z',
  };
  const projectsById = new Map([[activeProject.id, activeProject]]);

  it('produces plain-English reasons with no numeric score formulas', () => {
    const task = makeTask('t1', {
      due_date: '2026-12-17',
      priority: 'high',
      duration_mins: 10,
      project_id: 'proj-1',
    });

    const reasons = formatTaskWhyReasons(task, [task], projectsById, todayStr);
    assert.deepEqual(reasons, [
      'Due in 5 days',
      'Quick win (15 min or less)',
      'High priority',
      'Active project',
    ]);
  });

  it('returns an empty list when no urgency or importance factors apply', () => {
    const task = makeTask('t2');
    const reasons = formatTaskWhyReasons(task, [task], projectsById, todayStr);
    assert.deepEqual(reasons, []);
  });
});

describe('getProjectNextDueDate', () => {
  const project: Project = {
    id: 'proj-1',
    title: 'Auth Gateway',
    domain_id: 'dom-work',
    goal_id: null,
    status: 'doing',
    target_date: '2026-12-30',
    last_activity_at: '2026-12-12T00:00:00.000Z',
  };

  it('returns earliest open task due date when open tasks have due dates', () => {
    const tasks = [
      makeTask('done-early', {
        project_id: 'proj-1',
        state: 'done',
        due_date: '2026-12-13',
      }),
      makeTask('open-late', {
        project_id: 'proj-1',
        due_date: '2026-12-20',
      }),
      makeTask('open-soon', {
        project_id: 'proj-1',
        due_date: '2026-12-16',
      }),
    ];

    assert.equal(getProjectNextDueDate(project, tasks), '2026-12-16');
  });

  it('falls back to project.target_date when no open task has a due date', () => {
    const tasks = [
      makeTask('open-no-due', { project_id: 'proj-1', due_date: null }),
    ];
    assert.equal(getProjectNextDueDate(project, tasks), '2026-12-30');
  });
});
