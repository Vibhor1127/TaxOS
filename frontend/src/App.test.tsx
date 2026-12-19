// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import App from './App';

afterEach(() => { cleanup(); vi.restoreAllMocks(); });

function mockFetchSequence(responses: Array<{ ok: boolean; body: unknown }>) {
  let i = 0;
  vi.stubGlobal('fetch', vi.fn(async () => {
    const r = responses[Math.min(i++, responses.length - 1)];
    return { ok: r.ok, status: r.ok ? 200 : 401, json: async () => r.body };
  }));
}

describe('admin authentication journey (component interactions)', () => {
  it('login -> MFA enrollment -> confirmation -> recovery codes', async () => {
    mockFetchSequence([
      { ok: false, body: {} }, // initial /me
      { ok: true, body: { username: 'admin.synthetic', role: 'ADMIN', state: 'MFA_ENROLLMENT_REQUIRED' } },
      { ok: true, body: { secret: 'JBSWY3DPEHPK3PXP', otpauthUri: 'otpauth://totp/TaxOS' } },
      { ok: true, body: { status: 'mfa_enrolled', recoveryCodes: ['AAAA-1111', 'BBBB-2222'] } },
    ]);
    render(<App />);
    fireEvent.change(await screen.findByLabelText(/Username/), { target: { value: 'admin.synthetic' } });
    fireEvent.change(screen.getByLabelText(/Password/), { target: { value: 'Synthetic-Admin-Only-1!' } });
    fireEvent.click(screen.getByRole('button', { name: 'Sign in' }));
    expect(await screen.findByText(/Set up authenticator/)).toBeTruthy();
    fireEvent.change(screen.getByLabelText(/Password/), { target: { value: 'Synthetic-Admin-Only-1!' } });
    fireEvent.click(screen.getByRole('button', { name: 'Begin setup' }));
    expect(await screen.findByText('JBSWY3DPEHPK3PXP')).toBeTruthy();
    fireEvent.change(screen.getByLabelText(/Code/), { target: { value: '123456' } });
    fireEvent.click(screen.getByRole('button', { name: 'Confirm enrollment' }));
    expect(await screen.findByText('AAAA-1111')).toBeTruthy();
    expect(localStorage.length).toBe(0);
    expect(sessionStorage.length).toBe(0);
  });

  it('MFA challenge -> active -> logout, with error message on bad code', async () => {
    mockFetchSequence([
      { ok: true, body: { username: 'admin.synthetic', role: 'ADMIN', state: 'MFA_PENDING' } },
      { ok: false, body: { error: 'invalid_code' } },
      { ok: true, body: { status: 'mfa_verified', recoveryCodeUsed: false } },
      { ok: true, body: { username: 'admin.synthetic', role: 'ADMIN', state: 'ACTIVE' } },
      { ok: true, body: { status: 'logged_out' } },
    ]);
    render(<App />);
    fireEvent.change(await screen.findByLabelText(/Authenticator or recovery code/),
      { target: { value: '000000' } });
    fireEvent.click(screen.getByRole('button', { name: 'Verify' }));
    expect(await screen.findByRole('alert')).toBeTruthy();
    fireEvent.change(screen.getByLabelText(/Authenticator or recovery code/),
      { target: { value: '123456' } });
    fireEvent.click(screen.getByRole('button', { name: 'Verify' }));
    expect(await screen.findByText(/Signed in as admin.synthetic/)).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'Log out' }));
    await waitFor(() => expect(screen.getByText(/TaxOS sign in/)).toBeTruthy());
  });
});
