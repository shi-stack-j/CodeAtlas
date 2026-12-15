import HeroSection from '../components/landing/HeroSection';
import ProductPreviewSection from '../components/landing/ProductPreviewSection';
import FeaturesSection from '../components/landing/FeaturesSection';
import HowItWorksSection from '../components/landing/HowItWorksSection';
import TechStackSection from '../components/landing/TechStackSection';

export default function LandingPage() {
  return (
    <>
      <HeroSection />
      <ProductPreviewSection />
      <FeaturesSection />
      <HowItWorksSection />
      <TechStackSection />
    </>
  );
}
