import React from 'react';
import { Link } from 'react-router-dom';
import { Wrench } from 'lucide-react';

const YEAR = new Date().getFullYear();
const SITEMAP_COLUMNS = [
  {
    title: 'CampusFix+',
    links: [
      { label: 'Home', href: '/' },
      { label: 'Features', href: '/features' },
      { label: 'How It Works', href: '/how-it-works' },
      { label: 'Modules', href: '/modules' },
      { label: 'Roadmap', href: '/roadmap' },
      { label: 'About', href: '/about' },
    ],
  },
  {
    title: 'Account',
    links: [
      { label: 'Login', href: '/login' },
      { label: 'Get Started', href: '/register' },
      { label: 'Forgot password?', href: '/forgot-password' },
    ],
  },
];

export default function Footer() {
  return (
    <footer className="border-t border-slate-200 bg-slate-900 text-slate-400" aria-labelledby="footer-heading">
      <h2 id="footer-heading" className="sr-only">Footer</h2>
      
      <div className="mx-auto max-w-7xl px-4 py-8 sm:px-6 lg:px-8 lg:py-10">
        <div className="grid grid-cols-1 gap-8 md:grid-cols-3">
          {/* Brand info */}
          <div className="space-y-4">
            <Link to="/" className="flex items-center gap-2.5 text-white" aria-label="CampusFix+ Home">
              <div className="flex h-8 w-8 items-center justify-center rounded-lg bg-primary-600 text-white">
                <Wrench className="h-4 w-4" aria-hidden="true" />
              </div>
              <span className="text-lg font-bold tracking-tight">
                CampusFix<span className="text-primary-400">+</span>
              </span>
            </Link>
            <p className="text-xs leading-relaxed text-slate-400">
              Report campus maintenance issues, track repairs and review service deadlines.
            </p>
          </div>

          {/* Nav columns */}
          <div className="grid grid-cols-2 gap-8 md:col-span-2">
            {SITEMAP_COLUMNS.map((col) => (
              <div key={col.title}>
                <h3 className="text-xs font-semibold uppercase tracking-wider text-slate-200">
                  {col.title}
                </h3>
                <ul className="mt-3 space-y-2 text-xs">
                  {col.links.map((link) => (
                    <li key={link.label}>
                      <Link
                        to={link.href}
                        className="text-slate-300 transition-colors hover:text-white focus-visible:outline-none focus-visible:ring-1 focus-visible:ring-primary-400"
                      >
                        {link.label}
                      </Link>
                    </li>
                  ))}
                </ul>
              </div>
            ))}
          </div>
        </div>

        <p className="mt-8 border-t border-slate-800 pt-5 text-xs">© {YEAR} CampusFix+. All rights reserved.</p>
      </div>
    </footer>
  );
}
