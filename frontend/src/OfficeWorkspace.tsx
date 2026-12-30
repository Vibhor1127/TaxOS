import { useEffect, useRef, useState } from 'react';
import {
  addBusiness, addContact, addRegistration, archiveBusiness, archiveClient, archiveContact,
  completeTask, createClient, createLinkedTask, createStaff, disableStaff, getClient,
  getDashboard, grantClient, listGrants, listRegistrations, listStaff, listTasks,
  revokeGrant, searchClients, updateClient,
  type ClientRow, type Dashboard, type GrantRow, type RegistrationRow, type StaffRow, type TaskRow,
} from './api';

function friendly(code: string): string {
  if (code.includes('forbidden')) return 'You do not have permission for this action.';
  if (code.includes('identifier_format_invalid'))
    return 'That registration number is not in a valid format. Check each character, including the last one.';
  if (code.includes('duplicate_registration'))
    return 'This registration number is already recorded in the office. Ask the office Admin.';
  if (code.includes('duplicate')) return 'A similar record already exists.';
  if (code.includes('invalid')) return 'Please check the details entered and try again.';
  if (code.includes('last_active_admin')) return 'The last active Admin cannot be disabled.';
  if (code.includes('cannot_disable_self')) return 'You cannot disable your own account.';
  return 'Something went wrong. Please retry; if it persists, contact the office Admin.';
}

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
  const [bizId, setBizId] = useState('');
  const [regs, setRegs] = useState<RegistrationRow[]>([]);
  const [grants, setGrants] = useState<GrantRow[]>([]);
  const [editName, setEditName] = useState('');
  const [taskClient, setTaskClient] = useState('');
  const [taskAssignee, setTaskAssignee] = useState('');
  const [taskPriority, setTaskPriority] = useState('NORMAL');
  const [taskDue, setTaskDue] = useState('');
  const [staffUser, setStaffUser] = useState('');
  const [staffPass, setStaffPass] = useState('');
  const [page, setPage] = useState(0);
  const [clientType, setClientType] = useState('INDIVIDUAL');
  const [regType, setRegType] = useState('GSTIN');
  const detailSeq = useRef(0);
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
    const seq = ++detailSeq.current;
    const [c, tk, d] = await Promise.all([searchClients(query, undefined, page), listTasks(), getDashboard()]);
    if (detailSeq.current !== seq) return;
    setClients(c); setTasks(tk); setDash(d);
    if (selected) { const det = await getClient(selected);
      if (detailSeq.current === seq) setDetail(det); }
  }
  async function run(fn: () => Promise<void>) {
    setError('');
    try { await fn(); } catch (e) { setError(friendly(e instanceof Error ? e.message : '')); }
  }

  const canWrite = detail?.access === 'WRITE';
  if (loading) return <p role="status">Loading office workspace…</p>;
  return (
    <section aria-label="Office workspace">
      {error && <p role="alert">{error}</p>}
      {dash && <p>Dashboard ({dash.role}): {dash.clients} clients, {dash.openTasks} open tasks, {dash.doneTasks} done.</p>}
      <h2>Client directory</h2>
      <label>Search clients <input value={query} onChange={(e) => setQuery(e.target.value)} /></label>
      <button onClick={() => void run(async () => { setPage(0); setClients(await searchClients(query, undefined, 0)); })}>Search</button>
      <div>
        <button disabled={page === 0} onClick={() => void run(async () => {
          const p = page - 1; setPage(p); setClients(await searchClients(query, undefined, p)); })}>Previous page</button>
        <span>Page {page + 1}</span>
        <button disabled={clients.length < 20} onClick={() => void run(async () => {
          const p = page + 1; setPage(p); setClients(await searchClients(query, undefined, p)); })}>Next page</button>
      </div>
      {clients.length === 0 ? <p>No clients found.</p> : (
        <ul>{clients.map((c) => (
          <li key={c.id}>
            <button onClick={() => void run(async () => {
              const seq = ++detailSeq.current;
              setSelected(c.id); setDetail(null); setRegs([]); setGrants([]); setBizName(''); setContactName(''); setRegId(''); setBizId('');
              const d = await getClient(c.id);
              if (detailSeq.current !== seq) return;
              setDetail(d); setEditName(d.displayName);
              if (role === 'ADMIN') { const g = await listGrants(c.id); if (detailSeq.current === seq) setGrants(g); }
            })}>
              {c.displayName}</button> ({c.status})
            {(role === 'ADMIN' || (detail?.id === c.id && canWrite)) && (
              <button onClick={() => void run(async () => { await archiveClient(c.id); await refresh(); })}>Archive</button>)}
          </li>))}</ul>)}
      <form onSubmit={(e) => { e.preventDefault(); void run(async () => {
        if (!idemKey.current) idemKey.current = crypto.randomUUID();
        try { await createClient(newClient, false, idemKey.current, clientType); }
        catch (err) {
          if (err instanceof Error && err.message.includes('duplicate_candidate')
            && window.confirm('Possible duplicate client. Create anyway?'))
            await createClient(newClient, true, idemKey.current, clientType);
          else throw err;
        }
        idemKey.current = ''; setNewClient(''); await refresh();
      }); }}>
        <label>Client type <select value={clientType} onChange={(e) => setClientType(e.target.value)}>
          <option>INDIVIDUAL</option><option>BUSINESS</option><option>TRUST</option><option>OTHER</option>
        </select></label>
        <label>New synthetic client <input value={newClient}
          onChange={(e) => { setNewClient(e.target.value); idemKey.current = ''; }} required /></label>
        <button type="submit">Add client</button>
      </form>
      {detail && (
        <div>
          <h3>{detail.displayName}</h3>
          <p>Your access: {detail.access === 'WRITE' ? 'WRITE (can edit)' : 'READ-only'}</p>
          <form onSubmit={(e) => { e.preventDefault(); void run(async () => {
            await updateClient(detail.id, editName); await refresh(); }); }}>
            <label>Edit client name <input value={editName} onChange={(e) => setEditName(e.target.value)} required /></label>
            <button type="submit" disabled={!canWrite}>Save client</button>
          </form>
          <h4>Businesses</h4>
          <ul>{detail.businesses.map((b) => (
            <li key={b.id}>{b.legalName}
              <button onClick={() => void run(async () => { setBizId(b.id); setRegs(await listRegistrations(b.id)); })}>
                Select business</button>
              <button disabled={!canWrite} onClick={() => void run(async () => { await archiveBusiness(b.id); await refresh(); })}>
                Archive business</button>
            </li>))}</ul>
          {bizId && <div><h4>Registrations (masked)</h4>
            {regs.length === 0 ? <p>No registrations.</p> :
              <ul>{regs.map((r) => <li key={r.id}>{r.regType} ••••{r.identifierLast4} ({r.status})</li>)}</ul>}
          </div>}
          <form onSubmit={(e) => { e.preventDefault(); void run(async () => {
            await addBusiness(detail.id, bizName); setBizName(''); await refresh(); }); }}>
            <label>Business legal name <input value={bizName} onChange={(e) => setBizName(e.target.value)} required /></label>
            <button type="submit" disabled={!canWrite}>Add business</button>
          </form>
          <h4>Contacts</h4>
          <ul>{detail.contacts.map((c) => (
            <li key={c.id}>{c.name}
              <button disabled={!canWrite} onClick={() => void run(async () => { await archiveContact(c.id); await refresh(); })}>
                Archive contact</button>
            </li>))}</ul>
          <form onSubmit={(e) => { e.preventDefault(); void run(async () => {
            await addContact(detail.id, contactName); setContactName(''); await refresh(); }); }}>
            <label>Contact name <input value={contactName} onChange={(e) => setContactName(e.target.value)} required /></label>
            <button type="submit" disabled={!canWrite}>Add contact</button>
          </form>
          {bizId && (
            <form onSubmit={(e) => { e.preventDefault(); void run(async () => {
              await addRegistration(bizId, regType, regId); setRegId(''); setRegs(await listRegistrations(bizId)); await refresh(); }); }}>
              <label>Registration type <select value={regType} onChange={(e) => setRegType(e.target.value)}>
                <option>GSTIN</option><option>PAN</option><option>TAN</option><option>IEC</option><option>OTHER</option>
              </select></label>
              <label>Registration identifier <input value={regId} onChange={(e) => setRegId(e.target.value)} required /></label>
              <button type="submit" disabled={!canWrite}>Add registration</button>
            </form>)}
          {role === 'ADMIN' && staff.length > 0 && (
            <div>
              <h4>Client access grants</h4>
              {grants.length === 0 ? <p>No grants yet.</p> :
                <ul>{grants.map((g, i) => <li key={i}>{g.userId}: {g.permission}</li>)}</ul>}
              <ul>{staff.map((s) => (
                <li key={s.id}>{s.username} ({s.role})
                  <button onClick={() => void run(async () => { await grantClient(detail.id, s.id, 'READ'); setGrants(await listGrants(detail.id)); })}>Grant READ</button>
                  <button onClick={() => void run(async () => { await grantClient(detail.id, s.id, 'WRITE'); setGrants(await listGrants(detail.id)); })}>Grant WRITE</button>
                  <button onClick={() => void run(async () => { await revokeGrant(detail.id, s.id); setGrants(await listGrants(detail.id)); })}>Revoke</button>
                </li>))}</ul>
            </div>)}
        </div>)}
      <h2>Tasks</h2>
      {tasks.length === 0 ? <p>No tasks.</p> : (
        <ul>{tasks.map((t) => (
          <li key={t.id}>{t.title} — {t.status} — {t.priority} — assignee: {staff.find((s) => s.id === t.assigneeId)?.username ?? 'me'}{t.dueDate && t.dueDate !== 'null' ? ` — due ${t.dueDate}` : ''}
            {t.status === 'OPEN' && (
              <button onClick={() => void run(async () => { await completeTask(t.id); await refresh(); })}>
                Complete</button>)}
          </li>))}</ul>)}
      <form onSubmit={(e) => { e.preventDefault(); void run(async () => {
        await createLinkedTask(newTask, taskClient, taskAssignee, taskPriority, taskDue);
        setNewTask(''); await refresh(); }); }}>
        <label>New task <input value={newTask} onChange={(e) => setNewTask(e.target.value)} required /></label>
        <label>Client <select value={taskClient} onChange={(e) => setTaskClient(e.target.value)}>
          <option value="">No client</option>
          {clients.map((c) => <option key={c.id} value={c.id}>{c.displayName}</option>)}
        </select></label>
        <label>Assignee <select value={taskAssignee} onChange={(e) => setTaskAssignee(e.target.value)}>
          <option value="">Myself</option>
          {staff.map((s) => <option key={s.id} value={s.id}>{s.username}</option>)}
        </select></label>
        <label>Priority <select value={taskPriority} onChange={(e) => setTaskPriority(e.target.value)}>
          <option>LOW</option><option>NORMAL</option><option>HIGH</option><option>URGENT</option>
        </select></label>
        <label>Due date <input type="date" value={taskDue} onChange={(e) => setTaskDue(e.target.value)} /></label>
        <button type="submit">Add task</button>
      </form>
      {role === 'ADMIN' && (
        <div><h2>Staff</h2>
          <ul>{staff.map((s) => (
            <li key={s.id}>{s.username} — {s.role} — {s.enabled === false ? 'disabled' : 'enabled'}
              <button onClick={() => void run(async () => {
                if (window.confirm(`Disable ${s.username}? Their sessions will be revoked.`)) {
                  await disableStaff(s.id); setStaff(await listStaff());
                } })}>Disable</button>
            </li>))}</ul>
          <form onSubmit={(e) => { e.preventDefault(); void run(async () => {
            await createStaff(staffUser, staffPass, 'STAFF');
            setStaffUser(''); setStaffPass(''); setStaff(await listStaff()); }); }}>
            <label>Staff username <input value={staffUser} onChange={(e) => setStaffUser(e.target.value)} required /></label>
            <label>Initial password <input type="password" value={staffPass}
              onChange={(e) => setStaffPass(e.target.value)} required /></label>
            <button type="submit">Create staff</button>
          </form>
        </div>)}
    </section>
  );
}
