import { cn } from '../../utils/cn';

export default function StatusIndicator({ status }) {
  const config = {
    online: {
      dot: 'bg-emerald-400 shadow-[0_0_8px_rgba(52,211,153,0.85)]',
      label: 'API Online',
      text: 'text-emerald-300',
      border: 'border-emerald-500/30 bg-emerald-500/10',
    },
    checking: {
      dot: 'bg-cyan-400 animate-pulse',
      label: 'Checking API',
      text: 'text-cyan-300',
      border: 'border-cyan-500/30 bg-cyan-500/10',
    },
    offline: {
      dot: 'bg-slate-500',
      label: 'Preview Mode',
      text: 'text-slate-400',
      border: 'border-slate-700/80 bg-slate-900/80',
    },
  }[status] || {
    dot: 'bg-slate-500',
    label: 'Preview Mode',
    text: 'text-slate-400',
    border: 'border-slate-700/80 bg-slate-900/80',
  };

  return (
    <span
      className={cn(
        'inline-flex items-center gap-2 rounded-full border px-3 py-1 text-xs backdrop-blur-md',
        config.border
      )}
      title={
        status === 'online'
          ? 'Connected to Spring Boot /api/v1/health'
          : 'Backend health check unavailable or running standalone preview'
      }
    >
      <span className={cn('h-1.5 w-1.5 rounded-full', config.dot)} />
      <span className={cn('font-medium', config.text)}>{config.label}</span>
    </span>
  );
}
