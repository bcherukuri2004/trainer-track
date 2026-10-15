import { vi } from 'vitest';

type Reply = [number, unknown] | ((body: unknown, url: string) => [number, unknown]);

/**
 * Fake backend: routes "METHOD /path" (prefix match on the path without query) to a reply.
 * Records every call so tests can assert on what was sent.
 */
export function fakeApi(routes: Record<string, Reply>) {
  const calls: { method: string; url: string; body: unknown }[] = [];
  const fn = vi.fn().mockImplementation(async (input: RequestInfo | URL, init: RequestInit = {}) => {
    const url = String(input);
    const method = (init.method ?? 'GET').toUpperCase();
    const body = init.body ? JSON.parse(String(init.body)) : undefined;
    calls.push({ method, url, body });
    const path = url.split('?')[0].replace(/^\/api/, '');
    const key = Object.keys(routes).sort((a, b) => b.length - a.length)
      .find((k) => { const [m, p] = k.split(' '); return m === method && path.startsWith(p); });
    if (!key) return new Response(JSON.stringify({ code: 'NOT_MOCKED', message: `${method} ${path}` }), { status: 404 });
    const r = routes[key];
    const [status, payload] = typeof r === 'function' ? r(body, url) : r;
    return new Response(status === 204 ? null : JSON.stringify(payload), { status, headers: { 'Content-Type': 'application/json' } });
  });
  vi.stubGlobal('fetch', fn);
  return calls;
}

export const page = <T,>(content: T[]) => ({ content, page: 0, size: 20, totalElements: content.length, totalPages: 1 });

export const SESSION = {
  id: 9, trainerId: 2, trainerName: 'Asha Rao', branchId: 7, branchCode: 'HYD', branchName: 'Hyderabad', status: 'ACTIVE',
  topic: 'Hooks', startedAt: new Date(Date.now() - 3600_000).toISOString(), endedAt: null, durationSeconds: null,
  startLatitude: 17.4, startLongitude: 78.4, startAccuracyM: 10, startDistanceM: 23, endLatitude: null, endLongitude: null,
  endAccuracyM: null, endDistanceM: null, endWithinRadius: null, endReason: null, flagged: false, flagReason: null,
  locationErased: false, reviewStatus: 'PENDING', reviewNote: null,
};
