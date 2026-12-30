import React from 'react';
import { PLANNED_MODULES } from '../../../data/modules';

const PHASES = [
  {
    phase: 'Core',
    title: 'Complaint Management',
    status: 'Available',
    statusBadge: 'bg-emerald-50 text-emerald-700 border-emerald-200',
    deliverables: [
      'Student reports, locations and evidence',
      'Department and staff assignment',
      'SLA tracking, notifications and verification',
      'Role-based access and account approval',
    ],
  },
  {
    phase: 'Photo assistance',
    title: 'Enhanced AI Issue Detector',
    status: 'Limited availability',
    statusBadge: 'bg-indigo-50 text-indigo-700 border-indigo-200',
    deliverables: [
      'Photo quality checks and object detection',
      'Preliminary damage indications',
      'Annotated images and editable suggestions',
      'Check suggestions before submitting',
    ],
  },
  {
    phase: 'Reporting',
    title: 'Duplicate Complaint Detection',
    status: 'Limited availability',
    statusBadge: 'bg-amber-50 text-amber-800 border-amber-200',
    deliverables: ['Text and photo comparisons', 'Follow supported reports', 'Administrator review and corrections'],
  },
  {
    phase: 'Insights',
    title: 'Analytics Dashboard',
    status: 'Partial',
    statusBadge: 'bg-amber-50 text-amber-800 border-amber-200',
    deliverables: [
      'Current complaint and department statistics',
      'Resolution times and reopen rates',
      'Predict-Lite trends and hotspot summaries',
      'Planned statistics for the remaining modules',
    ],
  },
  {
    phase: 'Preventive maintenance',
    title: 'Predict-Lite',
    status: 'Available',
    statusBadge: 'bg-emerald-50 text-emerald-700 border-emerald-200',
    deliverables: ['Recurring complaints and location trends', 'Hotspot alerts and inspection recommendations'],
  },
  {
    phase: 'Next steps',
    title: 'Upcoming modules',
    status: 'Planned',
    statusBadge: 'bg-slate-100 text-slate-700 border-slate-200',
    deliverables: PLANNED_MODULES.map(mod => mod.name),
  },
];

export default function RoadmapSection() {
  return (
    <section className="bg-slate-50 py-16 sm:py-20" aria-labelledby="roadmap-heading">
      <div className="mx-auto max-w-7xl px-4 sm:px-6 lg:px-8">
        
        {/* Header */}
        <div className="mx-auto max-w-3xl text-center">
          <p className="text-xs font-bold uppercase tracking-wider text-primary-600">Service updates</p>
          <h2 id="roadmap-heading" className="mt-2 text-3xl font-extrabold tracking-tight text-slate-900 sm:text-4xl">
            CampusFix+ roadmap
          </h2>
          <p className="mt-4 text-base text-slate-600">
            See what’s available today and what’s planned.
          </p>
        </div>

        {/* Timeline Grid */}
        <div className="mt-14 grid grid-cols-1 gap-6 md:grid-cols-2 lg:grid-cols-3">
          {PHASES.map((p) => {
            return (
              <div
                key={p.phase}
                className="flex flex-col justify-between rounded-2xl border border-slate-200 bg-white p-6 shadow-sm transition-all hover:border-slate-300 hover:shadow-md"
              >
                <div>
                  <div className="flex flex-wrap gap-2 items-center justify-between">
                    <span className="text-xs font-extrabold uppercase tracking-wider text-slate-400 font-mono">
                      {p.phase}
                    </span>
                    <span className={`rounded-full border px-2 py-0.5 text-[10px] font-semibold ${p.statusBadge}`}>
                      {p.status}
                    </span>
                  </div>

                  <h3 className="mt-4 text-base font-bold text-slate-900">{p.title}</h3>

                  <ul className="mt-4 space-y-2 text-xs text-slate-600">
                    {p.deliverables.map((d) => (
                      <li key={d} className="flex items-start gap-2">
                        <span className="mt-1 h-1.5 w-1.5 shrink-0 rounded-full bg-slate-400" />
                        <span>{d}</span>
                      </li>
                    ))}
                  </ul>
                </div>

              </div>
            );
          })}
        </div>

      </div>
    </section>
  );
}
