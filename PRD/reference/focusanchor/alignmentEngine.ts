import {
  addDaysToDateStr,
  computeTaskScore,
  diffDaysFromToday,
  getTodayDateStr,
  isTaskOpen,
} from './scoring';
import {
  Domain,
  Goal,
  Habit,
  HabitPauseRange,
  HealthThresholds,
  Note,
  Project,
  Task,
} from '../types/schema';
import type { VaultNote } from '../types/vault';

export const DEFAULT_HEALTH_THRESHOLDS: HealthThresholds = {
  overflowingNowCount: 8,
  staleInboxDays: 7,
  dormantProjectDays: 30,
  chronicDelayCount: 3,
  recurringPileupCount: 3,
};

export interface GoalProgressSummary {
  goal: Goal;
  domain: Domain | undefined;
  completedMilestones: number;
  totalMilestones: number;
  linkedProjects: Project[];
  completedProjectsCount: number;
  progressPct: number;
}

export interface ProjectDayCell {
  dateStr: string;
  touchCount: number;
  isToday: boolean;
}

export interface ProjectMomentumSummary {
  project: Project;
  domain: Domain | undefined;
  openTasksCount: number;
  daysSinceLastActivity: number;
  cells21d: ProjectDayCell[];
  activeDaysCount21d: number;
}

export interface RecurringPileupGroup {
  signature: string;
  displayTitle: string;
  recurrenceRule: Task['recurrence_rule'];
  instances: Task[]; // sorted with the 1 recommended keeper first, rest are duplicates to archive
  keeperTask: Task;
  duplicateTasks: Task[];
}

export interface DuplicateTaskCluster {
  clusterKey: string;
  primaryTask: Task;
  duplicateTasks: Task[];
  allTasks: Task[];
  mergedPreview: {
    title: string;
    earliestDueDate: string | null;
    longestDurationMins: number | null;
    combinedNotesMd: string;
  };
}

export interface SystemHealthReport {
  score: number; // 0 to 100
  overflowingNow: {
    isTriggered: boolean;
    currentNowCount: number;
    threshold: number;
    excessCount: number;
    lowestScoreTaskIdsToMove: string[];
  };
  staleInbox: {
    isTriggered: boolean;
    thresholdDays: number;
    tasks: Array<{ task: Task; ageDays: number }>;
  };
  starvedProjects: {
    isTriggered: boolean;
    projects: Project[];
  };
  dormantProjects: {
    isTriggered: boolean;
    thresholdDays: number;
    projects: Array<{ project: Project; daysIdle: number }>;
  };
  recurringPileups: {
    isTriggered: boolean;
    thresholdCount: number;
    groups: RecurringPileupGroup[];
  };
  chronicProcrastination: {
    isTriggered: boolean;
    thresholdDelayCount: number;
    tasks: Task[];
  };
  duplicateClusters: {
    isTriggered: boolean;
    clusters: DuplicateTaskCluster[];
  };
}

export interface WeeklyReviewReport {
  windowStartStr: string;
  windowEndStr: string;
  totalCompleted7d: number;
  completedByDomain: Array<{
    domain: Domain;
    completedTasks: Task[];
  }>;
  projectsTouched: Array<{
    project: Project;
    domainName: string;
    lastActivityDate: string;
  }>;
  stalledTasks: Task[];
  averageDelayCount: number;
  recentBreadcrumbs: Note[];
}

export interface HabitDayCell {
  dateStr: string;
  status: 'done' | 'paused' | 'idle';
  isToday: boolean;
}

export interface HabitEvaluation {
  habit: Habit;
  domain: Domain | undefined;
  completedInWindow: number;
  effectiveTargetInWindow: number;
  pausedDaysInWindow: number;
  isPausedToday: boolean;
  isDoneToday: boolean;
  isConforming: boolean;
  isNeededToday: boolean;
  emaStrengthPct: number; // 0 to 100
  cells21d: HabitDayCell[];
}

/**
 * 1. Goals Panel: Deterministic progress bars computed automatically from
 * completed embedded `milestones` and linked `Projects`.
 */
export function computeGoalProgressSummaries(
  goals: Goal[],
  projects: Project[],
  tasks: Task[],
  domains: Domain[]
): GoalProgressSummary[] {
  const domainsById = new Map(domains.map((d) => [d.id, d]));

  return goals
    .filter((g) => g.status === 'active' || g.status === 'dream')
    .map((goal) => {
      const totalMilestones = goal.milestones.length;
      const completedMilestones = goal.milestones.filter((m) => m.done).length;

      const linkedProjects = projects.filter(
        (p) => p.goal_id === goal.id && p.status !== 'archived'
      );

      // Each linked project contributes a 0..1 completion unit based on status === 'done'
      // or ratio of completed tasks in that project
      let projectUnitsEarned = 0;
      let completedProjectsCount = 0;

      for (const proj of linkedProjects) {
        if (proj.status === 'done') {
          projectUnitsEarned += 1;
          completedProjectsCount += 1;
        } else {
          const projTasks = tasks.filter(
            (t) => t.project_id === proj.id && t.state !== 'archived'
          );
          if (projTasks.length > 0) {
            const doneCount = projTasks.filter((t) => t.state === 'done').length;
            projectUnitsEarned += doneCount / projTasks.length;
            if (doneCount === projTasks.length) {
              completedProjectsCount += 1;
            }
          }
        }
      }

      const totalUnits = totalMilestones + linkedProjects.length;
      const earnedUnits = completedMilestones + projectUnitsEarned;
      const progressPct =
        totalUnits > 0
          ? Math.max(0, Math.min(100, Math.round((earnedUnits / totalUnits) * 100)))
          : goal.status === 'achieved'
          ? 100
          : 0;

      return {
        goal,
        domain: domainsById.get(goal.domain_id),
        completedMilestones,
        totalMilestones,
        linkedProjects,
        completedProjectsCount,
        progressPct,
      };
    });
}

/**
 * 2. Project Momentum Strip: 21-day visual activity strip beside each active/on-hold Project.
 */
export function computeProjectMomentumSummaries(
  projects: Project[],
  tasks: Task[],
  breadcrumbs: Note[],
  projectNotes: VaultNote[],
  domains: Domain[],
  todayStr: string = getTodayDateStr()
): ProjectMomentumSummary[] {
  const domainsById = new Map(domains.map((d) => [d.id, d]));

  const last21Dates: string[] = [];
  for (let offset = -20; offset <= 0; offset++) {
    last21Dates.push(addDaysToDateStr(todayStr, offset));
  }

  return projects
    .filter(
      (p) =>
        p.status === 'doing' ||
        p.status === 'ongoing' ||
        p.status === 'on_hold' ||
        p.status === 'planned'
    )
    .map((project) => {
      const projTasks = tasks.filter((t) => t.project_id === project.id);
      const projBreadcrumbs = breadcrumbs.filter(
        (n) => n.project_id === project.id
      );
      const projNotes = projectNotes.filter(
        (n) =>
          typeof n.fm?.project_id === 'string' &&
          n.fm.project_id === project.id
      );

      const touchesByDate = new Map<string, number>();

      const bump = (isoOrDate: string | null | undefined) => {
        if (!isoOrDate) return;
        const dStr = isoOrDate.slice(0, 10);
        touchesByDate.set(dStr, (touchesByDate.get(dStr) ?? 0) + 1);
      };

      bump(project.last_activity_at);
      for (const t of projTasks) {
        bump(t.created_at);
        bump(t.last_touched_at);
      }
      for (const n of projBreadcrumbs) {
        bump(n.created_at);
        bump(n.updated_at);
      }
      for (const n of projNotes) {
        bump(typeof n.fm?.created === 'string' ? n.fm.created : null);
        bump(typeof n.fm?.updated === 'string' ? n.fm.updated : null);
      }

      const cells21d: ProjectDayCell[] = last21Dates.map((dStr) => ({
        dateStr: dStr,
        touchCount: touchesByDate.get(dStr) ?? 0,
        isToday: dStr === todayStr,
      }));

      const activeDaysCount21d = cells21d.filter((c) => c.touchCount > 0).length;
      const openTasksCount = projTasks.filter((t) => isTaskOpen(t)).length;
      const lastActDate = project.last_activity_at.slice(0, 10);
      const daysSinceLastActivity = Math.max(
        0,
        -diffDaysFromToday(lastActDate, todayStr)
      );

      return {
        project,
        domain: domainsById.get(project.domain_id),
        openTasksCount,
        daysSinceLastActivity,
        cells21d,
        activeDaysCount21d,
      };
    });
}

/**
 * Helper to normalize a task title for duplicate & recurring pileup detection.
 */
function normalizeTaskTitle(title: string): string {
  return title
    .toLowerCase()
    .replace(/\[.*?\]|\(.*?\)/g, ' ')
    .replace(/[^a-z0-9\s]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();
}

function tokenJaccardSimilarity(a: string, b: string): number {
  if (!a || !b) return 0;
  if (a === b) return 1;
  const tokensA = new Set(a.split(' ').filter((w) => w.length > 1));
  const tokensB = new Set(b.split(' ').filter((w) => w.length > 1));
  if (tokensA.size === 0 || tokensB.size === 0) return 0;
  let intersection = 0;
  for (const tok of tokensA) {
    if (tokensB.has(tok)) intersection++;
  }
  const union = new Set([...tokensA, ...tokensB]).size;
  return union === 0 ? 0 : intersection / union;
}

/**
 * 3. Deterministic Health Score (0-100) & One-Click Cleanup Diagnostics
 */
export function computeSystemHealthReport(
  tasks: Task[],
  projects: Project[],
  thresholds: HealthThresholds = DEFAULT_HEALTH_THRESHOLDS,
  todayStr: string = getTodayDateStr()
): SystemHealthReport {
  const projectsById = new Map(projects.map((p) => [p.id, p]));
  const openTasks = tasks.filter((t) => isTaskOpen(t));

  // 1) Overflowing Today (`now` > overflowingNowCount)
  const nowRootTasks = openTasks.filter(
    (t) => t.state === 'now' && t.parent_task_id === null
  );
  const scoredNowTasks = nowRootTasks
    .map((task) => ({
      task,
      score: computeTaskScore(task, tasks, projectsById, todayStr),
    }))
    .sort((a, b) => a.score.combinedScore - b.score.combinedScore); // ascending (lowest score first)

  const excessCount = Math.max(
    0,
    nowRootTasks.length - thresholds.overflowingNowCount
  );
  // Only move non-hard-deadline items (`due_date` null or > 1 day away so Stage-1 Deadline Guard won't immediately re-promote)
  const movableLowestNow = scoredNowTasks.filter(({ task }) => {
    if (!task.due_date) return true;
    return diffDaysFromToday(task.due_date, todayStr) > 1;
  });
  const lowestScoreTaskIdsToMove = movableLowestNow
    .slice(0, excessCount)
    .map((entry) => entry.task.id);

  // 2) Stale Inbox (items > staleInboxDays old)
  const staleInboxTasks = openTasks
    .filter((t) => t.state === 'inbox')
    .map((task) => ({
      task,
      ageDays: Math.max(0, -diffDaysFromToday(task.created_at.slice(0, 10), todayStr)),
    }))
    .filter((entry) => entry.ageDays > thresholds.staleInboxDays)
    .sort((a, b) => b.ageDays - a.ageDays);

  // 3) Starved Projects (`status = 'doing'` with 0 open tasks)
  const starvedProjects = projects.filter((p) => {
    if (p.status !== 'doing') return false;
    const hasOpen = openTasks.some((t) => t.project_id === p.id);
    return !hasOpen;
  });

  // 4) Dormant Projects (`last_activity_at` > dormantProjectDays)
  const dormantProjects = projects
    .filter(
      (p) =>
        p.status !== 'done' &&
        p.status !== 'archived' &&
        p.status !== 'backburner'
    )
    .map((project) => ({
      project,
      daysIdle: Math.max(
        0,
        -diffDaysFromToday(project.last_activity_at.slice(0, 10), todayStr)
      ),
    }))
    .filter((entry) => entry.daysIdle > thresholds.dormantProjectDays)
    .sort((a, b) => b.daysIdle - a.daysIdle);

  // 5) Recurring Task Pileups (>= recurringPileupCount open/overdue instances of the same recurring task)
  const recurringMap = new Map<string, Task[]>();
  for (const t of openTasks) {
    if (t.recurrence_rule !== 'none') {
      const sig = `${t.recurrence_rule}::${normalizeTaskTitle(t.title)}`;
      const list = recurringMap.get(sig) ?? [];
      list.push(t);
      recurringMap.set(sig, list);
    }
  }

  const recurringPileupGroups: RecurringPileupGroup[] = [];
  const recurringTaskIds = new Set<string>();

  for (const [sig, groupTasks] of recurringMap.entries()) {
    if (groupTasks.length >= thresholds.recurringPileupCount) {
      // Sort so the newest / latest due_date or do_date is first (the keeper)
      const sorted = [...groupTasks].sort((a, b) => {
        const dateA = a.due_date || a.do_date || a.created_at.slice(0, 10);
        const dateB = b.due_date || b.do_date || b.created_at.slice(0, 10);
        return dateB.localeCompare(dateA);
      });
      const keeperTask = sorted[0];
      const duplicateTasks = sorted.slice(1);
      for (const item of sorted) {
        recurringTaskIds.add(item.id);
      }
      recurringPileupGroups.push({
        signature: sig,
        displayTitle: keeperTask.title,
        recurrenceRule: keeperTask.recurrence_rule,
        instances: sorted,
        keeperTask,
        duplicateTasks,
      });
    }
  }

  // 6) Chronic Procrastination (`delay_count >= chronicDelayCount`)
  const chronicTasks = openTasks
    .filter((t) => t.delay_count >= thresholds.chronicDelayCount)
    .sort((a, b) => b.delay_count - a.delay_count);

  // 7) Duplicate Task Detector (near-identical titles among open root tasks not already in recurringPileupGroups)
  const nonRecurringOpenTasks = openTasks.filter(
    (t) => !recurringTaskIds.has(t.id) && t.parent_task_id === null
  );
  const visitedIds = new Set<string>();
  const duplicateClusters: DuplicateTaskCluster[] = [];

  for (let i = 0; i < nonRecurringOpenTasks.length; i++) {
    const taskA = nonRecurringOpenTasks[i];
    if (visitedIds.has(taskA.id)) continue;
    const normA = normalizeTaskTitle(taskA.title);
    if (!normA) continue;

    const cluster: Task[] = [taskA];
    for (let j = i + 1; j < nonRecurringOpenTasks.length; j++) {
      const taskB = nonRecurringOpenTasks[j];
      if (visitedIds.has(taskB.id)) continue;
      const normB = normalizeTaskTitle(taskB.title);
      if (!normB) continue;

      const isNearIdentical =
        normA === normB || tokenJaccardSimilarity(normA, normB) >= 0.78;
      if (isNearIdentical) {
        cluster.push(taskB);
      }
    }

    if (cluster.length > 1) {
      for (const c of cluster) visitedIds.add(c.id);

      const primaryTask = cluster[0];
      const duplicateTasks = cluster.slice(1);

      // Compute merge preview: earliest due_date, longest duration_mins, combined notes_md
      const dueDates = cluster
        .map((t) => t.due_date)
        .filter((d): d is string => Boolean(d))
        .sort();
      const earliestDueDate = dueDates[0] ?? null;

      const durations = cluster
        .map((t) => t.duration_mins)
        .filter((m): m is number => typeof m === 'number' && m > 0);
      const longestDurationMins =
        durations.length > 0 ? Math.max(...durations) : null;

      const uniqueNotes = Array.from(
        new Set(
          cluster
            .map((t) => t.notes_md.trim())
            .filter((n) => n.length > 0)
        )
      );
      const combinedNotesMd = uniqueNotes.join('\n\n---\n\n');

      duplicateClusters.push({
        clusterKey: normA,
        primaryTask,
        duplicateTasks,
        allTasks: cluster,
        mergedPreview: {
          title: primaryTask.title,
          earliestDueDate,
          longestDurationMins,
          combinedNotesMd,
        },
      });
    }
  }

  // Compute deterministic 0-100 Health Score
  let score = 100;
  if (excessCount > 0) {
    score -= Math.min(18, 8 + excessCount * 2);
  }
  if (staleInboxTasks.length > 0) {
    score -= Math.min(15, 5 + staleInboxTasks.length * 3);
  }
  if (starvedProjects.length > 0) {
    score -= Math.min(15, starvedProjects.length * 6);
  }
  if (dormantProjects.length > 0) {
    score -= Math.min(14, dormantProjects.length * 5);
  }
  if (recurringPileupGroups.length > 0) {
    score -= Math.min(14, recurringPileupGroups.length * 7);
  }
  if (chronicTasks.length > 0) {
    score -= Math.min(14, chronicTasks.length * 5);
  }
  if (duplicateClusters.length > 0) {
    score -= Math.min(10, duplicateClusters.length * 5);
  }
  const clampedScore = Math.max(0, Math.min(100, Math.round(score)));

  return {
    score: clampedScore,
    overflowingNow: {
      isTriggered: excessCount > 0,
      currentNowCount: nowRootTasks.length,
      threshold: thresholds.overflowingNowCount,
      excessCount,
      lowestScoreTaskIdsToMove,
    },
    staleInbox: {
      isTriggered: staleInboxTasks.length > 0,
      thresholdDays: thresholds.staleInboxDays,
      tasks: staleInboxTasks,
    },
    starvedProjects: {
      isTriggered: starvedProjects.length > 0,
      projects: starvedProjects,
    },
    dormantProjects: {
      isTriggered: dormantProjects.length > 0,
      thresholdDays: thresholds.dormantProjectDays,
      projects: dormantProjects,
    },
    recurringPileups: {
      isTriggered: recurringPileupGroups.length > 0,
      thresholdCount: thresholds.recurringPileupCount,
      groups: recurringPileupGroups,
    },
    chronicProcrastination: {
      isTriggered: chronicTasks.length > 0,
      thresholdDelayCount: thresholds.chronicDelayCount,
      tasks: chronicTasks,
    },
    duplicateClusters: {
      isTriggered: duplicateClusters.length > 0,
      clusters: duplicateClusters,
    },
  };
}

/**
 * 4. Weekly Review Generator (past 7 days)
 */
export function computeWeeklyReviewReport(
  domains: Domain[],
  projects: Project[],
  tasks: Task[],
  notes: Note[],
  todayStr: string = getTodayDateStr()
): WeeklyReviewReport {
  const windowStartStr = addDaysToDateStr(todayStr, -6);
  const domainsById = new Map(domains.map((d) => [d.id, d]));

  const isWithinPast7Days = (isoOrDate: string | null | undefined): boolean => {
    if (!isoOrDate) return false;
    const dStr = isoOrDate.slice(0, 10);
    const diff = diffDaysFromToday(dStr, todayStr);
    return diff >= -6 && diff <= 0;
  };

  const completed7d = tasks.filter(
    (t) => t.state === 'done' && isWithinPast7Days(t.last_touched_at)
  );

  const completedByDomain = domains
    .filter((d) => d.status === 'active')
    .map((domain) => ({
      domain,
      completedTasks: completed7d.filter((t) => t.domain_id === domain.id),
    }));

  const projectsTouched = projects
    .filter((p) => isWithinPast7Days(p.last_activity_at))
    .map((project) => ({
      project,
      domainName: domainsById.get(project.domain_id)?.name ?? 'Unassigned',
      lastActivityDate: project.last_activity_at.slice(0, 10),
    }));

  const stalledTasks = tasks.filter(
    (t) => isTaskOpen(t) && (t.delay_count >= 2 || t.state === 'waiting')
  );

  const openAndRecentTasks = tasks.filter(
    (t) => isTaskOpen(t) || isWithinPast7Days(t.last_touched_at)
  );
  const averageDelayCount =
    openAndRecentTasks.length > 0
      ? Number(
          (
            openAndRecentTasks.reduce((sum, t) => sum + t.delay_count, 0) /
            openAndRecentTasks.length
          ).toFixed(2)
        )
      : 0;

  const recentBreadcrumbs = notes
    .filter(
      (n) => n.note_type === 'breadcrumb' && isWithinPast7Days(n.created_at)
    )
    .sort((a, b) => b.created_at.localeCompare(a.created_at));

  return {
    windowStartStr,
    windowEndStr: todayStr,
    totalCompleted7d: completed7d.length,
    completedByDomain,
    projectsTouched,
    stalledTasks,
    averageDelayCount,
    recentBreadcrumbs,
  };
}

/**
 * 5. Non-Brittle Rolling-Window Habits Engine
 * - Rolling Conformity: checks if `target_reps` were completed within trailing `window_days`.
 *   Planned breaks inside `pause_ranges` render as neutral inactive gaps rather than misses.
 * - Gradual Habit Strength via Exponential Moving Average:
 *   `S_t = alpha * x_t + (1 - alpha) * S_{t-1}` (default `alpha = 0.15`),
 *   NEVER resetting to zero on a single missed day.
 */
export function isDatePaused(
  dateStr: string,
  pauseRanges: HabitPauseRange[]
): boolean {
  for (const range of pauseRanges) {
    if (range.from <= dateStr && dateStr <= range.until) {
      return true;
    }
  }
  return false;
}

export function evaluateHabit(
  habit: Habit,
  domainsById: Map<string, Domain>,
  todayStr: string = getTodayDateStr()
): HabitEvaluation {
  const logSet = new Set(habit.logs.map((d) => d.slice(0, 10)));
  const alpha =
    typeof habit.ema_alpha === 'number' &&
    habit.ema_alpha > 0 &&
    habit.ema_alpha <= 1
      ? habit.ema_alpha
      : 0.15;

  const windowDays = Math.max(1, habit.window_days);
  const targetReps = Math.max(1, Math.min(windowDays, habit.target_reps));

  // 1) 21-day visual history strip
  const cells21d: HabitDayCell[] = [];
  for (let offset = -20; offset <= 0; offset++) {
    const dStr = addDaysToDateStr(todayStr, offset);
    const done = logSet.has(dStr);
    const paused = isDatePaused(dStr, habit.pause_ranges);
    cells21d.push({
      dateStr: dStr,
      status: done ? 'done' : paused ? 'paused' : 'idle',
      isToday: dStr === todayStr,
    });
  }

  // 2) Rolling Conformity over trailing `window_days`
  let completedInWindow = 0;
  let pausedDaysInWindow = 0;
  let completedInPriorWindowMinusToday = 0;

  for (let offset = -(windowDays - 1); offset <= 0; offset++) {
    const dStr = addDaysToDateStr(todayStr, offset);
    const done = logSet.has(dStr);
    const paused = isDatePaused(dStr, habit.pause_ranges);
    if (done) {
      completedInWindow += 1;
      if (offset < 0) {
        completedInPriorWindowMinusToday += 1;
      }
    } else if (paused) {
      pausedDaysInWindow += 1;
    }
  }

  const activeDaysInWindow = Math.max(0, windowDays - pausedDaysInWindow);
  const effectiveTargetInWindow =
    activeDaysInWindow === 0
      ? 0
      : Math.max(
          1,
          Math.round((targetReps * activeDaysInWindow) / windowDays)
        );

  const isPausedToday = isDatePaused(todayStr, habit.pause_ranges);
  const isDoneToday = logSet.has(todayStr);

  const isConforming =
    isPausedToday ||
    effectiveTargetInWindow === 0 ||
    completedInWindow >= effectiveTargetInWindow;

  // A habit is "needed today to stay conforming" if today is not paused, not yet logged today,
  // and without today's rep the trailing window has fewer than effectiveTargetInWindow reps.
  const isNeededToday =
    !isPausedToday &&
    !isDoneToday &&
    effectiveTargetInWindow > 0 &&
    completedInPriorWindowMinusToday < effectiveTargetInWindow;

  // 3) Gradual Habit Strength via Exponential Moving Average:
  // S_t = alpha * x_t + (1 - alpha) * S_{t-1}
  // Paused days inside pause_ranges are neutral inactive gaps (S_t = S_{t-1}).
  // To ensure non-daily habits (e.g., 4 reps in 7 days) can reach 100% strength when conforming,
  // we scale the raw EMA by the target frequency ratio (windowDays / targetReps) and clamp to [0, 1].
  let rawEma = (targetReps / windowDays) * 0.5; // neutral starting baseline 35 days ago
  for (let offset = -34; offset <= 0; offset++) {
    const dStr = addDaysToDateStr(todayStr, offset);
    const done = logSet.has(dStr);
    const paused = isDatePaused(dStr, habit.pause_ranges);
    if (paused && !done) {
      // Planned break: neutral inactive gap, never decays strength
      continue;
    }
    const x_t = done ? 1 : 0;
    rawEma = alpha * x_t + (1 - alpha) * rawEma;
  }

  const targetRate = targetReps / windowDays;
  const normalizedStrength =
    targetRate > 0 ? Math.min(1, rawEma / targetRate) : rawEma;
  const emaStrengthPct = Math.max(
    0,
    Math.min(100, Math.round(normalizedStrength * 100))
  );

  return {
    habit,
    domain: domainsById.get(habit.domain_id),
    completedInWindow,
    effectiveTargetInWindow,
    pausedDaysInWindow,
    isPausedToday,
    isDoneToday,
    isConforming,
    isNeededToday,
    emaStrengthPct,
    cells21d,
  };
}

export function evaluateAllHabits(
  habits: Habit[],
  domains: Domain[],
  todayStr: string = getTodayDateStr()
): HabitEvaluation[] {
  const domainsById = new Map(domains.map((d) => [d.id, d]));
  return habits.map((habit) => evaluateHabit(habit, domainsById, todayStr));
}
