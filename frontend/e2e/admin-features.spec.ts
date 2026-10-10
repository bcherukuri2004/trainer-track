import { expect, test } from '@playwright/test';
import { ADMIN, seed, signIn } from './helpers';

test.describe('admin: newer features', () => {
  test('adds an administrator who can sign in, and the change is in the history', async ({ page, browser }) => {
    await signIn(page, ADMIN.email, ADMIN.password);
    await page.getByRole('link', { name: 'Administrators' }).click();
    await expect(page.getByText('(you)')).toBeVisible();
    // Your own row has no deactivate button.
    await expect(page.getByRole('row', { name: /\(you\)/ }).getByRole('button', { name: 'Deactivate' })).toHaveCount(0);

    const email = `e2e-admin-${Date.now().toString(36)}@trainertrack.local`;
    await page.getByRole('button', { name: 'Add administrator' }).click();
    const d = page.getByRole('dialog');
    await d.getByLabel('Full name').fill('E2E Second Admin');
    await d.getByLabel('Email').fill(email);
    await d.getByLabel('Temporary password').fill('Second123');
    await d.getByRole('button', { name: 'Add administrator' }).click();
    await expect(page.getByText('Administrator added')).toBeVisible();

    const other = await browser.newContext();
    const p2 = await other.newPage();
    await signIn(p2, email, 'Second123');
    await expect(p2.getByRole('heading', { name: 'Dashboard' })).toBeVisible();
    await other.close();

    await page.getByRole('link', { name: 'Change history' }).click();
    await page.getByLabel('Area').selectOption('ADMIN');
    await expect(page.getByRole('row', { name: /Added administrator.*E2E Second Admin/ }).first()).toBeVisible();
  });

  test('imports trainers from a CSV file with preview, errors and generated passwords', async ({ page }) => {
    await signIn(page, ADMIN.email, ADMIN.password);
    await page.getByRole('link', { name: 'Trainers' }).click();
    await page.getByRole('button', { name: 'Import CSV' }).click();
    const d = page.getByRole('dialog');
    const n = Date.now().toString(36);

    // 1) A file with problems: nothing can be imported.
    await d.getByLabel('CSV file').setInputFiles({
      name: 'bad.csv', mimeType: 'text/csv',
      buffer: Buffer.from(`full_name,email,password\nGood One,good-${n}@x.io,\n,not-an-email,weak\n`),
    });
    await expect(d.getByText('1 of 2 rows need fixing')).toBeVisible();
    await expect(d.getByRole('button', { name: /Import 2 trainers/ })).toBeDisabled();

    // 2) A clean file imports, and generated passwords are offered once.
    await d.getByLabel('CSV file').setInputFiles({
      name: 'good.csv', mimeType: 'text/csv',
      buffer: Buffer.from(`full_name,email,password\n"Rao, Asha",asha-${n}@x.io,\nVikram,vik-${n}@x.io,Given1234\n`),
    });
    await expect(d.getByText('All 2 rows look good.')).toBeVisible();
    await d.getByRole('button', { name: 'Import 2 trainers' }).click();
    await expect(d.getByText('Imported 2 trainers.')).toBeVisible();
    await expect(d.getByText(/Temporary passwords were created for 1 trainer/)).toBeVisible();
    const [file] = await Promise.all([page.waitForEvent('download'), d.getByRole('button', { name: 'Download passwords' }).click()]);
    expect(file.suggestedFilename()).toBe('trainertrack-temporary-passwords.csv');
    await d.getByRole('button', { name: 'Close', exact: true }).click();
    await page.getByLabel('Search').fill(`asha-${n}`);
    await expect(page.getByRole('cell', { name: 'Rao, Asha' })).toBeVisible();
  });

  test('change history is filterable and shows field-level edits', async ({ page, request }) => {
    const s = await seed(request);
    await signIn(page, ADMIN.email, ADMIN.password);
    await page.getByRole('link', { name: 'Branches' }).click();
    await page.getByLabel('Search').fill(s.branch.code);
    await page.getByRole('row', { name: new RegExp(s.branch.code) }).getByRole('button', { name: 'Edit' }).click();
    await page.getByRole('dialog').getByLabel('Allowed radius (m)').fill('180');
    await page.getByRole('dialog').getByRole('button', { name: 'Save changes' }).click();
    await expect(page.getByText('Branch updated')).toBeVisible();
    await page.getByRole('link', { name: 'Change history' }).click();
    await page.getByLabel('Change').selectOption('BRANCH_UPDATED');
    await expect(page.getByRole('row', { name: /radius \(m\): 100 → 180/ }).first()).toBeVisible();
  });
});
