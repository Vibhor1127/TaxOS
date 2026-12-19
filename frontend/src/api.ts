export interface Me { username: string; role: string; state: string }
export interface EnrollResult { secret: string; otpauthUri: string }
export interface ConfirmResult { status: string; recoveryCodes: string[] }

function csrfToken(): string {
  const match = document.cookie.match(/(?:^|;\s*)TAXOS_CSRF=([^;]+)/);
  return match ? decodeURIComponent(match[1]) : '';
}

export async function apiFetch(path: string, init: RequestInit = {}): Promise<Response> {
  const headers = new Headers(init.headers);
  if (init.method && init.method !== 'GET') headers.set('X-CSRF-Token', csrfToken());
  if (init.body) headers.set('Content-Type', 'application/json');
  return fetch(path, { ...init, headers, credentials: 'same-origin' });
}

async function postJson<T>(path: string, body: unknown): Promise<T> {
  const res = await apiFetch(path, { method: 'POST', body: JSON.stringify(body) });
  if (!res.ok) {
    const data = (await res.json().catch(() => ({}))) as { error?: string };
    throw new Error(data.error ?? `request_failed_${res.status}`);
  }
  return res.json() as Promise<T>;
}

export const login = (username: string, password: string) =>
  postJson<Me>('/api/auth/login', { username, password });
export const enrollMfa = (password: string, currentCode?: string) =>
  postJson<EnrollResult>('/api/auth/mfa/enroll', { password, currentCode });
export const confirmMfa = (code: string) =>
  postJson<ConfirmResult>('/api/auth/mfa/enroll/confirm', { code });
export const verifyMfa = (code: string) =>
  postJson<{ status: string; recoveryCodeUsed: boolean }>('/api/auth/mfa/verify', { code });
export const logout = () => postJson<{ status: string }>('/api/auth/logout', {});

export async function me(): Promise<Me | null> {
  const res = await apiFetch('/api/auth/me');
  if (!res.ok) return null;
  return res.json() as Promise<Me>;
}

export interface ClientRow { id: string; displayName: string; clientType: string; status: string; synthetic: boolean }
export interface TaskRow { id: string; title: string; status: string; priority: string }
export async function listClients(): Promise<ClientRow[]> {
  const res = await apiFetch('/api/clients'); if (!res.ok) throw new Error('clients_failed');
  const d=await res.json(); return Array.isArray(d)?d:[];
}
export const createClient = (displayName: string, confirmDuplicate = false) =>
  postJson<{ id: string }>('/api/clients', { displayName, clientType: 'INDIVIDUAL', confirmDuplicate });
export const createTask = (title: string) => postJson<{ id: string }>('/api/tasks', { title });
export const completeTask = (id: string) => postJson<{ status: string }>(`/api/tasks/${id}/complete`, {});
export async function listTasks(): Promise<TaskRow[]> {
  const res = await apiFetch('/api/tasks'); if (!res.ok) throw new Error('tasks_failed');
  const d=await res.json(); return Array.isArray(d)?d:[];
}
