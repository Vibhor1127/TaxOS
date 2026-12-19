// @vitest-environment jsdom
import { render, screen, waitFor } from '@testing-library/react';

import { beforeEach, describe, expect, it, vi } from 'vitest';
import OfficeWorkspace from './OfficeWorkspace';

describe('office workspace', () => {
  beforeEach(() => {
    vi.stubGlobal('fetch', vi.fn(async (path: string) => {
      const body = path.includes('/api/dashboard')
        ? { role: 'ADMIN', clients: 1, openTasks: 1, doneTasks: 0 }
        : path.includes('/api/clients')
          ? [{ id: 'c1', displayName: 'Synthetic Client', clientType: 'INDIVIDUAL', status: 'ACTIVE', synthetic: true }]
          : path.includes('/api/tasks')
            ? [{ id: 't1', title: 'Synthetic task', status: 'OPEN', priority: 'NORMAL' }]
            : path.includes('/api/staff')
              ? [{ id: 's1', username: 'staff.synthetic', role: 'STAFF' }]
              : {};
      return { ok: true, json: async () => body } as Response;
    }));
  });
  it('shows dashboard, clients, tasks and staff for admin', async () => {
    render(<OfficeWorkspace role="ADMIN" />);
    await waitFor(() => expect(screen.getByText(/1 clients/)).toBeTruthy());
    expect(screen.getAllByText(/Synthetic Client/).length).toBeGreaterThan(0);
    expect(screen.getByText(/Synthetic task/)).toBeTruthy();
    expect(screen.getAllByText(/staff\.synthetic/).length).toBeGreaterThan(0);
    
    expect(screen.getByRole('button', { name: 'Search' })).toBeTruthy();
  });
});
