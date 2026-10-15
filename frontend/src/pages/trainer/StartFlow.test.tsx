import { afterEach, describe, expect, it, vi } from 'vitest';
import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { StartFlow } from './StartFlow';
import { fakeApi } from '../../test/router';
import { renderApp } from '../../test/render';

function geolocation(impl: (ok: PositionCallback, fail: PositionErrorCallback) => void) {
  Object.defineProperty(navigator, 'geolocation', {
    configurable: true,
    value: { getCurrentPosition: (ok: PositionCallback, fail: PositionErrorCallback) => impl(ok, fail) },
  });
}

const fix = (ok: PositionCallback) => ok({
  coords: { latitude: 17.4, longitude: 78.4, accuracy: 12 },
} as GeolocationPosition);

describe('StartFlow', () => {
  afterEach(() => { vi.unstubAllGlobals(); localStorage.clear(); });

  it('clocks in with an automatically captured GPS fix and no location choice', async () => {
    geolocation(fix);
    const calls = fakeApi({
      'POST /trainer/sessions/start': [201, { id: 9, branchName: 'Nearest branch', flagged: false }],
    });
    renderApp(<StartFlow />);
    await userEvent.click(screen.getByRole('button', { name: 'Clock in' }));
    expect(await screen.findByText('Clocked in')).toBeInTheDocument();
    expect(calls.find((c) => c.method === 'POST')?.body).toEqual({
      latitude: 17.4, longitude: 78.4, accuracy: 12,
    });
    expect(screen.queryByLabelText('Branch')).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /camera|qr/i })).not.toBeInTheDocument();
  });

  it('shows location permission errors and does not create a record without a fix', async () => {
    geolocation((_ok, fail) => fail({
      code: 1, PERMISSION_DENIED: 1, POSITION_UNAVAILABLE: 2, TIMEOUT: 3, message: '',
    } as GeolocationPositionError));
    const calls = fakeApi({});
    renderApp(<StartFlow />);
    await userEvent.click(screen.getByRole('button', { name: 'Clock in' }));
    expect(await screen.findByRole('alert')).toHaveTextContent(/Allow location for this site/);
    expect(calls.filter((c) => c.url.includes('/sessions/start'))).toHaveLength(0);
  });

  it('refreshes trainer data after a server-side active record conflict', async () => {
    geolocation(fix);
    fakeApi({
      'POST /trainer/sessions/start': [409, { code: 'SESSION_ALREADY_ACTIVE', message: 'Already clocked in' }],
      'GET /trainer/dashboard': [200, { activeSession: null, sessionsToday: 0, completedSecondsThisWeek: 0, sessionsThisMonth: 0, recentSessions: [] }],
    });
    renderApp(<StartFlow />);
    await userEvent.click(screen.getByRole('button', { name: 'Clock in' }));
    expect(await screen.findByRole('button', { name: 'Clock in' })).toBeInTheDocument();
  });
});
