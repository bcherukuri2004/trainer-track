import { expect, test } from '@playwright/test';
import { ADMIN, signIn } from './helpers';
import { expectAccessible } from './a11y';

const PAGES = [
  ['/admin', 'Dashboard'], ['/admin/sessions', 'Sessions'], ['/admin/schedule', 'Schedule'], ['/admin/trainers', 'Trainers'],
  ['/admin/branches', 'Branches'], ['/admin/verifications', 'Verification log'], ['/admin/logins', 'Sign-in activity'],
  ['/admin/history', 'Change history'], ['/admin/reports', 'Reports'], ['/admin/admins', 'Administrators'],
  ['/admin/account', 'Account'],
] as const;

test('login page is accessible', async ({ page }) => {
  await page.goto('/login');
  await expectAccessible(page, 'login');
});

for (const mode of ['light', 'dark'] as const) {
  test(`admin pages are accessible (${mode})`, async ({ page }) => {
    await page.emulateMedia({ colorScheme: mode });
    await signIn(page, ADMIN.email, ADMIN.password);
    for (const [path, heading] of PAGES) {
      await page.goto(path);
      await expect(page.getByRole('heading', { name: heading, level: 1 })).toBeVisible();
      await page.waitForLoadState('networkidle');
      await expectAccessible(page, `${path} (${mode})`);
    }
  });
}

test('dialogs are accessible and keyboard-closable', async ({ page }) => {
  await signIn(page, ADMIN.email, ADMIN.password);
  await page.goto('/admin/trainers');
  await page.getByRole('button', { name: 'Add trainer' }).click();
  await expect(page.getByRole('dialog')).toBeVisible();
  await expect(page.getByRole('dialog').getByLabel('Full name')).toBeFocused();
  await expectAccessible(page, 'add-trainer dialog');
  await page.keyboard.press('Escape');
  await expect(page.getByRole('dialog')).toHaveCount(0);
});
