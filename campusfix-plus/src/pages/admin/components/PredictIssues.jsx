import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import Card from '../../../components/ui/Card';
import Button from '../../../components/ui/Button';
import Modal from '../../../components/ui/Modal';
import ErrorState from '../../../components/ui/ErrorState';
import usePredictLite from '../../../hooks/usePredictLite';
import { reviewRecommendation } from '../../../services/predictLiteService';
import { categoryName, departmentName, dateLabel } from '../../../utils/predictLite';
import { TrendChart } from './PredictCharts';

const colors = {
  LOW: 'bg-green-100 text-green-800',
  MODERATE: 'bg-yellow-100 text-yellow-900',
  HIGH: 'bg-orange-100 text-orange-800',
  CRITICAL: 'bg-red-100 text-red-800',
};
const sections = {
  hotspots: ['Maintenance hotspots', 'No high-risk maintenance hotspots were identified.'],
  'recurring-issues': ['Recurring issues', 'No recurring maintenance issues were identified.'],
  recommendations: ['Preventive recommendations', 'No recommendations match these filters.'],
};
export const control = 'h-10 w-full min-w-0 rounded-lg border border-slate-300 bg-white px-3 text-sm font-normal text-slate-800 focus:border-primary-500 focus:ring-2 focus:ring-primary-100';

function Badge({ risk }) {
  return <span className={'inline-block rounded-full px-2 py-1 text-[11px] font-bold ' + colors[risk]}>{risk}</span>;
}

function Pager({ data, onChange }) {
  const { page, size, total } = data;
  if (total <= size && !page) return null;
  return <div className="mt-3 flex flex-wrap items-center justify-end gap-2 text-xs text-slate-600">
    <span>{total} results · Page {page + 1} of {Math.max(1, Math.ceil(total / size))}</span>
    <Button variant="outline" size="xs" disabled={!page} onClick={() => onChange(page - 1)}>Previous</Button>
    <Button variant="outline" size="xs" disabled={(page + 1) * size >= total} onClick={() => onChange(page + 1)}>Next</Button>
  </div>;
}

function Review({ issue, onSaved }) {
  const [dismissing, setDismissing] = useState(false);
  const [reason, setReason] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  async function save(status) {
    setBusy(true);
    setError('');
    try {
      await reviewRecommendation(issue, status, status === 'DISMISSED' ? reason.trim() : undefined);
      onSaved();
    } catch (err) {
      setBusy(false);
      setError(err.message);
    }
  }
  return <div className="space-y-3 rounded-xl bg-slate-50 p-4">
    <p className="text-xs font-semibold text-slate-700">Review status · {issue.reviewStatus} {issue.reviewedAt && dateLabel(issue.reviewedAt)}</p>
    {issue.reason && <p className="break-words text-sm text-slate-700">{issue.reason}</p>}
    {error && <p role="alert" className="text-sm text-red-700">{error}</p>}
    {['OPEN', 'ACKNOWLEDGED'].includes(issue.reviewStatus) && (dismissing
      ? <form className="space-y-2" onSubmit={e => { e.preventDefault(); save('DISMISSED'); }}>
        <label className="block text-sm font-medium">Dismissal reason
          <textarea className={control + ' mt-1 min-h-20 py-2'} required maxLength={500} value={reason} onChange={e => setReason(e.target.value)} />
        </label>
        <Button size="sm" type="submit" variant="danger" disabled={busy || !reason.trim()}>Confirm dismissal</Button>
        <Button size="sm" type="button" variant="ghost" disabled={busy} onClick={() => setDismissing(false)}>Cancel</Button>
      </form>
      : <div className="flex flex-wrap gap-2">
        {issue.reviewStatus === 'OPEN' && <Button size="sm" variant="outline" disabled={busy} onClick={() => save('ACKNOWLEDGED')}>Acknowledge</Button>}
        <Button size="sm" disabled={busy} onClick={() => save('REVIEWED')}>Mark reviewed</Button>
        <Button size="sm" variant="ghost" disabled={busy} onClick={() => setDismissing(true)}>Dismiss</Button>
      </div>)}
  </div>;
}

function Details({ id, filters, staff, close, onSaved }) {
  const [page, setPage] = useState(0);
  const { data, error, retry } = usePredictLite('recommendations/' + id, { ...filters, page, size: 5 });
  const issue = data?.issue;
  return <Modal open onClose={close} title="Maintenance details" size="xl">
    {error ? <ErrorState message={error} onRetry={retry} /> : !issue ? <p role="status">Loading complaint history…</p> :
      <div className="space-y-4 break-words text-sm text-slate-700">
        <div className="space-y-2">
          <Badge risk={issue.riskLevel} />
          <h3 className="font-bold text-slate-900">{issue.location}</h3>
          <p>Category · {categoryName(issue.category)}</p>
          <p>Department · {departmentName(issue.department)}</p>
          <p>{issue.riskExplanation}</p>
          <p className="rounded-xl bg-indigo-50 p-3 text-indigo-950">{issue.recommendation}</p>
        </div>
        {!staff && <Review issue={issue} onSaved={onSaved} />}
        <div>
          <h3 className="font-semibold">Supporting complaints · {issue.analysisWindowDays} days</h3>
          <p className="mt-1 text-xs text-slate-500">First {dateLabel(issue.firstComplaint)} · Latest {dateLabel(issue.latestComplaint)}</p>
          {data.history.items.map(record => (
            <div key={record.id} className="mt-2 border-t border-slate-100 pt-2 text-xs">
              <Link to={(staff ? '/staff/tasks/' : '/admin/complaints/') + encodeURIComponent(record.id)}
                className="font-semibold text-primary-700 hover:underline">{record.id}</Link>
              <p>{dateLabel(record.createdAt)} · {record.status.replaceAll('_', ' ')} · {departmentName(record.department)}</p>
              {(record.resolutions.length > 0 || record.resolvedAt) &&
                <p>Resolution history · {(record.resolutions.length ? record.resolutions : [record.resolvedAt]).map(dateLabel).join(', ')}</p>}
            </div>
          ))}
          <Pager data={data.history} onChange={setPage} />
        </div>
        <div><h3 className="font-semibold">Complaint frequency · Selected period</h3><TrendChart trend={data.trend} /></div>
      </div>}
  </Modal>;
}

export default function PredictIssues({ filters, revision, refresh, data: overview }) {
  const [section, setSection] = useState('hotspots');
  const [search, setSearch] = useState('');
  const [options, setOptions] = useState({ page: 0, sort: 'risk' });
  const [selected, setSelected] = useState(null);
  const [notice, setNotice] = useState('');
  const staff = Boolean(overview.staffScope);
  const update = change => setOptions(prev => ({ ...prev, page: 0, ...change }));
  useEffect(() => {
    const timer = setTimeout(() => setOptions(prev => prev.q === search.trim() ? prev : { ...prev, q: search.trim(), page: 0 }), 300);
    return () => clearTimeout(timer);
  }, [search]);
  const { data, error, retry } = usePredictLite(section, { ...filters, ...options }, revision);
  const recommendations = section === 'recommendations';
  return <Card>
    <div className="flex flex-wrap gap-2">
      {Object.entries(sections).map(([key, [label]]) =>
        <Button key={key} size="sm" aria-pressed={key === section} variant={key === section ? 'primary' : 'ghost'}
          onClick={() => { setSection(key); update({ risk: '' }); }}>{label}</Button>)}
    </div>
    <p className="mt-3 text-xs text-slate-600">
      Rolling {overview.riskDays} days · {section === 'hotspots' ? 'High and critical priority groups' :
        recommendations ? 'Advisory actions for all groups, including routine monitoring' :
          'At least ' + overview.recurringThreshold + ' complaints at the same location in one category'}
    </p>
    <div className="my-4 grid gap-2 sm:grid-cols-3">
      <input className={control} type="search" placeholder="Search issues" aria-label="Search issues" maxLength={200}
        value={search} onChange={e => setSearch(e.target.value)} />
      <select className={control} aria-label="Maintenance risk" value={options.risk || ''} onChange={e => update({ risk: e.target.value })}>
        <option value="">All risk levels</option>
        {(section === 'hotspots' ? ['HIGH', 'CRITICAL'] : Object.keys(colors)).map(key => <option key={key}>{key}</option>)}
      </select>
      <select className={control} aria-label="Sort issues" value={options.sort} onChange={e => update({ sort: e.target.value })}>
        <option value="risk">Highest risk first</option><option value="count">Most complaints</option>
        <option value="latest">Most recent</option><option value="location">Location A–Z</option>
      </select>
    </div>
    {notice && <p role="status" className="my-2 text-sm text-green-800">{notice}</p>}
    {error ? <ErrorState message={error} onRetry={retry} /> : !data ? <p role="status">Loading issues…</p> : <>
      {!data.items.length ? <p className="py-6 text-center text-sm text-slate-500">{sections[section][1]}</p> :
        <div className="overflow-x-auto">
          <table className="w-full text-left text-xs text-slate-700">
            <thead className="bg-slate-50 text-slate-600">
              <tr>{['Campus location', 'Category', 'Count', 'Risk', 'Department', 'Latest report', 'Recommended action', 'Details'].map(label =>
                <th key={label} className="p-3">{label}</th>)}</tr>
            </thead>
            <tbody>{data.items.map(issue => (
              <tr key={issue.id} className="border-t border-slate-100 align-top hover:bg-slate-50">
                <th className="min-w-36 max-w-56 break-words p-3">{issue.location}</th>
                <td className="p-3">{categoryName(issue.category)}</td>
                <td className="p-3 font-semibold">{issue.complaintCount}</td>
                <td className="p-3"><Badge risk={issue.riskLevel} /></td>
                <td className="p-3">{departmentName(issue.department)}</td>
                <td className="whitespace-nowrap p-3">{dateLabel(issue.latestComplaint)}</td>
                <td className="min-w-44 p-3">{recommendations ? <>
                  <p className="font-medium">{issue.recommendation}</p>
                  <p className="mt-1 text-slate-500">{issue.riskExplanation}</p>
                  {!staff && <p className="mt-2 font-semibold">{issue.reviewStatus}</p>}
                </> : issue.action}</td>
                <td className="p-3"><button className="whitespace-nowrap font-semibold text-primary-700 hover:underline"
                  onClick={() => { setNotice(''); setSelected(issue.id); }}>View details</button></td>
              </tr>
            ))}</tbody>
          </table>
        </div>}
      <Pager data={data} onChange={page => update({ page })} />
    </>}
    {selected && <Details id={selected} filters={filters} staff={staff} close={() => setSelected(null)}
      onSaved={() => { setSelected(null); setNotice('Recommendation updated.'); refresh(); }} />}
  </Card>;
}
