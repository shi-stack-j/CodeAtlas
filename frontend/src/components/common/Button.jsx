import { Link } from 'react-router-dom';
import { cn } from '../../utils/cn';

const VARIANTS = {
  primary:
    'atlas-solid-cta relative bg-gradient-to-r from-cyan-500 via-blue-600 to-violet-600 text-white border border-cyan-400/30 shadow-[0_0_24px_-6px_rgba(34,211,238,0.45)] hover:shadow-[0_0_28px_-4px_rgba(34,211,238,0.65)] hover:brightness-110 active:scale-[0.98]',
  secondary:
    'bg-atlas-panel/90 text-atlas-text border border-atlas-border hover:border-cyan-500/40 hover:bg-atlas-elevated active:scale-[0.98]',
  ghost:
    'bg-transparent text-atlas-muted border border-transparent hover:border-atlas-border hover:bg-atlas-panel/60 hover:text-atlas-text',
  muted:
    'bg-atlas-panel text-atlas-muted border border-atlas-border hover:text-atlas-text',
  danger:
    'atlas-solid-cta bg-rose-600/95 text-white border border-rose-500/40 hover:bg-rose-500 active:scale-[0.98]',
};

const SIZES = {
  sm: 'h-8 px-3 text-xs',
  md: 'h-9 px-4 text-sm',
  lg: 'h-11 px-5 text-sm',
};

export default function Button({
  children,
  to,
  href,
  variant = 'primary',
  size = 'md',
  className = '',
  type = 'button',
  ...rest
}) {
  const classes = cn(
    'inline-flex cursor-pointer items-center justify-center gap-2 rounded-lg font-medium transition-all duration-200 focus:outline-none focus:ring-2 focus:ring-cyan-400/40 disabled:cursor-not-allowed disabled:opacity-55 whitespace-nowrap',
    VARIANTS[variant] || VARIANTS.primary,
    SIZES[size] || SIZES.md,
    className
  );

  if (to) {
    return (
      <Link to={to} className={classes} {...rest}>
        {children}
      </Link>
    );
  }

  if (href) {
    return (
      <a href={href} className={classes} {...rest}>
        {children}
      </a>
    );
  }

  return (
    <button type={type} className={classes} {...rest}>
      {children}
    </button>
  );
}
