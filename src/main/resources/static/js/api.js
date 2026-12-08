let csrf = null;

export class ApiError extends Error {
  constructor(status, message) { super(message); this.status = status; }
}

export function resetCsrf() { csrf = null; }

export async function api(path, { method = 'GET', body } = {}) {
  const headers = { Accept: 'application/json' };
  if (method !== 'GET') {
    if (!csrf) csrf = await api('/api/auth/csrf');
    headers[csrf.headerName] = csrf.token;
  }
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  let response;
  try {
    response = await fetch(path, { method, headers, credentials: 'same-origin',
      body: body === undefined ? undefined : JSON.stringify(body) });
  } catch {
    throw new ApiError(0, 'Cannot reach the server.');
  }
  const text = await response.text();
  let data = null;
  try { data = text ? JSON.parse(text) : null; } catch { /* non-JSON error page */ }
  if (!response.ok) {
    if (response.status === 401 && !path.startsWith('/api/auth/')) {
      resetCsrf();
      location.hash = '#/login';
    }
    if (response.status === 403) resetCsrf();
    throw new ApiError(response.status, data?.error || `Request failed (${response.status})`);
  }
  return data;
}
