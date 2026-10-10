import { defineConfig, devices } from '@playwright/test';

/**
 * End-to-end tests run against the real dev stack: backend on :8080 (dev profile, local MySQL)
 * and the Vite dev server on :5173. Start both before running `npm run e2e`.
 */
export default defineConfig({
  testDir: './e2e',
  timeout: 60_000,
  fullyParallel: false,
  workers: 1,
  reporter: [['list']],
  use: {
    baseURL: process.env.E2E_BASE_URL ?? 'http://localhost:5173',
    trace: 'retain-on-failure',
  },
  projects: [
    { name: 'mobile-trainer', use: { ...devices['Pixel 7'] }, testMatch: /\/trainer[^/]*\.spec\.ts$/ },
    { name: 'desktop-admin', use: { ...devices['Desktop Chrome'] }, testMatch: /\/admin[^/]*\.spec\.ts$/ },
  ],
});
