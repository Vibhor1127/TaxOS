import { describe, expect, it, vi, afterEach } from 'vitest';
import { apiFetch } from './api';

describe('apiFetch', () => {
  afterEach(() => vi.restoreAllMocks());
  it('sends CSRF header and same-origin credentials on mutations', async () => {
    // @ts-expect-error minimal document stub for node test env
    globalThis.document = { cookie: 'TAXOS_CSRF=test-token' };
    const fetchMock = vi.fn(async () => new Response('{}', { status: 200 }));
    vi.stubGlobal('fetch', fetchMock);
    await apiFetch('/api/auth/logout', { method: 'POST' });
    const [, init] = fetchMock.mock.calls[0] as unknown as [string, RequestInit];
    expect(init.credentials).toBe('same-origin');
    expect((init.headers as Headers).get('X-CSRF-Token')).toBe('test-token');
  });
});
