import React from 'react';
import PageHeader from '../../components/ui/PageHeader';
import RoadmapSection from './components/RoadmapSection';

export default function Roadmap() {
  return (
    <div className="py-8 sm:py-12">
      <div className="mx-auto max-w-7xl px-4 sm:px-6 lg:px-8">
        <PageHeader
          title="Roadmap"
          subtitle="Available services and upcoming improvements."
          breadcrumbs={[
            { label: 'Home', href: '/' },
            { label: 'Roadmap' },
          ]}
        />

        {/* Phased Roadmap Timeline */}
        <div className="mt-8">
          <RoadmapSection />
        </div>

      </div>
    </div>
  );
}
