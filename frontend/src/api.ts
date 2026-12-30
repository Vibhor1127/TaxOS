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

async function postJson<T>(path: string, body: unknown, method = 'POST', headers?: Record<string,string>): Promise<T> {
  const res = await apiFetch(path, { method, body: JSON.stringify(body), headers });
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
export interface TaskRow { id: string; title: string; status: string; priority: string; assigneeId?: string; dueDate?: string; clientId?: string }
export async function listClients(): Promise<ClientRow[]> {
  const res = await apiFetch('/api/clients'); if (!res.ok) throw new Error('clients_failed');
  const d=await res.json(); return Array.isArray(d)?d:[];
}
export const createClient = (displayName: string, confirmDuplicate = false, idempotencyKey?: string, clientType = 'INDIVIDUAL') =>
  postJson<{ id: string }>('/api/clients', { displayName, clientType, confirmDuplicate },
    'POST', idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : undefined);
export const createTask = (title: string) => postJson<{ id: string }>('/api/tasks', { title });
export const completeTask = (id: string) => postJson<{ status: string }>(`/api/tasks/${id}/complete`, {});
export async function listTasks(): Promise<TaskRow[]> {
  const res = await apiFetch('/api/tasks'); if (!res.ok) throw new Error('tasks_failed');
  const d=await res.json(); return Array.isArray(d)?d:[];
}

export interface Dashboard { role: string; clients: number; openTasks: number; doneTasks: number }
export interface StaffRow { id: string; username: string; role: string; enabled?: boolean }
async function getJson<T>(path: string, signal?: AbortSignal): Promise<T> {
  const res = await apiFetch(path, { signal }); if (!res.ok) throw new Error(`request_failed_${res.status}`);
  return res.json() as Promise<T>;
}
export const getDashboard = (s?: AbortSignal) => getJson<Dashboard>('/api/dashboard', s);
export const searchClients = async (q: string, s?: AbortSignal, page = 0): Promise<ClientRow[]> => {
  const d = await getJson<ClientRow[]>(`/api/clients?q=${encodeURIComponent(q)}&page=${page}&size=20`, s);
  return Array.isArray(d) ? d : [];
};
export const getClient = (id: string, s?: AbortSignal) =>
  getJson<{ id: string; displayName: string; businesses: { id: string; legalName: string }[];
    contacts: { id: string; name: string }[]; access: string }>(`/api/clients/${id}`, s);
export const addBusiness = (clientId: string, legalName: string) =>
  postJson(`/api/clients/${clientId}/businesses`, { legalName });
export const addContact = (clientId: string, name: string) =>
  postJson(`/api/clients/${clientId}/contacts`, { name });
export const addRegistration = (businessId: string, regType: string, identifier: string) =>
  postJson(`/api/businesses/${businessId}/registrations`, { regType, identifier });
export const archiveClient = (id: string) => postJson(`/api/clients/${id}`, {}, 'DELETE');
export const listStaff = async (s?: AbortSignal): Promise<StaffRow[]> => { const d = await getJson<StaffRow[]>('/api/staff', s); return Array.isArray(d) ? d : []; };
export const grantClient = (clientId: string, userId: string, permission: string) =>
  postJson(`/api/admin/clients/${clientId}/grants`, { userId, permission });
export const revokeGrant = (clientId: string, userId: string) =>
  postJson(`/api/admin/clients/${clientId}/grants/${userId}`, {}, 'DELETE');

export interface RegistrationRow { id: string; regType: string; identifierLast4: string; status: string }
export interface GrantRow { userId: string; permission: string }
export const listRegistrations = async (businessId: string): Promise<RegistrationRow[]> => {
  const d = await getJson<RegistrationRow[]>(`/api/businesses/${businessId}/registrations`);
  return Array.isArray(d) ? d : [];
};
export const listGrants = async (clientId: string): Promise<GrantRow[]> => {
  const d = await getJson<GrantRow[]>(`/api/admin/clients/${clientId}/grants`);
  return Array.isArray(d) ? d : [];
};
export const updateClient = (id: string, displayName: string) =>
  postJson(`/api/clients/${id}`, { displayName }, 'PATCH');
export const archiveBusiness = (id: string) => postJson(`/api/businesses/${id}`, {}, 'DELETE');
export const archiveContact = (id: string) => postJson(`/api/contacts/${id}`, {}, 'DELETE');
export const createStaff = (username: string, password: string, role: string) =>
  postJson('/api/admin/staff', { username, password, role });
export const disableStaff = (id: string) => postJson(`/api/admin/staff/${id}/disable`, {});
export const createLinkedTask = (title: string, clientId: string, assigneeId: string,
  priority: string, dueDate: string) =>
  postJson('/api/tasks', { title, clientId: clientId || undefined,
    assigneeId: assigneeId || undefined, priority, dueDate: dueDate || undefined });
