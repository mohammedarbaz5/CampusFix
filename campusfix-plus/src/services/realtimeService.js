import api from './apiClient';

const listeners = { created: new Set(), updated: new Set(), notification: new Set() };
let connection;

// One authenticated long poll serves both the dashboard and notification menu.
async function listen(signal) {
  while (!signal.aborted) {
    try {
      const { data } = await api.get('/events', { signal, timeout: 30000 });
      if (!data?.id || signal.aborted) continue;
      listeners.notification.forEach(fn => fn());
      const group = data.created ? listeners.created : listeners.updated;
      if (group.size) {
        const complaint = await api.get('/complaints/' + data.id, { signal });
        if (!signal.aborted) group.forEach(fn => fn(complaint.data));
      }
    } catch (err) {
      if (signal.aborted || err.status === 401) break;
      await new Promise(resolve => setTimeout(resolve, 3000));
    }
  }
}

function subscribe(group, handler) {
  listeners[group].add(handler);
  if (!connection) {
    connection = new AbortController();
    listen(connection.signal);
  }
  return () => {
    listeners[group].delete(handler);
    if (Object.values(listeners).every(set => !set.size)) cleanup();
  };
}

function cleanup() {
  connection?.abort();
  connection = null;
  Object.values(listeners).forEach(set => set.clear());
}

window.addEventListener('campus:logout', cleanup);
export const realtimeService = {
  syncUser(user) { if (!user) cleanup(); },
  onComplaintCreated: fn => subscribe('created', fn),
  onComplaintUpdated: fn => subscribe('updated', fn),
  onNotification: fn => subscribe('notification', fn),
  cleanup,
};
export default realtimeService;
