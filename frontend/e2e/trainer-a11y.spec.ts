import { expect, test } from '@playwright/test';
import { ADMIN, BRANCH_POINT, seed, signIn } from './helpers';
import { expectAccessible, expectNoHorizontalScroll } from './a11y';

for (const mode of ['light', 'dark'] as const) {
  test(`trainer screens are accessible and fit a phone (${mode})`, async ({ page, context, request }) => {
    await page.emulateMedia({ colorScheme: mode });
    const s = await seed(request);
    await context.grantPermissions(['geolocation']);
    await context.setGeolocation({ ...BRANCH_POINT, accuracy: 10 });
    await signIn(page, s.email, s.password);
    await expect(page.getByRole('heading', { name: 'Start a session' })).toBeVisible();
    await expectAccessible(page, `start (${mode})`);
    await expectNoHorizontalScroll(page, 'start');

    await page.getByLabel('Branch').selectOption({ label: s.branch.name });
    await page.getByRole('button', { name: 'Check my location' }).click();
    await page.getByRole('button', { name: 'Open camera' }).click();
    await page.getByRole('button', { name: 'Enter code instead' }).click();
    await page.getByLabel('Branch code').fill(s.branch.qrPayload);
    await page.getByRole('button', { name: 'Check code' }).click();
    await expectAccessible(page, `start steps done (${mode})`);
    await page.getByRole('button', { name: 'Start session' }).click();
    await expect(page.getByRole('region', { name: 'Session in progress' })).toBeVisible();
    await expectAccessible(page, `session pass (${mode})`);
    await expectNoHorizontalScroll(page, 'session pass');

    for (const [link, heading] of [['History', 'Your sessions'], ['Account', 'Account']] as const) {
      await page.getByRole('link', { name: link }).click();
      await expect(page.getByRole('heading', { name: heading, level: 1 })).toBeVisible();
      await expectAccessible(page, `${link} (${mode})`);
      await expectNoHorizontalScroll(page, link);
    }
  });
}

test('admin pages fit a phone too', async ({ page }) => {
  await signIn(page, ADMIN.email, ADMIN.password);
  for (const path of ['/admin', '/admin/sessions', '/admin/trainers', '/admin/reports', '/admin/history']) {
    await page.goto(path);
    await page.waitForLoadState('networkidle');
    await expectNoHorizontalScroll(page, path);
  }
});
