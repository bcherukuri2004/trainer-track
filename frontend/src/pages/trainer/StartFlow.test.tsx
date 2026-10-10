import { afterEach, describe, expect, it, vi } from 'vitest';
import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { StartFlow } from './StartFlow';
import { mockFetch, renderApp } from '../../test/render';

const BRANCHES = [{ id: 7, code: 'HYD', name: 'Hyderabad', address: 'Road 1', latitude: 17.4, longitude: 78.4, radiusMeters: 150 }];

function geolocation(impl: (ok: PositionCallback, fail: PositionErrorCallback) => void) {
  Object.defineProperty(navigator, 'geolocation', {
    configurable: true,
    value: { getCurrentPosition: (ok: PositionCallback, fail: PositionErrorCallback) => impl(ok, fail) },
  });
}
const fix = (ok: PositionCallback) => ok({ coords: { latitude: 17.4, longitude: 78.4, accuracy: 12 } } as GeolocationPosition);

describe('StartFlow', () => {
  afterEach(() => { vi.unstubAllGlobals(); localStorage.clear(); });

  it('explains when there are no branches', async () => {
    vi.stubGlobal('fetch', mockFetch((url) => url.includes('/auth/me') ? [401, {}] : [200, []]));
    renderApp(<StartFlow />);
    expect(await screen.findByText(/No branches are open/)).toBeInTheDocument();
  });

  it('gates steps: QR is only offered after location passes', async () => {
    vi.stubGlobal('fetch', mockFetch((url) => {
      if (url.includes('/trainer/branches')) return [200, BRANCHES];
      if (url.includes('/verify/gps')) return [200, { success: true, distanceMeters: 23, radiusMeters: 150, accuracyMeters: 12, failureReason: null, message: 'Location verified' }];
      return [401, {}];
    }));
    geolocation(fix);
    renderApp(<StartFlow />);
    await userEvent.selectOptions(await screen.findByLabelText('Branch'), '7');
    expect(screen.queryByRole('button', { name: 'Open camera' })).not.toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Check my location' }));
    expect(await screen.findByText(/23 m from the branch \(allowed: 150 m\)/)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Open camera' })).toBeInTheDocument();
  });

  it('shows distance and allows retry when out of range', async () => {
    vi.stubGlobal('fetch', mockFetch((url) => {
      if (url.includes('/trainer/branches')) return [200, BRANCHES];
      if (url.includes('/verify/gps')) return [200, { success: false, distanceMeters: 1800, radiusMeters: 150, accuracyMeters: 12, failureReason: 'OUT_OF_RANGE', message: 'You are outside the allowed area for this branch' }];
      return [401, {}];
    }));
    geolocation(fix);
    renderApp(<StartFlow />);
    await userEvent.selectOptions(await screen.findByLabelText('Branch'), '7');
    await userEvent.click(screen.getByRole('button', { name: 'Check my location' }));
    expect(await screen.findByText(/You are 1.8 km away; the limit is 150 m/)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Try again' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Open camera' })).not.toBeInTheDocument();
  });

  it('tells the trainer how to fix a blocked location permission', async () => {
    vi.stubGlobal('fetch', mockFetch((url) => url.includes('/trainer/branches') ? [200, BRANCHES] : [401, {}]));
    geolocation((_ok, fail) => fail({ code: 1, PERMISSION_DENIED: 1, POSITION_UNAVAILABLE: 2, TIMEOUT: 3, message: '' } as GeolocationPositionError));
    renderApp(<StartFlow />);
    await userEvent.selectOptions(await screen.findByLabelText('Branch'), '7');
    await userEvent.click(screen.getByRole('button', { name: 'Check my location' }));
    expect(await screen.findByRole('alert')).toHaveTextContent(/Allow location for this site/);
  });

  it('resets later steps when the branch changes', async () => {
    vi.stubGlobal('fetch', mockFetch((url) => {
      if (url.includes('/trainer/branches')) return [200, [...BRANCHES, { ...BRANCHES[0], id: 8, name: 'Other' }]];
      if (url.includes('/verify/gps')) return [200, { success: true, distanceMeters: 5, radiusMeters: 150, accuracyMeters: 5, failureReason: null, message: 'ok' }];
      return [401, {}];
    }));
    geolocation(fix);
    renderApp(<StartFlow />);
    const select = await screen.findByLabelText('Branch');
    await userEvent.selectOptions(select, '7');
    await userEvent.click(screen.getByRole('button', { name: 'Check my location' }));
    await screen.findByRole('button', { name: 'Open camera' });
    await userEvent.selectOptions(select, '8');
    expect(screen.queryByRole('button', { name: 'Open camera' })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Check my location' })).toBeInTheDocument();
  });
});
