/**
 * Validates whether a string is an HTTPS public GitHub repository URL.
 */
export function isValidGitHubRepoUrl(value) {
  if (!value || typeof value !== 'string') return false;
  const trimmed = value.trim();
  return /^https:\/\/(www\.)?github\.com\/[A-Za-z0-9](?:[A-Za-z0-9._-]{0,98}[A-Za-z0-9])?\/[A-Za-z0-9](?:[A-Za-z0-9._-]{0,98}[A-Za-z0-9])?(?:\.git)?\/?$/.test(
    trimmed
  );
}

/**
 * Counts lines in a source code string.
 */
export function countLines(source) {
  if (!source) return 0;
  return source.split('\n').length;
}

/**
 * Formats a byte count into human-readable B / KB / MB units.
 */
export function formatBytes(bytes) {
  if (bytes == null || Number.isNaN(bytes)) return '0 B';
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
}

/**
 * Formats an ISO timestamp for UI metadata displays.
 */
export function formatDateTime(isoString) {
  if (!isoString) return '—';
  const date = new Date(isoString);
  if (Number.isNaN(date.getTime())) return '—';
  return date.toLocaleString(undefined, {
    year: 'numeric',
    month: 'short',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  });
}
