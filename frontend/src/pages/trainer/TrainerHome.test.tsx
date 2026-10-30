import { afterEach, describe, expect, it, vi } from 'vitest';
import { screen } from '@testing-library/react';
import { renderApp } from '../../test/render';
import { fakeApi, SESSION } from '../../test/router';
import { TrainerHome } from './TrainerHome';

const DASH = { activeSession: null, sessionsToday: 0, completedSecondsThisWeek: 0, sessionsThisMonth: 0, recentSessions: [] };
const face = (enrolled: boolean, required: boolean) => [200, { enrolled, enrolledAt: null, required }] as [number, unknown];

describe('TrainerHome clock-in', () => {
  afterEach(() => vi.unstubAllGlobals());

  it('sends trainers without a face to set it up instead of clocking in', async () => {
    fakeApi({ 'GET /trainer/dashboard': [200, DASH], 'GET /trainer/face': face(false, true), 'GET /trainer/assignments': [200, []] });
    renderApp(<TrainerHome />);
    expect(await screen.findByRole('heading', { name: 'Scan your face first' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Set up face clock-in' })).toHaveAttribute('href', '/account');
    expect(screen.queryByRole('button', { name: /clock in/i })).not.toBeInTheDocument();
  });

  it('shows the face clock-in once the face is set up', async () => {
    fakeApi({ 'GET /trainer/dashboard': [200, DASH], 'GET /trainer/face': face(true, true), 'GET /trainer/assignments': [200, []] });
    renderApp(<TrainerHome />);
    expect(await screen.findByRole('button', { name: 'Clock in with face' })).toBeInTheDocument();
    expect(screen.queryByText('Scan your face first')).not.toBeInTheDocument();
  });

  it('keeps the plain clock-in when the face check is switched off', async () => {
    fakeApi({ 'GET /trainer/dashboard': [200, DASH], 'GET /trainer/face': face(false, false), 'GET /trainer/assignments': [200, []] });
    renderApp(<TrainerHome />);
    expect(await screen.findByRole('heading', { name: 'Clock in' })).toBeInTheDocument();
  });

  it('a trainer already clocked in (from before) can still clock out', async () => {
    fakeApi({ 'GET /trainer/dashboard': [200, { ...DASH, activeSession: SESSION }], 'GET /trainer/face': face(false, true),
      'GET /trainer/assignments': [200, []] });
    renderApp(<TrainerHome />);
    expect(await screen.findByRole('button', { name: /clock out/i })).toBeInTheDocument();
  });
});
