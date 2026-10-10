import { afterEach, describe, expect, it, vi } from 'vitest';
import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { ActivePass } from './ActivePass';
import type { Session } from '../../api/types';
import { renderApp } from '../../test/render';
import { fakeApi, SESSION } from '../../test/router';

function geo(ok: boolean) {
  Object.defineProperty(navigator, 'geolocation', {
    configurable: true,
    value: {
      getCurrentPosition: (s: PositionCallback, f: PositionErrorCallback) => ok
        ? s({ coords: { latitude: 17.4, longitude: 78.4, accuracy: 8 } } as GeolocationPosition)
        : f({ code: 1, PERMISSION_DENIED: 1, POSITION_UNAVAILABLE: 2, TIMEOUT: 3, message: '' } as GeolocationPositionError),
    },
  });
}

describe('ActivePass', () => {
  afterEach(() => vi.unstubAllGlobals());

  it('shows the branch, topic, running clock and verification stamps', () => {
    fakeApi({});
    renderApp(<ActivePass session={SESSION as Session} />);
    expect(screen.getByRole('heading', { name: 'Hyderabad' })).toBeInTheDocument();
    expect(screen.getByText('Hooks')).toBeInTheDocument();
    expect(screen.getByText(/^01:00:0\d$/)).toBeInTheDocument();
    expect(screen.getByText('23 m from branch')).toBeInTheDocument();
  });

  it('ends with a final location and reports success', async () => {
    geo(true);
    const calls = fakeApi({
      'POST /trainer/sessions/9/end': [200, {
        session: { ...SESSION, status: 'COMPLETED', durationSeconds: 3600, endedAt: new Date().toISOString() },
        finalCheck: { success: true, distanceMeters: 12, radiusMeters: 150, accuracyMeters: 8, failureReason: null, message: 'ok' },
      }],
    });
    renderApp(<ActivePass session={SESSION as Session} />);
    await userEvent.click(screen.getByRole('button', { name: 'End session' }));
    await userEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'End session' }));
    expect(await screen.findByText(/Final location confirmed, 12 m from the branch/)).toBeInTheDocument();
    expect(calls.find((c) => c.method === 'POST')?.body).toEqual({ latitude: 17.4, longitude: 78.4, accuracy: 8 });
  });

  it('still ends when location is blocked, and explains the flag', async () => {
    geo(false);
    const calls = fakeApi({
      'POST /trainer/sessions/9/end': [200, {
        session: { ...SESSION, status: 'COMPLETED', durationSeconds: 60, flagged: true },
        finalCheck: { success: false, distanceMeters: -1, radiusMeters: 150, accuracyMeters: null, failureReason: 'LOCATION_UNAVAILABLE', message: 'x' },
      }],
    });
    renderApp(<ActivePass session={SESSION as Session} />);
    await userEvent.click(screen.getByRole('button', { name: 'End session' }));
    await userEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'End session' }));
    expect(await screen.findByText(/marked for admin review/)).toBeInTheDocument();
    expect(screen.getByText(/Allow location for this site/)).toBeInTheDocument();
    expect(calls.find((c) => c.method === 'POST')?.body).toEqual({});
  });

  it('treats "already ended" as done instead of an error', async () => {
    geo(true);
    fakeApi({ 'POST /trainer/sessions/9/end': [409, { code: 'SESSION_NOT_ACTIVE', message: 'This session has already ended' }] });
    renderApp(<ActivePass session={SESSION as Session} />);
    await userEvent.click(screen.getByRole('button', { name: 'End session' }));
    await userEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'End session' }));
    expect(await screen.findByText('This session has already ended')).toBeInTheDocument();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('"Keep going" closes the dialog without ending', async () => {
    const calls = fakeApi({});
    renderApp(<ActivePass session={SESSION as Session} />);
    await userEvent.click(screen.getByRole('button', { name: 'End session' }));
    await userEvent.click(screen.getByRole('button', { name: 'Keep going' }));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(calls).toHaveLength(0);
  });
});
