import { defineConfig, devices } from '@playwright/test';
import { RECRUITER_URL } from './support/env.ts';

export default defineConfig({
  testDir: './tests',
  // Les parcours partagent une même plateforme, et la machine peut être modeste : un test à la fois.
  workers: 1,
  timeout: 90_000,
  expect: { timeout: 15_000 },
  forbidOnly: !!process.env.CI,
  retries: process.env.CI ? 1 : 0,
  reporter: process.env.CI ? [['list'], ['html', { open: 'never' }]] : 'list',
  use: {
    baseURL: RECRUITER_URL,
    locale: 'fr-FR',
    timezoneId: 'Africa/Casablanca',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
  },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'] } }],
});
