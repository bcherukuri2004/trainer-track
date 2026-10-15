import { afterEach, describe, expect, it, vi } from 'vitest';
import { screen, within } from '@testing-library/react';
import { PlanCard } from './PlanCard';
import { renderApp } from '../../test/render';
import { fakeApi } from '../../test/router';
import { isoDay } from '../../lib/format';
import { directionsUrl, planDay, shortTime } from '../../lib/plan';

const A = (over: Record<string, unknown>) => ({
  id: 1, trainerId: 2, trainerName: 'Asha', branchId: 7, branchCode: 'HYD', branchName: 'Banjara Hills',
  branchAddress: 'Road 1', branchLatitude: 17.4, branchLongitude: 78.45, date: isoDay(0), startTime: '10:00:00',
  topic: 'Hooks', notes: 'Room 3', status: 'TODAY', sessionId: null, ...over,
});

describe('PlanCard', () => {
  afterEach(() => vi.unstubAllGlobals());

  it('shows today’s branch, time, topic, note and a directions link, then what’s coming up', async () => {
    fakeApi({ 'GET /trainer/assignments': [200, [A({}), A({ id: 2, date: isoDay(1), branchName: 'Lakdikapul', startTime: null })]] });
    renderApp(<PlanCard />);
    expect(await screen.findByText('Go to Banjara Hills')).toBeInTheDocument();
    expect(screen.getByText('10:00')).toBeInTheDocument();
    expect(screen.getByText('Hooks')).toBeInTheDocument();
    expect(screen.getByText('Room 3')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Directions' })).toHaveAttribute('href',
      'https://www.google.com/maps/dir/?api=1&destination=17.4,78.45');
    const later = screen.getByRole('list', { name: 'Coming up' });
    expect(within(later).getByText('Tomorrow')).toBeInTheDocument();
    expect(within(later).getByText('Lakdikapul')).toBeInTheDocument();
  });

  it('marks a done assignment and says when nothing is scheduled today', async () => {
    fakeApi({ 'GET /trainer/assignments': [200, [A({ status: 'DONE', sessionId: 9 })]] });
    renderApp(<PlanCard />);
    expect(await screen.findByText('✓ Go to Banjara Hills')).toBeInTheDocument();
    vi.unstubAllGlobals();
  });

  it('shows "nothing today" when only future days are planned', async () => {
    fakeApi({ 'GET /trainer/assignments': [200, [A({ date: isoDay(3), status: 'UPCOMING' })]] });
    renderApp(<PlanCard />);
    expect(await screen.findByText('Nothing scheduled for today.')).toBeInTheDocument();
  });

  it('renders nothing at all when there is no plan', async () => {
    fakeApi({ 'GET /trainer/assignments': [200, []] });
    const { container } = renderApp(<PlanCard />);
    await new Promise((r) => setTimeout(r, 50));
    expect(container.querySelector('.plan')).toBeNull();
  });
});

describe('plan helpers', () => {
  it('formats times, days and directions', () => {
    expect(shortTime('09:05:00')).toBe('09:05');
    expect(shortTime(null)).toBe('');
    expect(planDay('2026-10-15', '2026-10-15', '2026-10-16')).toBe('Today');
    expect(planDay('2026-10-16', '2026-10-15', '2026-10-16')).toBe('Tomorrow');
    expect(planDay('2026-10-20', '2026-10-15', '2026-10-16')).toMatch(/20 Oct 2026/);
    expect(directionsUrl({ branchLatitude: -33.9, branchLongitude: 151.2 })).toBe(
      'https://www.google.com/maps/dir/?api=1&destination=-33.9,151.2');
  });
});
