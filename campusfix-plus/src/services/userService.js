import api, { publicApi } from './apiClient';
import { requestPasswordReset } from './authService';

export async function getUsers(filters = {}) {
  const { data } = await api.get('/admin/users');
  const query = filters.search?.toLowerCase();
  return data.filter(u => {
    if (filters.role && filters.role !== 'ALL' && u.role !== filters.role) return false;
    if (filters.status && filters.status !== 'ALL' && u.isActive !== (filters.status === 'ACTIVE')) return false;
    return !query || [u.name, u.email, u.employeeId, u.rollNumber, u.department]
      .some(field => field?.toLowerCase().includes(query));
  });
}

export const getUserByIdService = async id => (await api.get('/admin/users/' + id)).data;
export async function getStaffList() {
  return (await getUsers({ status: 'ACTIVE' })).filter(u =>
    ['STAFF','MAINTENANCE_STAFF','DEPARTMENT_STAFF'].includes(u.role));
}
export const getStaffByDepartment = async department =>
  (await getStaffList()).filter(user => user.department === department);

const staff = ({ email, name, role, department, assignedDepartment, designation, employeeId, phone }) =>
  ({ email: email.trim(), name, role, department: assignedDepartment || department, designation, employeeId, phone });

export const createStaffUser = async data =>
  (await api.post('/admin/users', { ...staff(data), password: data.password })).data;
export const createInvitation = async data => (await api.post('/admin/invitations', staff(data))).data;
export const lookupInvitation = async token => (await publicApi.post('/invitations/lookup', { token })).data;
export const acceptInvitation = async data => (await publicApi.post('/invitations/accept', data)).data;
export const rejectInvitation = async data => (await publicApi.post('/invitations/reject', data)).data;
export const getInvitations = async () => (await api.get('/admin/invitations')).data;
export const renewInvitation = async id => (await api.post('/admin/invitations/' + id + '/renew')).data;
export const revokeInvitation = async id => (await api.post('/admin/invitations/' + id + '/revoke')).data;
export const getAuditLogs = async (limit=50) => (await api.get('/admin/audit', { params: { limit } })).data;
export const initiatePasswordReset = requestPasswordReset;
export const toggleUserStatus = async id => (await api.post('/admin/users/' + id + '/toggle')).data;
export const changeUserRole = async (id, role) => (await api.patch('/admin/users/' + id + '/role', { role })).data;
export const updateUser = async (id, patch) => (await api.patch('/admin/users/' + id, patch)).data;

const queue = '/admin/account-requests';
export const getRequestCount = async () => (await api.get(queue + '/count')).data.pending;
export const getAccountRequests = async () => (await api.get(queue)).data;
export const reviewAccountRequest = (id, action, decision) => api.post(queue + '/' + id + '/' + action, decision);
