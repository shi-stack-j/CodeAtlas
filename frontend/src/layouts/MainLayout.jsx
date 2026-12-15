import { Outlet } from 'react-router-dom';
import Navbar from '../components/layout/Navbar';
import Footer from '../components/layout/Footer';

export default function MainLayout({ hideFooter = false }) {
  return (
    <div className="relative flex min-h-screen flex-col overflow-x-clip bg-atlas-bg text-atlas-text">
      {/* Subtle fixed cosmic mesh depth behind the entire platform */}
      <div
        className="pointer-events-none fixed inset-0 z-0 bg-atlas-mesh opacity-90"
        aria-hidden="true"
      />
      <div
        className="pointer-events-none fixed inset-0 z-0 bg-atlas-grid opacity-35"
        aria-hidden="true"
      />

      <Navbar />
      <main className="relative z-10 flex-1">
        <Outlet />
      </main>
      {!hideFooter && <Footer />}
    </div>
  );
}
