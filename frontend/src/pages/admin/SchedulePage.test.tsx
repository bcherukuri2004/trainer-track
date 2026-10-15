import { afterEach, describe, expect, it, vi } from 'vitest';
import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { SchedulePage } from './SchedulePage';
import { renderApp } from '../../test/render';
import { fakeApi, page } from '../../test/router';
import { isoDay } from '../../lib/format';

const T = { id: 2, fullName: 'Asha Rao', email: 'a@x.io', phone: null, active: true, lastLoginAt: null, createdAt: '' };
const B = { id: 7, code: 'HYD', name: 'Banjara Hills', address: null, latitude: 17.4, longitude: 78.4, radiusMeters: 150,
  active: true, qrPayload: '', qrGeneratedAt: '', createdAt: '' };
const A = (over: Record<string, unknown>) => ({
  id: 1, trainerId: 2, trainerName: 'Asha Rao', branchId: 7, branchCode: 'HYD', branchName: 'Banjara Hills', branchAddress: null,
  branchLatitude: 17.4, branchLongitude: 78.4, date: isoDay(0), startTime: '10:00:00', topic: 'Hooks', notes: null,
  status: 'TODAY', sessionId: null, ...over,
});

describe('SchedulePage', () => {
  afterEach(() => vi.unstubAllGlobals());

  it('lists the plan with statuses; done rows cannot be edited or cancelled', async () => {
    fakeApi({ 'GET /admin/assignments': [200, page([A({}), A({ id: 2, status: 'DONE', sessionId: 4 })])],
      'GET /admin/trainers/options': [200, [T]], 'GET /admin/branches/options': [200, [B]] });
    renderApp(<SchedulePage />);
    const rows = await screen.findAllByRole('row');
    expect(within(rows[1]).getByText('Today', { selector: '.pill' })).toBeInTheDocument();
    expect(within(rows[1]).getByRole('button', { name: 'Edit' })).toBeInTheDocument();
    expect(within(rows[2]).getByText('Done')).toBeInTheDocument();
    expect(within(rows[2]).queryByRole('button')).toBeNull();
  });

  it('defaults to the next two weeks and sends what the admin picked', async () => {
    const calls = fakeApi({
      'GET /admin/assignments': [200, page([])], 'GET /admin/trainers/options': [200, [T]], 'GET /admin/branches/options': [200, [B]],
      'POST /admin/assignments': [201, A({})],
    });
    renderApp(<SchedulePage />);
    expect(await screen.findByText(/Nothing scheduled in these dates/)).toBeInTheDocument();
    const list = calls.find((c) => c.url.startsWith('/api/admin/assignments'))!;
    expect(list.url).toContain(`from=${isoDay(0)}`);
    expect(list.url).toContain(`to=${isoDay(13)}`);
    await userEvent.click(screen.getByRole('button', { name: 'Schedule a trainer' }));
    const d = screen.getByRole('dialog');
    await userEvent.selectOptions(await within(d).findByLabelText('Trainer'), '2');
    await userEvent.selectOptions(within(d).getByLabelText('Branch'), '7');
    await userEvent.type(within(d).getByLabelText(/Start time/), '10:00');
    await userEvent.type(within(d).getByLabelText(/Topic/), 'Hooks');
    await userEvent.click(within(d).getByRole('button', { name: 'Schedule' }));
    expect(await screen.findByText('Asha Rao scheduled at Banjara Hills')).toBeInTheDocument();
    expect(calls.find((c) => c.method === 'POST')?.body).toEqual({
      trainerId: 2, branchId: 7, date: isoDay(0), startTime: '10:00', topic: 'Hooks', notes: '' });
  });

  it('shows server problems in the form', async () => {
    fakeApi({
      'GET /admin/assignments': [200, page([])], 'GET /admin/trainers/options': [200, [T]], 'GET /admin/branches/options': [200, [B]],
      'POST /admin/assignments': (body) => (body as { trainerId: number | null }).trainerId === null
        ? [400, { code: 'VALIDATION_FAILED', message: 'x', fieldErrors: { trainerId: 'Trainer is required' } }]
        : [400, { code: 'DATE_IN_PAST', message: 'Pick today or a future date' }],
    });
    renderApp(<SchedulePage />);
    await userEvent.click(await screen.findByRole('button', { name: 'Schedule a trainer' }));
    const d = screen.getByRole('dialog');
    await userEvent.click(within(d).getByRole('button', { name: 'Schedule' }));
    expect(await within(d).findByText('Trainer is required')).toBeInTheDocument();
    await userEvent.selectOptions(within(d).getByLabelText('Trainer'), '2');
    await userEvent.click(within(d).getByRole('button', { name: 'Schedule' }));
    expect(await within(d).findByRole('alert')).toHaveTextContent('Pick today or a future date');
  });

  it('asks before cancelling', async () => {
    const calls = fakeApi({ 'GET /admin/assignments': [200, page([A({})])], 'DELETE /admin/assignments/1': [204, null],
      'GET /admin/trainers/options': [200, [T]], 'GET /admin/branches/options': [200, [B]] });
    renderApp(<SchedulePage />);
    await userEvent.click(await screen.findByRole('button', { name: 'Cancel' }));
    expect(screen.getByText(/will no longer see Banjara Hills on today/)).toBeInTheDocument();
    expect(calls.some((c) => c.method === 'DELETE')).toBe(false);
    await userEvent.click(screen.getByRole('button', { name: 'Cancel assignment' }));
    expect(await screen.findByText('Assignment cancelled')).toBeInTheDocument();
  });
});
