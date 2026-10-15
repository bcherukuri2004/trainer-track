import { expect, test } from '@playwright/test';
import { seed, signIn } from './helpers';

test.describe('trainer clock flow (phone)', () => {
  test('clocks in and out, then sees the completed record in history', async ({ page, context, request }) => {
    const s = await seed(request);
    await context.grantPermissions(['geolocation']);
    await context.setGeolocation({ ...s.point, accuracy: 15 });

    await signIn(page, s.email, s.password);
    await expect(page.getByRole('heading', { name: 'Clock in' })).toBeVisible();
    await page.getByRole('button', { name: 'Clock in' }).click();

    const pass = page.getByRole('region', { name: 'Clocked in' });
    await expect(pass).toBeVisible();
    await expect(pass.getByText(s.branch.name)).toBeVisible();
    const clock = pass.locator('.pass-clock');
    const first = await clock.textContent();
    await page.waitForTimeout(1500);
    expect(await clock.textContent()).not.toBe(first);

    await page.reload();
    await expect(page.getByRole('region', { name: 'Clocked in' })).toBeVisible();
    await page.getByRole('button', { name: 'Clock out' }).click();
    await page.getByRole('dialog').getByRole('button', { name: 'Clock out' }).click();
    await expect(page.getByRole('region', { name: 'Clocked out' })).toBeVisible();
    await page.getByRole('button', { name: 'Done' }).click();
    await expect(page.getByRole('heading', { name: 'Clock in' })).toBeVisible();

    await page.getByRole('link', { name: 'History' }).click();
    await expect(page.getByRole('heading', { name: 'Your clock records' })).toBeVisible();
    const entry = page.getByRole('listitem').filter({ hasText: s.branch.name });
    await expect(entry).toHaveCount(1);
    await expect(entry.getByText('Completed')).toBeVisible();
  });

  test('allows clock-in outside the location radius and marks it for review', async ({ page, context, request }) => {
    const s = await seed(request);
    await context.grantPermissions(['geolocation']);
    await context.setGeolocation({
      latitude: s.point.latitude + 0.01,
      longitude: s.point.longitude,
      accuracy: 10,
    });
    await signIn(page, s.email, s.password);
    await page.getByRole('button', { name: 'Clock in' }).click();
    const pass = page.getByRole('region', { name: 'Clocked in' });
    await expect(pass).toBeVisible();
    await expect(pass.getByText(s.branch.name)).toBeVisible();
    await expect(pass.getByText('Needs review')).toBeVisible();
  });

  test('trainer cannot open admin pages', async ({ page, request }) => {
    const s = await seed(request);
    await signIn(page, s.email, s.password);
    await expect(page.getByRole('heading', { name: 'Clock in' })).toBeVisible();
    await page.goto('/admin/trainers');
    await expect(page).toHaveURL(/\/$/);
  });
});
