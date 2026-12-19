import { describe, expect, it } from 'vitest';
import { readFileSync } from 'node:fs';

describe('auth journey UI safeguards', () => {
  const src = readFileSync(new URL('./App.tsx', import.meta.url), 'utf8');
  it('covers login, enrollment, challenge, recovery and logout states', () => {
    for (const marker of ['MFA_ENROLLMENT_REQUIRED', 'MFA_PENDING', 'recoveryCodes', 'Log out', 'Sign in'])
      expect(src).toContain(marker);
  });
  it('never persists secrets in browser storage', () => {
    expect(src).not.toMatch(/localStorage|sessionStorage|indexedDB/);
  });
});
