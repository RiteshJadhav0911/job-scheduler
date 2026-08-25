const BASE = '/api';

function authHeaders() {
  const token = localStorage.getItem('token');
  return token ? { Authorization: `Bearer ${token}` } : {};
}

async function request(path, options = {}) {
  const res = await fetch(`${BASE}${path}`, {
    ...options,
    headers: {
      'Content-Type': 'application/json',
      ...authHeaders(),
      ...(options.headers || {}),
    },
  });
  if (!res.ok) {
    const text = await res.text().catch(() => '');
    throw new Error(text || `Request failed: ${res.status}`);
  }
  const contentType = res.headers.get('content-type') || '';
  return contentType.includes('application/json') ? res.json() : null;
}

export const api = {
  login: (body) => request('/auth/login', { method: 'POST', body: JSON.stringify(body) }),
  register: (body) => request('/auth/register', { method: 'POST', body: JSON.stringify(body) }),

  listProjects: () => request('/projects'),
  createProject: (body) => request('/projects', { method: 'POST', body: JSON.stringify(body) }),

  listQueues: (projectId) => request(`/projects/${projectId}/queues`),
  createQueue: (projectId, body) => request(`/projects/${projectId}/queues`, { method: 'POST', body: JSON.stringify(body) }),
  queueStats: (projectId, queueId) => request(`/projects/${projectId}/queues/${queueId}/stats`),
  pauseQueue: (projectId, queueId) => request(`/projects/${projectId}/queues/${queueId}/pause`, { method: 'POST' }),
  resumeQueue: (projectId, queueId) => request(`/projects/${projectId}/queues/${queueId}/resume`, { method: 'POST' }),

  listJobs: (queueId, status, page = 0) =>
    request(`/jobs?queueId=${queueId}${status ? `&status=${status}` : ''}&page=${page}&size=20`),
  createJob: (body) => request('/jobs', { method: 'POST', body: JSON.stringify(body) }),
  reprocessDeadLetter: (dlqId) => request(`/jobs/dead-letter/${dlqId}/reprocess`, { method: 'POST' }),

  listWorkers: (projectId) => request(`/workers?projectId=${projectId}`),

  dashboardMetrics: (projectId) => request(`/projects/${projectId}/dashboard/metrics`),

  listRetryPolicies: (projectId) => request(`/projects/${projectId}/retry-policies`),
  createRetryPolicy: (projectId, body) => request(`/projects/${projectId}/retry-policies`, { method: 'POST', body: JSON.stringify(body) }),
};
