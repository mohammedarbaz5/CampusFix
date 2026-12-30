import React from 'react';
import PageHeader from '../../components/ui/PageHeader';
import FeaturesSection from './components/FeaturesSection';
import { ArrowRight } from 'lucide-react';
import { Link } from 'react-router-dom';
import Button from '../../components/ui/Button';

export default function Features() {
  return (
    <div className="py-8 sm:py-12">
      <div className="mx-auto max-w-7xl px-4 sm:px-6 lg:px-8">
        <PageHeader
          title="Features"
          subtitle="Report a fault, assign a repair and follow its progress."
          breadcrumbs={[
            { label: 'Home', href: '/' },
            { label: 'Features' },
          ]}
        />

        {/* Core 8 Feature Grid */}
        <div className="mt-8">
          <FeaturesSection />
        </div>

        <div className="mt-8 flex justify-center">
          <Link to="/login">
            <Button variant="primary" icon={<ArrowRight className="h-4 w-4" />}>
              Log in to CampusFix+
            </Button>
          </Link>
        </div>
      </div>
    </div>
  );
}
