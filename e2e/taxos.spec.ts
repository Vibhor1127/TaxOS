import { expect, test } from '@playwright/test';

// Real-browser journeys against the Compose stack (synthetic seed only).
test('login page renders styled and rejects bad credentials', async ({ page }) => {
  await page.goto('/');
  await expect(page.getByRole('heading', { name: /TaxOS sign in/ })).toBeVisible();
  await page.getByLabel(/Username/).fill('staff.synthetic');
  await page.getByLabel(/Password/).fill('wrong-password');
  await page.getByRole('button', { name: 'Sign in' }).click();
  // Must be the credentials message, not a generic failure (a 403 would also show an alert).
  await expect(page.getByRole('alert')).toHaveText('Invalid username or password.');
});

test('staff login reaches office workspace', async ({ page }) => {
  await page.goto('/');
  await page.getByLabel(/Username/).fill('staff.synthetic');
  await page.getByLabel(/Password/).fill('Synthetic-Staff-Only-1!');
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page.getByText(/Client directory/)).toBeVisible();
  await page.screenshot({ path: 'e2e-artifacts/workspace.png', fullPage: true });
});

test('staff records a registration with format validation and masking', async ({ page }) => {
  const name = `E2E Synthetic Client ${Date.now()}`;
  await page.goto('/');
  await page.getByLabel(/Username/).fill('staff.synthetic');
  await page.getByLabel(/Password/).fill('Synthetic-Staff-Only-1!');
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page.getByText(/Client directory/)).toBeVisible();
  await page.getByLabel('New synthetic client').fill(name);
  await page.getByRole('button', { name: 'Add client' }).click();
  await page.getByRole('button', { name, exact: true }).click();
  await expect(page.getByText('Your access: WRITE (can edit)')).toBeVisible();
  await page.getByLabel('Business legal name').fill('E2E Synthetic Business');
  await page.getByRole('button', { name: 'Add business' }).click();
  await page.getByRole('button', { name: 'Select business' }).click();
  await page.getByLabel('Registration identifier').fill('ABCD');
  await page.getByRole('button', { name: 'Add registration' }).click();
  await expect(page.getByRole('alert')).toContainText('not in a valid format');
  await page.getByLabel('Registration identifier').fill('09ZZZPZ0002Z1Z6');
  await page.getByRole('button', { name: 'Add registration' }).click();
  await expect(page.getByText(/GSTIN\s+\S*Z1Z6\s+\(ACTIVE\)/)).toBeVisible();
  await expect(page.getByText('09ZZZPZ0002Z1Z6')).toHaveCount(0);
  await page.screenshot({ path: 'e2e-artifacts/registration.png', fullPage: true });
});
