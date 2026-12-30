import { useState } from 'react';
import { Link } from 'react-router-dom';
import { ClipboardCheck, MapPin, Radar, RefreshCw, Repeat2 } from 'lucide-react';
import { CAMPUS, findBuilding } from '../../constants/campus';
import { CATEGORY_META } from '../../constants/categories';
import { DEPARTMENT_META } from '../../constants/departments';
import { useAuth } from '../../hooks/useAuth';
import usePredictLite from '../../hooks/usePredictLite';
import Card from '../../components/ui/Card';
import Button from '../../components/ui/Button';
import ErrorState from '../../components/ui/ErrorState';
import PredictCharts from './components/PredictCharts';
import { departmentName, categoryName } from '../../utils/predictLite';
import PredictIssues, { control } from './components/PredictIssues';

const metrics = [
  ['recurringIssues', 'Recurring Issues', Repeat2, 'bg-indigo-50 text-indigo-700'],
  ['highRiskLocations', 'High-Risk Locations', MapPin, 'bg-orange-50 text-orange-700'],
  ['hotspots', 'Maintenance Hotspots', Radar, 'bg-red-50 text-red-700'],
  ['recommendedInspections', 'Recommended Inspections', ClipboardCheck, 'bg-teal-50 text-teal-700'],
];
const initial = { days: '30', bucket: 'DAILY', building: '', floor: '', room: '', category: '', department: '' };
const empty = 'Not enough complaint history is available to generate preventive maintenance insights.';

function Filters({ staff, onChange }) {
  const [form, setForm] = useState(initial);
  const building = findBuilding(form.building);
  const [today] = useState(() => new Date().toISOString().slice(0, 10));
  const update = (name, value) => setForm(prev => ({ ...prev, [name]: value,
    ...(name === 'building' && { floor: '', room: '' }), ...(name === 'floor' && { room: '' }) }));
  function select(name, label, options, disabled = false) {
    return <label className="min-w-0 text-xs font-semibold text-slate-600">{label}
      <select name={name} className={control + ' mt-1 disabled:bg-slate-50'} value={form[name]} disabled={disabled}
        onChange={e => update(name, e.target.value)}>
        {Object.entries(options).map(([value, text]) => <option key={value} value={value}>{text}</option>)}
      </select>
    </label>;
  }
  function apply(event) {
    event.preventDefault();
    const { days, from, to, ...filters } = form;
    onChange({ ...filters, room: filters.room.trim().toUpperCase(), ...(days === 'custom' ? { from, to } : { days }) });
  }
  return <Card padding="sm">
    <form className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4" onSubmit={apply}>
      {select('days', 'Historical period', { 7: 'Last 7 days', 30: 'Last 30 days', 90: 'Last 90 days', custom: 'Custom dates' })}
      {form.days === 'custom' && ['from', 'to'].map(key =>
        <label key={key} className="text-xs font-semibold text-slate-600">{key === 'from' ? 'From (UTC)' : 'Through (UTC)'}
          <input className={control + ' mt-1'} name={key} type="date" required max={today} min={key === 'to' ? form.from : undefined}
            value={form[key] || ''} onChange={e => update(key, e.target.value)} />
        </label>)}
      {select('bucket', 'Trend interval', { DAILY: 'Daily', WEEKLY: 'Weekly', MONTHLY: 'Monthly' })}
      {!staff && select('department', 'Department', { '': 'All departments', ...Object.fromEntries(
        Object.entries(DEPARTMENT_META).map(([id, d]) => [id, d.label])), UNASSIGNED: 'Unassigned' })}
      {select('category', 'Category', { '': 'All categories', ...Object.fromEntries(
        Object.entries(CATEGORY_META).map(([id, c]) => [id, c.label])) })}
      {select('building', 'Campus location', { '': 'All locations', ...Object.fromEntries(CAMPUS.buildings.map(b => [b.id, b.name])) })}
      {building?.floors.length > 0 && <>
        {select('floor', 'Floor', { '': 'All floors', ...Object.fromEntries(building.floors.map(f => [f.id, f.label])) })}
        <label className="min-w-0 text-xs font-semibold text-slate-600">Room number
          <input className={control + ' mt-1'} name="room" maxLength={32} placeholder="All rooms"
            value={form.room} onChange={e => update('room', e.target.value)} />
        </label>
      </>}
      <div className="flex items-end gap-1">
        <Button type="submit">Apply filters</Button>
        <Button type="button" variant="ghost" onClick={() => { setForm(initial); onChange(initial); }}>Reset</Button>
      </div>
    </form>
  </Card>;
}

function LocationCounts({ filters, revision }) {
  const [level, setLevel] = useState('BUILDING');
  const [page, setPage] = useState(0);
  const { data, error, retry } = usePredictLite('frequency', { ...filters, level, page, size: 10 }, revision);
  return <Card>
    <div className="mb-3 flex flex-wrap items-center justify-between gap-3">
      <h2 className="text-sm font-bold">Location frequency · Selected period</h2>
      <select className={control + ' max-w-56'} value={level} aria-label="Location level"
        onChange={e => { setLevel(e.target.value); setPage(0); }}>
        <option value="BUILDING">Building</option><option value="FLOOR">Floor</option>
        <option value="ROOM">Room or area</option><option value="SPECIFIC">Specific spot</option>
      </select>
    </div>
    {error ? <ErrorState message={error} onRetry={retry} /> : !data ? <p role="status">Loading locations…</p> :
      <>
        {!data.length && <p className="text-sm text-slate-500">No more locations in this period.</p>}
        {data.map((row, i) => <div key={i} className="flex justify-between gap-3 border-t border-slate-100 py-2 text-sm">
          <span className="break-words">{row.location} · {categoryName(row.category)}</span><strong>{row.complaintCount}</strong>
        </div>)}
        {(page > 0 || data.length === 10) && <div className="mt-2 flex justify-end gap-2">
          <Button variant="outline" size="xs" onClick={() => setPage(page - 1)} disabled={!page}>Previous</Button>
          <Button variant="outline" size="xs" onClick={() => setPage(page + 1)} disabled={data.length < 10}>Next</Button>
        </div>}
      </>}
  </Card>;
}

export function PredictLiteSummary() {
  const { data, error, retry } = usePredictLite('overview', {});
  return <Card padding="sm">
    <Link className="text-sm font-bold text-primary-700 hover:underline" to="/admin/predict-lite">Predict-Lite →</Link>
    {error ? <button className="ml-3 text-sm" onClick={retry}>Insights unavailable · Retry</button> :
      <p className="mt-1 text-sm text-slate-600">{!data ? 'Loading preventive insights…' :
        data.riskDays + ' days · ' + data.summary.recurringIssues + ' recurring issues · ' + data.summary.hotspots +
          ' hotspots · ' + data.summary.recommendedInspections + ' recommended inspections'}</p>}
  </Card>;
}

export default function PredictLite() {
  const { role } = useAuth();
  const staff = !['ADMIN', 'SUPER_ADMIN'].includes(role);
  const [filters, setFilters] = useState(initial);
  const [revision, setRevision] = useState(0);
  const refresh = () => setRevision(n => n + 1);
  const { data, error, retry, loading } = usePredictLite('overview', filters, revision);
  const hasRisk = data && Object.values(data.summary.distribution).some(Boolean);
  return <div className="space-y-5">
    <header className="flex flex-wrap items-center justify-between gap-3">
      <div>
        <h1 className="text-2xl font-bold tracking-tight">Predict-Lite</h1>
        <p className="mt-1 text-sm text-slate-600">Identify recurring campus issues and take preventive maintenance action.</p>
      </div>
      <div className="flex flex-wrap items-center gap-3">
        {data && <p className="text-xs text-slate-500">Last updated {new Date(data.updatedAt).toLocaleString()}</p>}
        <Button variant="outline" icon={RefreshCw} onClick={refresh} loading={loading}>Refresh</Button>
      </div>
    </header>
    <Filters staff={staff} onChange={setFilters} />
    {error ? <ErrorState message={error} onRetry={retry} /> : !data ? <p role="status">Loading preventive maintenance insights…</p> :
      <>
        <div className="space-y-1 text-sm">
          <h2 className="font-semibold">Rolling {data.riskDays}-day risk assessment · {data.riskFrom} – {data.riskTo} UTC</h2>
          <p className="text-xs text-slate-600">
            {staff && departmentName(data.staffScope) + ' · Read only. '}
            Risk indicates maintenance priority. Historical filters change report totals and trends. Today is still in progress.
          </p>
        </div>
        <div className="grid grid-cols-2 gap-3 xl:grid-cols-4">
          {metrics.map(([key, label, Icon, color]) => (
            <Card key={key} padding="sm" className="flex flex-wrap items-center gap-3">
              <span className={'rounded-xl p-2 ' + color}><Icon size={20} aria-hidden="true" /></span>
              <div><p className="text-xs font-semibold text-slate-600">{label}</p>
                <p className="mt-1 text-2xl font-bold tabular-nums">{data.summary[key]}</p></div>
            </Card>
          ))}
        </div>
        {!data.trend.comparison.current && <Card className="text-center text-sm text-slate-600">{empty}</Card>}
        <PredictIssues key={JSON.stringify(filters)} filters={filters} revision={revision} refresh={refresh} data={data} />
        {(hasRisk || data.trend.comparison.current > 0 || data.trend.comparison.previous > 0) && <PredictCharts data={data} />}
        {data.trend.comparison.current > 0 && <LocationCounts filters={filters} revision={revision} />}
      </>}
  </div>;
}
