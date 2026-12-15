import { useCallback, useEffect, useMemo, useState } from 'react';
import {
  AlertCircle,
  CheckCircle2,
  Cpu,
  Eye,
  EyeOff,
  KeyRound,
  Loader2,
  Lock,
  PlugZap,
  ShieldCheck,
  Trash2,
} from 'lucide-react';
import Badge from '../components/common/Badge';
import Button from '../components/common/Button';
import { useAiSession } from '../context/AiSessionContext';
import {
  createAiConfiguration,
  deleteAiConfiguration,
  listAiConfigurations,
  listAiProviders,
  testAiProviderConnection,
  updateAiConfiguration,
} from '../services/aiService';
import { extractApiError } from '../services/authService';
import { formatDateTime } from '../utils/formatters';

function getStatusBadge(config, hasSessionKey) {
  if (!config) {
    return hasSessionKey
      ? { label: 'Session Key Active', variant: 'blue' }
      : { label: 'Not Configured', variant: 'neutral' };
  }
  if (config.connectionStatus === 'CONNECTED') {
    return { label: 'Connected', variant: 'emerald' };
  }
  if (config.connectionStatus === 'FAILED') {
    return { label: 'Connection Failed', variant: 'amber' };
  }
  return { label: 'Not Tested', variant: 'accent' };
}

export default function AiSettingsPage() {
  const { getSessionKey, setSessionKey, clearSessionKey } = useAiSession();

  const [providers, setProviders] = useState([]);
  const [configurations, setConfigurations] = useState([]);
  const [loading, setLoading] = useState(true);
  const [pageError, setPageError] = useState('');

  const [selectedProviderId, setSelectedProviderId] = useState('GEMINI');
  const [credentialMode, setCredentialMode] = useState('SAVED');
  const [apiKeyInput, setApiKeyInput] = useState('');
  const [showApiKey, setShowApiKey] = useState(false);
  const [selectedModelId, setSelectedModelId] = useState('');
  const [customBaseUrl, setCustomBaseUrl] = useState('');

  const [saving, setSaving] = useState(false);
  const [testing, setTesting] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const [confirmDelete, setConfirmDelete] = useState(false);

  const [formError, setFormError] = useState('');
  const [formSuccess, setFormSuccess] = useState('');
  const [testOutcome, setTestOutcome] = useState(null);

  const configByProvider = useMemo(() => {
    const map = new Map();
    for (const cfg of configurations) {
      map.set(cfg.providerId, cfg);
    }
    return map;
  }, [configurations]);

  const selectedProvider = useMemo(
    () => providers.find((p) => p.id === selectedProviderId) || providers[0] || null,
    [providers, selectedProviderId]
  );

  const existingConfig = selectedProvider
    ? configByProvider.get(selectedProvider.id) || null
    : null;

  const hydrateFormForProvider = useCallback(
    (provider, config) => {
      if (!provider) return;
      setFormError('');
      setFormSuccess('');
      setTestOutcome(null);
      setConfirmDelete(false);
      setShowApiKey(false);

      if (config) {
        setCredentialMode(config.credentialMode);
        setSelectedModelId(
          config.selectedModelId || provider.suggestedModels?.[0]?.id || ''
        );
        setCustomBaseUrl(config.customBaseUrl || '');
        // Never prefill saved encrypted credentials; only restore in-memory session key if present
        setApiKeyInput(
          config.credentialMode === 'SESSION_ONLY' ? getSessionKey(provider.id) : ''
        );
      } else {
        setCredentialMode('SAVED');
        setSelectedModelId(provider.suggestedModels?.[0]?.id || '');
        setCustomBaseUrl('');
        setApiKeyInput(getSessionKey(provider.id));
      }
    },
    [getSessionKey]
  );

  const loadInitialData = useCallback(async () => {
    try {
      setLoading(true);
      setPageError('');
      const [providerList, configList] = await Promise.all([
        listAiProviders(),
        listAiConfigurations(),
      ]);
      setProviders(providerList);
      setConfigurations(configList);

      const initialProvider =
        providerList.find((p) => p.id === selectedProviderId) || providerList[0] || null;
      if (initialProvider) {
        setSelectedProviderId(initialProvider.id);
        const matchingConfig = configList.find((c) => c.providerId === initialProvider.id) || null;
        hydrateFormForProvider(initialProvider, matchingConfig);
      }
    } catch (err) {
      setPageError(extractApiError(err, 'Unable to load AI provider settings.').message);
    } finally {
      setLoading(false);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    loadInitialData();
  }, [loadInitialData]);

  const handleSelectProvider = (provider) => {
    setSelectedProviderId(provider.id);
    hydrateFormForProvider(provider, configByProvider.get(provider.id) || null);
  };

  const validateForm = ({ requireKeyForTest = false } = {}) => {
    if (!selectedProvider) return 'Select an AI provider.';
    if (!selectedModelId.trim()) return 'Model ID is required.';

    if (selectedProvider.requiresCustomBaseUrl) {
      const trimmedUrl = customBaseUrl.trim();
      if (!trimmedUrl) {
        return 'Custom API base URL is required for custom providers.';
      }
      if (!/^https:\/\/.+/i.test(trimmedUrl)) {
        return 'Custom API base URL must begin with https://.';
      }
    }

    const trimmedKey = apiKeyInput.trim();
    if (credentialMode === 'SAVED') {
      const hasExistingSavedKey =
        existingConfig?.credentialMode === 'SAVED' && existingConfig?.hasSavedCredential;
      if (!trimmedKey && !hasExistingSavedKey) {
        return 'Enter an API key to save credentials securely.';
      }
    } else if (requireKeyForTest && !trimmedKey) {
      return 'Enter a session-only API key to test connectivity.';
    }

    return '';
  };

  const handleSave = async (event) => {
    event.preventDefault();
    setFormError('');
    setFormSuccess('');

    const validationError = validateForm({ requireKeyForTest: false });
    if (validationError) {
      setFormError(validationError);
      return;
    }

    const trimmedKey = apiKeyInput.trim();
    const payload = {
      providerId: selectedProvider.id,
      selectedModelId: selectedModelId.trim(),
      credentialMode,
      apiKey: credentialMode === 'SAVED' ? trimmedKey || null : null,
      customBaseUrl: selectedProvider.requiresCustomBaseUrl ? customBaseUrl.trim() : null,
    };

    try {
      setSaving(true);
      let saved;
      if (existingConfig) {
        saved = await updateAiConfiguration(existingConfig.id, payload);
        setFormSuccess(`Updated ${selectedProvider.displayName} configuration.`);
      } else {
        saved = await createAiConfiguration(payload);
        setFormSuccess(`Saved ${selectedProvider.displayName} configuration.`);
      }

      if (credentialMode === 'SESSION_ONLY') {
        if (trimmedKey) {
          setSessionKey(selectedProvider.id, trimmedKey);
        }
      } else {
        clearSessionKey(selectedProvider.id);
        setApiKeyInput('');
      }

      setConfigurations((prev) => [
        saved,
        ...prev.filter((item) => item.id !== saved.id),
      ]);
    } catch (err) {
      setFormError(extractApiError(err, 'Unable to save AI provider configuration.').message);
    } finally {
      setSaving(false);
    }
  };

  const handleTestConnection = async () => {
    setFormError('');
    setFormSuccess('');
    setTestOutcome(null);

    const validationError = validateForm({ requireKeyForTest: true });
    if (validationError) {
      setFormError(validationError);
      return;
    }

    const trimmedKey = apiKeyInput.trim();
    if (credentialMode === 'SESSION_ONLY' && trimmedKey) {
      setSessionKey(selectedProvider.id, trimmedKey);
    }

    try {
      setTesting(true);
      const outcome = await testAiProviderConnection({
        configurationId: existingConfig?.id || null,
        providerId: selectedProvider.id,
        selectedModelId: selectedModelId.trim(),
        credentialMode,
        apiKey: trimmedKey || null,
        customBaseUrl: selectedProvider.requiresCustomBaseUrl ? customBaseUrl.trim() : null,
      });

      setTestOutcome(outcome);

      if (existingConfig) {
        const refreshed = await listAiConfigurations();
        setConfigurations(refreshed);
      }
    } catch (err) {
      setFormError(extractApiError(err, 'Unable to test provider connection.').message);
    } finally {
      setTesting(false);
    }
  };

  const handleDelete = async () => {
    if (!existingConfig) return;
    try {
      setDeleting(true);
      setFormError('');
      setFormSuccess('');
      await deleteAiConfiguration(existingConfig.id);
      clearSessionKey(selectedProvider.id);
      setConfigurations((prev) => prev.filter((c) => c.id !== existingConfig.id));
      setApiKeyInput('');
      setConfirmDelete(false);
      setTestOutcome(null);
      setFormSuccess(`Removed ${selectedProvider.displayName} configuration.`);
    } catch (err) {
      setFormError(extractApiError(err, 'Unable to remove configuration.').message);
    } finally {
      setDeleting(false);
    }
  };

  if (loading) {
    return (
      <div className="mx-auto flex max-w-6xl flex-col items-center justify-center px-4 py-24">
        <div className="h-7 w-7 animate-spin rounded-full border-2 border-slate-700 border-t-blue-400" />
        <p className="mt-4 text-sm text-slate-400">Loading AI provider settings...</p>
      </div>
    );
  }

  const isCustomModelSelected =
    selectedProvider?.suggestedModels?.length > 0 &&
    !selectedProvider.suggestedModels.some((m) => m.id === selectedModelId);

  return (
    <div className="mx-auto max-w-6xl px-4 py-10 sm:px-6 lg:px-8">
      {/* Page Header */}
      <div className="flex flex-wrap items-start justify-between gap-4 border-b border-slate-800/80 pb-6">
        <div>
          <p className="font-mono text-xs uppercase tracking-widest text-cyan-400">
            Bring Your Own Key (BYOK)
          </p>
          <h1 className="mt-2 font-display text-2xl font-bold tracking-tight text-white sm:text-3xl">
            AI Provider Settings
          </h1>
          <p className="mt-1.5 max-w-2xl text-sm text-slate-400">
            Configure your own AI provider credentials. All AI chat, RAG, and documentation
            generation bills directly to your own provider account.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2.5">
          <div className="inline-flex items-center gap-2 rounded-xl border border-violet-500/30 bg-violet-500/10 px-3 py-2 text-xs text-violet-200">
            <ShieldCheck className="h-4 w-4 shrink-0 text-violet-400" />
            <span>AES-256-GCM Encrypted · Memory-Only Session</span>
          </div>
          <Button to="/ai/chat" variant="primary" size="sm">
            Open AI Chat
          </Button>
        </div>
      </div>

      {pageError && (
        <div
          role="alert"
          className="mt-6 flex items-start gap-2 rounded-lg border border-red-500/30 bg-red-500/10 p-3.5 text-xs text-red-200"
        >
          <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-red-400" />
          <span>{pageError}</span>
        </div>
      )}

      {/* Provider Selection Cards */}
      <div className="mt-8 grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        {providers.map((provider) => {
          const cfg = configByProvider.get(provider.id);
          const hasMemKey = Boolean(getSessionKey(provider.id));
          const badge = getStatusBadge(cfg, hasMemKey);
          const isSelected = selectedProvider?.id === provider.id;

          return (
            <div
              key={provider.id}
              className={`atlas-glass atlas-glass-hover flex flex-col justify-between rounded-2xl p-4 transition-all ${
                isSelected
                  ? 'border-cyan-400/60 shadow-glow-cyan ring-1 ring-cyan-400/35'
                  : ''
              }`}
            >
              <div>
                <div className="flex items-start justify-between gap-2">
                  <div className="flex h-9 w-9 items-center justify-center rounded-xl border border-cyan-500/25 bg-cyan-500/10 text-cyan-300">
                    <Cpu className="h-4 w-4" />
                  </div>
                  <Badge variant={badge.variant}>{badge.label}</Badge>
                </div>

                <h2 className="mt-3 text-sm font-semibold text-slate-100">
                  {provider.displayName}
                </h2>
                <p className="mt-1 line-clamp-3 text-xs leading-relaxed text-slate-400">
                  {provider.description}
                </p>

                {cfg && (
                  <div className="mt-3 space-y-1 border-t border-atlas-border-subtle pt-2.5 font-mono text-[11px] text-slate-400">
                    <p className="truncate text-slate-300">Model: {cfg.selectedModelId}</p>
                    <p>
                      Mode:{' '}
                      {cfg.credentialMode === 'SAVED'
                        ? cfg.maskedApiKey || 'Saved'
                        : hasMemKey
                          ? 'Session (active)'
                          : 'Session (re-enter key)'}
                    </p>
                  </div>
                )}
              </div>

              <div className="mt-4">
                <Button
                  variant={isSelected ? 'primary' : 'secondary'}
                  size="sm"
                  className="w-full"
                  onClick={() => handleSelectProvider(provider)}
                >
                  {isSelected ? 'Configuring' : 'Configure'}
                </Button>
              </div>
            </div>
          );
        })}
      </div>

      {/* Selected Provider Configuration Form */}
      {selectedProvider && (
        <div className="mt-8 grid gap-6 lg:grid-cols-12">
          <form
            onSubmit={handleSave}
            className="atlas-glass rounded-2xl p-6 lg:col-span-8"
          >
            <div className="flex flex-wrap items-center justify-between gap-2 border-b border-atlas-border-subtle pb-4">
              <div>
                <h2 className="text-base font-semibold text-slate-100">
                  {selectedProvider.displayName} Configuration
                </h2>
                <p className="mt-0.5 text-xs text-slate-400">
                  {existingConfig
                    ? 'Update your model, credential mode, or API key.'
                    : 'Choose how to manage your API key and select a default model.'}
                </p>
              </div>
              <Badge
                variant={
                  getStatusBadge(existingConfig, Boolean(getSessionKey(selectedProvider.id)))
                    .variant
                }
              >
                {
                  getStatusBadge(existingConfig, Boolean(getSessionKey(selectedProvider.id)))
                    .label
                }
              </Badge>
            </div>

            {formError && (
              <div
                role="alert"
                className="mt-4 flex items-start gap-2 rounded-lg border border-red-500/30 bg-red-500/10 p-3 text-xs text-red-200"
              >
                <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-red-400" />
                <span>{formError}</span>
              </div>
            )}

            {formSuccess && (
              <div
                role="status"
                className="mt-4 flex items-start gap-2 rounded-lg border border-emerald-500/30 bg-emerald-500/10 p-3 text-xs text-emerald-200"
              >
                <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-400" />
                <span>{formSuccess}</span>
              </div>
            )}

            {testOutcome && (
              <div
                role="status"
                className={`mt-4 flex items-start gap-2 rounded-lg border p-3 text-xs ${
                  testOutcome.success
                    ? 'border-emerald-500/30 bg-emerald-500/10 text-emerald-200'
                    : 'border-amber-500/30 bg-amber-500/10 text-amber-200'
                }`}
              >
                {testOutcome.success ? (
                  <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-400" />
                ) : (
                  <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-amber-400" />
                )}
                <div>
                  <p className="font-medium">{testOutcome.message}</p>
                  <p className="mt-0.5 font-mono text-[10.5px] opacity-80">
                    Code: {testOutcome.code} · Tested {formatDateTime(testOutcome.testedAt)}
                  </p>
                </div>
              </div>
            )}

            {/* 1. Credential Storage Mode */}
            <div className="mt-5">
              <label className="block text-xs font-medium text-slate-300">
                Credential storage mode
              </label>
              <div className="mt-2 grid gap-3 sm:grid-cols-2">
                <button
                  type="button"
                  onClick={() => {
                    setCredentialMode('SAVED');
                    setApiKeyInput('');
                  }}
                  className={`flex flex-col rounded-lg border p-3.5 text-left transition-colors ${
                    credentialMode === 'SAVED'
                      ? 'border-blue-500/60 bg-blue-500/10'
                      : 'border-atlas-border bg-atlas-bg hover:border-slate-700'
                  }`}
                >
                  <div className="flex items-center gap-2 text-xs font-semibold text-slate-100">
                    <Lock className="h-3.5 w-3.5 text-blue-400" />
                    <span>Save API Key Securely</span>
                  </div>
                  <p className="mt-1 text-[11px] leading-relaxed text-slate-400">
                    Encrypted with AES-256-GCM and a unique nonce before storing in MySQL. Never
                    returned in plaintext.
                  </p>
                </button>

                <button
                  type="button"
                  onClick={() => {
                    setCredentialMode('SESSION_ONLY');
                    setApiKeyInput(getSessionKey(selectedProvider.id));
                  }}
                  className={`flex flex-col rounded-lg border p-3.5 text-left transition-colors ${
                    credentialMode === 'SESSION_ONLY'
                      ? 'border-indigo-500/60 bg-indigo-500/10'
                      : 'border-atlas-border bg-atlas-bg hover:border-slate-700'
                  }`}
                >
                  <div className="flex items-center gap-2 text-xs font-semibold text-slate-100">
                    <KeyRound className="h-3.5 w-3.5 text-indigo-400" />
                    <span>Session-only API Key</span>
                  </div>
                  <p className="mt-1 text-[11px] leading-relaxed text-slate-400">
                    Held strictly in React runtime memory. Cleared on page refresh or logout; you
                    must re-enter it in new sessions.
                  </p>
                </button>
              </div>
            </div>

            {/* 2. API Key Input */}
            <div className="mt-5">
              <label htmlFor="ai-api-key" className="block text-xs font-medium text-slate-300">
                API Key
              </label>
              <div className="relative mt-1.5">
                <KeyRound className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-500" />
                <input
                  id="ai-api-key"
                  type={showApiKey ? 'text' : 'password'}
                  autoComplete="off"
                  value={apiKeyInput}
                  onChange={(e) => {
                    setApiKeyInput(e.target.value);
                    if (formError) setFormError('');
                  }}
                  placeholder={
                    credentialMode === 'SAVED' &&
                    existingConfig?.credentialMode === 'SAVED' &&
                    existingConfig?.hasSavedCredential
                      ? `Leave blank to keep existing key (${existingConfig.maskedApiKey})`
                      : `Enter your ${selectedProvider.displayName} API key`
                  }
                  className="h-10 w-full rounded-lg border border-atlas-border bg-atlas-bg pl-9 pr-10 font-mono text-xs text-slate-100 placeholder:text-slate-500 focus:border-blue-500/60 focus:outline-none"
                />
                <button
                  type="button"
                  onClick={() => setShowApiKey((prev) => !prev)}
                  aria-label={showApiKey ? 'Hide API key' : 'Show API key'}
                  className="absolute right-2.5 top-1/2 -translate-y-1/2 p-1 text-slate-400 hover:text-slate-200"
                >
                  {showApiKey ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                </button>
              </div>
              {credentialMode === 'SAVED' &&
                existingConfig?.credentialMode === 'SAVED' &&
                existingConfig?.hasSavedCredential && (
                  <p className="mt-1.5 text-[11px] text-slate-400">
                    Leave this field empty to keep your existing saved credential (
                    <code className="font-mono text-slate-300">{existingConfig.maskedApiKey}</code>
                    ).
                  </p>
                )}
            </div>

            {/* 3. Custom API Base URL (Custom Provider Only) */}
            {selectedProvider.requiresCustomBaseUrl && (
              <div className="mt-5">
                <label
                  htmlFor="ai-custom-url"
                  className="block text-xs font-medium text-slate-300"
                >
                  Custom API Base URL (HTTPS)
                </label>
                <input
                  id="ai-custom-url"
                  type="url"
                  value={customBaseUrl}
                  onChange={(e) => {
                    setCustomBaseUrl(e.target.value);
                    if (formError) setFormError('');
                  }}
                  placeholder="https://openrouter.ai/api/v1"
                  className="mt-1.5 h-10 w-full rounded-lg border border-atlas-border bg-atlas-bg px-3 font-mono text-xs text-slate-100 placeholder:text-slate-500 focus:border-blue-500/60 focus:outline-none"
                />
                <p className="mt-1 text-[11px] text-slate-500">
                  Must be a public HTTPS OpenAI-compatible base URL. Localhost and private network
                  targets are blocked.
                </p>
              </div>
            )}

            {/* 4. Model Selection */}
            <div className="mt-5">
              <label htmlFor="ai-model-id" className="block text-xs font-medium text-slate-300">
                Model ID
              </label>
              {selectedProvider.suggestedModels?.length > 0 && (
                <select
                  value={isCustomModelSelected ? '__custom__' : selectedModelId}
                  onChange={(e) => {
                    const val = e.target.value;
                    if (val === '__custom__') {
                      setSelectedModelId('');
                    } else {
                      setSelectedModelId(val);
                    }
                  }}
                  aria-label="Suggested models"
                  className="mt-1.5 h-10 w-full rounded-lg border border-atlas-border bg-atlas-bg px-3 font-mono text-xs text-slate-100 focus:border-blue-500/60 focus:outline-none"
                >
                  {selectedProvider.suggestedModels.map((model) => (
                    <option key={model.id} value={model.id}>
                      {model.label} ({model.id})
                    </option>
                  ))}
                  <option value="__custom__">Custom model ID...</option>
                </select>
              )}

              {(selectedProvider.requiresCustomBaseUrl || isCustomModelSelected) && (
                <input
                  id="ai-model-id"
                  type="text"
                  value={selectedModelId}
                  onChange={(e) => setSelectedModelId(e.target.value)}
                  placeholder="e.g. meta-llama/llama-3.3-70b-instruct"
                  className="mt-2 h-10 w-full rounded-lg border border-atlas-border bg-atlas-bg px-3 font-mono text-xs text-slate-100 placeholder:text-slate-500 focus:border-blue-500/60 focus:outline-none"
                />
              )}
            </div>

            {/* Action Buttons */}
            <div className="mt-6 flex flex-wrap items-center justify-between gap-3 border-t border-atlas-border-subtle pt-5">
              <div className="flex flex-wrap items-center gap-2.5">
                <Button type="submit" variant="primary" size="md" disabled={saving || testing}>
                  {saving ? (
                    <>
                      <Loader2 className="h-4 w-4 animate-spin" />
                      <span>Saving...</span>
                    </>
                  ) : (
                    <span>{existingConfig ? 'Update Configuration' : 'Save Configuration'}</span>
                  )}
                </Button>

                <Button
                  type="button"
                  variant="secondary"
                  size="md"
                  disabled={testing || saving}
                  onClick={handleTestConnection}
                >
                  {testing ? (
                    <>
                      <Loader2 className="h-4 w-4 animate-spin" />
                      <span>Testing...</span>
                    </>
                  ) : (
                    <>
                      <PlugZap className="h-4 w-4" />
                      <span>Test Connection</span>
                    </>
                  )}
                </Button>
              </div>

              {existingConfig && (
                <div>
                  {confirmDelete ? (
                    <div className="flex items-center gap-2 rounded-md border border-red-500/30 bg-red-500/10 px-2.5 py-1.5 text-xs">
                      <span className="text-red-200">Remove config?</span>
                      <button
                        type="button"
                        disabled={deleting}
                        onClick={handleDelete}
                        className="rounded bg-red-600 px-2 py-0.5 font-medium text-white hover:bg-red-500"
                      >
                        {deleting ? 'Removing...' : 'Confirm'}
                      </button>
                      <button
                        type="button"
                        disabled={deleting}
                        onClick={() => setConfirmDelete(false)}
                        className="rounded border border-slate-700 bg-atlas-bg px-2 py-0.5 text-slate-300"
                      >
                        Cancel
                      </button>
                    </div>
                  ) : (
                    <button
                      type="button"
                      onClick={() => setConfirmDelete(true)}
                      className="inline-flex items-center gap-1.5 rounded-md border border-slate-800 bg-atlas-bg px-3 py-2 text-xs text-slate-400 transition-colors hover:border-red-500/40 hover:text-red-300"
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                      <span>Remove Configuration</span>
                    </button>
                  )}
                </div>
              )}
            </div>
          </form>

          {/* Right Security & Status Card */}
          <div className="space-y-4 lg:col-span-4">
            <div className="atlas-glass rounded-2xl p-5">
              <h3 className="text-xs font-semibold uppercase tracking-wider text-slate-400">
                Configuration Status
              </h3>

              <dl className="mt-4 space-y-3 text-xs">
                <div>
                  <dt className="text-slate-500">Provider</dt>
                  <dd className="mt-0.5 font-medium text-slate-100">
                    {selectedProvider.displayName}
                  </dd>
                </div>

                <div>
                  <dt className="text-slate-500">Storage Mode</dt>
                  <dd className="mt-0.5 font-mono text-slate-200">
                    {existingConfig
                      ? existingConfig.credentialMode === 'SAVED'
                        ? 'Saved (AES-256-GCM Encrypted)'
                        : 'Session-only (Runtime Memory)'
                      : credentialMode === 'SAVED'
                        ? 'Saved (Pending Save)'
                        : 'Session-only (Runtime Memory)'}
                  </dd>
                </div>

                <div>
                  <dt className="text-slate-500">Masked Credential</dt>
                  <dd className="mt-0.5 font-mono text-slate-200">
                    {existingConfig?.credentialMode === 'SAVED' && existingConfig?.maskedApiKey
                      ? existingConfig.maskedApiKey
                      : getSessionKey(selectedProvider.id)
                        ? 'Held in runtime memory'
                        : 'No key stored'}
                  </dd>
                </div>

                <div>
                  <dt className="text-slate-500">Last Connection Test</dt>
                  <dd className="mt-0.5 font-mono text-slate-300">
                    {existingConfig?.lastTestedAt
                      ? formatDateTime(existingConfig.lastTestedAt)
                      : 'Not tested yet'}
                  </dd>
                  {existingConfig?.lastTestMessage && (
                    <p className="mt-1 text-[11px] text-slate-400">
                      {existingConfig.lastTestMessage}
                    </p>
                  )}
                </div>
              </dl>
            </div>

            <div className="atlas-glass rounded-2xl p-5 text-xs leading-relaxed text-slate-400">
              <div className="flex items-center gap-2 text-slate-200">
                <ShieldCheck className="h-4 w-4 text-cyan-400" />
                <h3 className="font-semibold">BYOK Security Model</h3>
              </div>
              <ul className="mt-3 space-y-2">
                <li>
                  • Saved keys are encrypted on the backend with AES-256-GCM and a fresh random
                  nonce per save.
                </li>
                <li>
                  • Decrypted keys are never sent back to the browser and are never logged.
                </li>
                <li>
                  • Session-only keys stay strictly in React memory and vanish on refresh or logout.
                </li>
                <li>
                  • All provider calls execute server-side through authenticated CODEATLAS routes.
                </li>
              </ul>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
