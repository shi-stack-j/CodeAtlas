import { useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { AnimatePresence, motion } from 'motion/react';
import {
  FolderGit2,
  KeyRound,
  LogOut,
  Menu,
  MessageSquare,
  Moon,
  Sparkles,
  Sun,
  User,
  X,
} from 'lucide-react';
import BrandMark from '../../assets/BrandMark';
import Button from '../common/Button';
import { useTheme } from '../../context/ThemeContext';
import { useAuth } from '../../hooks/useAuth';

const NAV_LINKS = [
  { label: 'Product', target: '/#product-preview', hash: 'product-preview' },
  { label: 'Features', target: '/#features', hash: 'features' },
  { label: 'How it works', target: '/#how-it-works', hash: 'how-it-works' },
  { label: 'Sample Demo', target: '/workspace/sample', hash: null },
  { label: 'Documentation', target: '/docs', hash: null },
];

function getInitials(name) {
  if (!name) return 'U';
  const parts = name.trim().split(/\s+/);
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
  return `${parts[0][0]}${parts[parts.length - 1][0]}`.toUpperCase();
}

export default function Navbar() {
  const [mobileOpen, setMobileOpen] = useState(false);
  const location = useLocation();
  const navigate = useNavigate();
  const { user, isAuthenticated, isInitializing, logout } = useAuth();
  const { isDark, toggleTheme } = useTheme();

  const handleNavClick = (event, item) => {
    setMobileOpen(false);
    if (!item.hash) return;

    event.preventDefault();
    if (location.pathname !== '/') {
      navigate('/');
      setTimeout(() => {
        document.getElementById(item.hash)?.scrollIntoView({ behavior: 'smooth' });
      }, 60);
    } else {
      document.getElementById(item.hash)?.scrollIntoView({ behavior: 'smooth' });
    }
  };

  const handleLogout = async () => {
    setMobileOpen(false);
    await logout();
    navigate('/sign-in', { replace: true });
  };

  return (
    <header className="sticky top-0 z-40 border-b border-atlas-border-subtle bg-atlas-bg/85 backdrop-blur-xl transition-colors duration-200">
      <div className="mx-auto flex h-16 max-w-7xl items-center justify-between px-4 sm:px-6 lg:px-8">
        <Link
          to="/"
          className="group flex items-center gap-2.5 text-sm font-semibold tracking-tight text-atlas-text"
          onClick={() => setMobileOpen(false)}
        >
          <BrandMark className="h-8 w-8 transition-transform duration-200 group-hover:scale-105" />
          <span className="font-display tracking-wide">
            CODEATLAS{' '}
            <span className="bg-gradient-to-r from-cyan-600 to-violet-600 bg-clip-text text-transparent dark:from-cyan-400 dark:to-violet-400">
              AI
            </span>
          </span>
        </Link>

        <nav className="hidden items-center gap-1 lg:flex" aria-label="Primary">
          {NAV_LINKS.filter((item) => !(isAuthenticated && item.hash)).map((item) => {
            const active = !item.hash && location.pathname === item.target;
            const classes = `rounded-md px-3 py-1.5 text-xs font-medium transition-colors ${
              active
                ? 'bg-cyan-500/12 text-cyan-700 dark:text-cyan-300'
                : 'text-atlas-muted hover:bg-atlas-panel/70 hover:text-atlas-text'
            }`;
            return item.hash ? (
              <a
                key={item.label}
                href={item.target}
                onClick={(e) => handleNavClick(e, item)}
                className={classes}
              >
                {item.label}
              </a>
            ) : (
              <Link key={item.label} to={item.target} className={classes}>
                {item.label}
              </Link>
            );
          })}
        </nav>

        <div className="hidden items-center gap-2 lg:flex">
          <button
            type="button"
            onClick={toggleTheme}
            aria-label={isDark ? 'Switch to light theme' : 'Switch to dark theme'}
            title={isDark ? 'Switch to light theme' : 'Switch to dark theme'}
            className="inline-flex h-8 w-8 items-center justify-center rounded-lg border border-atlas-border bg-atlas-surface text-atlas-muted transition-all hover:border-cyan-500/40 hover:text-atlas-text"
          >
            {isDark ? <Sun className="h-4 w-4 text-amber-300" /> : <Moon className="h-4 w-4 text-indigo-600" />}
          </button>

          {isInitializing ? (
            <div className="atlas-skeleton h-8 w-32 rounded-lg" />
          ) : isAuthenticated ? (
            <>
              <Button
                to="/dashboard"
                variant={location.pathname === '/dashboard' ? 'secondary' : 'ghost'}
                size="sm"
              >
                <FolderGit2 className="h-3.5 w-3.5 text-cyan-500 dark:text-cyan-400" />
                Repositories
              </Button>
              <Button
                to="/ai/chat"
                variant={location.pathname === '/ai/chat' ? 'secondary' : 'ghost'}
                size="sm"
              >
                <MessageSquare className="h-3.5 w-3.5 text-violet-500 dark:text-violet-400" />
                AI Chat
              </Button>
              <Button
                to="/settings/ai"
                variant={location.pathname === '/settings/ai' ? 'secondary' : 'ghost'}
                size="sm"
              >
                <KeyRound className="h-3.5 w-3.5 text-blue-500 dark:text-blue-400" />
                AI Settings
              </Button>
              <Link
                to="/profile"
                className={`inline-flex items-center gap-2 rounded-lg border px-2.5 py-1.5 text-xs font-medium transition-all ${
                  location.pathname === '/profile'
                    ? 'border-cyan-500/40 bg-cyan-500/10 text-atlas-text'
                    : 'border-atlas-border bg-atlas-surface text-atlas-text hover:border-cyan-500/35'
                }`}
              >
                <span className="flex h-5 w-5 items-center justify-center rounded-md bg-gradient-to-br from-cyan-500/25 to-violet-500/25 font-mono text-[10px] font-semibold text-cyan-700 dark:text-cyan-300">
                  {getInitials(user?.name)}
                </span>
                <span className="max-w-[110px] truncate">{user?.name}</span>
              </Link>
              <Button variant="ghost" size="sm" onClick={handleLogout} title="Sign out">
                <LogOut className="h-3.5 w-3.5" />
                <span className="sr-only xl:not-sr-only">Logout</span>
              </Button>
            </>
          ) : (
            <>
              <Button to="/sign-in" variant="ghost" size="sm">
                Sign In
              </Button>
              <Button to="/register" variant="primary" size="sm">
                <Sparkles className="h-3.5 w-3.5" />
                Get Started
              </Button>
            </>
          )}
        </div>

        {/* Mobile theme toggle + hamburger menu */}
        <div className="flex items-center gap-2 lg:hidden">
          <button
            type="button"
            onClick={toggleTheme}
            aria-label={isDark ? 'Switch to light theme' : 'Switch to dark theme'}
            className="inline-flex h-9 w-9 items-center justify-center rounded-lg border border-atlas-border bg-atlas-surface text-atlas-muted transition hover:border-cyan-500/40 hover:text-atlas-text"
          >
            {isDark ? <Sun className="h-4 w-4 text-amber-300" /> : <Moon className="h-4 w-4 text-indigo-600" />}
          </button>
          <button
            type="button"
            className="inline-flex h-9 w-9 items-center justify-center rounded-lg border border-atlas-border bg-atlas-surface text-atlas-muted transition hover:border-cyan-500/40 hover:text-atlas-text"
            onClick={() => setMobileOpen((prev) => !prev)}
            aria-label="Toggle navigation menu"
            aria-expanded={mobileOpen}
          >
            {mobileOpen ? <X className="h-4 w-4" /> : <Menu className="h-4 w-4" />}
          </button>
        </div>
      </div>

      <AnimatePresence>
        {mobileOpen && (
          <motion.div
            initial={{ opacity: 0, height: 0 }}
            animate={{ opacity: 1, height: 'auto' }}
            exit={{ opacity: 0, height: 0 }}
            transition={{ duration: 0.2 }}
            className="overflow-hidden border-t border-atlas-border-subtle bg-atlas-surface/95 backdrop-blur-xl lg:hidden"
          >
            <div className="space-y-1 px-4 py-4">
              {NAV_LINKS.map((item) =>
                item.hash ? (
                  <a
                    key={item.label}
                    href={item.target}
                    onClick={(e) => handleNavClick(e, item)}
                    className="block rounded-lg px-3 py-2 text-sm text-atlas-muted transition hover:bg-atlas-panel hover:text-atlas-text"
                  >
                    {item.label}
                  </a>
                ) : (
                  <Link
                    key={item.label}
                    to={item.target}
                    onClick={() => setMobileOpen(false)}
                    className="block rounded-lg px-3 py-2 text-sm text-atlas-muted transition hover:bg-atlas-panel hover:text-atlas-text"
                  >
                    {item.label}
                  </Link>
                )
              )}

              <div className="mt-3 flex flex-col gap-2 border-t border-atlas-border-subtle pt-3">
                {isAuthenticated ? (
                  <>
                    <div className="flex items-center gap-2.5 rounded-lg border border-atlas-border bg-atlas-panel/70 px-3 py-2">
                      <span className="flex h-7 w-7 items-center justify-center rounded-md bg-gradient-to-br from-cyan-500/25 to-violet-500/25 font-mono text-xs font-semibold text-cyan-700 dark:text-cyan-300">
                        {getInitials(user?.name)}
                      </span>
                      <div className="min-w-0">
                        <p className="truncate text-xs font-medium text-atlas-text">{user?.name}</p>
                        <p className="truncate text-[11px] text-atlas-muted">{user?.email}</p>
                      </div>
                    </div>
                    <Button
                      to="/dashboard"
                      variant="primary"
                      size="md"
                      onClick={() => setMobileOpen(false)}
                    >
                      <FolderGit2 className="h-4 w-4" />
                      Repositories
                    </Button>
                    <Button
                      to="/ai/chat"
                      variant="secondary"
                      size="md"
                      onClick={() => setMobileOpen(false)}
                    >
                      <MessageSquare className="h-4 w-4" />
                      AI Chat
                    </Button>
                    <Button
                      to="/settings/ai"
                      variant="secondary"
                      size="md"
                      onClick={() => setMobileOpen(false)}
                    >
                      <KeyRound className="h-4 w-4" />
                      AI Settings
                    </Button>
                    <Button
                      to="/profile"
                      variant="secondary"
                      size="md"
                      onClick={() => setMobileOpen(false)}
                    >
                      <User className="h-4 w-4" />
                      Profile
                    </Button>
                    <Button variant="ghost" size="md" onClick={handleLogout}>
                      <LogOut className="h-4 w-4" />
                      Logout
                    </Button>
                  </>
                ) : (
                  <>
                    <Button
                      to="/sign-in"
                      variant="secondary"
                      size="md"
                      onClick={() => setMobileOpen(false)}
                    >
                      Sign In
                    </Button>
                    <Button
                      to="/register"
                      variant="primary"
                      size="md"
                      onClick={() => setMobileOpen(false)}
                    >
                      Get Started
                    </Button>
                  </>
                )}
              </div>
            </div>
          </motion.div>
        )}
      </AnimatePresence>
    </header>
  );
}
