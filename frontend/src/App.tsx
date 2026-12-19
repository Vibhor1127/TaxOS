import { useEffect, useState } from 'react';
import { login, me, type Me } from './api';

export default function App() {
  const [user, setUser] = useState<Me | null>(null);
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');

  useEffect(() => { void me().then(setUser); }, []);

  async function onSubmit(e: React.FormEvent) {
    e.preventDefault(); setError('');
    try { setUser(await login(username, password)); }
    catch { setError('Login failed. Check credentials or account lock.'); }
  }

  if (user?.state === 'ACTIVE') {
    return (
      <main>
        <h1>TaxOS</h1>
        <p>Signed in as {user.username} ({user.role}).</p>
        <p>Milestone 1 secure foundation. Synthetic data only — no client records yet.</p>
      </main>
    );
  }
  return (
    <main>
      <h1>TaxOS sign in</h1>
      {user && <p>Multi-factor authentication is required to continue ({user.state}).</p>}
      <form onSubmit={onSubmit}>
        <label>Username <input value={username} onChange={(e) => setUsername(e.target.value)} required /></label>
        <label>Password <input type="password" value={password} onChange={(e) => setPassword(e.target.value)} required /></label>
        <button type="submit">Sign in</button>
      </form>
      {error && <p role="alert">{error}</p>}
    </main>
  );
}
