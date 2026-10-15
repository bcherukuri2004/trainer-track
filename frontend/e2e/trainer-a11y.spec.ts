import { expect, test } from '@playwright/test';
import { ADMIN, seed, signIn } from './helpers';
import { expectAccessible, expectNoHorizontalScroll } from './a11y';

for (const mode of ['light', 'dark'] as const) {
  test(`trainer screens are accessible and fit a phone (${mode})`, async ({ page, context, request }) => {
    await page.emulateMedia({ colorScheme: mode });
    const s = await seed(request);
    await context.grantPermissions(['geolocation']);
    await context.setGeolocation({ ...s.point, accuracy: 10 });
    await signIn(page, s.email, s.password);
    await expect(page.getByRole('heading', { name: 'Clock in' })).toBeVisible();
    await expectAccessible(page, `clock in (${mode})`);
    await expectNoHorizontalScroll(page, 'clock in');

    await page.getByRole('button', { name: 'Clock in' }).click();
    await expect(page.getByRole('region', { name: 'Clocked in' })).toBeVisible();
    await expectAccessible(page, `clocked in (${mode})`);
    await expectNoHorizontalScroll(page, 'clocked in');

    for (const [link, heading] of [['History', 'Your clock records'], ['Account', 'Account']] as const) {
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
