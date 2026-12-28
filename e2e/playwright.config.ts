import { defineConfig, devices } from '@playwright/test'
import { API, SITE } from './support/env.ts'

// The addresses are fixed on purpose: these tests create accounts, bookings and emails, so they only ever run
// against the throwaway copy started below, never against a real server.
export default defineConfig({
  testDir: './tests',
  fullyParallel: true,
  workers: process.env.CI ? 2 : 4,
  forbidOnly: !!process.env.CI,
  retries: process.env.CI ? 1 : 0,
  timeout: 45_000,
  expect: { timeout: 8_000 },
  reporter: [['list'], ['html', { open: 'never' }]],
  globalTeardown: './support/teardown.ts',
  use: {
    baseURL: SITE,
    actionTimeout: 10_000,
    locale: 'pt-AO',
    timezoneId: 'Africa/Luanda',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
  },
  projects: [
    { name: 'computer', use: { ...devices['Desktop Chrome'], channel: 'chrome' }, testIgnore: /phone\.spec/ },
    { name: 'phone', use: { ...devices['Pixel 7'], channel: 'chrome' }, testMatch: /phone\.spec/ },
  ],
  webServer: [
    {
      name: 'backend',
      command: './start-backend.sh',
      url: `${API}/actuator/health`,
      timeout: 240_000,
      gracefulShutdown: { signal: 'SIGTERM', timeout: 10_000 },
    },
    {
      name: 'frontend',
      command: 'npx vite build --outDir ../e2e/.work/site --emptyOutDir && npx vite preview --outDir ../e2e/.work/site --port 15173 --strictPort',
      cwd: '../frontend',
      env: { VITE_API_URL: API },
      url: SITE,
      timeout: 120_000,
    },
  ],
})
