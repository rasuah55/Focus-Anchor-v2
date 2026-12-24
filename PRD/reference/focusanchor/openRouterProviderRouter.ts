import { getMetaCached, setMetaDebounced } from './idbStorage';

export type ProviderCycleMode = 'round_robin' | 'priority';

export interface DiscoveredProviderEndpoint {
  providerName: string; // e.g., "DeepSeek", "Fireworks", "Together", "DeepInfra"
  slug: string; // Routing slug used in OpenRouter `provider.order`
  tag?: string;
  quantization?: string;
  promptPricePerMillion: number | null;
  completionPricePerMillion: number | null;
  uptimeLast30m: number | null;
  /** 9B: added by hand in Settings, so it can be removed again */
  custom?: boolean;
}

export interface OpenRouterProviderConfig {
  mode: ProviderCycleMode;
  enabledProviders: string[];
  /**
   * Always false. Kept so older saved configs still parse; requests never let
   * OpenRouter route to a provider outside enabledProviders.
   */
  allowFallbacks: false;
  nextIndex: number;
  lastModelDiscovered: string;
  discoveredEndpoints: DiscoveredProviderEndpoint[];
}

export interface ProviderRuntimeStatus {
  lastUsedProvider: string | null;
  lastUsedAt: string | null;
  lastFailoverNote: string | null;
  cooldownUntilByProvider: Record<string, number>;
}

const PROVIDER_CONFIG_KEY = 'focus_anchor_openrouter_provider_config_v1';
const COOLDOWN_MS = 60_000; // 60s cooldown when a provider hits 429 or 5xx

export const DEFAULT_DEEPSEEK_PROVIDERS: DiscoveredProviderEndpoint[] = [
  {
    providerName: 'DeepSeek',
    slug: 'DeepSeek',
    promptPricePerMillion: 0.12,
    completionPricePerMillion: 0.5,
    uptimeLast30m: null,
  },
  {
    providerName: 'Fireworks',
    slug: 'Fireworks',
    promptPricePerMillion: null,
    completionPricePerMillion: null,
    uptimeLast30m: null,
  },
  {
    providerName: 'Together',
    slug: 'Together',
    promptPricePerMillion: null,
    completionPricePerMillion: null,
    uptimeLast30m: null,
  },
  {
    providerName: 'DeepInfra',
    slug: 'DeepInfra',
    promptPricePerMillion: null,
    completionPricePerMillion: null,
    uptimeLast30m: null,
  },
  {
    providerName: 'Novita',
    slug: 'Novita',
    promptPricePerMillion: null,
    completionPricePerMillion: null,
    uptimeLast30m: null,
  },
  {
    providerName: 'Nebius',
    slug: 'Nebius',
    promptPricePerMillion: null,
    completionPricePerMillion: null,
    uptimeLast30m: null,
  },
  {
    providerName: 'Parasail',
    slug: 'Parasail',
    promptPricePerMillion: null,
    completionPricePerMillion: null,
    uptimeLast30m: null,
  },
];

// In-memory runtime telemetry & cooldown map (never persisted with secrets)
const runtimeStatus: ProviderRuntimeStatus = {
  lastUsedProvider: null,
  lastUsedAt: null,
  lastFailoverNote: null,
  cooldownUntilByProvider: {},
};

// Atomic in-memory round-robin cursor so 2x/3x parallel workers immediately
// fan out across distinct providers instead of racing on persisted nextIndex
let inMemoryRoundRobinCursor: number | null = null;
let cursorPersistTimer: ReturnType<typeof setTimeout> | null = null;

function schedulePersistRoundRobinCursor(
  cfg: OpenRouterProviderConfig,
  nextIdx: number
): void {
  if (cursorPersistTimer !== null) {
    clearTimeout(cursorPersistTimer);
  }
  cursorPersistTimer = setTimeout(() => {
    cursorPersistTimer = null;
    try {
      const latest = loadOpenRouterProviderConfig();
      void setMetaDebounced(PROVIDER_CONFIG_KEY, { ...latest, nextIndex: nextIdx });
    } catch {
      void setMetaDebounced(PROVIDER_CONFIG_KEY, { ...cfg, nextIndex: nextIdx });
    }
  }, 1500);
}

const DEFAULT_PROVIDER_ATTEMPT_TIMEOUT_MS = 45_000;

const statusListeners = new Set<() => void>();

export function subscribeProviderRouterUpdates(listener: () => void): () => void {
  statusListeners.add(listener);
  return () => statusListeners.delete(listener);
}

function notifyProviderListeners(): void {
  for (const fn of statusListeners) {
    try {
      fn();
    } catch {
      // ignore subscriber errors
    }
  }
}

export function createDefaultProviderConfig(): OpenRouterProviderConfig {
  return {
    mode: 'round_robin',
    enabledProviders: ['DeepSeek', 'Fireworks', 'Together', 'DeepInfra'],
    allowFallbacks: false,
    nextIndex: 0,
    lastModelDiscovered: '',
    discoveredEndpoints: [...DEFAULT_DEEPSEEK_PROVIDERS],
  };
}

export function loadOpenRouterProviderConfig(): OpenRouterProviderConfig {
  try {
    const raw = getMetaCached<unknown>(PROVIDER_CONFIG_KEY);
    if (!raw) return createDefaultProviderConfig();
    const parsed = (
      typeof raw === 'string' ? JSON.parse(raw) : raw
    ) as Partial<OpenRouterProviderConfig>;
    const base = createDefaultProviderConfig();
    // The old 'auto' mode let OpenRouter pick any provider; it becomes priority
    // order over the same list.
    const rawMode = (parsed as { mode?: unknown }).mode;
    const mode: ProviderCycleMode =
      rawMode === 'round_robin' || rawMode === 'priority'
        ? rawMode
        : rawMode === 'auto'
        ? 'priority'
        : base.mode;
    const enabledProviders = Array.isArray(parsed.enabledProviders)
      ? Array.from(
          new Set(
            parsed.enabledProviders
              .filter((p): p is string => typeof p === 'string' && Boolean(p.trim()))
              .map((p) => p.trim())
          )
        )
      : base.enabledProviders;
    const discoveredEndpoints =
      Array.isArray(parsed.discoveredEndpoints) &&
      parsed.discoveredEndpoints.length > 0
        ? parsed.discoveredEndpoints
        : base.discoveredEndpoints;

    return {
      mode,
      enabledProviders,
      allowFallbacks: false,
      nextIndex:
        typeof parsed.nextIndex === 'number' && parsed.nextIndex >= 0
          ? parsed.nextIndex
          : 0,
      lastModelDiscovered:
        typeof parsed.lastModelDiscovered === 'string'
          ? parsed.lastModelDiscovered
          : '',
      discoveredEndpoints,
    };
  } catch {
    return createDefaultProviderConfig();
  }
}

export function saveOpenRouterProviderConfig(
  config: OpenRouterProviderConfig
): void {
  void setMetaDebounced(PROVIDER_CONFIG_KEY, config);
  notifyProviderListeners();
}

export function getProviderRuntimeStatus(): ProviderRuntimeStatus {
  const now = Date.now();
  const activeCooldowns: Record<string, number> = {};
  for (const [slug, until] of Object.entries(
    runtimeStatus.cooldownUntilByProvider
  )) {
    if (until > now) activeCooldowns[slug] = until;
  }
  runtimeStatus.cooldownUntilByProvider = activeCooldowns;
  return {
    ...runtimeStatus,
    cooldownUntilByProvider: { ...activeCooldowns },
  };
}

export function markProviderCooldown(slug: string, reason: string): void {
  runtimeStatus.cooldownUntilByProvider[slug] = Date.now() + COOLDOWN_MS;
  runtimeStatus.lastFailoverNote = `${slug} paused 60s (${reason})`;
  notifyProviderListeners();
}

export function clearProviderCooldowns(): void {
  runtimeStatus.cooldownUntilByProvider = {};
  runtimeStatus.lastFailoverNote = null;
  notifyProviderListeners();
}

export function advanceRoundRobinPointer(): OpenRouterProviderConfig {
  const cfg = loadOpenRouterProviderConfig();
  if (cfg.enabledProviders.length > 0) {
    const baseIdx =
      inMemoryRoundRobinCursor !== null
        ? inMemoryRoundRobinCursor
        : cfg.nextIndex;
    const nextIdx = (baseIdx + 1) % cfg.enabledProviders.length;
    inMemoryRoundRobinCursor = nextIdx;
    cfg.nextIndex = nextIdx;
    saveOpenRouterProviderConfig(cfg);
  }
  return cfg;
}

/**
 * Returns the next provider slug that will be attempted first according to the
 * active mode, round-robin cursor, and active cooldowns.
 */
export function getNextScheduledProvider(
  cfg: OpenRouterProviderConfig = loadOpenRouterProviderConfig()
): string | null {
  if (cfg.enabledProviders.length === 0) return null;
  const startIdx =
    cfg.mode === 'round_robin'
      ? (inMemoryRoundRobinCursor ?? cfg.nextIndex) % cfg.enabledProviders.length
      : 0;
  const order = buildCandidateOrder(cfg, startIdx);
  return order[0] ?? null;
}

function buildCandidateOrder(
  cfg: OpenRouterProviderConfig,
  explicitStartIdx?: number
): string[] {
  const enabled = cfg.enabledProviders;
  if (enabled.length === 0) return [];

  const startIdx =
    explicitStartIdx !== undefined
      ? ((explicitStartIdx % enabled.length) + enabled.length) % enabled.length
      : cfg.mode === 'round_robin'
      ? cfg.nextIndex % enabled.length
      : 0;
  const rotated = [
    ...enabled.slice(startIdx),
    ...enabled.slice(0, startIdx),
  ];

  // Move any currently cooled-down providers to the back of the rotation
  const now = Date.now();
  const healthy: string[] = [];
  const cooled: string[] = [];
  for (const slug of rotated) {
    const until = runtimeStatus.cooldownUntilByProvider[slug] ?? 0;
    if (until > now) {
      cooled.push(slug);
    } else {
      healthy.push(slug);
    }
  }
  return [...healthy, ...cooled];
}

function parsePerMillionPrice(raw: unknown): number | null {
  if (typeof raw !== 'string' && typeof raw !== 'number') return null;
  const perToken = Number(raw);
  if (!Number.isFinite(perToken) || perToken < 0) return null;
  return Number((perToken * 1_000_000).toFixed(4));
}

/**
 * Fetches live active provider endpoints for a given OpenRouter model ID
 * via `GET https://openrouter.ai/api/v1/models/<author>/<slug>/endpoints`.
 */
export async function discoverOpenRouterModelProviders(
  modelId: string
): Promise<DiscoveredProviderEndpoint[]> {
  const trimmed = modelId.trim();
  const parts = trimmed.split('/');
  if (parts.length < 2 || !parts[0] || !parts[1]) {
    throw new Error(
      'Model ID must be in "author/model-slug" format (e.g., deepseek/deepseek-v4.1-flash).'
    );
  }

  const isAlias = parts[0].startsWith('~');
  const author = encodeURIComponent(parts[0]);
  const slug = encodeURIComponent(parts.slice(1).join('/'));
  const endpointUrl = `https://openrouter.ai/api/v1/models/${author}/${slug}/endpoints`;

  const res = await fetch(endpointUrl, {
    method: 'GET',
    headers: { Accept: 'application/json' },
    signal: AbortSignal.timeout(10_000),
  });

  if (!res.ok) {
    throw new Error(
      isAlias
        ? `OpenRouter couldn't list providers for the alias ${trimmed} (HTTP ${res.status}). Try a fixed model ID such as deepseek/deepseek-v4.1-flash-1017.`
        : `OpenRouter endpoints lookup returned HTTP ${res.status} for ${trimmed}.`
    );
  }

  const json = (await res.json()) as {
    data?: {
      endpoints?: Array<{
        provider_name?: string;
        tag?: string;
        quantization?: string;
        pricing?: { prompt?: string; completion?: string };
        uptime_last_30m?: number;
        status?: number;
      }>;
    };
  };

  const rawEndpoints = Array.isArray(json?.data?.endpoints)
    ? json.data.endpoints
    : [];

  const dedup = new Map<string, DiscoveredProviderEndpoint>();
  for (const ep of rawEndpoints) {
    const providerName = (ep.provider_name || '').trim();
    if (!providerName) continue;
    // Skip clearly offline endpoints if OpenRouter marked status < 0
    if (typeof ep.status === 'number' && ep.status < 0) continue;

    const existing = dedup.get(providerName.toLowerCase());
    const promptPrice = parsePerMillionPrice(ep.pricing?.prompt);
    const completionPrice = parsePerMillionPrice(ep.pricing?.completion);

    // Keep the cheaper active endpoint if a provider lists multiple quantizations
    if (
      !existing ||
      (promptPrice !== null &&
        (existing.promptPricePerMillion === null ||
          promptPrice < existing.promptPricePerMillion))
    ) {
      dedup.set(providerName.toLowerCase(), {
        providerName,
        slug: providerName,
        tag: ep.tag,
        quantization: ep.quantization,
        promptPricePerMillion: promptPrice,
        completionPricePerMillion: completionPrice,
        uptimeLast30m:
          typeof ep.uptime_last_30m === 'number' ? ep.uptime_last_30m : null,
      });
    }
  }

  const discovered = Array.from(dedup.values());
  if (discovered.length === 0) {
    throw new Error(
      `No live endpoints returned for ${trimmed}. Using built-in provider presets.`
    );
  }

  const currentCfg = loadOpenRouterProviderConfig();
  // Discovery only lists providers. It never adds one to the enabled list:
  // which providers see your notes is your choice in Settings.
  // Keep providers you turned on visible even if this model doesn't list them,
  // so you can still turn them off.
  const listed = new Set(discovered.map((d) => d.slug));
  const missingEnabled: DiscoveredProviderEndpoint[] = currentCfg.enabledProviders
    .filter((slug) => !listed.has(slug))
    .map((slug) => ({
      providerName: slug,
      slug,
      promptPricePerMillion: null,
      completionPricePerMillion: null,
      uptimeLast30m: null,
    }));
  saveOpenRouterProviderConfig({
    ...currentCfg,
    nextIndex: 0,
    lastModelDiscovered: trimmed,
    discoveredEndpoints: [...discovered, ...missingEnabled],
  });

  return discovered;
}

export interface RoutedOpenRouterFetchResult {
  response: Response;
  providerUsed: string | null;
  attemptedProviders: string[];
  failoverOccurred: boolean;
}

/**
 * Executes an OpenRouter `/api/v1/chat/completions` POST request with:
 * - Auto Round-Robin cycling across enabled providers (when mode === 'round_robin')
 * - Priority ordering (when mode === 'priority')
 * - Instant failover with 60s provider cooldown on 429 / 5xx / network errors (bounded to max 3 attempts)
 */
/**
 * A fetch signal that fires on the per-attempt timeout OR when the caller
 * cancels (e.g. the user taps Cancel in AI chat).
 */
export function makeTimeoutSignal(
  timeoutMs: number,
  external?: AbortSignal
): AbortSignal {
  const timeoutSignal = AbortSignal.timeout(timeoutMs);
  if (!external) return timeoutSignal;
  const anyFn = (AbortSignal as unknown as {
    any?: (signals: AbortSignal[]) => AbortSignal;
  }).any;
  if (typeof anyFn === 'function') {
    return anyFn.call(AbortSignal, [timeoutSignal, external]);
  }
  const controller = new AbortController();
  const abortFrom = (source: AbortSignal) => {
    if (!controller.signal.aborted) controller.abort(source.reason);
  };
  if (external.aborted) abortFrom(external);
  else external.addEventListener('abort', () => abortFrom(external), { once: true });
  if (timeoutSignal.aborted) abortFrom(timeoutSignal);
  else
    timeoutSignal.addEventListener('abort', () => abortFrom(timeoutSignal), {
      once: true,
    });
  return controller.signal;
}

export function makeCancelledError(): Error {
  const err = new Error('Cancelled.');
  err.name = 'AbortError';
  return err;
}

/**
 * The provider block sent with every OpenRouter request. Only providers you
 * turned on, only zero-data-retention endpoints, no data collection, and no
 * fallback to providers outside the list.
 */
export function buildProviderPayload(order: string[]): {
  order: string[];
  only: string[];
  zdr: true;
  data_collection: 'deny';
  allow_fallbacks: false;
} {
  return {
    order: [...order],
    only: [...order],
    zdr: true,
    data_collection: 'deny',
    allow_fallbacks: false,
  };
}

export async function fetchOpenRouterWithProviderCycle(params: {
  endpoint: string;
  apiKey: string;
  body: Record<string, unknown>;
  maxFailoverAttempts?: number;
  timeoutMs?: number;
  signal?: AbortSignal;
}): Promise<RoutedOpenRouterFetchResult> {
  const cfg = loadOpenRouterProviderConfig();

  // Atomically reserve a distinct starting slot BEFORE awaiting network I/O so
  // concurrent parallel workers (2x/3x) immediately distribute across providers.
  let assignedStartIdx = 0;
  if (cfg.mode === 'round_robin' && cfg.enabledProviders.length > 0) {
    const currentIdx =
      inMemoryRoundRobinCursor !== null
        ? inMemoryRoundRobinCursor % cfg.enabledProviders.length
        : cfg.nextIndex % cfg.enabledProviders.length;
    assignedStartIdx = currentIdx;
    const nextIdx = (currentIdx + 1) % cfg.enabledProviders.length;
    inMemoryRoundRobinCursor = nextIdx;
    schedulePersistRoundRobinCursor(cfg, nextIdx);
  }

  const candidates = buildCandidateOrder(cfg, assignedStartIdx);
  if (candidates.length === 0) {
    throw new Error(
      'No AI providers are turned on. Pick at least one in Settings > AI providers.'
    );
  }

  const maxAttempts =
    candidates.length > 1
      ? Math.min(params.maxFailoverAttempts ?? 3, candidates.length)
      : 1;
  const attemptTimeoutMs =
    params.timeoutMs ?? DEFAULT_PROVIDER_ATTEMPT_TIMEOUT_MS;

  const attemptedProviders: string[] = [];
  let lastResponse: Response | null = null;
  let lastNetworkError: Error | null = null;

  for (let attempt = 0; attempt < maxAttempts; attempt++) {
    if (params.signal?.aborted) {
      throw makeCancelledError();
    }
    const primaryProvider = candidates[attempt] ?? null;
    if (primaryProvider) {
      attemptedProviders.push(primaryProvider);
    }

    const rotatedForAttempt =
      candidates.length > 0
        ? [...candidates.slice(attempt), ...candidates.slice(0, attempt)]
        : [];

    const providerPayload = buildProviderPayload(rotatedForAttempt);

    const requestBody = {
      ...params.body,
      provider: providerPayload,
    };

    let res: Response;
    try {
      res = await fetch(params.endpoint, {
        method: 'POST',
        headers: {
          Authorization: `Bearer ${params.apiKey}`,
          'Content-Type': 'application/json',
          'X-Title': 'ADHD Life OS',
        },
        body: JSON.stringify(requestBody),
        signal: makeTimeoutSignal(attemptTimeoutMs, params.signal),
      });
    } catch (err) {
      // The user cancelled: stop at once, no provider cooldown, no failover.
      if (params.signal?.aborted) {
        throw makeCancelledError();
      }
      const isTimeout =
        err instanceof Error &&
        (err.name === 'TimeoutError' ||
          err.name === 'AbortError' ||
          /timed?\s*out/i.test(err.message));
      lastNetworkError = isTimeout
        ? new Error(
            `OpenRouter provider timed out after ${Math.round(
              attemptTimeoutMs / 1000
            )}s.`
          )
        : err instanceof Error
        ? err
        : new Error('Network error contacting OpenRouter.');
      if (primaryProvider) {
        markProviderCooldown(
          primaryProvider,
          isTimeout ? `timeout (${Math.round(attemptTimeoutMs / 1000)}s)` : 'network error'
        );
      }
      if (attempt < maxAttempts - 1) {
        continue;
      }
      throw lastNetworkError;
    }

    lastResponse = res;

    // Instant failover on retryable provider errors (429 rate-limit, 408 timeout, 502/503/504/520+ provider failure)
    const isRetryableProviderError =
      res.status === 429 ||
      res.status === 408 ||
      res.status >= 500;

    if (isRetryableProviderError && primaryProvider) {
      markProviderCooldown(primaryProvider, `HTTP ${res.status}`);
      if (attempt < maxAttempts - 1) {
        continue;
      }
    }

    // Success (or non-retryable 4xx like 400/401/402)
    if (res.ok) {
      const responseHeaderProvider =
        res.headers.get('x-openrouter-provider') ||
        primaryProvider ||
        'OpenRouter';
      runtimeStatus.lastUsedProvider = responseHeaderProvider;
      runtimeStatus.lastUsedAt = new Date().toISOString();
      if (attempt === 0) {
        runtimeStatus.lastFailoverNote = null;
      }
      notifyProviderListeners();

      return {
        response: res,
        providerUsed: responseHeaderProvider,
        attemptedProviders,
        failoverOccurred: attempt > 0,
      };
    }

    // Non-retryable error (400/401/402) — return immediately so caller handles schema fallback or auth error
    return {
      response: res,
      providerUsed: primaryProvider,
      attemptedProviders,
      failoverOccurred: attempt > 0,
    };
  }

  if (lastResponse) {
    return {
      response: lastResponse,
      providerUsed: attemptedProviders[attemptedProviders.length - 1] ?? null,
      attemptedProviders,
      failoverOccurred: attemptedProviders.length > 1,
    };
  }

  throw lastNetworkError ?? new Error('All OpenRouter providers failed.');
}
