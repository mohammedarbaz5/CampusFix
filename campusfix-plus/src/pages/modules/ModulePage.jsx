/**
 * ModulePage — reusable template rendered at /modules/:slug.
 * All content is driven by the MODULES_REGISTRY in src/data/modules.js.
 */
import React from 'react';
import { useParams, Link, Navigate } from 'react-router-dom';
import * as Icons from 'lucide-react';
import { getModuleBySlug } from '../../data/modules';
import Card from '../../components/ui/Card';

const CATEGORY_COLORS = {
  Intelligence: { bg: 'bg-violet-50', text: 'text-violet-700', ring: 'ring-violet-200', icon: 'bg-violet-100' },
  Operations: { bg: 'bg-teal-50', text: 'text-teal-700', ring: 'ring-teal-200', icon: 'bg-teal-100' },
  Community: { bg: 'bg-orange-50', text: 'text-orange-700', ring: 'ring-orange-200', icon: 'bg-orange-100' },
  Insights: { bg: 'bg-indigo-50', text: 'text-indigo-700', ring: 'ring-indigo-200', icon: 'bg-indigo-100' },
};

export default function ModulePage() {
  const { slug } = useParams();
  const mod = getModuleBySlug(slug);

  if (!mod) return <Navigate to="/modules" replace />;

  const colors = CATEGORY_COLORS[mod.category] || CATEGORY_COLORS.Intelligence;
  const IconComp = Icons[mod.icon] || Icons.Sparkles;

  return (
    <div className="py-8 sm:py-12">
      <div className="mx-auto max-w-4xl px-4 sm:px-6 lg:px-8 space-y-8">

        {/* Breadcrumb */}
        <nav className="text-xs text-slate-500 flex items-center gap-1.5" aria-label="Breadcrumb">
          <Link to="/" className="hover:text-slate-900">Home</Link>
          <Icons.ChevronRight className="h-3 w-3" />
          <Link to="/modules" className="hover:text-slate-900">Modules</Link>
          <Icons.ChevronRight className="h-3 w-3" />
          <span className="text-slate-900 font-medium truncate">{mod.name}</span>
        </nav>

        {/* ── Hero ───────────────────────────────────────────────── */}
        <div className={`rounded-2xl border ${colors.ring} ${colors.bg} p-6 sm:p-8`}>
          <div className="flex flex-col sm:flex-row sm:items-start gap-4">
            <div className={`flex h-14 w-14 shrink-0 items-center justify-center rounded-2xl ${colors.icon} ring-1 ${colors.ring}`}>
              <IconComp className={`h-7 w-7 ${colors.text}`} aria-hidden="true" />
            </div>
            <div className="flex-1 min-w-0">
              <div className="flex flex-wrap items-center gap-2 mb-1">
                <span className={`inline-flex items-center gap-1 text-[11px] font-semibold px-2.5 py-0.5 rounded-full ring-1 ${colors.bg} ${colors.text} ${colors.ring}`}>
                  {mod.category}
                </span>
                <span className="text-xs font-semibold text-slate-700">{mod.status}</span>
              </div>
              <h1 className="text-2xl font-extrabold text-slate-900 tracking-tight sm:text-3xl">{mod.name}</h1>
              <p className="mt-2 text-sm text-slate-600 leading-relaxed">{mod.summary}</p>
            </div>
          </div>
        </div>


        {/* ── Problem Statement ─────────────────────────────────── */}
        <Card className="p-6">
          <div className="flex items-center gap-2 mb-3">
            <Icons.AlertCircle className="h-4 w-4 text-rose-500" aria-hidden="true" />
            <h2 className="text-sm font-bold text-slate-900 uppercase tracking-wider">Why it matters</h2>
          </div>
          <p className="text-sm text-slate-600 leading-relaxed">{mod.problem}</p>
        </Card>

        {/* ── Module details ──────────────────────────────── */}
        <div>
          <h2 className="text-base font-bold text-slate-900 mb-4 flex items-center gap-2">
            <Icons.Sparkles className="h-4 w-4 text-violet-500" aria-hidden="true" />
            {mod.status === 'Planned' ? 'Planned capabilities' : 'Capabilities'}
          </h2>
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            {mod.capabilities.map((cap, i) => (
              <div key={i} className="flex items-start gap-3 rounded-xl border border-slate-200 bg-white p-4 hover:border-slate-300 transition-colors">
                <div className={`flex h-6 w-6 shrink-0 items-center justify-center rounded-full text-[11px] font-bold ${colors.bg} ${colors.text}`}>
                  {i + 1}
                </div>
                <p className="text-xs text-slate-700 leading-relaxed">{cap}</p>
              </div>
            ))}
          </div>
        </div>

        {/* ── Module details ──────────────────────── */}
        <Card className="p-6">
          <h2 className="text-sm font-bold text-slate-900 mb-1 flex items-center gap-2">
            <Icons.GitBranch className="h-4 w-4 text-indigo-500" aria-hidden="true" />
            Workflow
          </h2>
          <p className="text-sm text-slate-600">{mod.workflowIntegration}</p>
        </Card>

        <div className="flex items-center justify-between pt-2 border-t border-slate-100">
          <Link
            to="/modules"
            className="inline-flex items-center gap-1.5 text-xs font-medium text-slate-600 hover:text-slate-900 transition-colors"
          >
            <Icons.ArrowLeft className="h-3.5 w-3.5" />
            Back to All Modules
          </Link>
        </div>

      </div>
    </div>
  );
}
