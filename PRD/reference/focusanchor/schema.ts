import type {
  AlertRecord,
  DevelopmentRecord,
  InterestRecord,
  StudySystemState,
  VaultNote,
} from './vault';
import type { FocusSessionRecord } from '../services/focusSessionService';
import type { ActivityLogEvent } from '../services/activityLog';

export interface Domain {
  id: string;
  name: string;
  domain_type: 'area' | 'resource';
  status: 'active' | 'archived';
  description: string;
  color: string;
  sample?: true;
}

export interface GoalMilestone {
  id: string;
  title: string;
  done: boolean;
}

export interface Goal {
  id: string;
  title: string;
  domain_id: string;
  status: 'dream' | 'active' | 'achieved' | 'archived';
  target_date: string | null;
  milestones: GoalMilestone[];
  last_touched_at?: string;
  notion_url?: string | null;
  notion_page_id?: string | null;
  notion_synced_hash?: string | null;
  notion_last_synced_at?: string | null;
  notion_last_edited_time?: string | null;
  sample?: true;
}

export type ProjectStatus =
  | 'planned'
  | 'doing'
  | 'ongoing'
  | 'on_hold'
  | 'backburner'
  | 'done'
  | 'archived';

export interface Project {
  id: string;
  title: string;
  domain_id: string;
  goal_id: string | null;
  status: ProjectStatus;
  target_date: string | null;
  last_activity_at: string;
  notion_url?: string | null;
  notion_page_id?: string | null;
  notion_synced_hash?: string | null;
  notion_last_synced_at?: string | null;
  notion_last_edited_time?: string | null;
  notion_template_applied?: boolean;
  sample?: true;
}

export type TaskState =
  | 'inbox'
  | 'later'
  | 'now'
  | 'waiting'
  | 'backburner'
  | 'done'
  | 'archived';

export type TaskPriority = 'none' | 'low' | 'med' | 'high';
export type TaskEnergy = 'low' | 'med' | 'high' | null;
export type RecurrenceRule = 'none' | 'daily' | 'weekly' | 'monthly';

export interface Task {
  id: string;
  title: string;
  notes_md: string;
  state: TaskState;
  priority: TaskPriority;
  energy: TaskEnergy;
  do_date: string | null;
  due_date: string | null;
  start_date: string | null;
  duration_mins: number | null;
  project_id: string | null;
  domain_id: string | null;
  parent_task_id: string | null; // enforce max 1 level of subtasks
  blocked_by_id: string | null;
  is_started: boolean;
  delay_count: number; // increment whenever do_date is pushed forward
  recurrence_rule: RecurrenceRule;
  created_at: string;
  age_reset_at: string;
  last_touched_at: string;
  user_locked_fields: string[]; // automatically include 'due_date' when user manually sets it
  inbox_snooze_until?: string | null;
  suggested_project_name?: string | null;
  suggested_project_domain_id?: string | null;
  note_uid?: string | null;
  note_line_text?: string | null;
  notion_url?: string | null;
  notion_page_id?: string | null;
  notion_synced_hash?: string | null;
  notion_last_synced_at?: string | null;
  notion_last_edited_time?: string | null;
  completed_at?: string | null;
  sample?: true;
}

export interface Note {
  id: string;
  title: string;
  body_md: string;
  note_type: 'note' | 'breadcrumb';
  project_id: string | null;
  domain_id: string | null;
  task_id: string | null;
  created_at: string;
  updated_at: string;
  sample?: true;
}

export interface FeatureFlags {
  aiEnabled: boolean;
  aiAutoApplySmallChanges: boolean;
  randomizers: boolean;
  eisenhowerView: boolean;
  superFocus: boolean;
  dayProgressBar: boolean;
  breadcrumbs: boolean;
  kudos: boolean;
  healthDashboard: boolean;
  habits: boolean;
  intel: boolean;
  study: boolean;
  helpTips: boolean;
}

export type Stage4AllowedFeatureFlagKey =
  | 'randomizers'
  | 'eisenhowerView'
  | 'superFocus'
  | 'dayProgressBar'
  | 'breadcrumbs'
  | 'kudos'
  | 'healthDashboard'
  | 'habits'
  | 'intel'
  | 'study'
  | 'helpTips';

export type AIInverseOp =
  | { type: 'delete_task'; taskId: string }
  | { type: 'restore_task'; previousTask: Task }
  | { type: 'delete_project'; projectId: string }
  | { type: 'restore_project'; previousProject: Project }
  | { type: 'delete_goal'; goalId: string }
  | { type: 'restore_goal'; previousGoal: Goal }
  | { type: 'delete_note'; noteId: string }
  | { type: 'restore_note'; previousNote: Note }
  | { type: 'restore_vault_note'; previousVaultNote: VaultNote }
  | { type: 'delete_vault_note'; uid: string }
  | { type: 'delete_habit'; habitId: string }
  | { type: 'restore_habit'; previousHabit: Habit }
  | { type: 'delete_interest'; interestId: string }
  | { type: 'restore_interest'; previousInterest: InterestRecord }
  | { type: 'delete_development'; developmentId: string }
  | { type: 'restore_development'; previousDevelopment: DevelopmentRecord }
  | { type: 'delete_alert'; alertId: string }
  | { type: 'restore_study_state'; previousStudyState: StudySystemState }
  | { type: 'restore_alert'; previousAlert: AlertRecord }
  | { type: 'delete_event'; eventId: string }
  | { type: 'revert_adaptive_change'; historyEntryId: string }
  | { type: 'restore_focus_session'; previousSession: FocusSessionRecord | null }
  | { type: 'remove_activity_log_event'; event: ActivityLogEvent }
  | { type: 'restore_feature_flag'; flag: Stage4AllowedFeatureFlagKey; previousValue: boolean }
  | { type: 'restore_suggestion_daily_limit'; previousLimit: number }
  | { type: 'restore_day_hours'; previousDayStartHour: number; previousDayEndHour: number };

export interface AIActivityBatch {
  batchId: string;
  timestamp: string;
  actionLabel: string;
  details?: string[];
  inverseOps: AIInverseOp[];
  reverted?: boolean;
}

export interface AISettings {
  modelName: string;
  /** Use the app's pinned model (src/config/pinnedModel.ts). Default on. */
  followPinnedModel?: boolean;
}

export type CosmeticThemeId =
  | 'default'
  | 'slate_dark'
  | 'warm_paper'
  | 'matcha'
  | 'midnight_synth';

export type CheckAnimationStyle = 'pulse' | 'spark' | 'ripple';

export interface KudosProfile {
  points: number;
  totalCompletedCount: number;
  unlockedThemes: CosmeticThemeId[];
  activeTheme: CosmeticThemeId;
  checkAnimation: CheckAnimationStyle;
  dayStartHour: number; // default 9 (09:00)
  dayEndHour: number; // default 22 (22:00)
  lastBonusMessage?: string | null;
}

export interface HabitPauseRange {
  from: string; // YYYY-MM-DD
  until: string; // YYYY-MM-DD
}

export interface Habit {
  id: string;
  title: string;
  domain_id: string;
  target_reps: number;
  window_days: number;
  pause_ranges: HabitPauseRange[];
  logs: string[]; // Array of YYYY-MM-DD dates when completed
  ema_alpha: number; // default 0.15
  sample?: true;
}

export interface HealthThresholds {
  overflowingNowCount: number; // default 8
  staleInboxDays: number; // default 7
  dormantProjectDays: number; // default 30
  chronicDelayCount: number; // default 3
  recurringPileupCount: number; // default 3
}

export interface AppDataStore {
  version: number;
  domains: Domain[];
  goals: Goal[];
  projects: Project[];
  tasks: Task[];
  notes: Note[];
  featureFlags: FeatureFlags;
  aiActivityLog?: AIActivityBatch[];
  aiSettings?: AISettings;
  kudosProfile?: KudosProfile;
  habits?: Habit[];
  healthThresholds?: HealthThresholds;
}

export interface TaskScoreBreakdown {
  computedUrgency: number;
  computedImportance: number;
  combinedScore: number;
  reasons: string[];
  daysToDue: number | null;
  isBlockingOther: boolean;
  isBlockedByIncomplete: boolean;
}
