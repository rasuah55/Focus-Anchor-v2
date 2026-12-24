import { AppDataStore, Project, Task, TaskScoreBreakdown } from '../types/schema';

/**
 * Helper to parse YYYY-MM-DD or ISO date string into local midnight timestamp (ms)
 */
export function toLocalMidnightMs(dateStr: string): number {
  if (/^\d{4}-\d{2}-\d{2}$/.test(dateStr)) {
    const [y, m, d] = dateStr.split('-').map(Number);
    return new Date(y, m - 1, d, 0, 0, 0, 0).getTime();
  }
  const dt = new Date(dateStr);
  return new Date(dt.getFullYear(), dt.getMonth(), dt.getDate(), 0, 0, 0, 0).getTime();
}

export function getTodayDateStr(now: Date = new Date()): string {
  const y = now.getFullYear();
  const m = String(now.getMonth() + 1).padStart(2, '0');
  const d = String(now.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

export function addDaysToDateStr(baseDateStr: string, days: number): string {
  const ms = toLocalMidnightMs(baseDateStr);
  const dt = new Date(ms);
  dt.setDate(dt.getDate() + days);
  return getTodayDateStr(dt);
}

/**
 * Difference in calendar days: (targetDate - todayDate)
 * Positive means in the future, 0 means today, negative means in the past (overdue).
 */
export function diffDaysFromToday(dateStr: string, todayStr: string = getTodayDateStr()): number {
  const targetMs = toLocalMidnightMs(dateStr);
  const todayMs = toLocalMidnightMs(todayStr);
  return Math.round((targetMs - todayMs) / (1000 * 60 * 60 * 24));
}

export function isTaskOpen(task: Task): boolean {
  return task.state !== 'done' && task.state !== 'archived';
}

export function getProjectNextDueDate(
  project: Project,
  tasks: Task[]
): string | null {
  const openDueDates = tasks
    .filter(
      (t) =>
        t.project_id === project.id &&
        isTaskOpen(t) &&
        Boolean(t.due_date && t.due_date.trim().length > 0)
    )
    .map((t) => t.due_date!.trim())
    .sort((a, b) => toLocalMidnightMs(a) - toLocalMidnightMs(b));

  if (openDueDates.length > 0) {
    return openDueDates[0];
  }
  return project.target_date ?? null;
}

/**
 * Hard deadline (`due_date`) piecewise curve:
 * - Approaches +12 as days-to-due approaches 0 (e.g. from 14 days out down to 0 days)
 * - Holds at +12 for 2 days overdue (daysToDue in [-2, 0])
 * - Smoothly decays toward +2 over the next 14 days (daysToDue from -2 down to -16)
 *   so missed deadlines don't permanently paralyze the list.
 */
export function computeDueDateUrgency(daysToDue: number): number {
  if (daysToDue > 14) {
    // Gentle baseline awareness for far future due dates
    return Math.max(0.5, 2 - (daysToDue - 14) * 0.05);
  }
  if (daysToDue >= 0) {
    // Approaches +12 as daysToDue -> 0.
    // Smooth curve from +2 at 14 days out up to +12 at 0 days out:
    const progress = (14 - daysToDue) / 14; // 0 at 14d, 1 at 0d
    return Number((2 + 10 * Math.pow(progress, 1.6)).toFixed(2));
  }
  if (daysToDue >= -2) {
    // Holds at +12 for up to 2 days overdue
    return 12;
  }
  // Overdue by more than 2 days: decay smoothly from +12 at -2d toward +2 over the next 14 days (-2 to -16)
  const overduePastGrace = Math.abs(daysToDue + 2); // 0 at -2d, 14 at -16d
  if (overduePastGrace >= 14) {
    return 2;
  }
  const decayFactor = 1 - overduePastGrace / 14;
  return Number((2 + 10 * decayFactor).toFixed(2));
}

/**
 * Compute deterministic Urgency, Importance, and Combined Score for an open task.
 */
export function computeTaskScore(
  task: Task,
  allTasks: Task[],
  projectsById: Map<string, Project>,
  todayStr: string = getTodayDateStr()
): TaskScoreBreakdown {
  let urgency = 0;
  const reasons: string[] = [];

  // 1. Hard deadline piecewise curve
  let daysToDue: number | null = null;
  if (task.due_date) {
    daysToDue = diffDaysFromToday(task.due_date, todayStr);
    const dueBoost = computeDueDateUrgency(daysToDue);
    urgency += dueBoost;
    if (daysToDue < 0) {
      reasons.push(`Overdue ${Math.abs(daysToDue)}d (+${dueBoost})`);
    } else if (daysToDue === 0) {
      reasons.push(`Due today (+${dueBoost})`);
    } else {
      reasons.push(`Due in ${daysToDue}d (+${dueBoost})`);
    }
  }

  // 2. do_date or start_date <= today: +5
  const doDateReady = task.do_date !== null && diffDaysFromToday(task.do_date, todayStr) <= 0;
  const startDateReady = task.start_date !== null && diffDaysFromToday(task.start_date, todayStr) <= 0;
  if (doDateReady || startDateReady) {
    urgency += 5;
    reasons.push('Scheduled for today/past (+5)');
  }

  // 3. is_started: +4
  if (task.is_started) {
    urgency += 4;
    reasons.push('In progress / started (+4)');
  }

  // 4. Blocking another open task (blocked_by_id points here): +8
  const isBlockingOther = allTasks.some(
    (other) => other.id !== task.id && isTaskOpen(other) && other.blocked_by_id === task.id
  );
  if (isBlockingOther) {
    urgency += 8;
    reasons.push('Unblocks another task (+8)');
  }

  // 5. Age factor: up to +2 scaled by days since age_reset_at (cap at 14 days for +2)
  if (task.age_reset_at) {
    const daysSinceReset = -diffDaysFromToday(task.age_reset_at, todayStr);
    if (daysSinceReset > 0) {
      const ageScore = Number(Math.min(2, (daysSinceReset / 14) * 2).toFixed(2));
      if (ageScore > 0) {
        urgency += ageScore;
        reasons.push(`Age ${daysSinceReset}d (+${ageScore})`);
      }
    }
  }

  // 6. Quick-win bonus: +1.5 if duration_mins <= 15
  if (task.duration_mins !== null && task.duration_mins > 0 && task.duration_mins <= 15) {
    urgency += 1.5;
    reasons.push(`Quick win ${task.duration_mins}m (+1.5)`);
  }

  // 7. Unactionable penalties: waiting (-3), blocked by an incomplete task (-5)
  if (task.state === 'waiting') {
    urgency -= 3;
    reasons.push('Waiting state (-3)');
  }

  let isBlockedByIncomplete = false;
  if (task.blocked_by_id) {
    const blocker = allTasks.find((t) => t.id === task.blocked_by_id);
    if (blocker && isTaskOpen(blocker)) {
      isBlockedByIncomplete = true;
      urgency -= 5;
      reasons.push(`Blocked by "${blocker.title}" (-5)`);
    }
  }

  // Importance: Priority weight (high: 6, med: 3.9, low: 1.8, none: 0) + active project boost (+2)
  const priorityWeights: Record<Task['priority'], number> = {
    high: 6,
    med: 3.9,
    low: 1.8,
    none: 0,
  };
  let importance = priorityWeights[task.priority] ?? 0;
  if (importance > 0) {
    reasons.push(`${task.priority.toUpperCase()} priority (+${importance})`);
  }

  if (task.project_id) {
    const project = projectsById.get(task.project_id);
    if (project && (project.status === 'doing' || project.status === 'ongoing')) {
      importance += 2;
      reasons.push('Active project (+2)');
    }
  }

  const computedUrgency = Number(urgency.toFixed(2));
  const computedImportance = Number(importance.toFixed(2));
  const combinedScore = Number((computedUrgency + computedImportance).toFixed(2));

  return {
    computedUrgency,
    computedImportance,
    combinedScore,
    reasons,
    daysToDue,
    isBlockingOther,
    isBlockedByIncomplete,
  };
}

export function formatTaskWhyReasons(
  task: Task,
  allTasks: Task[],
  projectsById: Map<string, Project>,
  todayStr: string = getTodayDateStr()
): string[] {
  const reasons: string[] = [];

  if (task.due_date) {
    const daysToDue = diffDaysFromToday(task.due_date, todayStr);
    if (daysToDue < 0) {
      const absDays = Math.abs(daysToDue);
      reasons.push(`Overdue by ${absDays} ${absDays === 1 ? 'day' : 'days'}`);
    } else if (daysToDue === 0) {
      reasons.push('Due today');
    } else if (daysToDue === 1) {
      reasons.push('Due tomorrow');
    } else {
      reasons.push(`Due in ${daysToDue} days`);
    }
  }

  const doDiff = task.do_date ? diffDaysFromToday(task.do_date, todayStr) : null;
  const startDiff = task.start_date
    ? diffDaysFromToday(task.start_date, todayStr)
    : null;
  if (doDiff !== null && doDiff <= 0) {
    reasons.push(doDiff === 0 ? 'Scheduled for today' : 'Scheduled from earlier');
  } else if (startDiff !== null && startDiff <= 0) {
    reasons.push('Ready to start');
  }

  if (task.is_started) {
    reasons.push('Already started');
  }

  const isBlockingOther = allTasks.some(
    (other) =>
      other.id !== task.id && isTaskOpen(other) && other.blocked_by_id === task.id
  );
  if (isBlockingOther) {
    reasons.push('Unblocks another task');
  }

  if (task.duration_mins !== null && task.duration_mins > 0 && task.duration_mins <= 15) {
    reasons.push('Quick win (15 min or less)');
  }

  if (task.priority === 'high') {
    reasons.push('High priority');
  } else if (task.priority === 'med') {
    reasons.push('Medium priority');
  } else if (task.priority === 'low') {
    reasons.push('Low priority');
  }

  if (task.project_id) {
    const project = projectsById.get(task.project_id);
    if (project && (project.status === 'doing' || project.status === 'ongoing')) {
      reasons.push('Active project');
    }
  }

  if (task.state === 'waiting') {
    reasons.push('Marked as waiting');
  }

  if (task.blocked_by_id) {
    const blocker = allTasks.find((t) => t.id === task.blocked_by_id);
    if (blocker && isTaskOpen(blocker)) {
      reasons.push(`Blocked by "${blocker.title}"`);
    }
  }

  if (task.age_reset_at) {
    const daysSinceReset = -diffDaysFromToday(task.age_reset_at, todayStr);
    if (daysSinceReset > 0) {
      reasons.push(`Waiting ${daysSinceReset} ${daysSinceReset === 1 ? 'day' : 'days'}`);
    }
  }

  return reasons;
}

/**
 * Enforces deterministic invariants across the data store:
 * 1. Auto-inherit `domain_id` from `project_id` whenever a task is linked to a project.
 * 2. Enforce max 1 level of subtasks (if a parent task itself has a parent_task_id, flatten to top-level parent).
 * 3. Stage-1 Deadline Guard: Any open task with `due_date <= 1 day` from today auto-promotes to `state = 'now'`.
 */
export function enforceDeterministicRules(
  store: AppDataStore,
  todayStr: string = getTodayDateStr()
): { store: AppDataStore; promotedCount: number } {
  const projectsById = new Map<string, Project>(store.projects.map((p) => [p.id, p]));
  const tasksById = new Map<string, Task>(store.tasks.map((t) => [t.id, t]));
  let promotedCount = 0;

  const updatedTasks = store.tasks.map((task) => {
    let nextTask = { ...task };

    // Rule 1: Auto-inherit domain_id from project_id
    if (nextTask.project_id) {
      const proj = projectsById.get(nextTask.project_id);
      if (proj && nextTask.domain_id !== proj.domain_id) {
        nextTask.domain_id = proj.domain_id;
      }
    }

    // Rule 2: Enforce max 1 level of subtasks
    if (nextTask.parent_task_id) {
      const parent = tasksById.get(nextTask.parent_task_id);
      if (!parent || parent.id === nextTask.id) {
        nextTask.parent_task_id = null;
      } else if (parent.parent_task_id) {
        // Parent is already a subtask; attach to root parent instead
        nextTask.parent_task_id = parent.parent_task_id;
      }
    }

    // Rule 3: Stage-1 Deadline Guard (due_date <= 1 day from today auto-promotes to state = 'now')
    if (isTaskOpen(nextTask) && nextTask.due_date) {
      const daysToDue = diffDaysFromToday(nextTask.due_date, todayStr);
      if (daysToDue <= 1 && nextTask.state !== 'now') {
        nextTask.state = 'now';
        promotedCount++;
      }
    }

    return nextTask;
  });

  return {
    store: {
      ...store,
      tasks: updatedTasks,
    },
    promotedCount,
  };
}

/**
 * Stage-1 Deadline Guard:
 * Any open task with `due_date <= 7 days` is pinned in a compact "Upcoming Deadlines" Top Mini Rail.
 */
export function getUpcomingDeadlineTasks(
  tasks: Task[],
  domainFilter: string | 'all',
  todayStr: string = getTodayDateStr()
): Array<{ task: Task; daysToDue: number }> {
  return tasks
    .filter((t) => {
      if (!isTaskOpen(t) || !t.due_date) return false;
      if (domainFilter !== 'all' && t.domain_id !== domainFilter) return false;
      const days = diffDaysFromToday(t.due_date, todayStr);
      return days <= 7;
    })
    .map((task) => ({
      task,
      daysToDue: diffDaysFromToday(task.due_date!, todayStr),
    }))
    .sort((a, b) => a.daysToDue - b.daysToDue);
}

/**
 * Future Resurfacing:
 * When a task in `later` or `waiting` has `start_date <= today` or `do_date <= today`,
 * surface it in a compact "Just Came Up" triage banner.
 */
export function getResurfacedTasks(
  tasks: Task[],
  domainFilter: string | 'all',
  todayStr: string = getTodayDateStr()
): Task[] {
  return tasks.filter((t) => {
    if (t.state !== 'later' && t.state !== 'waiting') return false;
    if (domainFilter !== 'all' && t.domain_id !== domainFilter) return false;
    const startReady = t.start_date !== null && diffDaysFromToday(t.start_date, todayStr) <= 0;
    const doReady = t.do_date !== null && diffDaysFromToday(t.do_date, todayStr) <= 0;
    return startReady || doReady;
  });
}

/**
 * Determines whether an open task is considered "Hidden" in Daily Execution:
 * `waiting`, `backburner`, future `start_date` (> today), or `later` without a
 * `do_date <= today`.
 */
export function isTaskHiddenState(task: Task, todayStr: string = getTodayDateStr()): boolean {
  if (!isTaskOpen(task)) return false;
  if (task.state === 'waiting' || task.state === 'backburner') return true;
  if (task.start_date && diffDaysFromToday(task.start_date, todayStr) > 0) return true;
  if (task.state === 'later') {
    if (!task.do_date) return true;
    if (diffDaysFromToday(task.do_date, todayStr) > 0) return true;
  }
  return false;
}
