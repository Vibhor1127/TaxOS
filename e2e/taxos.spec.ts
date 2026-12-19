import { expect, test } from '@playwright/test';

// Real-browser journeys against the Compose stack (synthetic seed only).
test('login page renders styled and rejects bad credentials', async ({ page }) => {
  await page.goto('/');
  await expect(page.getByRole('heading', { name: /TaxOS sign in/ })).toBeVisible();
  await page.getByLabel(/Username/).fill('staff.synthetic');
  await page.getByLabel(/Password/).fill('wrong-password');
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page.getByRole('alert')).toBeVisible();
});

test('staff login reaches office workspace', async ({ page }) => {
  await page.goto('/');
  await page.getByLabel(/Username/).fill('staff.synthetic');
  await page.getByLabel(/Password/).fill('Synthetic-Staff-Only-1!');
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page.getByText(/Client directory/)).toBeVisible();
  await page.screenshot({ path: 'e2e-artifacts/workspace.png', fullPage: true });
});
