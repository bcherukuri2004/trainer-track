import { afterEach, describe, expect, it, vi } from 'vitest';
import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { renderApp } from '../../test/render';
import { fakeApi, SESSION } from '../../test/router';
import type { Session } from '../../api/types';

// The real camera + face model can't run in tests: a stand-in hands back a fixed fingerprint.
vi.mock('../../components/FaceCapture', () => ({
  FaceCapture: ({ actionLabel, onFace }: { actionLabel: string; onFace: (d: number[]) => void }) => (
    <button type="button" onClick={() => onFace(Array(128).fill(0.05))}>{actionLabel}</button>
  ),
}));
import { FaceClock } from './FaceClock';
import { FaceSetup } from '../FaceSetup';

function noLocation() {
  Object.defineProperty(navigator, 'geolocation', { configurable: true, value: {
    getCurrentPosition: (_s: PositionCallback, f: PositionErrorCallback) =>
      f({ code: 1, PERMISSION_DENIED: 1, POSITION_UNAVAILABLE: 2, TIMEOUT: 3, message: '' } as GeolocationPositionError) } });
}
function atBranch() {
  Object.defineProperty(navigator, 'geolocation', { configurable: true, value: {
    getCurrentPosition: (s: PositionCallback) => s({ coords: { latitude: 17.4, longitude: 78.4, accuracy: 9 } } as GeolocationPosition) } });
}

describe('FaceClock', () => {
  afterEach(() => vi.unstubAllGlobals());

  it('clocks in with the face fingerprint and location', async () => {
    atBranch();
    const calls = fakeApi({ 'POST /trainer/face/clock': [200, { action: 'IN', session: SESSION }] });
    renderApp(<FaceClock active={null} />);
    await userEvent.click(screen.getByRole('button', { name: 'Clock in with face' }));
    await userEvent.click(screen.getByRole('button', { name: 'Clock in' }));
    expect(await screen.findByText('Clocked in at Hyderabad')).toBeInTheDocument();
    const body = calls.find((c) => c.method === 'POST')!.body as { descriptor: number[]; latitude: number };
    expect(body.descriptor).toHaveLength(128);
    expect(body.latitude).toBe(17.4);
  });

  it('offers clock-out when a session is running, even without location', async () => {
    noLocation();
    const calls = fakeApi({ 'POST /trainer/face/clock': [200, { action: 'OUT', session: { ...SESSION, status: 'COMPLETED' } }] });
    renderApp(<FaceClock active={SESSION as Session} />);
    await userEvent.click(screen.getByRole('button', { name: 'Clock out with face' }));
    await userEvent.click(screen.getByRole('button', { name: 'Clock out' }));
    expect(await screen.findByText('Clocked out')).toBeInTheDocument();
    expect((calls.find((c) => c.method === 'POST')!.body as Record<string, unknown>).latitude).toBeUndefined();
  });

  it('shows the server’s reason when the face does not match', async () => {
    atBranch();
    fakeApi({ 'POST /trainer/face/clock': [422, { code: 'FACE_MISMATCH', message: 'Face not recognised. Face the camera in good light and try again' }] });
    renderApp(<FaceClock active={null} />);
    await userEvent.click(screen.getByRole('button', { name: 'Clock in with face' }));
    await userEvent.click(screen.getByRole('button', { name: 'Clock in' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Face not recognised');
  });
});

describe('FaceSetup', () => {
  afterEach(() => vi.unstubAllGlobals());

  it('needs consent before setting up, then saves the fingerprint', async () => {
    const calls = fakeApi({ 'GET /trainer/face': [200, { enrolled: false, enrolledAt: null }],
      'POST /trainer/face': [200, { enrolled: true, enrolledAt: '2026-10-30T10:00:00Z' }] });
    renderApp(<FaceSetup />);
    const setup = await screen.findByRole('button', { name: 'Set up face clock-in' });
    expect(setup).toBeDisabled();
    await userEvent.click(screen.getByRole('checkbox'));
    await userEvent.click(setup);
    await userEvent.click(screen.getByRole('button', { name: 'Save my face' }));
    expect(await screen.findByText('Face clock-in is set up')).toBeInTheDocument();
    expect(calls.find((c) => c.method === 'POST')!.body).toMatchObject({ consent: true });
  });

  it('lets an enrolled trainer delete their face data', async () => {
    const calls = fakeApi({ 'GET /trainer/face': [200, { enrolled: true, enrolledAt: '2026-10-30T10:00:00Z' }],
      'DELETE /trainer/face': [204, null] });
    renderApp(<FaceSetup />);
    await userEvent.click(await screen.findByRole('button', { name: 'Delete my face data' }));
    expect(await screen.findByText('Face data deleted')).toBeInTheDocument();
    expect(calls.some((c) => c.method === 'DELETE')).toBe(true);
  });
});
