import { DuplicateMetrics } from '../Duplicates';
import { useState, useEffect } from 'react';
import {
  BarChart, Bar, ResponsiveContainer, XAxis, YAxis, Tooltip, CartesianGrid, Legend
} from 'recharts';
import { RotateCcw, CheckCircle, Clock } from 'lucide-react';
import { PredictLiteSummary } from './PredictLite';
import Card from '../../components/ui/Card';
import ErrorState from '../../components/ui/ErrorState';
import { getResolutionTargetHours, resolutionHours } from '../../utils/sla';
import { getAllComplaintsRaw } from '../../services/complaintService';
import { STATUSES } from '../../constants/statuses';
import { DEPARTMENT_META } from '../../constants/departments';

export default function AdminAnalytics() {
  const [complaints, setComplaints] = useState(null);
  const [error, setError] = useState('');

  const [attempt, setAttempt] = useState(0);
  useEffect(() => {
    let current = true;
    getAllComplaintsRaw().then(rows => {
      if (current) setComplaints(rows.filter(c => !c.canonical));
    }).catch(err => {
      if (current) setError(err.message);
    });
    return () => { current = false; };
  }, [attempt]);

  if (error) return <ErrorState message={error} onRetry={() => { setError(''); setAttempt(n => n + 1); }} />;
  if (!complaints) return <p role="status">Loading analytics…</p>;
  if (!complaints.length) return (
    <div className="space-y-4">
    <Card className="p-6">
      <h1 className="text-xl font-bold text-slate-900">Maintenance Analytics</h1>
      <p className="mt-2 text-sm text-slate-600">No complaints yet. Charts will appear after the first report.</p>
    </Card>
    <DuplicateMetrics />
      <PredictLiteSummary />
    </div>
  );

  const resolved = complaints.filter(c => [STATUSES.RESOLVED, STATUSES.VERIFIED].includes(c.status));
  const reopened = complaints.filter(c => c.status === STATUSES.REOPENED || c.timeline.some(event => event.status === STATUSES.REOPENED));
  const everResolved = new Set([...resolved, ...reopened]);
  const percentage = (count, total) => total ? Math.round(count / total * 100) + '%' : 'Unavailable';
  const distCounts = { '< 4h': 0, '4–24h': 0, '24–48h': 0, '> 48h': 0 };
  let timed = 0, onTime = 0;
  for (const complaint of resolved) {
    const hours = resolutionHours(complaint);
    if (hours === null) continue;
    timed++;
    if (hours <= getResolutionTargetHours(complaint.priority)) onTime++;
    const tier = hours < 4 ? '< 4h' : hours <= 24 ? '4–24h' : hours <= 48 ? '24–48h' : '> 48h';
    distCounts[tier]++;
  }
  const resolutionDistData = Object.entries(distCounts).map(([tier, count]) => ({ tier, count }));

  const deptStats = Object.entries(DEPARTMENT_META).map(([key, meta]) => {
    const records = complaints.filter(c => c.department === key && c.status !== STATUSES.REJECTED);
    const completed = records.filter(c => [STATUSES.RESOLVED, STATUSES.VERIFIED].includes(c.status)).length;
    return { department: meta.shortLabel, resolved: completed, backlog: records.length - completed };
  }).filter(row => row.resolved || row.backlog);

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold text-slate-900 tracking-tight">Maintenance Analytics</h1>
        <p className="text-sm text-slate-500 mt-1">
          Review complaint resolution times and departmental workloads.
        </p>
      </div>

      <DuplicateMetrics />
      <PredictLiteSummary />

      {/* High-level KPI summary */}
      <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
        <Card className="p-4 flex items-center gap-4">
          <div className="p-2.5 rounded-xl bg-emerald-50 text-emerald-600"><CheckCircle className="w-6 h-6" /></div>
          <div>
            <div className="text-xs font-semibold text-slate-500">Overall Resolution Ratio</div>
            <div className="text-2xl font-bold text-slate-900">
              {percentage(resolved.length, complaints.length)}
            </div>
          </div>
        </Card>
        <Card className="p-4 flex items-center gap-4">
          <div className="p-2.5 rounded-xl bg-orange-50 text-orange-600"><RotateCcw className="w-6 h-6" /></div>
          <div>
            <div className="text-xs font-semibold text-slate-500">Student Reopen Rate</div>
            <div className="text-2xl font-bold text-slate-900">{percentage(reopened.length, everResolved.size)}</div>
          </div>
        </Card>
        <Card className="p-4 flex items-center gap-4">
          <div className="p-2.5 rounded-xl bg-indigo-50 text-indigo-600"><Clock className="w-6 h-6" /></div>
          <div>
            <div className="text-xs font-semibold text-slate-500">Resolved within SLA</div>
            <div className="text-2xl font-bold text-slate-900">{percentage(onTime, timed)}</div>
          </div>
        </Card>
      </div>

      {/* Charts Grid */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        {/* Resolution Time Distribution */}
        <Card className="p-5">
          <div className="flex items-center justify-between mb-4">
            <div>
              <h3 className="text-sm font-semibold text-slate-800">Resolution Time Distribution</h3>
              <p className="text-xs text-slate-500">Time from report to resolution</p>
            </div>
          </div>
          {timed === 0 ? <p className="text-sm text-slate-500">No resolution times recorded yet.</p> : (
            <div className="h-64">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={resolutionDistData} margin={{ top: 10, right: 10, left: -10, bottom: 0 }}>
                  <CartesianGrid strokeDasharray="3 3" vertical={false} stroke="#f1f5f9" />
                  <XAxis dataKey="tier" fontSize={11} />
                  <YAxis fontSize={11} allowDecimals={false} />
                  <Tooltip />
                  <Bar dataKey="count" fill="#6366f1" radius={[4, 4, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </div>
          )}
        </Card>

        {/* Department Throughput & Backlog */}
        <Card className="p-5">
          <div className="flex items-center justify-between mb-4">
            <div>
              <h3 className="text-sm font-semibold text-slate-800">Department Workload vs Resolved</h3>
              <p className="text-xs text-slate-500">Resolved volume compared to active backlog</p>
            </div>
          </div>
          {!deptStats.length ? <p className="text-sm text-slate-500">No department workload recorded yet.</p> : (
            <div className="h-64">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={deptStats} margin={{ top: 10, right: 10, left: -10, bottom: 20 }}>
                  <CartesianGrid strokeDasharray="3 3" vertical={false} stroke="#f1f5f9" />
                  <XAxis dataKey="department" fontSize={11} interval={0} angle={-20} textAnchor="end" />
                  <YAxis fontSize={11} allowDecimals={false} />
                  <Tooltip />
                  <Legend verticalAlign="top" height={36} wrapperStyle={{ fontSize: '11px' }} />
                  <Bar dataKey="resolved" fill="#10b981" name="Resolved Tickets" radius={[4, 4, 0, 0]} />
                  <Bar dataKey="backlog" fill="#f59e0b" name="Active Backlog" radius={[4, 4, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </div>
          )}
        </Card>
      </div>
    </div>
  );
}
