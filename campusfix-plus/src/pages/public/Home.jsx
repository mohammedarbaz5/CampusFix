import React from 'react';
import HeroSection from './components/HeroSection';
import FeaturesSection from './components/FeaturesSection';
import HowItWorksSection from './components/HowItWorksSection';
import AudienceSection from './components/AudienceSection';
import ModulesPreviewSection from './components/ModulesPreviewSection';
import RoadmapSection from './components/RoadmapSection';
import CallToActionSection from './components/CallToActionSection';

export default function Home() {
  return (
    <div className="flex flex-col">
      <HeroSection />
      <FeaturesSection />
      <HowItWorksSection />
      <AudienceSection />
      <ModulesPreviewSection />
      <RoadmapSection />
      <CallToActionSection />
    </div>
  );
}
