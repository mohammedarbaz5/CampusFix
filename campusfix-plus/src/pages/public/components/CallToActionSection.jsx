import React from 'react';
import { Link } from 'react-router-dom';
import { ArrowRight } from 'lucide-react';
import Button from '../../../components/ui/Button';

export default function CallToActionSection() {
  return (
    <section className="relative overflow-hidden bg-gradient-to-br from-primary-900 via-indigo-950 to-slate-950 py-16 text-white sm:py-20" aria-label="Get started">
      {/* Subtle decorative glow */}
      <div className="pointer-events-none absolute inset-0 overflow-hidden">
        <div className="absolute -bottom-20 -right-20 h-96 w-96 rounded-full bg-primary-600/20 blur-3xl" />
        <div className="absolute -top-20 -left-20 h-96 w-96 rounded-full bg-teal-500/10 blur-3xl" />
      </div>

      <div className="relative mx-auto max-w-7xl px-4 text-center sm:px-6 lg:px-8">
        <h2 className="text-3xl font-extrabold tracking-tight sm:text-4xl lg:text-5xl">
          Need a repair on campus?
        </h2>

        <p className="mx-auto mt-4 max-w-2xl text-sm leading-relaxed text-slate-300 sm:text-base">
          Sign in to report an issue or check the progress of a repair.
        </p>

        <div className="mt-8 flex flex-wrap items-center justify-center gap-3.5">
          <Link to="/login">
            <Button variant="primary" size="lg" icon={<ArrowRight className="h-4 w-4" />}>
              Login
            </Button>
          </Link>
          <Link to="/register">
            <Button variant="ghost" size="lg" className="text-slate-300 hover:bg-white/10 hover:text-white">
              Get Started
            </Button>
          </Link>
        </div>
      </div>
    </section>
  );
}
