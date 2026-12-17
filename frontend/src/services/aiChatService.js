import apiClient, { fetchWithApiAuth } from './apiClient';

export async function listAiRepositories({ signal } = {}) {
  const response = await apiClient.get('/api/v1/ai/repositories', { signal });
  return response.data;
}

export async function listConversations({ signal } = {}) {
  const response = await apiClient.get('/api/v1/ai/conversations', { signal });
  return response.data;
}

export async function createConversation(payload = {}) {
  const response = await apiClient.post('/api/v1/ai/conversations', payload);
  return response.data;
}

export async function renameConversation(conversationId, title) {
  const response = await apiClient.patch(`/api/v1/ai/conversations/${conversationId}`, { title });
  return response.data;
}

export async function updateConversationRepositoryContext(conversationId, repositoryId) {
  const response = await apiClient.post(
    `/api/v1/ai/conversations/${conversationId}/repository-context`,
    { repositoryId: repositoryId || null }
  );
  return response.data;
}

export async function deleteConversation(conversationId) {
  const response = await apiClient.delete(`/api/v1/ai/conversations/${conversationId}`);
  return response.data;
}

export async function listConversationMessages(conversationId, page = 0, size = 100, { signal } = {}) {
  const response = await apiClient.get(`/api/v1/ai/conversations/${conversationId}/messages`, {
    params: { page, size },
    signal,
  });
  return response.data;
}

/**
 * Streams a chat message response over Server-Sent Events (SSE) using fetch
 * so JWT Authorization headers and POST JSON bodies work without EventSource limits.
 */
export async function streamConversationMessage(
  conversationId,
  payload,
  { onRetrieving, onStart, onDelta, onDone, onError, signal } = {}
) {
  const response = await fetchWithApiAuth(
    `/api/v1/ai/conversations/${conversationId}/messages/stream`,
    {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Accept: 'text/event-stream',
      },
      body: JSON.stringify(payload),
      signal,
    }
  );

  if (!response.ok) {
    let message = `Request failed (${response.status})`;
    try {
      const text = await response.text();
      if (text) {
        const parsed = JSON.parse(text);
        if (parsed?.message) {
          message = parsed.message;
        }
      }
    } catch {
      // Ignore parse failure on non-JSON error responses
    }
    throw new Error(message);
  }

  if (!response.body) {
    throw new Error('Streaming response body is unavailable in this browser.');
  }

  const reader = response.body.getReader();
  const decoder = new TextDecoder('utf-8');
  let buffer = '';
  let receivedDone = false;
  let receivedError = false;

  const dispatchBlock = (rawBlock) => {
    const block = rawBlock.replace(/\r/g, '');
    if (!block.trim()) {
      return;
    }

    let eventName = 'message';
    const dataLines = [];
    for (const line of block.split('\n')) {
      if (line.startsWith(':')) {
        continue;
      }
      if (line.startsWith('event:')) {
        eventName = line.slice(6).trim();
      } else if (line.startsWith('data:')) {
        dataLines.push(line.slice(5).trimStart());
      }
    }

    if (dataLines.length === 0) {
      return;
    }

    const rawData = dataLines.join('\n');
    let parsedData = rawData;
    try {
      parsedData = JSON.parse(rawData);
    } catch {
      // Plain-text fallback
    }

    if (eventName === 'retrieving') {
      onRetrieving?.(parsedData);
    } else if (eventName === 'start') {
      onStart?.(parsedData);
    } else if (eventName === 'delta') {
      const text = typeof parsedData === 'string' ? parsedData : parsedData?.text || '';
      if (text) {
        onDelta?.(text);
      }
    } else if (eventName === 'done') {
      receivedDone = true;
      onDone?.(parsedData);
    } else if (eventName === 'error') {
      receivedError = true;
      const errMsg =
        typeof parsedData === 'string'
          ? parsedData
          : parsedData?.message || 'AI provider streaming failed.';
      onError?.(new Error(errMsg));
    }
  };

  while (true) {
    const { value, done } = await reader.read();
    if (done) {
      break;
    }
    buffer += decoder.decode(value, { stream: true });
    let separatorIdx;
    while ((separatorIdx = buffer.search(/\r?\n\r?\n/)) !== -1) {
      const match = buffer.match(/\r?\n\r?\n/);
      const block = buffer.slice(0, separatorIdx);
      buffer = buffer.slice(separatorIdx + match[0].length);
      dispatchBlock(block);
    }
  }

  const remainder = buffer + decoder.decode();
  if (remainder.trim()) {
    dispatchBlock(remainder);
  }

  if (!receivedDone && !receivedError && !signal?.aborted) {
    throw new Error('Stream ended unexpectedly before completion.');
  }
}
