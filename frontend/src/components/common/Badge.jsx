import { cn } from '../../utils/cn';

const VARIANTS = {
  neutral: 'border-slate-700/80 bg-slate-900/80 text-slate-300',
  default: 'border-slate-700/80 bg-slate-900/80 text-slate-300',
  accent: 'border-violet-500/35 bg-violet-500/12 text-violet-300',
  cyan: 'border-cyan-500/35 bg-cyan-500/12 text-cyan-300',
  blue: 'border-blue-500/35 bg-blue-500/12 text-blue-300',
  amber: 'border-amber-500/35 bg-amber-500/12 text-amber-300',
  warning: 'border-amber-500/35 bg-amber-500/12 text-amber-300',
  emerald: 'border-emerald-500/35 bg-emerald-500/12 text-emerald-300',
  success: 'border-emerald-500/35 bg-emerald-500/12 text-emerald-300',
  danger: 'border-rose-500/35 bg-rose-500/12 text-rose-300',
};

export default function Badge({ children, variant = 'neutral', className = '' }) {
  return (
    <span
      className={cn(
        'inline-flex items-center gap-1.5 whitespace-nowrap rounded-md border px-2 py-0.5 text-xs font-medium tracking-tight',
        VARIANTS[variant] || VARIANTS.neutral,
        className
      )}
    >
      {children}
    </span>
  );
}
