import { expect, test } from '@playwright/test';
import { seed, signIn } from './helpers';

// Chromium's fake camera shows a test pattern with no face in it. Getting "No face found" back proves the whole
// chain runs in a real browser: camera, model download, and the face model itself. (A real face can't be
// automated here; try it yourself on the Account page.)
test.use({
  launchOptions: { args: ['--use-fake-ui-for-media-stream', '--use-fake-device-for-media-stream'] },
  permissions: ['camera', 'geolocation'],
});

test('face setup: consent gate, live camera, model runs and reports no face in a test pattern', async ({ page, request }) => {
  const s = await seed(request);
  await signIn(page, s.email, s.password);
  await page.getByRole('link', { name: 'Account' }).click();
  const setup = page.getByRole('button', { name: 'Set up face clock-in' });
  await expect(setup).toBeDisabled();
  await page.getByRole('checkbox').check();
  await setup.click();
  const capture = page.getByRole('button', { name: 'Save my face' });
  await expect(capture).toBeEnabled({ timeout: 15_000 }); // camera is live
  await capture.click();
  await expect(page.getByText(/No face found|More than one face/)).toBeVisible({ timeout: 60_000 });
  // Today screen still offers the normal clock-in until a face is saved.
  await page.getByRole('link', { name: 'Today' }).click();
  await expect(page.getByRole('button', { name: 'Clock in', exact: true })).toBeVisible();
});
