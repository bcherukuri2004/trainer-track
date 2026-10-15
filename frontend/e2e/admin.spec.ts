import { expect, test } from '@playwright/test';
import { ADMIN, API, seed, signIn } from './helpers';

test.describe('admin', () => {
  test('sees a live clock record, reviews it after clock-out, and exports reports', async ({ page, request }) => {
    const s = await seed(request);
    // Trainer starts a session through the API.
    const login = await request.post(`${API}/auth/login`, { data: { email: s.email, password: s.password } });
    const trainerToken = (await login.json()).token;
    const start = await request.post(`${API}/trainer/sessions/start`, {
      headers: { Authorization: `Bearer ${trainerToken}` },
      data: { ...s.point, accuracy: 10 },
    });
    expect(start.status()).toBe(201);
    const started = await start.json();

    await signIn(page, ADMIN.email, ADMIN.password);
    await expect(page.getByRole('heading', { name: 'Dashboard' })).toBeVisible();
    const board = page.getByRole('region', { name: /In session now/ });
    await expect(board.getByText(s.trainerName)).toBeVisible();

    await page.getByRole('link', { name: 'Manage active sessions' }).click();
    await expect(page).toHaveURL(/status=ACTIVE/);
    const row = page.getByRole('row', { name: new RegExp(`${s.trainerName}.*${s.branch.name}`) }).first();
    await expect(row).toBeVisible();
    const ended = await request.post(`${API}/trainer/sessions/${started.id}/end`, {
      headers: { Authorization: 'Bearer ' + trainerToken },
      data: { ...s.point, accuracy: 10 },
    });
    expect(ended.status()).toBe(200);
    await page.getByLabel('Status').selectOption('COMPLETED');
    const completedRow = page.getByRole('row', { name: new RegExp(`${s.trainerName}.*${s.branch.name}`) }).first();
    await completedRow.getByRole('button', { name: 'Details' }).click();
    await page.getByRole('button', { name: 'Mark reviewed' }).click();
    await expect(page.getByText('Clock record marked reviewed')).toBeVisible();
    await page.getByRole('button', { name: 'Close dialog' }).click();

    await page.getByRole('link', { name: 'Reports' }).click();
    await page.getByRole('radio', { name: /Sessions/ }).click();
    await expect(page.getByRole('heading', { name: 'Session Report' })).toBeVisible();
    const [xlsx] = await Promise.all([page.waitForEvent('download'), page.getByRole('button', { name: 'Download Excel' }).click()]);
    expect(xlsx.suggestedFilename()).toMatch(/^trainertrack-sessions-.*\.xlsx$/);
    const [csv] = await Promise.all([page.waitForEvent('download'), page.getByRole('button', { name: 'Download CSV' }).click()]);
    expect(csv.suggestedFilename()).toMatch(/\.csv$/);
    // The on-screen preview shows only the first 50 rows; the export holds them all.
    const fs = await import('node:fs/promises');
    expect(await fs.readFile(await csv.path(), 'utf8')).toContain(s.trainerName);
  });

  test('adds a trainer, validates input, and deactivates them', async ({ page }) => {
    await signIn(page, ADMIN.email, ADMIN.password);
    await page.getByRole('link', { name: 'Trainers' }).click();
    await page.getByRole('button', { name: 'Add trainer' }).click();
    const dialog = page.getByRole('dialog');
    await dialog.getByLabel('Full name').fill('Validation Check');
    await dialog.getByLabel('Email').fill('not-an-email');
    await dialog.getByLabel('Temporary password').fill('Passw0rd1');
    await dialog.getByRole('button', { name: 'Add trainer' }).click();
    await expect(dialog.getByText('Email is invalid')).toBeVisible();

    const email = `ui-${Date.now().toString(36)}@trainertrack.local`;
    await dialog.getByLabel('Email').fill(email);
    await dialog.getByRole('button', { name: 'Add trainer' }).click();
    await expect(page.getByText('Trainer added')).toBeVisible();

    await page.getByLabel('Search').fill(email);
    const row = page.getByRole('row', { name: new RegExp(email) });
    await row.getByRole('button', { name: 'Deactivate' }).click();
    await page.getByRole('dialog').getByRole('button', { name: 'Deactivate' }).click();
    await expect(row.getByText('Deactivated')).toBeVisible();
  });

  test('branch form rejects bad coordinates and shows a printable QR', async ({ page }) => {
    await signIn(page, ADMIN.email, ADMIN.password);
    await page.getByRole('link', { name: 'Branches' }).click();
    await page.getByRole('button', { name: 'Add branch' }).click();
    const d = page.getByRole('dialog');
    const code = `UI${Date.now().toString(36)}`.slice(0, 20).toUpperCase();
    await d.getByLabel('Branch code').fill(code);
    await d.getByLabel('Name').fill(`UI Branch ${code}`);
    await d.getByLabel('Latitude').fill('123');
    await d.getByLabel('Longitude').fill('78.4');
    await d.getByLabel('Allowed radius (m)').fill('5');
    await d.getByRole('button', { name: 'Add branch' }).click();
    await expect(d.getByText('Latitude must be between -90 and 90')).toBeVisible();
    await expect(d.getByText(/Radius must be at least 10/)).toBeVisible();
    await d.getByLabel('Latitude').fill('17.4');
    await d.getByLabel('Allowed radius (m)').fill('120');
    await d.getByRole('button', { name: 'Add branch' }).click();
    await expect(page.getByText('Branch added')).toBeVisible();

    await page.getByLabel('Search').fill(code);
    await page.getByRole('row', { name: new RegExp(code) }).getByRole('button', { name: 'QR code' }).click();
    await expect(page.getByRole('img', { name: new RegExp(`QR code for UI Branch ${code}`) })).toBeVisible();
    // The typed code is not on the printable sheet; it sits in a collapsed section on screen only.
    await expect(page.getByText(new RegExp(`TRAINERTRACK\\|v1\\|${code}\\|`))).toBeHidden();
    await page.getByText('Typed code for trainers whose camera doesn’t work').click();
    await expect(page.getByText(new RegExp(`TRAINERTRACK\\|v1\\|${code}\\|`))).toBeVisible();
  });
});
