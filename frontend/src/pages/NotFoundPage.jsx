import { ArrowLeft } from 'lucide-react';
import Button from '../components/common/Button';
import { PageTransition } from '../components/common/MotionPrimitives';

export default function NotFoundPage() {
  return (
    <PageTransition className="mx-auto flex min-h-[65vh] max-w-lg flex-col items-center justify-center px-4 py-24 text-center">
      <div className="atlas-glass w-full rounded-2xl p-8">
        <p className="font-mono text-xs uppercase tracking-widest text-cyan-400">Error 404</p>
        <h1 className="mt-2 font-display text-3xl font-bold text-white">Route Not Found</h1>
        <p className="mt-2 text-sm text-slate-400">
          The requested path does not exist in CODEATLAS AI.
        </p>
        <div className="mt-6 flex flex-wrap justify-center gap-3">
          <Button to="/" variant="secondary" size="md">
            <ArrowLeft className="h-4 w-4" />
            Back to Home
          </Button>
          <Button to="/workspace/sample" variant="primary" size="md">
            Open Sample Workspace
          </Button>
        </div>
      </div>
    </PageTransition>
  );
}
