import { afterEach, describe, expect, it, vi } from 'vitest';
import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { ImportDialog } from './ImportDialog';
import { renderApp } from '../test/render';
import { fakeApi } from '../test/router';

const file = (text: string, name = 'f.csv') => new File([text], name, { type: 'text/csv' });
const row = (line: number, errors: string[] = [], pw: string | null = null) =>
  ({ line, values: ['A', `a${line}@x.io`, ''], errors, generatedPassword: pw });

describe('ImportDialog', () => {
  afterEach(() => vi.unstubAllGlobals());

  it('previews, blocks import while rows are invalid, and lists problems', async () => {
    fakeApi({ 'POST /admin/import/trainers': [200, { dryRun: true, imported: false, total: 2, valid: 1, invalid: 1,
      columns: ['full_name', 'email', 'password'], rows: [row(2), row(3, ['email: Email is invalid'])] }] });
    renderApp(<ImportDialog kind="trainers" onClose={() => {}} />);
    await userEvent.upload(screen.getByLabelText('CSV file'), file('x'));
    expect(await screen.findByText(/1 of 2 rows need fixing/)).toBeInTheDocument();
    expect(screen.getByText('email: Email is invalid')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Import 2 trainers' })).toBeDisabled();
  });

  it('imports a clean file and offers generated passwords once', async () => {
    const calls = fakeApi({ 'POST /admin/import/trainers': (body) => (body as { dryRun: boolean }).dryRun
      ? [200, { dryRun: true, imported: false, total: 1, valid: 1, invalid: 0, columns: ['full_name', 'email', 'password'], rows: [row(2)] }]
      : [200, { dryRun: false, imported: true, total: 1, valid: 1, invalid: 0, columns: ['full_name', 'email', 'password'], rows: [row(2, [], 'abcDEF2345gh')] }] });
    const create = vi.fn(() => 'blob:x');
    vi.stubGlobal('URL', { ...URL, createObjectURL: create, revokeObjectURL: vi.fn() });
    renderApp(<ImportDialog kind="trainers" onClose={() => {}} />);
    await userEvent.upload(screen.getByLabelText('CSV file'), file('full_name,email\nA,a2@x.io'));
    await userEvent.click(await screen.findByRole('button', { name: 'Import 1 trainers' }));
    expect(await screen.findByText('Imported 1 trainers.')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Download passwords' }));
    expect(create).toHaveBeenCalledOnce();
    expect(calls.filter((c) => c.method === 'POST').map((c) => (c.body as { dryRun: boolean }).dryRun)).toEqual([true, false]);
  });

  it('refuses files over 1 MB before sending anything', async () => {
    const calls = fakeApi({});
    renderApp(<ImportDialog kind="branches" onClose={() => {}} />);
    await userEvent.upload(screen.getByLabelText('CSV file'), file('x'.repeat(1_000_001)));
    expect(await screen.findByText(/larger than 1 MB/)).toBeInTheDocument();
    expect(calls).toHaveLength(0);
  });

  it('shows header errors from the server', async () => {
    fakeApi({ 'POST /admin/import/branches': [400, { code: 'CSV_BAD_HEADER', message: "Unknown column 'foo'" }] });
    renderApp(<ImportDialog kind="branches" onClose={() => {}} />);
    await userEvent.upload(screen.getByLabelText('CSV file'), file('foo\n1'));
    expect(await screen.findByRole('alert')).toHaveTextContent("Unknown column 'foo'");
  });

  it('offers a template download', async () => {
    fakeApi({});
    const create = vi.fn(() => 'blob:x');
    vi.stubGlobal('URL', { ...URL, createObjectURL: create, revokeObjectURL: vi.fn() });
    renderApp(<ImportDialog kind="branches" onClose={() => {}} />);
    await userEvent.click(screen.getByRole('button', { name: 'Download template' }));
    expect(create).toHaveBeenCalledOnce();
  });
});
