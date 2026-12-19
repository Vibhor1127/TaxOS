export interface Me { username: string; role: string; state: string }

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

export async function login(username: string, password: string): Promise<Me> {
  const res = await apiFetch('/api/auth/login', {
    method: 'POST', body: JSON.stringify({ username, password }),
  });
  if (!res.ok) throw new Error('Login failed');
  return res.json() as Promise<Me>;
}

export async function me(): Promise<Me | null> {
  const res = await apiFetch('/api/auth/me');
  if (!res.ok) return null;
  return res.json() as Promise<Me>;
}
