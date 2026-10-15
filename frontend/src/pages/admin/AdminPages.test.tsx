import { afterEach, describe, expect, it, vi } from 'vitest';
import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Route, Routes } from 'react-router-dom';
import { ReportsPage } from './ReportsPage';
import { TrainersPage } from './TrainersPage';
import { SessionsPage } from './SessionsPage';
import { AdminsPage } from './AdminsPage';
import { BranchesPage } from './BranchesPage';
import { DashboardPage } from './DashboardPage';
import { renderApp } from '../../test/render';
import { fakeApi, page, SESSION } from '../../test/router';

const TRAINER = { id: 2, fullName: 'Asha Rao', email: 'asha@x.io', phone: null, active: true, lastLoginAt: null, createdAt: '2026-01-01T00:00:00Z' };

describe('admin pages', () => {
  afterEach(() => { vi.unstubAllGlobals(); localStorage.clear(); });

  it('reports: previews data, validates dates, shows empty state', async () => {
    fakeApi({ 'GET /admin/reports/': (_b, url) => url.includes('sessions')
      ? [200, { title: 'Session Report', from: 'a', to: 'b', headers: ['Trainer', 'Minutes'], rows: [['Asha', 12.5]] }]
      : [200, { title: 'Daily Session Summary', from: 'a', to: 'b', headers: ['Date'], rows: [] }] });
    renderApp(<ReportsPage />);
    expect(await screen.findByText('No data in this date range.')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('radio', { name: /Sessions/ }));
    expect(await screen.findByRole('cell', { name: '12.5' })).toBeInTheDocument();
    await userEvent.clear(screen.getByLabelText('From'));
    await userEvent.type(screen.getByLabelText('From'), '2099-01-01');
    expect(screen.getByText(/start date on or before the end date/)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Download Excel' })).toBeDisabled();
  });

  it('trainers: lists, shows field errors from the server, and confirms deactivation', async () => {
    const calls = fakeApi({
      'GET /admin/trainers': [200, page([TRAINER])],
      'POST /admin/trainers': [400, { code: 'VALIDATION_FAILED', message: 'x', fieldErrors: { email: 'Email is invalid' } }],
      'PATCH /admin/trainers/2/status': [200, { ...TRAINER, active: false }],
    });
    renderApp(<TrainersPage />);
    expect(await screen.findByRole('button', { name: 'Asha Rao' })).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Add trainer' }));
    const d = screen.getByRole('dialog');
    await userEvent.type(within(d).getByLabelText('Full name'), 'X');
    await userEvent.type(within(d).getByLabelText('Email'), 'bad');
    await userEvent.click(within(d).getByRole('button', { name: 'Add trainer' }));
    expect(await within(d).findByText('Email is invalid')).toBeInTheDocument();
    await userEvent.click(within(d).getByRole('button', { name: 'Cancel' }));
    await userEvent.click(screen.getByRole('button', { name: 'Deactivate' }));
    expect(screen.getByText(/will be signed out/)).toBeInTheDocument();
    await userEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Deactivate' }));
    expect(await screen.findByText('Trainer deactivated')).toBeInTheDocument();
    expect(calls.find((c) => c.method === 'PATCH')?.body).toEqual({ active: false });
  });

  it('sessions: filters live in the URL and admins can inspect a running clock record', async () => {
    const calls = fakeApi({
      'GET /admin/sessions': [200, page([SESSION])],
      'GET /admin/trainers/options': [200, [TRAINER]],
      'GET /admin/branches/options': [200, []],
    });
    renderApp(<Routes><Route path="/admin/sessions" element={<SessionsPage />} /></Routes>, '/admin/sessions?status=ACTIVE');
    expect(await screen.findByText('Asha Rao')).toBeInTheDocument();
    expect(calls.some((c) => c.url.includes('status=ACTIVE'))).toBe(true);
    await userEvent.click(screen.getByRole('button', { name: 'Details' }));
    expect(within(screen.getByRole('dialog')).getByText(/23 m from branch/)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Close' })).not.toBeInTheDocument();
    await userEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Close dialog' }));
    expect(calls.some((c) => c.method === 'POST')).toBe(false);
  });

  it('sessions: admins can flag a completed clock record without editing its data', async () => {
    const calls = fakeApi({
      'GET /admin/sessions': [200, page([{ ...SESSION, status: 'COMPLETED', endedAt: '2026-01-01T10:00:00Z', durationSeconds: 3600 }])],
      'GET /admin/trainers/options': [200, [TRAINER]],
      'GET /admin/branches/options': [200, []],
      'POST /admin/sessions/9/review': (_body) => [200, {
        ...SESSION, status: 'COMPLETED', endedAt: '2026-01-01T10:00:00Z', durationSeconds: 3600,
        flagged: true, reviewStatus: 'FLAGGED', reviewNote: 'Confirm the location',
      }],
    });
    renderApp(<Routes><Route path="/admin/sessions" element={<SessionsPage />} /></Routes>, '/admin/sessions');
    await userEvent.click(await screen.findByRole('button', { name: 'Details' }));
    const dialog = screen.getByRole('dialog');
    await userEvent.type(within(dialog).getByLabelText('Follow-up reason (required to flag)'), 'Confirm the location');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Flag for follow-up' }));
    expect(await screen.findByText('Clock record flagged for follow-up')).toBeInTheDocument();
    expect(within(dialog).getByRole('region', { name: 'Administrator review' }))
      .toHaveTextContent('Confirm the location');
    expect(calls.find((c) => c.url.includes('/review'))?.body).toEqual({
      status: 'FLAGGED', reason: 'Confirm the location',
    });
    expect(within(dialog).getByText(/Original clock times and GPS readings are read-only/)).toBeInTheDocument();
  });

  it('administrators: hides self-deactivation and surfaces the last-admin rule', async () => {
    localStorage.setItem('tt.token', 't');
    fakeApi({
      'GET /auth/me': [200, { id: 1, fullName: 'Me', email: 'me@x.io', role: 'ADMIN' }],
      'GET /admin/admins': [200, [{ ...TRAINER, id: 1, fullName: 'Me' }, { ...TRAINER, id: 5, fullName: 'Other' }]],
      'PATCH /admin/admins/5/status': [409, { code: 'LAST_ADMIN', message: 'At least one administrator must stay active' }],
    });
    renderApp(<AdminsPage />);
    expect(await screen.findByText('(you)')).toBeInTheDocument();
    expect(screen.getAllByRole('button', { name: 'Deactivate' })).toHaveLength(1);
    await userEvent.click(screen.getByRole('button', { name: 'Deactivate' }));
    await userEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Deactivate' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('At least one administrator must stay active');
  });

  it('branches: QR sheet asks before issuing a new code', async () => {
    const BR = { id: 7, code: 'HYD', name: 'Hyderabad', address: null, latitude: 17.4, longitude: 78.4, radiusMeters: 150,
      active: true, qrPayload: 'TRAINERTRACK|v1|HYD|abcdefghijklmnopqrstuvwxyz', qrGeneratedAt: '2026-01-01T00:00:00Z', createdAt: '2026-01-01T00:00:00Z' };
    const calls = fakeApi({ 'GET /admin/branches': [200, page([BR])], 'POST /admin/branches/7/qr/regenerate': [200, { ...BR, qrPayload: 'TRAINERTRACK|v1|HYD|zzzzzzzzzzzzzzzzzzzzzzzzzz' }] });
    renderApp(<BranchesPage />);
    await userEvent.click(await screen.findByRole('button', { name: 'QR code' }));
    await userEvent.click(screen.getByRole('button', { name: 'Issue new code' }));
    expect(screen.getByText(/will stop working immediately/)).toBeInTheDocument();
    expect(calls.some((c) => c.method === 'POST')).toBe(false);
    await userEvent.click(screen.getAllByRole('button', { name: 'Issue new code' })[0]);
    expect(await screen.findByText('New QR code issued')).toBeInTheDocument();
  });

  it('dashboard: live board lists who is in session', async () => {
    fakeApi({ 'GET /admin/dashboard': [200, {
      trainers: { total: 3, active: 2 }, branches: { total: 2, active: 2 }, totalCompletedSessions: 5,
      today: { sessionsStarted: 1, sessionsCompleted: 0, flaggedSessions: 1, completedSeconds: 0, verificationsPassed: 2, verificationsFailed: 3 },
      activeSessions: [SESSION], recentSessions: [], recentVerifications: [] }] });
    renderApp(<DashboardPage />);
    const board = await screen.findByRole('region', { name: /In session now/ });
    expect(within(board).getByText('Asha Rao')).toBeInTheDocument();
    expect(screen.getByText('failed checks today')).toBeInTheDocument();
  });
});
