import axios from 'axios';

export const baseURL = (import.meta.env.VITE_API_URL || 'http://localhost:8080/api/v1').replace(/\/$/, '');
const options = { baseURL, withCredentials: true, timeout: 15000, headers: { 'X-CampusFix': '1' } };
export const publicApi = axios.create(options);
const api = axios.create(options);

let token = null;
let identity = null;
let pendingRefresh = null;
let generation = 0;

function failure(err) {
  const message = err.response?.data?.message || (err.response ? err.message : 'Cannot reach the CampusFix server.');
  return Promise.reject(Object.assign(new Error(message), { status: err.response?.status }));
}

publicApi.interceptors.response.use(response => response, failure);

export function clearSession() {
  generation++;
  token = null;
  identity = null;
  window.dispatchEvent(new Event('campus:logout'));
}

export function startSession(data) {
  generation++;
  identity = data.user.id;
  token = data.accessToken;
  return data.user;
}

// Serialize cookie rotation across tabs, and share one in-flight refresh per tab.
export function withCookieLock(operation) {
  return navigator.locks ? navigator.locks.request('campus-refresh', operation) : operation();
}

export function refresh() {
  if (!pendingRefresh) {
    const current = generation;
    const rotate = async () => {
      if (current !== generation) return null;
      const { data } = await publicApi.post('/auth/refresh');
      if (current !== generation) return null;
      if (identity && identity !== data.user.id) {
        clearSession();
        return null;
      }
      identity = data.user.id;
      token = data.accessToken;
      return data.user;
    };
    pendingRefresh = withCookieLock(rotate)
      .catch(err => {
        if (current === generation && err.status === 401) clearSession();
        throw err;
      })
      .finally(() => { pendingRefresh = null; });
  }
  return pendingRefresh;
}

api.interceptors.request.use(config => {
  config.generation = generation;
  if (token) config.headers.Authorization = 'Bearer ' + token;
  return config;
});

api.interceptors.response.use(response => {
  if (response.config.generation !== generation) throw new Error('Session changed.');
  return response;
}, async err => {
  const request = err.config;
  if (err.response?.status !== 401 || !request || request.retried || generation !== request.generation)
    return failure(err);
  request.retried = true;
  if (request.headers.Authorization === 'Bearer ' + token || !token) await refresh();
  if (!token || generation !== request.generation) return failure(err);
  return api(request);
});

export default api;
