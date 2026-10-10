import { describe, expect, it } from 'vitest';
import { failureText, formatClock, formatDuration, formatHours, formatMeters, isoDay } from './format';
import { distanceMeters } from './geo';

describe('formatDuration', () => {
  it.each([
    [0, '0 s'], [45, '45 s'], [60, '1 m'], [3599, '59 m'], [3600, '1 h 00 m'], [3900, '1 h 05 m'], [90061, '25 h 01 m'],
  ])('%i s -> %s', (s, out) => expect(formatDuration(s)).toBe(out));
  it('handles missing and invalid values', () => {
    expect(formatDuration(null)).toBe('—');
    expect(formatDuration(undefined)).toBe('—');
    expect(formatDuration(-5)).toBe('—');
    expect(formatDuration(Number.NaN)).toBe('—');
    expect(formatDuration(Number.POSITIVE_INFINITY)).toBe('—');
  });
});

describe('formatClock', () => {
  it('pads and never goes negative', () => {
    expect(formatClock(0)).toBe('00:00:00');
    expect(formatClock(3725.9)).toBe('01:02:05');
    expect(formatClock(-10)).toBe('00:00:00');
    expect(formatClock(360000)).toBe('100:00:00');
  });
});

describe('formatMeters / formatHours', () => {
  it('switches units sensibly', () => {
    expect(formatMeters(12.4)).toBe('12 m');
    expect(formatMeters(999.6)).toBe('1000 m');
    expect(formatMeters(1500)).toBe('1.5 km');
    expect(formatMeters(25_000)).toBe('25 km');
    expect(formatMeters(null)).toBe('—');
    expect(formatMeters(Number.NaN)).toBe('—');
    expect(formatHours(0)).toBe('0.0 h');
    expect(formatHours(5400)).toBe('1.5 h');
    expect(formatHours(40 * 3600)).toBe('40 h');
  });
});

describe('isoDay', () => {
  it('uses India time, not the device timezone', () => {
    // 20:00 UTC on 1 Jan is already 2 Jan in India (UTC+5:30)
    expect(isoDay(0, new Date('2026-01-01T20:00:00Z'))).toBe('2026-01-02');
    expect(isoDay(0, new Date('2026-01-01T18:00:00Z'))).toBe('2026-01-01');
    expect(isoDay(-6, new Date('2026-01-03T00:00:00Z'))).toBe('2025-12-28');
  });
});

describe('failureText', () => {
  it('maps known codes and passes through unknown ones', () => {
    expect(failureText('OUT_OF_RANGE')).toBe('Outside branch area');
    expect(failureText('SOMETHING_NEW')).toBe('SOMETHING_NEW');
    expect(failureText(null)).toBe('');
  });
});

describe('distanceMeters', () => {
  it('matches the server formula', () => {
    expect(distanceMeters(17.4036, 78.462, 17.4036, 78.462)).toBe(0);
    expect(distanceMeters(17.4036, 78.462, 17.4046, 78.462)).toBeCloseTo(111.2, 0);
    expect(distanceMeters(0, 0, 0, 180)).toBeGreaterThan(20_000_000);
  });
});
