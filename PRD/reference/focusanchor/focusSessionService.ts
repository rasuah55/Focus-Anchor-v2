import {
  deleteMetaDebounced,
  getMetaCached,
  setMetaDebounced,
} from './idbStorage';
import { type ActivityLogEvent, logActivity } from './activityLog';

export const FOCUS_SESSION_META_KEY = 'focus_anchor_focus_session_v1';

export interface FocusSessionRecord {
  taskId: string;
  endsAt: number | null;
  pausedRemainingMs: number | null;
  durationMs: number;
}

const listeners = new Set<() => void>();

function notifyListeners(): void {
  for (const listener of listeners) {
    try {
      listener();
    } catch {
      // Ignore subscriber errors
    }
  }
}

export function formatFocusSeconds(totalSeconds: number): string {
  const clamped = Math.max(0, Math.floor(totalSeconds));
  const mins = Math.floor(clamped / 60);
  const secs = clamped % 60;
  return `${String(mins).padStart(2, '0')}:${String(secs).padStart(2, '0')}`;
}

export function computeSecondsLeftFromEndsAt(
  endsAt: number,
  now: number = Date.now()
): number {
  return Math.max(0, Math.ceil((endsAt - now) / 1000));
}

export function getFocusSession(): FocusSessionRecord | null {
  const raw = getMetaCached<unknown>(FOCUS_SESSION_META_KEY);
  if (!raw || typeof raw !== 'object') return null;

  const rec = raw as Record<string, unknown>;
  if (typeof rec.taskId !== 'string' || rec.taskId.length === 0) return null;
  if (
    typeof rec.durationMs !== 'number' ||
    !Number.isFinite(rec.durationMs) ||
    rec.durationMs < 0
  ) {
    return null;
  }

  const endsAt =
    rec.endsAt === null ||
    (typeof rec.endsAt === 'number' && Number.isFinite(rec.endsAt))
      ? (rec.endsAt as number | null)
      : null;

  const pausedRemainingMs =
    rec.pausedRemainingMs === null ||
    (typeof rec.pausedRemainingMs === 'number' &&
      Number.isFinite(rec.pausedRemainingMs) &&
      rec.pausedRemainingMs >= 0)
      ? (rec.pausedRemainingMs as number | null)
      : null;

  if (endsAt === null && pausedRemainingMs === null) {
    return null;
  }

  return {
    taskId: rec.taskId,
    endsAt,
    pausedRemainingMs,
    durationMs: rec.durationMs,
  };
}

export function saveFocusSession(session: FocusSessionRecord): void {
  void setMetaDebounced(FOCUS_SESSION_META_KEY, session, { immediate: true });
  notifyListeners();
}

export function clearFocusSession(): void {
  void deleteMetaDebounced(FOCUS_SESSION_META_KEY, { immediate: true });
  notifyListeners();
}

/**
 * Real minutes actually spent in the current focus session (rounded), derived
 * from the remaining time saved on the session record.
 */
export function getFocusSessionElapsedMinutes(
  session: FocusSessionRecord,
  now: number = Date.now()
): number {
  let remainingMs: number;
  if (session.endsAt !== null) {
    remainingMs = Math.max(0, session.endsAt - now);
  } else if (session.pausedRemainingMs !== null) {
    remainingMs = Math.max(0, session.pausedRemainingMs);
  } else {
    remainingMs = 0;
  }
  const elapsedMs = Math.max(0, session.durationMs - remainingMs);
  return Math.round(elapsedMs / 60000);
}

/**
 * Ends the session because the timer elapsed or the task was completed.
 * Logs `focus_finished` with the real elapsed minutes before clearing.
 */
export function finishFocusSession(
  taskId?: string,
  now: number = Date.now()
): ActivityLogEvent | null {
  const session = getFocusSession();
  if (taskId !== undefined && session?.taskId !== taskId) return null;
  clearFocusSession();
  if (!session) return null;
  return logActivity(
    {
      kind: 'focus_finished',
      task_id: session.taskId,
      minutes: getFocusSessionElapsedMinutes(session, now),
    },
    now
  );
}

/**
 * Ends the session because the user reset the timer or snoozed the task.
 * Logs `focus_abandoned` with the real elapsed minutes before clearing.
 */
export function abandonFocusSession(
  taskId?: string,
  now: number = Date.now()
): ActivityLogEvent | null {
  const session = getFocusSession();
  if (taskId !== undefined && session?.taskId !== taskId) return null;
  clearFocusSession();
  if (!session) return null;
  return logActivity(
    {
      kind: 'focus_abandoned',
      task_id: session.taskId,
      minutes: getFocusSessionElapsedMinutes(session, now),
    },
    now
  );
}

export function subscribeFocusSession(listener: () => void): () => void {
  listeners.add(listener);
  return () => {
    listeners.delete(listener);
  };
}
