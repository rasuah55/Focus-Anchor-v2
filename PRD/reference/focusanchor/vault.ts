/**
 * Types for the IndexedDB ("focusanchor") PKM vault stores defined in docs/PKM_SYNC_SPEC.md.
 */

export type VaultNoteOrigin = 'app' | 'keep' | 'vault';

export interface VaultNoteFrontmatterCache {
  id?: string;
  uid?: string;
  origin?: string;
  title?: string;
  type?: 'idea' | 'quote' | 'reference' | 'source' | 'moc' | 'log' | string;
  status?: string;
  tags?: string[];
  summary?: string;
  destination?: string;
  actionable?: boolean;
  triage?: 'keep' | 'review' | 'drop' | string;
  triage_reason?: string;
  source_url?: string;
  created?: string;
  updated?: string;
  notion_url?: string;
  notion_page_id?: string;
  add_to_notion?: boolean;
  [key: string]: unknown;
}

export interface VaultNote {
  uid: string;
  path: string;
  text: string;
  sha: string;
  base_sha: string | null;
  last_sent_sha?: string | null;
  origin: VaultNoteOrigin | string;
  fm: VaultNoteFrontmatterCache;
  dirty: boolean;
  deleted: boolean;
  updated_at: string;
}

export type OutboxOp = 'upsert' | 'delete' | 'attachment' | 'app_data';
export type OutboxEntryStatus = 'pending' | 'sent' | 'applied';

export interface OutboxEntry {
  id: string;
  op: OutboxOp;
  uid?: string;
  base_sha?: string | null;
  text?: string;
  name?: string;
  data?: unknown;
  label?: string;
  status: OutboxEntryStatus;
  batch_id?: string | null;
  sent_at?: string | null;
  applied_at?: string | null;
  created_at: string;
  updated_at: string;
}

export interface AttachmentRecord {
  name: string;
  mime_type?: string;
  data: string; // base64 payload
  size_bytes?: number;
  created_at: string;
}

export interface LinkPreviewRecord {
  url: string;
  status?: 'ok' | 'failed' | 'skipped' | 'offline';
  via?: 'oembed' | 'page' | 'file';
  final_url?: string;
  title?: string;
  description?: string;
  excerpt?: string;
  site?: string;
  provider?: string;
  author?: string;
  thumbnail_url?: string;
  unreadable?: string;
  reason?: string;
  fetched_at: string;
}

export type VaultNoteType =
  | 'idea'
  | 'quote'
  | 'reference'
  | 'source'
  | 'moc'
  | 'log';

export type VaultNoteStatus =
  | '🌱 Seedling'
  | '🌿 Growing'
  | '🌳 Evergreen'
  | '📦 Archived';

export type VaultNoteTriage = 'keep' | 'review' | 'drop';

export interface ProposedTagRecord {
  tag: string;
  noteUid: string;
  noteTitle: string;
  suggestedAt: string;
}

export interface PendingTagJob {
  uid: string;
  linkedTaskId: string | null;
  labels: string[];
  modelName?: string;
  queuedAt: string;
  attempts: number;
  lastError?: string | null;
}

export type NoteTaggingAlertKind = 'deadline' | 'date' | 'follow_up';

export interface NoteTaggingAlertItem {
  title: string;
  due_at: string; // ISO date (YYYY-MM-DD) or ISO date-time
  kind: NoteTaggingAlertKind;
}

export interface NoteTaggingResult {
  title: string;
  summary: string;
  type: VaultNoteType;
  tags: string[];
  new_tags: string[];
  destination: string;
  actionable: boolean;
  triage: VaultNoteTriage;
  triage_reason: string;
  alerts?: NoteTaggingAlertItem[];
}

export interface NotionLedgerEntry {
  id: string;
  app_uid?: string;
  notion_page_id?: string;
  destination_db_id?: string;
  estimated_blocks: number;
  action: 'create' | 'update' | 'template' | string;
  created_at: string;
}

export interface MigrationRecord {
  done: boolean;
  version: number;
  migratedAt: string;
  migratedKeys: string[];
  verifiedCount: number;
}

export interface StoragePersistenceStatus {
  supported: boolean;
  persisted: boolean | null;
  checkedAt: string | null;
  usageBytes: number | null;
  quotaBytes: number | null;
  error?: string | null;
}

export interface DropboxConfig {
  owner: string;
  repo: string;
  token: string;
  deviceId: string;
  deviceName: string;
  keyId: string;
  connectedAt: string;
}

export interface DropboxConflict {
  uid: string;
  kept_as: string;
  conflict_uid: string;
}

export interface VaultDestinationSpec {
  id: string;
  label: string;
  hint?: string;
}

export interface DropboxSyncState {
  seq: number;
  lastAppliedPackageId: string | null;
  lastAppliedPackageAt: string | null;
  lastFullPackageId: string | null;
  lastFullPackageAt: string | null;
  pendingFullRequestAt: string | null;
  lastSentBatchId: string | null;
  lastSentAt: string | null;
  lastCheckedAt: string | null;
  lastSuccessAt: string | null;
  lastError: string | null;
  backoffUntil: number | null;
  conflicts: DropboxConflict[];
  pendingRestoreAppData: unknown | null;
  pendingRestorePackageId: string | null;
  pendingRestoreReceivedAt: string | null;
}

export type PhoneBatchChange =
  | { op: 'upsert'; uid: string; base_sha: string | null; text: string }
  | { op: 'delete'; uid: string; base_sha: string | null }
  | { op: 'attachment'; name: string; data: string }
  | { op: 'app_data'; data: unknown };

export interface PhoneBatchPayload {
  type: 'phone-batch';
  v: 1;
  batch_id: string;
  device_id: string;
  seq: number;
  created_at: string;
  acked_package: string | null;
  want_full: boolean;
  want_app_data: boolean;
  changes: PhoneBatchChange[];
}

export interface VaultPackageNote {
  uid: string;
  path: string;
  sha: string;
  origin: string;
  text: string;
}

export interface VaultPackagePayload {
  type: 'vault-package';
  v: 1;
  package_id: string;
  device_id: string;
  created_at: string;
  full: boolean;
  applied_batches: string[];
  conflicts: DropboxConflict[];
  removed: string[];
  notes: VaultPackageNote[];
  tag_registry?: string[];
  destinations?: VaultDestinationSpec[];
  app_data?: unknown;
}

// ============================================================================
// Spec 5: Notion Planner, Block Ledger, Executor & Pull-Back Types
// ============================================================================

export interface NotionBudgetConfig {
  totalBlocks: number; // default 5000
  reservedBlocks: number; // default 1500
  verifiedOffsetBlocks: number; // optional calibration offset against Notion's usage counter
  lastVerifiedAt: string | null;
}

export interface NotionBudgetSummary {
  totalBlocks: number;
  reservedBlocks: number;
  budgetBlocks: number; // max(0, totalBlocks - reservedBlocks)
  ledgerUsedBlocks: number;
  verifiedOffsetBlocks: number;
  usedBlocks: number; // ledgerUsedBlocks + verifiedOffsetBlocks
  remainingBlocks: number; // budgetBlocks - usedBlocks
  entryCount: number;
  lastVerifiedAt: string | null;
}

export type NotionPlanAction =
  | 'create_row'
  | 'update_row'
  | 'row_with_template'
  | 'propose_database';

export type NotionPlanRule = 'b' | 'c' | 'd' | 'e' | 'f' | 'g' | 'h' | 'i';

export type NotionPlanSourceKind = 'vault_note' | 'task' | 'project' | 'goal';

export interface NotionPlanItem {
  id: string;
  sourceKind: NotionPlanSourceKind;
  sourceId: string;
  appId: string;
  obsidianId?: string;
  title: string;
  rule: NotionPlanRule;
  action: NotionPlanAction;
  destinationId: string;
  destinationLabel: string;
  destinationUrl: string;
  existingPageId: string | null;
  properties: Record<string, string | string[] | boolean | null>;
  templateMarkdown?: string;
  estimatedBlocks: number;
  syncHash: string;
  reason: string;
  aiRationale?: string;
}

export interface NotionPlanGroup {
  id: string;
  destinationId: string;
  destinationLabel: string;
  destinationUrl: string;
  destinationRole?: string;
  action: NotionPlanAction;
  items: NotionPlanItem[];
  propertiesSummary: string[];
  estimatedBlocks: number;
  approved: boolean;
  databaseProposalNote?: string;
  /** 9B: items the user skipped inside an approved group */
  skippedItemIds?: string[];
}

export interface NotionSyncPlan {
  id: string;
  generatedAt: string;
  groups: NotionPlanGroup[];
  totalEstimatedBlocks: number;
  approvedEstimatedBlocks: number;
  budget: NotionBudgetSummary;
  overBudget: boolean;
  aiReviewedCount: number;
  aiSkippedCount: number;
  skippedAlreadySyncedCount: number;
  excludedCount: number;
}

export interface NotionExecutionItemResult {
  itemId: string;
  sourceKind: NotionPlanSourceKind;
  sourceId: string;
  title: string;
  destinationLabel: string;
  action: NotionPlanAction;
  status: 'created' | 'updated' | 'dry_run' | 'proposed_only' | 'skipped' | 'error';
  notionPageId?: string | null;
  notionUrl?: string | null;
  estimatedBlocks: number;
  message: string;
}

export interface NotionExecutionReport {
  planId: string;
  dryRun: boolean;
  startedAt: string;
  finishedAt: string;
  executedCount: number;
  createdCount: number;
  updatedCount: number;
  proposedCount: number;
  skippedCount: number;
  estimatedBlocksConsumed: number;
  stoppedEarly: boolean;
  stopError: string | null;
  items: NotionExecutionItemResult[];
  budgetAfter: NotionBudgetSummary;
}

export interface NotionPullBackChange {
  sourceKind: 'task' | 'project' | 'goal';
  sourceId: string;
  title: string;
  notionPageId: string;
  notionEditedAt: string;
  localEditedAt: string;
  fieldsChanged: string[];
}

export interface NotionPullBackReport {
  checkedCount: number;
  updatedCount: number;
  unchangedCount: number;
  changes: NotionPullBackChange[];
  errors: Array<{ sourceId: string; title: string; error: string }>;
  summary: string;
}

// ============================================================================
// IndexedDB v2 Stores: alerts, events, interests, developments, ai_usage
// ============================================================================

export type AlertSource =
  | 'note'
  | 'intel'
  | 'ai_brief'
  | 'study'
  | 'suggestion'
  | 'review';
export type AlertDepth = 'headline' | 'brief' | 'deep';
export type AlertStatus = 'new' | 'shown' | 'acted' | 'skipped';

export interface AlertRecord {
  id: string;
  source: AlertSource;
  title: string;
  body: string;
  created_at: string;
  due_at: string | null;
  depth: AlertDepth | string;
  topic_tags: string[];
  status: AlertStatus;
  note_uid: string | null;
  task_id: string | null;
  cost_usd: number;
}

export type AlertEventKind =
  | 'shown'
  | 'opened'
  | 'skipped'
  | 'acted'
  | 'answered'
  | 'useful'
  | 'not_useful';

export interface AlertEventRecord {
  id: string;
  alert_id: string;
  kind: AlertEventKind;
  at: string;
  correct?: boolean | null;
  seconds?: number | null;
  meta?: Record<string, unknown>;
}

export type InterestDepth = 'headline' | 'brief' | 'deep';
export type InterestPriority = 'low' | 'med' | 'high' | number;

export interface InterestRecord {
  id: string;
  name: string;
  description: string;
  instructions: string;
  search_terms: string[];
  sources: string[];
  depth: InterestDepth;
  frequency_days: number;
  recency_days: number;
  priority: InterestPriority;
  item_target: number;
  tags: string[];
  group: string;
  active: boolean;
  last_scanned_at: string | null;
  created_at?: string;
  updated_at?: string;
}

export type DevelopmentImportance = 'low' | 'med' | 'high' | number;

export interface DevelopmentRecord {
  id: string;
  interest_id: string;
  title: string;
  summary: string;
  category: string;
  source_urls: string[];
  found_at: string;
  published_at: string | null;
  importance: DevelopmentImportance;
}

export interface AiUsageRecord {
  id: string;
  at: string;
  feature: string;
  model: string;
  input_tokens: number;
  output_tokens: number;
  cost_usd: number;
  estimated: boolean;
}

export interface FullJsonExportCounts {
  domains: number;
  goals: number;
  projects: number;
  tasks: number;
  notes: number;
  vault_notes: number;
  habits: number;
  tag_registry: number;
  chat_threads: number;
  meta_keys: number;
  notion_ledger: number;
  link_previews: number;
  attachments: number;
  alerts: number;
  events: number;
  interests: number;
  developments: number;
  ai_usage: number;
  activity_log?: number;
}

export interface FullJsonExportResult {
  json: string;
  sizeBytes: number;
  attachmentCount: number;
  attachmentsBytes: number;
  largeFileWarning: string | null;
  counts: FullJsonExportCounts;
}

// ============================================================================
// Intelligence System: Run Log, Resumable Checkpoints & AI Research Brief
// ============================================================================

export type IntelligenceRunStatus = 'finished' | 'partial' | 'failed' | 'imported';

export interface IntelligenceRunRecord {
  id: string;
  started_at: string;
  finished_at: string | null;
  interest_id: string | null;
  interest_name: string;
  depth: InterestDepth;
  status: IntelligenceRunStatus;
  rounds: number;
  items_found: number;
  items_new: number;
  cost_usd: number;
  estimated: boolean;
  queries_used?: string[];
  notes?: string;
  importance?: string;
  period_start?: string | null;
  period_end?: string | null;
  survey_usefulness?: string | null;
}

export type AiBriefCategory =
  | 'research and techniques'
  | 'methods, efficiency and quirks'
  | 'use cases and tools'
  | 'policy and board changes'
  | 'company news';

export interface AiBriefItem {
  id: string;
  development_id?: string | null;
  interest_id?: string | null;
  title: string;
  summary: string;
  why_it_matters: string;
  category: AiBriefCategory;
  source_urls: string[];
  published_date: string | null;
}

export interface AiBriefPayload {
  version: 1;
  interest_id: string;
  interest_name: string;
  generated_at: string;
  recency_days: number;
  rounds: number;
  total_items: number;
  cost_usd: number;
  estimated: boolean;
  partial: boolean;
  categories: Record<AiBriefCategory, AiBriefItem[]>;
}

export interface IntelligenceCheckpointItem {
  title: string;
  summary: string;
  why_it_matters: string;
  category: string;
  source_urls: string[];
  published_date: string | null;
  importance: DevelopmentImportance;
  development_id?: string;
}

export interface IntelligenceCheckpoint {
  run_id: string;
  interest_id: string;
  interest_name: string;
  depth: InterestDepth;
  is_ai_research: boolean;
  started_at: string;
  updated_at: string;
  rounds: number;
  queries_tried: string[];
  titles_found: string[];
  accumulated_items: IntelligenceCheckpointItem[];
  cost_usd: number;
  estimated: boolean;
  item_target: number;
  recency_days: number;
  alert_id: string | null;
}

// ============================================================================
// Quick Suggestions (<= 15 min) Alert Payload & Skip Memory
// ============================================================================

export type SuggestionLinkedKind = 'task' | 'note' | 'development';

export interface SuggestionAlertPayload {
  version: 1;
  title: string;
  why: string;
  minutes: number;
  linked_kind: SuggestionLinkedKind | null;
  task_id: string | null;
  note_uid: string | null;
  development_id: string | null;
  linked_label: string | null;
  action_kind: 'create_now_task' | 'promote_task_to_now';
  cost_usd: number;
  cost_estimated: boolean;
  total_call_cost_usd: number;
  fingerprint: string;
  generated_at: string;
}

export interface SkippedSuggestionEntry {
  fingerprint: string;
  normalized_title: string;
  linked_ref: string | null;
  title: string;
  skipped_at: string;
}

// ============================================================================
// Adaptive Daily Learning Prompts (Probability & CFA Level 1)
// ============================================================================

export type StudySubjectId = string;
export type StudyPromptLengthMode = 'standard' | 'short' | 'micro';

/** Editable subject metadata stored in study state (moved from studyService). */
export interface StudySubjectMeta {
  id: StudySubjectId;
  projectTitle: string;
  shortLabel: string;
  description: string;
}

export interface StudyTopicProposalItem {
  id: string;
  title: string;
  notes: string;
  included: boolean;
}

export interface StudyQuestion {
  id: string;
  prompt: string;
  choices: string[];
  correct_index: number;
  answer: string;
  explanation: string;
}

export interface StudyPromptPayload {
  version: 1;
  kind: 'daily_prompt';
  subject: StudySubjectId;
  subject_label: string;
  topic_task_id: string | null;
  topic_title: string;
  concept_key: string;
  concept_title: string;
  concept_summary: string;
  key_rule: string | null;
  length_mode: StudyPromptLengthMode;
  is_review_missed: boolean;
  review_reason: string | null;
  questions: StudyQuestion[];
  prompt_date: string; // YYYY-MM-DD
  cost_usd: number;
  cost_estimated: boolean;
  generated_at: string;
}

export interface StudyPauseCheckPayload {
  version: 1;
  kind: 'pause_check';
  unopened_days: number;
  subjects: StudySubjectId[];
  message: string;
  created_date: string; // YYYY-MM-DD
}

/** Locally-computed study suggestion (no AI): timing/size come from usagePatterns. */
export interface StudySuggestionPayload {
  version: 1;
  kind: 'suggestion';
  subject: StudySubjectId;
  subject_label: string;
  reason: string;
  topic_task_id: string | null;
  topic_title: string;
  suggested_minutes: number;
  suggested_time_of_day: string | null; // 'morning' | 'afternoon' | 'evening' | 'night' | null
  prompt_date: string; // YYYY-MM-DD
}

export type StudyAlertPayload =
  | StudyPromptPayload
  | StudySuggestionPayload
  | StudyPauseCheckPayload;

export interface StudyConceptScheduleEntry {
  concept_key: string;
  concept_title: string;
  subject: StudySubjectId;
  topic_task_id: string | null;
  topic_title: string;
  last_tested_at: string;
  next_due_date: string; // YYYY-MM-DD
  interval_days: number;
  wrong_count: number;
  correct_streak: number;
  last_wrong_summary: string | null;
  last_wrong_alert_id?: string | null;
}

export interface StudySubjectState {
  subject: StudySubjectId;
  project_id: string | null;
  project_title: string;
  approved_at: string | null;
  current_topic_task_id: string | null;
  last_prompt_date: string | null;
  /** "Less often" adjustment applied to the pattern's days-per-week (negative number). */
  days_per_week_offset: number;
  /** Local YYYY-MM-DD until which `days_per_week_offset` applies. */
  days_per_week_offset_until: string | null;
}

export interface StudySystemState {
  version: 1;
  approved: boolean;
  paused: boolean;
  paused_at: string | null;
  resumed_at: string | null;
  pause_prompt_dismissed_after_date: string | null;
  default_domain_id: string | null;
  subject_meta: Record<StudySubjectId, StudySubjectMeta>;
  subjects: Record<StudySubjectId, StudySubjectState>;
  concept_schedules: Record<string, StudyConceptScheduleEntry>;
  draft_topics: Record<StudySubjectId, StudyTopicProposalItem[]>;
}

// ============================================================================
// Weekly Adaptive Review & Self-Tuning System
// ============================================================================

export type AdaptiveTrackedSource =
  | 'note'
  | 'intel'
  | 'ai_brief'
  | 'study'
  | 'suggestion';

export type AdaptiveCadencePreference = 'reduced' | 'normal' | 'boosted';

export interface AdaptiveReviewSettings {
  /** Cold start minimum days of observed data before proposing changes for a bucket (default 14). */
  minDays: number;
  /** Cold start minimum shown alerts before proposing changes for a bucket (default 20). */
  minShown: number;
  /** Bounds for interest scan frequency (days). */
  interestMinFrequencyDays: number;
  interestMaxFrequencyDays: number;
  /** Bounds for interest scan depth. */
  interestMinDepth: InterestDepth;
  interestMaxDepth: InterestDepth;
  /** Bounds for daily quick suggestions cap. */
  suggestionMinDailyLimit: number;
  suggestionMaxDailyLimit: number;
  /** Bounds for daily study prompt interval (days between prompts). */
  studyMinIntervalDays: number;
  studyMaxIntervalDays: number;
  /** Allow proposing to pause an interest skipped 3 weeks running. */
  allowPauseInterests: boolean;
  /** Enforce at most 1 step per item per week during the first 4 weeks (28 days). */
  firstFourWeeksOneStepCap: boolean;
}

export interface AdaptiveMetricBucket {
  scope: 'source' | 'interest' | 'topic';
  key: string;
  label: string;
  firstObservedAt: string | null;
  daysOfData: number;
  shownCount: number;
  openedCount: number;
  actedCount: number;
  skippedCount: number;
  usefulCount: number;
  notUsefulCount: number;
  answeredCount: number;
  correctCount: number;
  openRate: number | null;
  actRate: number | null;
  skipRate: number | null;
  usefulnessRate: number | null;
  answerAccuracy: number | null;
  eligible: boolean;
  consecutiveWeeksSkipped: number;
  surveySignal: 'positive' | 'negative' | 'mixed' | null;
  surveyNotes: string | null;
}

export type AdaptiveProposalKind =
  | 'interest_frequency'
  | 'interest_depth'
  | 'interest_pause'
  | 'suggestion_daily_limit'
  | 'study_cadence'
  | 'topic_cadence'
  | 'source_cadence';

export type AdaptiveProposalDirection =
  | 'less_often'
  | 'more_often'
  | 'shallower'
  | 'deeper'
  | 'pause';

export interface AdaptiveProposalMetricsSummary {
  daysOfData: number;
  shownCount: number;
  openRate: number | null;
  actRate: number | null;
  skipRate: number | null;
  usefulnessRate: number | null;
  answerAccuracy: number | null;
  consecutiveWeeksSkipped: number;
  usefulCount: number;
  notUsefulCount: number;
}

export interface AdaptiveProposal {
  id: string;
  reviewId: string;
  kind: AdaptiveProposalKind;
  targetKind: 'interest' | 'source' | 'topic' | 'suggestion' | 'study';
  targetId: string;
  targetLabel: string;
  title: string;
  direction: AdaptiveProposalDirection;
  field: string;
  currentValue: string | number | boolean;
  proposedValue: string | number | boolean;
  currentDisplay: string;
  proposedDisplay: string;
  reason: string;
  metrics: AdaptiveProposalMetricsSummary;
  clampedByLimits: boolean;
  cappedByFirstFourWeeks: boolean;
  status: 'pending' | 'accepted' | 'skipped' | 'reverted';
  historyEntryId: string | null;
}

export interface AdaptiveStudyAccuracySummary {
  answeredCount: number;
  correctCount: number;
  accuracy: number | null;
  bySubject: Record<
    StudySubjectId,
    {
      answeredCount: number;
      correctCount: number;
      accuracy: number | null;
    }
  >;
}

export interface AdaptiveReviewSnapshot {
  id: string;
  ranAt: string;
  windowStartAt: string;
  windowEndAt: string;
  overallDaysOfData: number;
  overallShownCount: number;
  totalEventsCount: number;
  firstFourWeeksActive: boolean;
  sourceMetrics: AdaptiveMetricBucket[];
  interestMetrics: AdaptiveMetricBucket[];
  topicMetrics: AdaptiveMetricBucket[];
  studyAccuracy: AdaptiveStudyAccuracySummary;
  proposalCount: number;
  alertId: string | null;
  coldStartOnly: boolean;
  instructionsNote: string | null;
}

export interface AdaptiveChangeHistoryEntry {
  id: string;
  reviewId: string;
  alertId: string | null;
  proposalId: string;
  kind: AdaptiveProposalKind;
  targetKind: AdaptiveProposal['targetKind'];
  targetId: string;
  targetLabel: string;
  title: string;
  field: string;
  beforeValue: string | number | boolean;
  afterValue: string | number | boolean;
  beforeDisplay: string;
  afterDisplay: string;
  reason: string;
  metrics: AdaptiveProposalMetricsSummary;
  status: 'applied' | 'reverted' | 'skipped';
  decidedAt: string;
  revertedAt: string | null;
}

export interface WeeklyAdaptiveReviewAlertPayload {
  version: 1;
  review_id: string;
  generated_at: string;
  overall_days_of_data: number;
  overall_shown_count: number;
  first_four_weeks_active: boolean;
  summary: string;
  instructions_note: string | null;
  proposals: AdaptiveProposal[];
}

export interface AdaptiveSystemState {
  version: 1;
  startedAt: string | null;
  lastReviewAt: string | null;
  settings: AdaptiveReviewSettings;
  studyIntervalDays: number;
  topicCadence: Record<string, AdaptiveCadencePreference>;
  sourceCadence: Record<string, AdaptiveCadencePreference>;
  snapshots: AdaptiveReviewSnapshot[];
  history: AdaptiveChangeHistoryEntry[];
}





