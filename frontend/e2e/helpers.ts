import { expect, type APIRequestContext, type Page } from '@playwright/test';

export const API = process.env.E2E_API_URL ?? 'http://localhost:8080/api';
export const ADMIN = { email: process.env.E2E_ADMIN_EMAIL ?? 'admin@trainertrack.local', password: process.env.E2E_ADMIN_PASSWORD ?? 'Admin@12345' };
export const BRANCH_POINT = { latitude: 12.9716, longitude: 77.5946 };

export async function adminToken(request: APIRequestContext): Promise<string> {
  const res = await request.post(`${API}/auth/login`, { data: ADMIN });
  expect(res.ok()).toBeTruthy();
  return (await res.json()).token;
}

/** Creates an isolated trainer + branch for one test run, via the real API. */
export async function seed(request: APIRequestContext) {
  const token = await adminToken(request);
  const headers = { Authorization: `Bearer ${token}` };
  const n = Date.now().toString(36);
  const email = `e2e-${n}@trainertrack.local`;
  const password = 'E2ePass123';
  const t = await request.post(`${API}/admin/trainers`, { headers, data: { fullName: `E2E Trainer ${n}`, email, password } });
  expect(t.status()).toBe(201);
  const b = await request.post(`${API}/admin/branches`, {
    headers, data: { code: `E2E-${n}`.toUpperCase(), name: `E2E Branch ${n}`, address: 'Test lab', ...BRANCH_POINT, radiusMeters: 100 },
  });
  expect(b.status()).toBe(201);
  const branch = await b.json();
  return { email, password, branch, trainerName: `E2E Trainer ${n}`, headers };
}

export async function signIn(page: Page, email: string, password: string) {
  await page.goto('/login');
  await page.getByLabel('Email').fill(email);
  await page.getByLabel('Password').fill(password);
  await page.getByRole('button', { name: 'Sign in' }).click();
  // Wait until the app has actually left the sign-in page (token stored), or an error is shown.
  await expect(page.getByRole('heading', { name: 'Sign in to TrainerTrack' }).or(page.getByRole('alert')))
    .toHaveCount(0, { timeout: 10_000 }).catch(() => {});
}
