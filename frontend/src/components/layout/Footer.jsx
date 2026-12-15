import { Link } from 'react-router-dom';
import { GitBranch } from 'lucide-react';
import BrandMark from '../../assets/BrandMark';

export default function Footer() {
  return (
    <footer className="relative z-10 border-t border-atlas-border-subtle bg-atlas-bg/90 backdrop-blur-lg">
      <div className="mx-auto max-w-7xl px-4 py-12 sm:px-6 lg:px-8">
        <div className="grid gap-10 md:grid-cols-12">
          <div className="md:col-span-5">
            <Link to="/" className="inline-flex items-center gap-2.5 text-sm font-semibold text-slate-100">
              <BrandMark className="h-7 w-7" />
              <span className="font-display tracking-wide">
                CODEATLAS{' '}
                <span className="bg-gradient-to-r from-cyan-400 to-violet-400 bg-clip-text text-transparent">
                  AI
                </span>
              </span>
            </Link>
            <p className="mt-3 font-mono text-[11px] font-medium uppercase tracking-widest text-cyan-400/90">
              Navigate the Code. Understand the System.
            </p>
            <p className="mt-3 max-w-sm text-sm leading-relaxed text-slate-400">
              AI-powered codebase intelligence and developer onboarding platform mapping
              software architecture, dependencies, and grounded documentation.
            </p>
          </div>

          <div className="grid grid-cols-2 gap-8 sm:grid-cols-3 md:col-span-7">
            <div>
              <h3 className="font-mono text-[11px] font-semibold uppercase tracking-widest text-slate-300">
                Product
              </h3>
              <ul className="mt-4 space-y-2.5 text-sm text-slate-400">
                <li>
                  <a href="/#product-preview" className="transition-colors hover:text-cyan-300">
                    Workspace Preview
                  </a>
                </li>
                <li>
                  <a href="/#features" className="transition-colors hover:text-cyan-300">
                    Capabilities
                  </a>
                </li>
                <li>
                  <a href="/#how-it-works" className="transition-colors hover:text-cyan-300">
                    How It Works
                  </a>
                </li>
                <li>
                  <Link to="/workspace/sample" className="transition-colors hover:text-cyan-300">
                    Sample Workspace
                  </Link>
                </li>
              </ul>
            </div>

            <div>
              <h3 className="font-mono text-[11px] font-semibold uppercase tracking-widest text-slate-300">
                Resources
              </h3>
              <ul className="mt-4 space-y-2.5 text-sm text-slate-400">
                <li>
                  <Link to="/docs" className="transition-colors hover:text-cyan-300">
                    Documentation
                  </Link>
                </li>
                <li>
                  <a href="/#technology" className="transition-colors hover:text-cyan-300">
                    Technology Stack
                  </a>
                </li>
                <li>
                  <span
                    className="inline-flex cursor-not-allowed items-center gap-1.5 text-slate-500"
                    title="GitHub repository link will be published after initial release"
                  >
                    <GitBranch className="h-3.5 w-3.5" />
                    GitHub Repository (Placeholder)
                  </span>
                </li>
              </ul>
            </div>

            <div>
              <h3 className="font-mono text-[11px] font-semibold uppercase tracking-widest text-slate-300">
                Platform
              </h3>
              <ul className="mt-4 space-y-2.5 text-sm text-slate-400">
                <li>
                  <Link to="/sign-in" className="transition-colors hover:text-cyan-300">
                    Sign in
                  </Link>
                </li>
                <li>
                  <Link to="/register" className="transition-colors hover:text-cyan-300">
                    Get started
                  </Link>
                </li>
                <li>
                  <Link to="/dashboard" className="transition-colors hover:text-cyan-300">
                    Dashboard
                  </Link>
                </li>
                <li>
                  <Link to="/ai/chat" className="transition-colors hover:text-cyan-300">
                    AI Assistant
                  </Link>
                </li>
              </ul>
            </div>
          </div>
        </div>

        <div className="mt-10 flex flex-col items-start justify-between gap-4 border-t border-slate-800/75 pt-6 text-xs text-slate-500 sm:flex-row sm:items-center">
          <p>© {new Date().getFullYear()} CODEATLAS AI. Built for engineering clarity.</p>
          <p className="font-mono text-[11px] text-slate-500">
            Java 21 · Spring Boot · React · MySQL 8 · BYOK AI
          </p>
        </div>
      </div>
    </footer>
  );
}
