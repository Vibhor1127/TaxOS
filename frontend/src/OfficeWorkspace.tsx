import { useEffect, useRef, useState } from 'react';
import {
  addBusiness, addContact, addRegistration, archiveClient, completeTask, createClient,
  createTask, getClient, getDashboard, grantClient, listStaff, listTasks, revokeGrant,
  searchClients, type ClientRow, type Dashboard, type StaffRow, type TaskRow,
} from './api';

export default function OfficeWorkspace({ role }: { role: string }) {
  const [dash, setDash] = useState<Dashboard | null>(null);
  const [clients, setClients] = useState<ClientRow[]>([]);
  const [tasks, setTasks] = useState<TaskRow[]>([]);
  const [staff, setStaff] = useState<StaffRow[]>([]);
  const [query, setQuery] = useState('');
  const [selected, setSelected] = useState<string>('');
  const [detail, setDetail] = useState<Awaited<ReturnType<typeof getClient>> | null>(null);
  const [newClient, setNewClient] = useState('');
  const [newTask, setNewTask] = useState('');
  const [bizName, setBizName] = useState('');
  const [contactName, setContactName] = useState('');
  const [regId, setRegId] = useState('');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const idemKey = useRef<string>('');

  useEffect(() => {
    const ctrl = new AbortController();
    setLoading(true);
    Promise.all([
      getDashboard(ctrl.signal).then(setDash),
      searchClients('', ctrl.signal).then((c) => setClients(Array.isArray(c) ? c : [])),
      listTasks().then(setTasks),
      role === 'ADMIN' ? listStaff(ctrl.signal).then(setStaff) : Promise.resolve(),
    ]).catch((e) => { if (!ctrl.signal.aborted) setError(e instanceof Error ? e.message : 'load_failed'); })
      .finally(() => { if (!ctrl.signal.aborted) setLoading(false); });
    return () => ctrl.abort();
  }, [role]);

  async function refresh() {
    setClients(await searchClients(query)); setTasks(await listTasks());
    setDash(await getDashboard());
    if (selected) setDetail(await getClient(selected));
  }
  async function run(fn: () => Promise<void>) {
    setError('');
    try { await fn(); } catch (e) { setError(e instanceof Error ? e.message : 'request_failed'); }
  }

  if (loading) return <p role="status">Loading office workspace…</p>;
  return (
    <section aria-label="Office workspace">
      {error && <p role="alert">{error}</p>}
      {dash && <p>Dashboard ({dash.role}): {dash.clients} clients, {dash.openTasks} open tasks, {dash.doneTasks} done.</p>}
      <h2>Client directory</h2>
      <label>Search clients <input value={query} onChange={(e) => setQuery(e.target.value)} /></label>
      <button onClick={() => void run(async () => setClients(await searchClients(query)))}>Search</button>
      {clients.length === 0 ? <p>No clients found.</p> : (
        <ul>{clients.map((c) => (
          <li key={c.id}>
            <button onClick={() => void run(async () => { setSelected(c.id); setDetail(await getClient(c.id)); })}>
              {c.displayName}</button> ({c.status})
            <button onClick={() => void run(async () => { await archiveClient(c.id); await refresh(); })}>Archive</button>
          </li>))}</ul>)}
      <form onSubmit={(e) => { e.preventDefault(); void run(async () => {
        if (!idemKey.current) idemKey.current = crypto.randomUUID();
        try { await createClient(newClient, false, idemKey.current); }
        catch (err) {
          if (err instanceof Error && err.message.includes('duplicate_candidate')
            && window.confirm('Possible duplicate client. Create anyway?'))
            await createClient(newClient, true, idemKey.current);
          else throw err;
        }
        idemKey.current = ''; setNewClient(''); await refresh();
      }); }}>
        <label>New synthetic client <input value={newClient}
          onChange={(e) => { setNewClient(e.target.value); idemKey.current = ''; }} required /></label>
        <button type="submit">Add client</button>
      </form>
      {detail && (
        <div>
          <h3>{detail.displayName}</h3>
          <h4>Businesses</h4>
          <ul>{detail.businesses.map((b) => <li key={b.id}>{b.legalName}</li>)}</ul>
          <form onSubmit={(e) => { e.preventDefault(); void run(async () => {
            await addBusiness(detail.id, bizName); setBizName(''); await refresh(); }); }}>
            <label>Business legal name <input value={bizName} onChange={(e) => setBizName(e.target.value)} required /></label>
            <button type="submit">Add business</button>
          </form>
          <h4>Contacts</h4>
          <ul>{detail.contacts.map((c) => <li key={c.id}>{c.name}</li>)}</ul>
          <form onSubmit={(e) => { e.preventDefault(); void run(async () => {
            await addContact(detail.id, contactName); setContactName(''); await refresh(); }); }}>
            <label>Contact name <input value={contactName} onChange={(e) => setContactName(e.target.value)} required /></label>
            <button type="submit">Add contact</button>
          </form>
          {detail.businesses[0] && (
            <form onSubmit={(e) => { e.preventDefault(); void run(async () => {
              await addRegistration(detail.businesses[0].id, 'GSTIN', regId); setRegId(''); await refresh(); }); }}>
              <label>Registration identifier <input value={regId} onChange={(e) => setRegId(e.target.value)} required /></label>
              <button type="submit">Add registration</button>
            </form>)}
          {role === 'ADMIN' && staff.length > 0 && (
            <div>
              <h4>Client access grants</h4>
              <ul>{staff.map((s) => (
                <li key={s.id}>{s.username} ({s.role})
                  <button onClick={() => void run(async () => { await grantClient(detail.id, s.id, 'READ'); })}>Grant READ</button>
                  <button onClick={() => void run(async () => { await grantClient(detail.id, s.id, 'WRITE'); })}>Grant WRITE</button>
                  <button onClick={() => void run(async () => { await revokeGrant(detail.id, s.id); })}>Revoke</button>
                </li>))}</ul>
            </div>)}
        </div>)}
      <h2>Tasks</h2>
      {tasks.length === 0 ? <p>No tasks.</p> : (
        <ul>{tasks.map((t) => (
          <li key={t.id}>{t.title} — {t.status}
            {t.status === 'OPEN' && (
              <button onClick={() => void run(async () => { await completeTask(t.id); await refresh(); })}>
                Complete</button>)}
          </li>))}</ul>)}
      <form onSubmit={(e) => { e.preventDefault(); void run(async () => {
        await createTask(newTask); setNewTask(''); await refresh(); }); }}>
        <label>New task <input value={newTask} onChange={(e) => setNewTask(e.target.value)} required /></label>
        <button type="submit">Add task</button>
      </form>
      {role === 'ADMIN' && (
        <div><h2>Staff</h2>
          <ul>{staff.map((s) => <li key={s.id}>{s.username} — {s.role}</li>)}</ul></div>)}
    </section>
  );
}
