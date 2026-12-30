import { portalForRole } from '../constants/navigation';
import api from './apiClient';
import realtimeService from './realtimeService';

function formatNotification(n, userRole) {
  const portal = portalForRole(userRole);
  const collection = portal === 'staff' ? 'tasks' : 'complaints';
  const link = portal === 'student' && /^(Following ·|Duplicate )/.test(n.title) ? '/student/supported' :
    portal === 'admin' && n.title.startsWith('Duplicate ') ? '/admin/duplicates' : n.complaint_id ? '/' + portal + '/' + collection + '/' + encodeURIComponent(n.complaint_id) : '/' + portal + '/notifications';

  return {
    id: n.id,
    userId: n.recipient_id,
    complaintId: n.complaint_id,
    type: n.type,
    title: n.title,
    body: n.message,
    read: n.is_read,
    createdAt: n.created_at,
    link,
  };
}

export async function getNotifications(userId, { role, limit, unreadOnly } = {}) {
  if (!userId) return [];
  const { data } = await api.get('/notifications', { params: { limit, unreadOnly } });
  return data.map(n => formatNotification(n,role));
}
async function updateRead(path) {
  const response = await api.post(path);
  window.dispatchEvent(new Event('campus:notifications-read'));
  return response;
}

export const markRead = id => updateRead('/notifications/' + id + '/read');
export const markAllRead = () => updateRead('/notifications/read');
export const getUnreadCount = async () => (await api.get('/notifications/unread')).data;
export function subscribeToUserNotifications(handler) {
  window.addEventListener('campus:notifications-read', handler);
  const unsubscribe = realtimeService.onNotification(handler);
  return () => {
    window.removeEventListener('campus:notifications-read', handler);
    unsubscribe();
  };
}
