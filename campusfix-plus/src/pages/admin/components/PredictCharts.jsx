import {
  BarChart, Bar, LineChart, Line, XAxis, YAxis, CartesianGrid, Tooltip, Legend, ResponsiveContainer,
} from 'recharts';
import Card from '../../../components/ui/Card';
import { categoryName, departmentName, dateLabel } from '../../../utils/predictLite';

function comparisonLabel({ current, previous, direction, percentageChange }) {
  if (percentageChange == null) return current + ' vs ' + previous + ' · Insufficient data';
  return current + ' vs ' + previous + ' · ' + direction.toLowerCase() + ' (' + (percentageChange > 0 ? '+' : '') + percentageChange + '%)';
}

export function TrendChart({ trend }) {
  return <>
    <p className="mt-2 text-sm font-semibold text-slate-700">{comparisonLabel(trend.comparison)}</p>
    <p className="mb-3 text-xs text-slate-500">Compared with {trend.previousFrom} – {trend.previousTo}</p>
    {!trend.comparison.current && !trend.comparison.previous
      ? <p className="text-sm text-slate-500">No reports in either period.</p>
      : <div className="h-52">
        <ResponsiveContainer width="100%" height="100%">
          <LineChart data={trend.points} margin={{ right: 16, left: -20, top: 10 }}>
            <CartesianGrid vertical={false} stroke="#e2e8f0" />
            <XAxis dataKey="date" minTickGap={26} fontSize={11} tickFormatter={d => dateLabel(d).slice(0, -5)} />
            <YAxis allowDecimals={false} fontSize={11} />
            <Tooltip labelFormatter={dateLabel} />
            <Line dataKey="count" name="Complaints" stroke="#4f46e5" strokeWidth={2.5} dot={trend.points.length < 15} />
          </LineChart>
        </ResponsiveContainer>
      </div>}
  </>;
}

function Bars({ rows, series }) {
  if (!rows.length || !rows.some(row => series.some(([key]) => row[key]))) {
    return <p className="mt-6 text-sm text-slate-500">No matching groups in this period.</p>;
  }
  return (
    <div className="mt-3" style={{ height: Math.max(230, rows.length * 38 + 55) }}>
      <ResponsiveContainer width="100%" height="100%">
        <BarChart data={rows} layout="vertical" margin={{ right: 12 }}>
          <CartesianGrid horizontal={false} stroke="#e2e8f0" />
          <XAxis type="number" allowDecimals={false} fontSize={11} />
          <YAxis dataKey="name" type="category" width={98} fontSize={11} interval={0} />
          <Tooltip />
          {series.length > 1 && <Legend wrapperStyle={{ fontSize: 12 }} />}
          {series.map(([key, label, color]) => (
            <Bar key={key} dataKey={key} name={label} fill={color} maxBarSize={22} radius={[0, 4, 4, 0]} />
          ))}
        </BarChart>
      </ResponsiveContainer>
    </div>
  );
}

export default function PredictCharts({ data }) {
  const { departments, categories, trend, summary, riskDays } = data;
  const history = data.from + ' – ' + data.to + ' · UTC';
  const riskPeriod = 'Rolling ' + riskDays + ' days';
  const heading = 'text-sm font-bold text-slate-800';
  const hint = 'mt-1 text-xs text-slate-500';
  return <>
    <div className="grid grid-cols-1 gap-4 xl:grid-cols-2">
      <Card className="min-w-0">
        <h2 className={heading}>Complaint Frequency Trend</h2>
        <p className={hint}>{history}</p>
        <TrendChart trend={trend} />
      </Card>
      <Card className="min-w-0">
        <h2 className={heading}>Frequently Reported Categories</h2>
        <p className={hint}>{history}</p>
        <Bars rows={categories.map(c => ({ name: categoryName(c.category), count: c.complaintCount }))}
          series={[['count', 'Complaints', '#0d9488']]} />
      </Card>
      <Card className="min-w-0">
        <h2 className={heading}>Department Risk Analysis</h2>
        <p className={hint}>{riskPeriod} · Location and category groups</p>
        <Bars rows={departments.map(d => ({ name: departmentName(d.department), ...d.risk }))}
          series={[['recurringIssues', 'Recurring', '#6366f1'], ['hotspots', 'High or critical', '#ea580c']]} />
      </Card>
      <Card className="min-w-0">
        <h2 className={heading}>Risk Distribution</h2>
        <p className={hint}>{riskPeriod} · Maintenance priority by group</p>
        <Bars rows={Object.entries(summary.distribution).map(([name, count]) => ({ name, count }))}
          series={[['count', 'Groups', '#4f46e5']]} />
      </Card>
    </div>
    <Card>
      <h2 className={heading}>Department insights</h2>
      <p className={hint}>Volumes compare the selected and preceding periods. Locations and inspections use the rolling {riskDays} days.</p>
      <div className="mt-4 overflow-x-auto">
        <table className="w-full whitespace-nowrap text-left text-xs">
          <thead className="text-slate-500"><tr>
            {['Department', 'Reports', 'Resolved', 'Open', 'Trend', 'Recurring groups', 'High locations', 'Critical locations', 'Inspections'].map(label =>
              <th key={label} className="p-2">{label}</th>)}
          </tr></thead>
          <tbody>{departments.map(d => (
            <tr key={d.department} className="border-t border-slate-100">
              <th className="p-2">{departmentName(d.department)}</th>
              {[d.total, d.resolved, d.unresolved, comparisonLabel(d.trend), d.risk.recurringIssues,
                d.highLocations, d.criticalLocations, d.risk.recommendedInspections].map((value, i) =>
                <td key={i} className="p-2">{value}</td>)}
            </tr>
          ))}</tbody>
        </table>
      </div>
    </Card>
  </>;
}
