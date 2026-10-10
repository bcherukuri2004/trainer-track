import { afterEach, describe, expect, it } from 'vitest';
import { clearExpiry, landingFor, noteExpiry, takeExpiry } from './expiry';
import { retryDelay, retryOnNetwork } from './retry';
import { ApiError } from '../api/client';

describe('sign-in expiry note', () => {
  afterEach(() => sessionStorage.clear());

  it('round-trips a normal app path', () => {
    noteExpiry('/admin/sessions?status=ACTIVE');
    expect(takeExpiry()).toEqual({ returnTo: '/admin/sessions?status=ACTIVE' });
    clearExpiry();
    expect(takeExpiry()).toBeNull();
  });

  it.each([
    '//evil.example/x', 'https://evil.example', 'javascript:alert(1)', '/\\evil.example', '\\\\evil', '', 'admin',
    '/a b', '/<script>',
  ])('never returns to an unsafe target: %s', (bad) => {
    noteExpiry(bad);
    expect(takeExpiry()?.returnTo).toBe('/');
  });

  it('survives corrupt storage', () => {
    sessionStorage.setItem('tt.expired', '{not json');
    expect(takeExpiry()).toBeNull();
    sessionStorage.setItem('tt.expired', JSON.stringify({ returnTo: 42 }));
    expect(takeExpiry()?.returnTo).toBe('/');
  });

  it('only lands on pages the role may see', () => {
    expect(landingFor('ADMIN', '/admin/trainers')).toBe('/admin/trainers');
    expect(landingFor('ADMIN', '/history')).toBe('/admin');
    expect(landingFor('TRAINER', '/history')).toBe('/history');
    expect(landingFor('TRAINER', '/admin/trainers')).toBe('/');
    expect(landingFor('TRAINER', '/administrator')).toBe('/administrator');
    expect(landingFor('TRAINER', '/login')).toBe('/');
    expect(landingFor('ADMIN', null)).toBe('/admin');
  });
});

describe('retry policy', () => {
  it('retries only network failures, at most 3 times', () => {
    const net = new ApiError(0, 'NETWORK', 'offline');
    expect(retryOnNetwork(0, net)).toBe(true);
    expect(retryOnNetwork(2, net)).toBe(true);
    expect(retryOnNetwork(3, net)).toBe(false);
    expect(retryOnNetwork(0, new ApiError(409, 'SESSION_ALREADY_ACTIVE', 'x'))).toBe(false);
    expect(retryOnNetwork(0, new ApiError(500, 'INTERNAL_ERROR', 'x'))).toBe(false);
    expect(retryOnNetwork(0, new Error('x'))).toBe(false);
  });
  it('backs off and caps the delay', () => {
    expect(retryDelay(0)).toBe(1000);
    expect(retryDelay(2)).toBe(4000);
    expect(retryDelay(10)).toBe(8000);
  });
});
