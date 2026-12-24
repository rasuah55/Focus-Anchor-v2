import 'fake-indexeddb/auto';
import { afterEach, beforeEach, describe, it } from 'node:test';
import assert from 'node:assert/strict';
import {
  buildProviderPayload,
  clearProviderCooldowns,
  createDefaultProviderConfig,
  fetchOpenRouterWithProviderCycle,
  loadOpenRouterProviderConfig,
  saveOpenRouterProviderConfig,
} from './openRouterProviderRouter';
import { initFocusAnchorStorage, setMetaDebounced } from './idbStorage';

const KEY = 'focus_anchor_openrouter_provider_config_v1';
const realFetch = globalThis.fetch;

type Captured = { provider: Record<string, unknown> };
let calls: Captured[] = [];

function mockFetch(statuses: number[]) {
  let i = 0;
  globalThis.fetch = (async (_url: unknown, init?: { body?: string }) => {
    const body = JSON.parse(String(init?.body ?? '{}'));
    calls.push({ provider: body.provider });
    const status = statuses[Math.min(i++, statuses.length - 1)];
    return new Response('{}', { status });
  }) as typeof fetch;
}

function assertLocked(provider: Record<string, unknown>, expectedOrder: string[]) {
  assert.deepEqual(provider.order, expectedOrder);
  assert.deepEqual(provider.only, expectedOrder);
  assert.equal(provider.zdr, true);
  assert.equal(provider.data_collection, 'deny');
  assert.equal(provider.allow_fallbacks, false);
}

describe('OpenRouter provider lock', () => {
  beforeEach(async () => {
    await initFocusAnchorStorage();
    calls = [];
    clearProviderCooldowns();
  });
  afterEach(() => {
    globalThis.fetch = realFetch;
  });

  it('builds a payload with only, zdr, no data collection and no fallbacks', () => {
    assertLocked(buildProviderPayload(['Fireworks', 'Together']), ['Fireworks', 'Together']);
  });

  it('defaults to no fallbacks', () => {
    assert.equal(createDefaultProviderConfig().allowFallbacks, false);
  });

  it('migrates saved auto mode to priority and drops saved fallbacks', async () => {
    await setMetaDebounced(KEY, {
      ...createDefaultProviderConfig(),
      mode: 'auto',
      allowFallbacks: true,
    } as unknown as Record<string, unknown>);
    const cfg = loadOpenRouterProviderConfig();
    assert.equal(cfg.mode, 'priority');
    assert.equal(cfg.allowFallbacks, false);
  });

  it('locks providers in priority mode, including on the last retry', async () => {
    saveOpenRouterProviderConfig({
      ...createDefaultProviderConfig(),
      mode: 'priority',
      enabledProviders: ['Fireworks', 'Together', 'DeepInfra'],
    });
    mockFetch([503, 503, 503]);
    await fetchOpenRouterWithProviderCycle({
      endpoint: 'https://openrouter.ai/api/v1/chat/completions',
      apiKey: 'test',
      body: { model: 'x' },
    });
    assert.equal(calls.length, 3);
    assertLocked(calls[0].provider, ['Fireworks', 'Together', 'DeepInfra']);
    for (const c of calls) {
      assert.equal(c.provider.allow_fallbacks, false);
      assert.equal(c.provider.zdr, true);
      assert.deepEqual([...(c.provider.only as string[])].sort(), ['DeepInfra', 'Fireworks', 'Together']);
    }
  });

  it('locks providers in round-robin mode', async () => {
    saveOpenRouterProviderConfig({
      ...createDefaultProviderConfig(),
      mode: 'round_robin',
      enabledProviders: ['Fireworks', 'Together'],
    });
    mockFetch([200]);
    await fetchOpenRouterWithProviderCycle({
      endpoint: 'https://openrouter.ai/api/v1/chat/completions',
      apiKey: 'test',
      body: { model: 'x' },
    });
    assert.equal(calls.length, 1);
    const p = calls[0].provider;
    assert.equal(p.allow_fallbacks, false);
    assert.equal(p.zdr, true);
    assert.equal(p.data_collection, 'deny');
    assert.deepEqual([...(p.only as string[])].sort(), ['Fireworks', 'Together']);
  });

  it('refuses to send when no provider is turned on', async () => {
    saveOpenRouterProviderConfig({ ...createDefaultProviderConfig(), enabledProviders: [] });
    mockFetch([200]);
    await assert.rejects(
      fetchOpenRouterWithProviderCycle({
        endpoint: 'https://openrouter.ai/api/v1/chat/completions',
        apiKey: 'test',
        body: { model: 'x' },
      }),
      /No AI providers are turned on/
    );
    assert.equal(calls.length, 0);
  });
});
