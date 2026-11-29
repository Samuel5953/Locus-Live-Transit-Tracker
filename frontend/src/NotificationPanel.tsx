import { useCallback, useEffect, useState } from 'react';
import {
  fetchNotifications,
  fetchUnreadNotificationCount,
  markAllNotificationsRead,
  markNotificationRead,
  type AppNotification,
} from './api';

function formatWhen(value: string): string {
  return new Date(value).toLocaleString(undefined, {
    month: 'short',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  });
}

export default function NotificationPanel() {
  const [items, setItems] = useState<AppNotification[]>([]);
  const [unread, setUnread] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [list, count] = await Promise.all([
        fetchNotifications(),
        fetchUnreadNotificationCount(),
      ]);
      setItems(list);
      setUnread(count.count);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not load notifications');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  async function handleRead(notification: AppNotification) {
    if (notification.readAt) {
      return;
    }
    try {
      const updated = await markNotificationRead(notification.id);
      setItems((current) => current.map((item) => (item.id === updated.id ? updated : item)));
      setUnread((current) => Math.max(0, current - 1));
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not update notification');
    }
  }

  async function handleReadAll() {
    try {
      await markAllNotificationsRead();
      const now = new Date().toISOString();
      setItems((current) => current.map((item) => ({ ...item, readAt: item.readAt ?? now })));
      setUnread(0);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not update notifications');
    }
  }

  return (
    <article className="panel role-panel notification-panel">
      <div className="panel-title">
        <div>
          <p className="eyebrow">Phase 7 · notifications</p>
          <h2>Notifications</h2>
          <p className="panel-subtitle">
            Payments, reminders and disruption alerts delivered to this account.
          </p>
        </div>
        <div className="notification-actions">
          <span className={`chip ${unread > 0 ? 'chip-on' : ''}`}>{unread} unread</span>
          <button
            type="button"
            className="secondary-button small"
            onClick={() => void handleReadAll()}
            disabled={unread === 0}
          >
            Mark all read
          </button>
          <button
            type="button"
            className="secondary-button small"
            onClick={() => void load()}
            disabled={loading}
          >
            {loading ? 'Loading' : 'Refresh'}
          </button>
        </div>
      </div>

      {error && <div className="notice notice-error inline">{error}</div>}

      <div className="fleet-list">
        {!loading && items.length === 0 && <p className="empty-state">No notifications yet.</p>}
        {items.slice(0, 12).map((notification) => (
          <button
            type="button"
            className={`fleet-item notification-item ${notification.readAt ? '' : 'unread'}`}
            key={notification.id}
            onClick={() => void handleRead(notification)}
          >
            <div>
              <strong>{notification.title}</strong>
              <span>{notification.body}</span>
            </div>
            <div className="fleet-meta">
              <span className="chip">{notification.type.replaceAll('_', ' ')}</span>
              <span>{formatWhen(notification.createdAt)}</span>
            </div>
          </button>
        ))}
      </div>
    </article>
  );
}
