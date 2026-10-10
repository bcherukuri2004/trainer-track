import { expect, test } from '@playwright/test';
import { API, BRANCH_POINT, seed, signIn } from './helpers';

test.describe('trainer: connection and sign-in problems', () => {
  test('shows an offline banner and recovers', async ({ page, context, request }) => {
    const s = await seed(request);
    await signIn(page, s.email, s.password);
    await expect(page.getByRole('heading', { name: 'Start a session' })).toBeVisible();
    await context.setOffline(true);
    await expect(page.getByText(/You’re offline/)).toBeVisible();
    await context.setOffline(false);
    await expect(page.getByText(/You’re offline/)).toHaveCount(0);
  });

  test('sign-in revoked elsewhere: clear message, session still running after signing in again', async ({ page, context, request }) => {
    const s = await seed(request);
    await context.grantPermissions(['geolocation']);
    await context.setGeolocation({ ...BRANCH_POINT, accuracy: 10 });
    // Start a session through the API, then sign in on the phone.
    const t = (await (await request.post(`${API}/auth/login`, { data: { email: s.email, password: s.password } })).json()).token;
    expect((await request.post(`${API}/trainer/sessions/start`, {
      headers: { Authorization: `Bearer ${t}` },
      data: { branchId: s.branch.id, ...BRANCH_POINT, accuracy: 10, qrPayload: s.branch.qrPayload },
    })).status()).toBe(201);
    await signIn(page, s.email, s.password);
    await expect(page.getByRole('region', { name: 'Session in progress' })).toBeVisible();

    // An admin resets the trainer's password: every existing sign-in is revoked.
    await request.post(`${API}/admin/trainers/${(await (await request.get(`${API}/admin/trainers?q=${encodeURIComponent(s.email)}`, { headers: s.headers })).json()).content[0].id}/reset-password`,
      { headers: s.headers, data: { newPassword: 'NewPass456' } });
    await page.getByRole('link', { name: 'History' }).click();
    await expect(page.getByText(/Your sign-in expired/)).toBeVisible();
    await page.getByLabel('Email').fill(s.email);
    await page.getByLabel('Password').fill('NewPass456');
    await page.getByRole('button', { name: 'Sign in' }).click();
    await page.getByRole('link', { name: 'Today' }).click();
    await expect(page.getByRole('region', { name: 'Session in progress' })).toBeVisible();
  });
});
