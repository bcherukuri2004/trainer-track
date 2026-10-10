import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { api, ApiError, setUnauthorizedHandler, tokenStore, withQuery } from './client';

function respond(status: number, body: unknown, raw = false) {
  return vi.fn().mockResolvedValue(new Response(raw ? (body as string) : JSON.stringify(body), { status }));
}

describe('withQuery', () => {
  it('drops empty values and encodes the rest', () => {
    expect(withQuery('/x', { a: 1, b: '', c: null, d: undefined, e: 'a b&c' })).toBe('/x?a=1&e=a+b%26c');
    expect(withQuery('/x', {})).toBe('/x');
    expect(withQuery('/x')).toBe('/x');
  });
});

describe('api', () => {
  beforeEach(() => localStorage.clear());
  afterEach(() => vi.unstubAllGlobals());

  it('sends the bearer token and parses JSON', async () => {
    tokenStore.set('abc');
    const fetchMock = respond(200, { ok: true });
    vi.stubGlobal('fetch', fetchMock);
    await expect(api('GET', '/thing')).resolves.toEqual({ ok: true });
    expect(fetchMock.mock.calls[0][0]).toBe('/api/thing');
    expect(fetchMock.mock.calls[0][1].headers.Authorization).toBe('Bearer abc');
  });

  it('turns server errors into ApiError with code and field errors', async () => {
    vi.stubGlobal('fetch', respond(400, { code: 'VALIDATION_FAILED', message: 'Bad', fieldErrors: { email: 'x' } }));
    const err = await api<never>('POST', '/x', {}).catch((e: unknown) => e as ApiError);
    expect(err).toBeInstanceOf(ApiError);
    expect(err.code).toBe('VALIDATION_FAILED');
    expect(err.fieldErrors.email).toBe('x');
  });

  it('copes with a non-JSON error body', async () => {
    vi.stubGlobal('fetch', respond(502, '<html>Bad gateway</html>', true));
    const err = await api<never>('GET', '/x').catch((e: unknown) => e as ApiError);
    expect(err.status).toBe(502);
    expect(err.message).toMatch(/server had a problem/i);
  });

  it('reports network failures plainly', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('Failed to fetch')));
    const err = await api<never>('GET', '/x').catch((e: unknown) => e as ApiError);
    expect(err.code).toBe('NETWORK');
  });

  it('clears the token and notifies on 401', async () => {
    tokenStore.set('expired');
    const handler = vi.fn();
    setUnauthorizedHandler(handler);
    vi.stubGlobal('fetch', respond(401, { code: 'UNAUTHORIZED', message: 'Authentication required' }));
    await api<never>('GET', '/auth/me').catch(() => {});
    expect(tokenStore.get()).toBeNull();
    expect(handler).toHaveBeenCalledOnce();
  });

  it('ignores a 401 for a token that has since been replaced', async () => {
    tokenStore.set('old');
    const handler = vi.fn();
    setUnauthorizedHandler(handler);
    vi.stubGlobal('fetch', vi.fn().mockImplementation(async () => {
      tokenStore.set('new'); // password change landed while this request was in flight
      return new Response(JSON.stringify({ code: 'UNAUTHORIZED', message: 'x' }), { status: 401 });
    }));
    await api<never>('GET', '/trainer/dashboard').catch(() => {});
    expect(tokenStore.get()).toBe('new');
    expect(handler).not.toHaveBeenCalled();
  });

  it('does not treat a failed login as a session expiry', async () => {
    const handler = vi.fn();
    setUnauthorizedHandler(handler);
    vi.stubGlobal('fetch', respond(401, { code: 'INVALID_CREDENTIALS', message: 'Invalid email or password' }));
    await api<never>('POST', '/auth/login', {}).catch(() => {});
    expect(handler).not.toHaveBeenCalled();
  });

  it('returns undefined for 204', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(null, { status: 204 })));
    await expect(api('POST', '/auth/logout')).resolves.toBeUndefined();
  });
});
