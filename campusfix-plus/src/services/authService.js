import api, { baseURL, clearSession, publicApi, refresh, startSession, withCookieLock } from './apiClient';

async function authenticate(path, payload) {
  return withCookieLock(async () => {
    const { data } = await publicApi.post('/auth/' + path, payload);
    return startSession(data);
  });
}

export const login = credentials => authenticate('login', credentials);
export const register = ({ name, email, password, rollNumber, department }) =>
  authenticate('register', { name, email: email.trim(), password, rollNumber, department });
export async function submitAccountRequest(data) {
  const response = await publicApi.post('/account-requests', data);
  if (response.status !== 201 || response.data?.status !== 'PENDING' || response.data.requestedType !== data.requestedType) {
    throw new Error('We could not confirm your request. Contact your campus administrator before trying again.');
  }
}

export async function getMe() {
  try {
    return await refresh();
  } catch (err) {
    if (err.status === 401) return null;
    throw err;
  }
}

export async function logout() {
  try {
    await withCookieLock(() => api.post('/auth/logout'));
  } finally {
    clearSession();
  }
}

export const providers = async () => (await publicApi.get('/auth/providers')).data;
export const academicDepartments = async () => (await publicApi.get('/auth/academic-departments')).data;

export async function signInWithGoogle() {
  window.location.assign(baseURL.replace(/\/api\/v1$/, '') + '/oauth2/authorization/google');
}

export const requestPasswordReset = email => publicApi.post('/auth/forgot-password', { email: email.trim() });
export async function resetPassword(token, newPassword) {
  await publicApi.post('/auth/reset-password', { token, newPassword });
  clearSession();
}

export async function changePassword(currentPassword, newPassword) {
  await api.post('/auth/change-password', { currentPassword, newPassword });
  clearSession();
}
