import { useEffect, useState } from 'react';
import Button from '../../../components/ui/Button';
import { ALL_DEPARTMENTS, DEPARTMENT_META } from '../../../constants/departments';
import { getRequestCount, getAccountRequests, reviewAccountRequest, renewInvitation, revokeInvitation } from '../../../services/userService';

const department = code => DEPARTMENT_META[code]?.label || 'Unspecified';
const date = value => new Date(value).toLocaleString();

export default function AccountRequests() {
  const [count, setCount] = useState(null);
  const [rows, setRows] = useState([]);
  const [open, setOpen] = useState(false);
  const [history, setHistory] = useState(false);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    let active = true;
    async function refresh() {
      try {
        const pending = await getRequestCount();
        if (active) setCount(pending);
      } catch {
        if (active) setCount(null);
      }
    }
    refresh();
    const timer = setInterval(refresh, 30000);
    return () => { active = false; clearInterval(timer); };
  }, []);

  async function load(action) {
    setBusy(true);
    setError('');
    try {
      if (action) await action();
      const results = await getAccountRequests();
      setRows(results);
      setCount(results.filter(r => r.status === 'PENDING').length);
      setOpen(true);
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="rounded-2xl border border-primary-100 bg-white p-5 shadow-sm">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h2 className="font-bold text-slate-900">Account Requests
          <span className="ml-2 rounded-full bg-primary-50 px-3 py-1 text-xs text-primary-700" aria-live="polite">
            {count === null ? 'Count unavailable' : count + ' pending'}
          </span>
        </h2>
        <div className="flex gap-2">
          {open && <Button size="sm" variant="outline" onClick={() => setOpen(false)}>Close</Button>}
          <Button size="sm" loading={busy} onClick={() => load()}>{open ? 'Refresh' : 'Review requests'}</Button>
        </div>
      </div>
      {error && <p className="mt-3 text-sm text-rose-700" role="alert">{error}</p>}
      {open && <>
        <div className="my-4 flex gap-2">
          {['Pending', 'Previous requests'].map((text, index) => (
            <Button key={text} size="sm" variant={history === Boolean(index) ? 'primary' : 'outline'}
              onClick={() => setHistory(Boolean(index))}>{text}</Button>
          ))}
        </div>
        {!rows.some(row => (row.status !== 'PENDING') === history) &&
          <p className="text-sm text-slate-500">No requests in this view.</p>}
        {rows.filter(row => (row.status !== 'PENDING') === history).map(row => (
          <details key={row.id} className="border-t border-slate-100 py-3 text-sm text-slate-700 break-words">
            <summary className="cursor-pointer font-medium">
              {row.requested_type === 'ADMIN' ? 'Admin' : row.requested_type === 'STAFF' ? 'Staff' : 'Type unspecified'} · {row.name} · {row.email} · {date(row.created_at)} · {row.status}
            </summary>
            <div className="mt-3 space-y-2 rounded-xl bg-slate-50 p-4">
              <p>Employee ID · {row.employee_id || 'Unspecified'}</p>
              <p>Department · {department(row.department)}</p>
              <p>Designation · {row.designation}</p>
              <p className="whitespace-pre-wrap">Reason · {row.reason}</p>
              {history ? <>
                <p>Reviewed on {date(row.reviewed_at)}</p>
                {row.rejection_reason && <p>Rejection reason · {row.rejection_reason}</p>}
                {row.invitation_id && <>
                  <p>{row.assigned_role} · {department(row.assigned_department)}</p>
                  <p>Activation · {row.activation_status} · Email delivery · {row.delivery_status}</p>
                  {['PENDING', 'EXPIRED'].includes(row.activation_status) && <div className="flex flex-wrap gap-2">
                    <Button size="sm" disabled={busy} onClick={() => load(() => renewInvitation(row.invitation_id))}>
                      Renew and email activation
                    </Button>
                    <Button size="sm" variant="outline" disabled={busy} onClick={() => load(() => revokeInvitation(row.invitation_id))}>
                      Revoke activation
                    </Button>
                  </div>}
                </>}
              </> : <Decision row={row} busy={busy} load={load} />}
            </div>
          </details>
        ))}
      </>}
    </section>
  );
}

function Decision({ row, busy, load }) {
  const [action, setAction] = useState('approve');
  function submit(event) {
    event.preventDefault();
    const data = Object.fromEntries(new FormData(event.currentTarget));
    load(() => reviewAccountRequest(row.id, action, data));
  }
  return (
    <form onSubmit={submit} className="grid gap-3 pt-3 sm:grid-cols-2">
      <label className="sm:col-span-2">Decision
        <select className="input-base" value={action} onChange={e => setAction(e.target.value)}>
          <option value="approve">Approve</option><option value="reject">Reject</option><option value="cancel">Cancel request</option>
        </select>
      </label>
      {action === 'approve' && <>
        <label>Assign role
          <select className="input-base" name="role" required defaultValue="">
            <option value="">Select role</option>
            {row.requested_type !== 'ADMIN' && <>
              <option value="STAFF">Staff</option>
              <option value="MAINTENANCE_STAFF">Maintenance Staff</option>
              <option value="DEPARTMENT_STAFF">Department Staff</option>
            </>}
            {row.requested_type !== 'STAFF' && <option value="ADMIN">Administrator</option>}
          </select>
        </label>
        <label>Assign department
          <select className="input-base" name="department" required defaultValue={row.department || ''}>
            <option value="">Select department</option>
            {ALL_DEPARTMENTS.map(code => <option key={code} value={code}>{department(code)}</option>)}
          </select>
        </label>
      </>}
      {action === 'reject' && <label className="sm:col-span-2">Rejection reason
        <textarea className="input-base" name="rejectionReason" required maxLength={500} placeholder="Enter rejection reason" />
      </label>}
      <Button className="justify-self-start" type="submit" disabled={busy}>
        {{approve: 'Approve and prepare activation', reject: 'Reject request', cancel: 'Confirm cancellation'}[action]}
      </Button>
    </form>
  );
}
