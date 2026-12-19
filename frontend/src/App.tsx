import { useEffect, useState } from 'react';
import { confirmMfa, createClient, enrollMfa, completeTask, createTask, listClients, listTasks, login, logout, me, verifyMfa, type ClientRow, type Me, type TaskRow } from './api';

// Secrets (password, TOTP secret, recovery codes) live only in component state
// for the current step and are never written to browser storage.
export default function App() {
  const [user, setUser] = useState<Me | null>(null);
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [code, setCode] = useState('');
  const [secret, setSecret] = useState('');
  const [otpauthUri, setOtpauthUri] = useState('');
  const [recoveryCodes, setRecoveryCodes] = useState<string[]>([]);
  const [error, setError] = useState('');
  const [clients, setClients] = useState<ClientRow[]>([]);
  const [tasks, setTasks] = useState<TaskRow[]>([]);
  const [newClient, setNewClient] = useState('');
  const [newTask, setNewTask] = useState('');
  useEffect(() => {
    if (user?.state === 'ACTIVE') {
      void listClients().then(setClients).catch(() => undefined);
      void listTasks().then(setTasks).catch(() => undefined);
    }
  }, [user?.state]);

  useEffect(() => { void me().then(setUser); }, []);

  async function run(fn: () => Promise<void>) {
    setError('');
    try { await fn(); } catch (e) {
      setError(e instanceof Error ? friendly(e.message) : 'Something went wrong. Please retry.');
    }
  }
  function friendly(msg: string): string {
    if (msg.includes('invalid_credentials')) return 'Invalid username or password.';
    if (msg.includes('account_locked') || msg.includes('mfa_locked'))
      return 'Too many failed attempts. Account temporarily locked — try again later.';
    if (msg.includes('invalid_code')) return 'Invalid or expired code. Check your authenticator and retry.';
    if (msg.includes('enrollment_expired')) return 'Enrollment expired. Start authenticator setup again.';
    return 'Request failed. Please retry.';
  }

  if (recoveryCodes.length > 0) {
    return (
      <main>
        <h1>Save your recovery codes</h1>
        <p>Store these somewhere safe offline. Each code works once. They will not be shown again.</p>
        <ul>{recoveryCodes.map((c) => <li key={c}><code>{c}</code></li>)}</ul>
        <button onClick={() => { setRecoveryCodes([]); void me().then(setUser); }}>
          I have saved them
        </button>
      </main>
    );
  }

  if (user?.state === 'ACTIVE') {
    return (
      <main>
        <h1>TaxOS</h1>
        <p>Signed in as {user.username} ({user.role}).</p>
        <p>Milestone 2 client &amp; office core. Synthetic data only.</p>
        <h2>Clients</h2>
        <ul>{clients.map((c) => <li key={c.id}>{c.displayName} ({c.status})</li>)}</ul>
        <form onSubmit={(e) => { e.preventDefault(); void run(async () => {
          try { await createClient(newClient); }
          catch (e) { if (e instanceof Error && e.message.includes('duplicate_candidate')
            && window.confirm('Possible duplicate client. Create anyway?')) await createClient(newClient, true);
            else throw e; }
          setNewClient(''); setClients(await listClients());
        }); }}>
          <label>New synthetic client <input value={newClient}
            onChange={(e) => setNewClient(e.target.value)} required /></label>
          <button type="submit">Add client</button>
        </form>
        <h2>Tasks</h2>
        <ul>{tasks.map((t) => <li key={t.id}>{t.title} — {t.status}
          {t.status === 'OPEN' && <button onClick={() => void run(async () => {
            await completeTask(t.id); setTasks(await listTasks()); })}>Complete</button>}</li>)}</ul>
        <form onSubmit={(e) => { e.preventDefault(); void run(async () => {
          await createTask(newTask); setNewTask(''); setTasks(await listTasks()); }); }}>
          <label>New task <input value={newTask} onChange={(e) => setNewTask(e.target.value)} required /></label>
          <button type="submit">Add task</button>
        </form>
        <button onClick={() => void run(async () => { await logout(); setUser(null); setClients([]); setTasks([]); })}>
          Log out
        </button>
        {error && <p role="alert">{error}</p>}
      </main>
    );
  }

  if (user?.state === 'MFA_ENROLLMENT_REQUIRED') {
    return (
      <main>
        <h1>Set up authenticator</h1>
        {!secret ? (
          <form onSubmit={(e) => { e.preventDefault(); void run(async () => {
            const r = await enrollMfa(password); setSecret(r.secret); setOtpauthUri(r.otpauthUri);
            setPassword('');
          }); }}>
            <p>Confirm your password to begin first-time MFA enrollment.</p>
            <label>Password <input type="password" value={password}
              onChange={(e) => setPassword(e.target.value)} required /></label>
            <button type="submit">Begin setup</button>
          </form>
        ) : (
          <form onSubmit={(e) => { e.preventDefault(); void run(async () => {
            const r = await confirmMfa(code); setCode(''); setSecret(''); setOtpauthUri('');
            setRecoveryCodes(r.recoveryCodes);
          }); }}>
            <p>Add this secret to your authenticator app, then enter the 6-digit code:</p>
            <p><code>{secret}</code></p>
            <p><a href={otpauthUri}>Open in authenticator app</a></p>
            <label>Code <input inputMode="numeric" value={code}
              onChange={(e) => setCode(e.target.value)} required /></label>
            <button type="submit">Confirm enrollment</button>
          </form>
        )}
        {error && <p role="alert">{error}</p>}
      </main>
    );
  }

  if (user?.state === 'MFA_PENDING') {
    return (
      <main>
        <h1>Enter authentication code</h1>
        <form onSubmit={(e) => { e.preventDefault(); void run(async () => {
          await verifyMfa(code); setCode(''); setUser(await me());
        }); }}>
          <label>Authenticator or recovery code <input value={code}
            onChange={(e) => setCode(e.target.value)} required /></label>
          <button type="submit">Verify</button>
        </form>
        {error && <p role="alert">{error}</p>}
      </main>
    );
  }

  return (
    <main>
      <h1>TaxOS sign in</h1>
      <form onSubmit={(e) => { e.preventDefault(); void run(async () => {
        setUser(await login(username, password)); setPassword('');
      }); }}>
        <label>Username <input value={username} onChange={(e) => setUsername(e.target.value)} required /></label>
        <label>Password <input type="password" value={password}
          onChange={(e) => setPassword(e.target.value)} required /></label>
        <button type="submit">Sign in</button>
      </form>
      {error && <p role="alert">{error}</p>}
    </main>
  );
}
