import { expect, test } from '@playwright/test';
import { ADMIN, signIn, seed } from './helpers';

test('admin schedules a trainer, the trainer sees it on their phone and clocks in there, admin sees it done', async ({ browser, request }) => {
  const s = await seed(request);

  // Admin (desktop): schedule the trainer at the seeded branch for today.
  const adminCtx = await browser.newContext();
  const admin = await adminCtx.newPage();
  await signIn(admin, ADMIN.email, ADMIN.password);
  await admin.getByRole('link', { name: 'Schedule' }).click();
  await admin.getByRole('button', { name: 'Schedule a trainer' }).click();
  const d = admin.getByRole('dialog');
  await d.getByLabel('Trainer', { exact: true }).selectOption({ label: s.trainerName });
  await d.getByLabel('Branch').selectOption({ label: s.branch.name });
  await d.getByLabel(/Start time/).fill('10:00');
  await d.getByLabel(/Topic/).fill('E2E: scheduled class');
  await d.getByLabel(/Note for the trainer/).fill('Room 3');
  await d.getByRole('button', { name: 'Schedule' }).click();
  await expect(admin.getByText(`${s.trainerName} scheduled at ${s.branch.name}`)).toBeVisible();
  await admin.getByLabel('Trainer', { exact: true }).selectOption({ label: s.trainerName });
  const row = admin.getByRole('row', { name: new RegExp(s.branch.name) });
  await expect(row.getByText('Today', { exact: true }).last()).toBeVisible();

  // Trainer (phone): sees the plan and clocks in at that branch.
  const phone = await browser.newContext({ viewport: { width: 390, height: 844 }, isMobile: true, hasTouch: true,
    geolocation: { ...s.point, accuracy: 10 }, permissions: ['geolocation'] });
  const trainer = await phone.newPage();
  await signIn(trainer, s.email, s.password);
  const plan = trainer.getByRole('region', { name: 'Your plan' });
  await expect(plan.getByText(`Go to ${s.branch.name}`)).toBeVisible();
  await expect(plan.getByText('10:00')).toBeVisible();
  await expect(plan.getByText('Room 3')).toBeVisible();
  await expect(plan.getByRole('link', { name: 'Directions' })).toHaveAttribute('href', /google\.com\/maps\/dir/);
  await trainer.getByRole('button', { name: 'Clock in' }).click();
  await expect(trainer.getByRole('region', { name: 'Clocked in' })).toBeVisible();
  await expect(plan.getByText(`✓ Go to ${s.branch.name}`)).toBeVisible();

  // Admin: the assignment is now Done.
  await admin.reload();
  await expect(admin.getByRole('row', { name: new RegExp(s.branch.name) }).getByText('Done')).toBeVisible();
  await adminCtx.close();
  await phone.close();
});
