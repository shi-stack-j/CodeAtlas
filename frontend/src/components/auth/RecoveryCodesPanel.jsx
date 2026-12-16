import { useState } from 'react';
import { Check, Copy, Download, ShieldAlert } from 'lucide-react';
import Button from '../common/Button';

/**
 * Displays one-time backup recovery codes once after Google Authenticator activation
 * or regeneration, with copy and text-file download helpers.
 */
export default function RecoveryCodesPanel({
  codes = [],
  title = 'Save Your Backup Recovery Codes',
  subtitle = 'Each code works only once to recover your account if you lose your authenticator device. These codes will not be shown again.',
  continueLabel = 'I have saved these codes',
  onContinue,
}) {
  const [copied, setCopied] = useState(false);

  const handleCopyAll = async () => {
    try {
      await navigator.clipboard.writeText(codes.join('\n'));
      setCopied(true);
      setTimeout(() => setCopied(false), 1800);
    } catch {
      // Ignore clipboard permission errors.
    }
  };

  const handleDownload = () => {
    const content = [
      'CODEATLAS AI — Backup Recovery Codes',
      'Keep these codes in a secure password manager. Each code can only be used once.',
      '',
      ...codes,
      '',
    ].join('\n');
    const blob = new Blob([content], { type: 'text/plain;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = 'codeatlas-recovery-codes.txt';
    document.body.appendChild(link);
    link.click();
    link.remove();
    URL.revokeObjectURL(url);
  };

  return (
    <div className="space-y-4">
      <div className="rounded-xl border border-amber-500/35 bg-amber-500/10 p-4 text-xs text-amber-100">
        <div className="flex items-start gap-2.5">
          <ShieldAlert className="mt-0.5 h-4 w-4 shrink-0 text-amber-400" />
          <div>
            <p className="font-semibold text-white">{title}</p>
            <p className="mt-1 leading-relaxed text-amber-100/90">{subtitle}</p>
          </div>
        </div>
      </div>

      <div className="grid grid-cols-2 gap-2 rounded-xl border border-slate-800 bg-[#04070D]/80 p-3.5">
        {codes.map((code) => (
          <div
            key={code}
            className="rounded-lg border border-slate-800/80 bg-slate-950/70 px-3 py-2 text-center font-mono text-xs font-semibold tracking-wider text-cyan-300 select-all"
          >
            {code}
          </div>
        ))}
      </div>

      <div className="flex flex-wrap gap-2">
        <Button type="button" variant="secondary" size="sm" onClick={handleCopyAll}>
          {copied ? <Check className="h-3.5 w-3.5" /> : <Copy className="h-3.5 w-3.5" />}
          {copied ? 'Copied all' : 'Copy all'}
        </Button>
        <Button type="button" variant="secondary" size="sm" onClick={handleDownload}>
          <Download className="h-3.5 w-3.5" />
          Download .txt
        </Button>
      </div>

      {onContinue && (
        <Button type="button" variant="primary" size="lg" onClick={onContinue} className="w-full rounded-xl">
          {continueLabel}
        </Button>
      )}
    </div>
  );
}
