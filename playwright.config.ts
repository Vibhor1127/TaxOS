import { defineConfig } from '@playwright/test';
export default defineConfig({
  testDir: './e2e', timeout: 60_000, retries: 0,
  use: { baseURL: process.env.TAXOS_BASE_URL ?? 'http://127.0.0.1:8080', trace: 'retain-on-failure' },
});
