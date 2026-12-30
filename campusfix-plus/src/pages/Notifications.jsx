import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '../hooks/useAuth';
import { getNotifications, markRead, subscribeToUserNotifications } from '../services/notificationService';
import Card from '../components/ui/Card';
import PageHeader from '../components/ui/PageHeader';
import ErrorState from '../components/ui/ErrorState';

export default function Notifications() {
  const { user, role } = useAuth();
  const navigate = useNavigate();
  const [items, setItems] = useState(null);
  const [error, setError] = useState('');
  const [retry, setRetry] = useState(0);

  useEffect(() => {
    let active = true;
    async function load() {
      try {
        const rows = await getNotifications(user.id, { role });
        if (active) {
          setItems(rows);
          setError('');
        }
      } catch (err) {
        if (active) setError(err.message);
      }
    }
    load();
    const unsubscribe = subscribeToUserNotifications(load);
    return () => { active = false; unsubscribe(); };
  }, [user.id, role, retry]);

  async function open(item) {
    try {
      if (!item.read) await markRead(item.id);
      navigate(item.link);
    } catch (err) {
      setError(err.message);
    }
  }

  return (
    <div className="space-y-5">
      <PageHeader title="Notifications" subtitle="Recent updates on campus repairs." />
      <Card className="divide-y divide-slate-100">
        {error ? <ErrorState message={error} onRetry={() => setRetry(n => n + 1)} /> :
          !items ? <p role="status">Loading notifications…</p> :
          !items.length ? <p className="text-sm text-slate-600">No recent notifications.</p> :
          items.map(item => (
            <button type="button" key={item.id} onClick={() => open(item)}
              className="block w-full rounded-lg p-3 text-left text-sm hover:bg-slate-50">
              <span className="block font-semibold text-slate-900">
                {!item.read && <span className="mr-2 text-primary-700">Unread</span>}
                {item.title}
              </span>
              <span className="block break-words text-slate-600">{item.body}</span>
              {item.createdAt && <time className="text-xs text-slate-500" dateTime={item.createdAt}>{new Date(item.createdAt).toLocaleString()}</time>}
            </button>
          ))}
      </Card>
    </div>
  );
}
