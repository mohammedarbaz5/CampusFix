import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import api from '../services/apiClient';
import Button from '../components/ui/Button';
import Card from '../components/ui/Card';
import StatusBadge from '../components/ui/StatusBadge';
import ImageThumbnailWithLightbox from '../components/ui/ImageThumbnailWithLightbox';
import { formatLocation } from '../constants/campus';

function useRecords(url) {
  const [revision, refresh] = useState(0);
  const [result, setResult] = useState({});
  const key = url + ':' + revision;
  useEffect(() => {
    const controller = new AbortController();
    api.get(url, { signal: controller.signal }).then(({ data }) => {
      if (!controller.signal.aborted) setResult({ key, data });
    }).catch(e => {
      if (!controller.signal.aborted) setResult({ key, error: e.message });
    });
    return () => controller.abort();
  }, [url, key]);
  const retry = () => refresh(n => n + 1);
  const current = result.key === key ? result : {};
  const state = current.error ? <p role="alert">{current.error} <Button onClick={retry}>Retry</Button></p> :
    !current.data ? <p role="status">Loading…</p> : null;
  return { data: current.data, state, retry };
}

export function SupportedComplaints({ compact = false }) {
  const { data, state, retry } = useRecords('/complaints/supported');
  const [busy, setBusy] = useState('');
  const [error, setError] = useState('');
  async function withdraw(id) {
    setBusy(id);
    setError('');
    try {
      await api.delete('/complaints/' + id + '/support');
      retry();
    } catch (e) { setError(e.message); }
    finally { setBusy(''); }
  }
  return <section className="space-y-4">
    <div className="flex items-center justify-between gap-2">
      <h2 className="text-lg font-bold">Supported Complaints</h2>
      {compact && <Link className="text-sm text-primary-700" to="/student/supported">View all</Link>}
    </div>
    {state}
    {error && <p role="alert">{error}</p>}
    {data?.length === 0 && <p className="text-sm text-slate-600">Reports you support or follow will appear here.</p>}
    <div className="grid gap-3 md:grid-cols-2">
      {data?.slice(0, compact ? 2 : undefined).map(({ complaint: c, linked }) =>
        <Card key={c.id} className="min-w-0 space-y-2 break-words text-sm">
          <p className="text-xs font-semibold text-slate-500">{c.id} · {c.category}</p>
          <h3 className="font-semibold">{c.title}</h3><StatusBadge status={c.status} />
          <p>{c.location}</p><p>{c.supporters} supporters · Updated {new Date(c.updated || c.created).toLocaleString()}</p>
          {c.resolved && ['RESOLVED','VERIFIED'].includes(c.status) && <p>Resolved {new Date(c.resolved).toLocaleString()}</p>}
          {linked && <p>Following because your report is linked to this issue.</p>}
          {c.supported && <Button variant="outline" size="sm" disabled={!!busy} loading={busy === c.id} onClick={() => withdraw(c.id)}>Withdraw support</Button>}
        </Card>)}
    </div>
  </section>;
}

function Comparison({ pair, refresh }) {
  const [canonical, choose] = useState(pair.canonical || pair.original.id);
  const [reason, setReason] = useState('');
  const [ack, setAck] = useState(false);
  const [busy, setBusy] = useState('');
  const [error, setError] = useState('');
  const pending = pair.state === 'PENDING';
  const reports = [pair.original, pair.incoming];
  const working = reports.some(c => c.assigned_to_name || ['ASSIGNED','IN_PROGRESS'].includes(c.status));
  async function decide(action) {
    setBusy(action);
    setError('');
    try {
      await api.post('/admin/duplicates/' + pair.id + '/' + action, {
        canonical, reason, acknowledgeWork: ack,
        originalVersion: pair.original.updated_at, incomingVersion: pair.incoming.updated_at,
      });
      refresh();
    } catch (e) { setError(e.message); }
    finally { setBusy(''); }
  }
  const action = (value, text, disabled = false) =>
    <Button size="sm" variant={value === 'confirm' ? 'primary' : 'outline'} disabled={disabled || !!busy || !reason.trim()}
      loading={busy === value} onClick={() => decide(value)}>{text}</Button>;
  return <Card className="space-y-4 text-sm">
    <div className="flex flex-wrap items-center gap-2">
      <span className="rounded-full bg-amber-50 px-3 py-1 font-semibold text-amber-900">Similarity {pair.score}/100</span>
      <span>{pair.reasons.join(' · ')}</span><small>{pair.mode}</small>
    </div>
    {pair.explanation && <p className="break-words">Student’s explanation — {pair.explanation}</p>}
    <div className="grid gap-4 lg:grid-cols-2">
      {reports.map(c => <div key={c.id} className="min-w-0 space-y-2 break-words rounded-xl border border-slate-200 p-4">
        <div className="flex flex-wrap justify-between gap-2">
          <Link className="font-semibold text-primary-700" to={'/admin/complaints/' + c.id}>{c.id}</Link>
          <StatusBadge status={c.status} />
        </div>
        <h3 className="font-bold">{c.title}</h3>
        <p>{new Date(c.created_at).toLocaleString()} · {c.category}</p>
        <p>{formatLocation(c.location)}</p>
        <p className="max-h-40 overflow-auto whitespace-pre-wrap">{c.description}</p>
        <p>{[c.department, c.assigned_to_name].filter(Boolean).join(' · ') || 'Unassigned'}</p>
        <div className="flex flex-wrap gap-2">{c.evidence?.map(photo =>
          <ImageThumbnailWithLightbox key={photo.key} src={photo.url || photo.key} alt={photo.name} className="h-20 w-20 rounded-lg" />)}</div>
        {pending && <label className="flex items-center gap-2 font-semibold">
          <input type="radio" name={pair.id} checked={canonical === c.id} onChange={() => choose(c.id)} />Keep as original
        </label>}
        {c.confirmed_duplicate_of && <p>Linked to {c.confirmed_duplicate_of}</p>}
      </div>)}
    </div>
    {pair.reason && <p className="break-words">Review decision — {pair.reason}</p>}
    {(pending || pair.state === 'CONFIRMED') && <>
      {pending && working && <label className="flex items-start gap-2 text-amber-900">
        <input type="checkbox" checked={ack} onChange={e => setAck(e.target.checked)} />
        I reviewed current assignments. Pause further work on the duplicate and preserve its assignment history.
      </label>}
      <label className="block">Decision reason
        <input className="input-base mt-1" required maxLength={500} value={reason} onChange={e => setReason(e.target.value)} />
      </label>
      {error && <p role="alert">{error}</p>}
      <div className="flex flex-wrap gap-3">
        {pending ? <>{action('confirm', 'Confirm duplicate', working && !ack)}{action('reject', 'Mark as separate')}</> :
          action('correct', 'Restore independent complaints')}
      </div>
    </>}
  </Card>;
}

export function DuplicateReviews() {
  const [status, setStatus] = useState('PENDING');
  const [page, setPage] = useState(0);
  const { data, state, retry } = useRecords('/admin/duplicates?state=' + status + '&page=' + page);
  return <section className="space-y-4">
    <h1 className="text-2xl font-bold">Duplicate Complaints</h1>
    <p className="text-sm">Compare the evidence before choosing an original. Similarity scores are suggestions.</p>
    <div className="flex flex-wrap gap-3">
      <select className="input-base max-w-56" aria-label="Review status" value={status} onChange={e => { setStatus(e.target.value); setPage(0); }}>
        {['PENDING','CONFIRMED','SEPARATE','CORRECTED'].map(s => <option key={s}>{s}</option>)}
      </select>
      <Button variant="outline" onClick={retry}>Refresh</Button>
    </div>
    {state}
    {data?.length === 0 && <Card>No complaint pairs in this view.</Card>}
    {data?.map(pair => <Comparison key={pair.id} pair={pair} refresh={retry} />)}
    <div className="flex gap-2"><Button disabled={!page} onClick={() => setPage(page-1)}>Previous</Button>
      <Button disabled={data?.length !== 10} onClick={() => setPage(page+1)}>Next</Button></div>
  </section>;
}

export function DuplicateMetrics() {
  const { data, state } = useRecords('/admin/duplicates/metrics');
  if (state) return state;
  return <Card className="space-y-3 text-sm">
    <Link to="/admin/duplicates" className="font-bold text-primary-700">Duplicate review →</Link>
    <dl className="grid grid-cols-2 gap-3 lg:grid-cols-4">
      {Object.entries({ Reports: data.total, 'Independent incidents': data.total-data.confirmed,
        'Confirmed duplicates': data.confirmed, 'Reports pending review': data.potential,
        'Supported complaints': data.supported, 'Support relationships': data.supports, Decisions: data.decisions,
        'Confirmed / all reports': data.total ? (100*data.confirmed/data.total).toFixed(1)+'%' : '—' })
        .map(([label, value]) => <div key={label}><dt>{label}</dt><dd className="text-xl font-bold">{value}</dd></div>)}
    </dl>
    {!!data.popular.length && <h3 className="font-semibold">Most supported active reports</h3>}
    {data.popular.map(c => <p key={c.id}>{c.id} · {c.title} · {c.supporters} supporters</p>)}
  </Card>;
}
