import { expect, test } from '@playwright/test';
import { BRANCH_POINT, seed, signIn } from './helpers';

test.describe('trainer session flow (phone)', () => {
  test('verify location, scan QR, start, end, see history', async ({ page, context, request }) => {
    const s = await seed(request);
    await context.grantPermissions(['geolocation']);
    await context.setGeolocation({ ...BRANCH_POINT, accuracy: 15 });

    await signIn(page, s.email, s.password);
    await expect(page.getByRole('heading', { name: 'Start a session' })).toBeVisible();

    await page.getByLabel('Branch').selectOption({ label: s.branch.name });
    await page.getByRole('button', { name: 'Check my location' }).click();
    await expect(page.getByText(/from the branch \(allowed: 100 m\)/)).toBeVisible();

    // No camera in CI: use the typed-code fallback with the real branch payload.
    await page.getByRole('button', { name: 'Open camera' }).click();
    await page.getByRole('button', { name: 'Enter code instead' }).click();
    await page.getByLabel('Branch code').fill(s.branch.qrPayload);
    await page.getByRole('button', { name: 'Check code' }).click();
    await expect(page.getByText('QR code verified.')).toBeVisible();

    await page.getByLabel(/What are you teaching/).fill('E2E: React hooks');
    await page.getByRole('button', { name: 'Start session' }).click();

    const pass = page.getByRole('region', { name: 'Session in progress' });
    await expect(pass).toBeVisible();
    await expect(pass.getByText(s.branch.name)).toBeVisible();
    await expect(pass.getByText('E2E: React hooks')).toBeVisible();
    const clock = pass.locator('.pass-clock');
    const first = await clock.textContent();
    await page.waitForTimeout(1500);
    expect(await clock.textContent()).not.toBe(first);

    // Survives a reload (state comes from the server).
    await page.reload();
    await expect(page.getByRole('region', { name: 'Session in progress' })).toBeVisible();

    await page.getByRole('button', { name: 'End session' }).click();
    await page.getByRole('dialog').getByRole('button', { name: 'End session' }).click();
    await expect(page.getByRole('region', { name: 'Session ended' })).toBeVisible();
    await expect(page.getByText(/Final location confirmed/)).toBeVisible();
    await page.getByRole('button', { name: 'Done' }).click();
    await expect(page.getByRole('heading', { name: 'Start a session' })).toBeVisible();

    await page.getByRole('link', { name: 'History' }).click();
    await expect(page.getByRole('heading', { name: 'Your sessions' })).toBeVisible();
    const entry = page.getByRole('listitem').filter({ hasText: s.branch.name });
    await expect(entry).toHaveCount(1);
    await expect(entry.getByText('Completed')).toBeVisible();
    await expect(entry.getByText('E2E: React hooks')).toBeVisible();
  });

  test('outside the radius is refused and nothing starts', async ({ page, context, request }) => {
    const s = await seed(request);
    await context.grantPermissions(['geolocation']);
    await context.setGeolocation({ latitude: BRANCH_POINT.latitude + 0.01, longitude: BRANCH_POINT.longitude, accuracy: 10 });
    await signIn(page, s.email, s.password);
    await page.getByLabel('Branch').selectOption({ label: s.branch.name });
    await page.getByRole('button', { name: 'Check my location' }).click();
    await expect(page.getByText(/You are 1.1 km away; the limit is 100 m/)).toBeVisible();
    await expect(page.getByRole('button', { name: 'Open camera' })).toHaveCount(0);
  });

  test('wrong QR is rejected', async ({ page, context, request }) => {
    const s = await seed(request);
    await context.grantPermissions(['geolocation']);
    await context.setGeolocation({ ...BRANCH_POINT, accuracy: 10 });
    await signIn(page, s.email, s.password);
    await page.getByLabel('Branch').selectOption({ label: s.branch.name });
    await page.getByRole('button', { name: 'Check my location' }).click();
    await page.getByRole('button', { name: 'Open camera' }).click();
    await page.getByRole('button', { name: 'Enter code instead' }).click();
    await page.getByLabel('Branch code').fill('https://example.com/not-ours');
    await page.getByRole('button', { name: 'Check code' }).click();
    await expect(page.getByText('This is not a TrainerTrack branch QR code.')).toBeVisible();
    await expect(page.getByRole('button', { name: 'Start session' })).toHaveCount(0);
  });

  test('trainer cannot open admin pages', async ({ page, request }) => {
    const s = await seed(request);
    await signIn(page, s.email, s.password);
    await expect(page.getByRole('heading', { name: 'Start a session' })).toBeVisible();
    await page.goto('/admin/trainers');
    await expect(page).toHaveURL(/\/$/);
  });
});
