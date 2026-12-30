import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Loader2 } from 'lucide-react';
import Button from '../../../../components/ui/Button';
import StatusBadge from '../../../../components/ui/StatusBadge';
import api from '../../../../services/apiClient';
import { useToast } from '../../../../hooks/useToast';

export default function DuplicatePanel({ check }) {
  const [busy, setBusy] = useState('');
  const [error, setError] = useState('');
  const navigate = useNavigate();
  const { toast } = useToast();
  const { current, checking, note, setNote } = check;
  if (checking) return <p role="status" className="mt-4 flex gap-2 text-sm"><Loader2 size={18} className="animate-spin"/> Checking for similar existing complaints...</p>;
  if (!current) return null;
  async function support(id) {
    check.setSupporting(true);
    setBusy(id);
    setError('');
    try {
      await api.post('/complaints/' + id + '/support');
      toast.success('You’re following ' + id + '. No new complaint was created.');
      navigate('/student/supported');
    } catch (e) { setError(e.message); }
    finally { setBusy(''); check.setSupporting(false); }
  }
  if (current.failed) return <p role="alert" className="my-4 text-sm text-amber-800">The duplicate check failed. Your draft is saved on this page. You can still submit it.</p>;
  return <section aria-live="polite" className="mt-4 space-y-3 rounded-xl border border-amber-200 bg-amber-50 p-4 text-sm">
    {current.degraded && <p>Advanced similarity is limited. Available evidence was used.</p>}
    {!!current.matches.length && <>
      <h3 className="text-base font-bold">Similar Complaints Found</h3>
      <p>An issue similar to yours may have already been reported. You can support an existing complaint or continue submitting a new one.</p>
      {current.matches.map(({ complaint: c, evidence }) => <article key={c.id} className="space-y-2 rounded-lg bg-white p-3 break-words">
        <div className="flex flex-wrap justify-between gap-2 text-xs font-semibold"><span>{c.id}</span>
          <span className="text-amber-800">{evidence.level === 'HIGH_MATCH' ? 'High Match' : 'Possible Match'} · {evidence.score}/100</span></div>
        <h4 className="font-bold">{c.title}</h4>
        <p>{c.category} · {c.location}</p>
        <StatusBadge status={c.status} />
        <p className="text-xs">Reported {new Date(c.created).toLocaleDateString()} · {c.supporters} supporters</p>
        <p className="text-xs text-slate-600">{evidence.reasons.join(' · ')}</p>
        <details><summary className="cursor-pointer font-semibold text-primary-700">View Complaint</summary>
          <p className="py-2">Last update {new Date(c.updated || c.created).toLocaleString()}</p>
          {c.own ? <a className="underline" href={'/student/complaints/' + c.id} target="_blank" rel="noreferrer">Open my report and evidence</a> : <p>Reporter details and photos are private.</p>}
        </details>
        {c.own || c.supported ? <p>{c.own ? 'Your report' : 'Already following'}</p> :
          <Button type="button" size="sm" disabled={!!busy} loading={busy === c.id} onClick={() => support(c.id)}>Support Existing Complaint</Button>}
      </article>)}
      {error && <p role="alert">{error}</p>}
      <label className="block">How is your issue different? (optional)
        <textarea className="input-base mt-1 w-full" maxLength={500} value={note} onChange={e => setNote(e.target.value)} />
      </label>
    </>}
  </section>;
}
