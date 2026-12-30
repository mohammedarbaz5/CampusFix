import { Link } from 'react-router-dom';
import { ClipboardList, Bell, CheckCircle2 } from 'lucide-react';
import PageHeader from '../../components/ui/PageHeader';
import Card from '../../components/ui/Card';

const steps = [
  [ClipboardList, 'Report a maintenance issue', 'Choose a campus location and add directions if needed. Describe the problem and attach a photo if it helps locate the fault.'],
  [Bell, 'Follow the repair', 'Your campus team reviews the report and assigns the work. Check your notifications and complaint timeline for updates.'],
  [CheckCircle2, 'Confirm the result', 'When the technician finishes, check the repair. If the issue persists, reopen the complaint and explain what still needs attention.'],
];

export default function About() {
  return (
    <div className="mx-auto max-w-4xl space-y-6 px-4 py-8 sm:px-6 sm:py-12">
      <PageHeader title="About CampusFix+"
        subtitle="CampusFix+ brings students, maintenance staff and administrators together to manage campus repairs."
        breadcrumbs={[{ label: 'Home', href: '/' }, { label: 'About' }]} />
      <Card className="divide-y divide-slate-100 px-6">
        {steps.map(([Icon, title, body]) => (
          <div key={title} className="flex gap-4 py-6">
            <Icon aria-hidden="true" className="mt-1 h-5 w-5 shrink-0 text-primary-600" />
            <div>
              <h2 className="font-semibold text-slate-900">{title}</h2>
              <p className="mt-1 text-sm leading-relaxed text-slate-600">{body}</p>
            </div>
          </div>
        ))}
      </Card>
      <Link to="/register" className="inline-block text-sm font-semibold text-primary-700 hover:underline">Get Started →</Link>
    </div>
  );
}
