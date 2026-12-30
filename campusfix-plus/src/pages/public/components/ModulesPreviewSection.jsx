import React from 'react';
import { Link } from 'react-router-dom';
import ComingSoonBadge from '../../../components/ui/ComingSoonBadge';
import Button from '../../../components/ui/Button';

import * as Icons from 'lucide-react';
import { PLANNED_MODULES } from '../../../data/modules';

export default function ModulesPreviewSection() {
  return (
    <section className="bg-white py-16 sm:py-20 border-b border-slate-200" aria-labelledby="modules-heading">
      <div className="mx-auto max-w-7xl px-4 sm:px-6 lg:px-8">
        
        {/* Header */}
        <div className="mx-auto max-w-3xl text-center">
          <h2 id="modules-heading" className="text-3xl font-extrabold tracking-tight text-slate-900 sm:text-4xl">
            Planned CampusFix+ modules
          </h2>
          <p className="mt-4 text-base text-slate-600">
            Explore how these proposals could help staff coordinate follow-up and return lost items.
          </p>
        </div>

        {/* Planned modules */}
        <div className="mx-auto mt-12 grid max-w-4xl grid-cols-1 gap-6 sm:grid-cols-2">
          {PLANNED_MODULES.map((mod) => {
            const Icon = Icons[mod.icon];
            return (
              <div
                key={mod.slug}
                className="relative flex flex-col justify-between rounded-xl border border-slate-200 bg-slate-50/60 p-5 shadow-sm transition-all hover:border-slate-300 hover:bg-white"
              >
                <div>
                  <div className="flex items-center justify-between">
                    <div className="inline-flex h-10 w-10 items-center justify-center rounded-lg bg-teal-50 text-teal-700 ring-1 ring-teal-200">
                      <Icon className="h-5 w-5" aria-hidden="true" />
                    </div>
                    <ComingSoonBadge />
                  </div>

                  <h3 className="mt-4 text-base font-bold text-slate-900">{mod.name}</h3>
                  <p className="mt-2 text-xs leading-relaxed text-slate-600">{mod.summary}</p>
                </div>

                <div className="mt-5 border-t border-slate-200/60 pt-3 flex items-center justify-between text-[11px] text-slate-500">
                  <span className="font-mono font-medium text-slate-700">{mod.category}</span>
                  <Link to={`/modules/${mod.slug}`} className="font-semibold text-primary-600 hover:text-primary-700">
                    Learn more →
                  </Link>
                </div>
              </div>
            );
          })}
        </div>

        <div className="mt-10 text-center">
          <Link to="/modules">
            <Button variant="outline" size="sm" icon={<Icons.ArrowRight className="h-4 w-4" />}>
              View all modules
            </Button>
          </Link>
        </div>

      </div>
    </section>
  );
}
