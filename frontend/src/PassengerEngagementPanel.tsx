import { useCallback, useEffect, useState, type FormEvent } from 'react';
import {
  closeLostItem,
  createFeedback,
  fetchBookings,
  fetchMyFeedback,
  fetchMyLostItems,
  reportLostItem,
  type Booking,
  type Feedback,
  type LostItem,
} from './api';

function formatDateTime(value: string | null): string {
  if (!value) {
    return '—';
  }
  return new Date(value).toLocaleString(undefined, {
    month: 'short',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  });
}

export default function PassengerEngagementPanel() {
  const [bookings, setBookings] = useState<Booking[]>([]);
  const [feedback, setFeedback] = useState<Feedback[]>([]);
  const [lostItems, setLostItems] = useState<LostItem[]>([]);
  const [tripId, setTripId] = useState('');
  const [rating, setRating] = useState(5);
  const [comment, setComment] = useState('');
  const [lostTripId, setLostTripId] = useState('');
  const [itemName, setItemName] = useState('');
  const [description, setDescription] = useState('');
  const [contactPhone, setContactPhone] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const load = useCallback(async () => {
    try {
      const [allBookings, myFeedback, myLostItems] = await Promise.all([
        fetchBookings(),
        fetchMyFeedback(),
        fetchMyLostItems(),
      ]);
      setBookings(allBookings.filter((booking) => booking.status === 'CONFIRMED'));
      setFeedback(myFeedback);
      setLostItems(myLostItems);
      setError(null);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not load feedback data');
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  async function submitFeedback(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      await createFeedback({
        tripId: tripId || null,
        rating,
        comment: comment.trim() || undefined,
      });
      setComment('');
      setRating(5);
      setNotice('Thanks! Your feedback was published.');
      await load();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not submit feedback');
    } finally {
      setBusy(false);
    }
  }

  async function submitLostItem(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      await reportLostItem({
        tripId: lostTripId || null,
        itemName: itemName.trim(),
        description: description.trim() || undefined,
        contactPhone: contactPhone.trim() || undefined,
      });
      setItemName('');
      setDescription('');
      setContactPhone('');
      setNotice('Lost item reported. The operator will be able to review it.');
      await load();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not report lost item');
    } finally {
      setBusy(false);
    }
  }

  async function handleClose(itemId: string) {
    setBusy(true);
    setError(null);
    try {
      await closeLostItem(itemId);
      setNotice('Lost item report closed.');
      await load();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not close report');
    } finally {
      setBusy(false);
    }
  }

  const tripLabel = (booking: Booking) =>
    `${booking.reference} · ${booking.routeCode ?? 'Route'} · ${booking.tripId.slice(0, 8)}`;

  return (
    <section className="panel passenger-engagement">
      <div className="panel-title">
        <div>
          <p className="eyebrow">Phase 8 · feedback & lost and found</p>
          <h2>Rate your trip</h2>
          <p className="panel-subtitle">
            Share feedback on a confirmed booking and report lost items from your journeys.
          </p>
        </div>
      </div>

      {error && <div className="notice notice-error inline">{error}</div>}
      {notice && <div className="notice notice-success inline">{notice}</div>}

      <div className="engagement-grid">
        <div className="engagement-column">
          <form className="fleet-form" onSubmit={(event) => void submitFeedback(event)}>
            <h3>Submit feedback</h3>
            <label>
              Trip
              <select value={tripId} onChange={(event) => setTripId(event.target.value)}>
                <option value="">General feedback</option>
                {bookings.map((booking) => (
                  <option key={booking.bookingId} value={booking.tripId}>{tripLabel(booking)}</option>
                ))}
              </select>
            </label>
            <label>
              Rating
              <select value={rating} onChange={(event) => setRating(Number(event.target.value))}>
                {[5, 4, 3, 2, 1].map((value) => (
                  <option key={value} value={value}>{value} star{value === 1 ? '' : 's'}</option>
                ))}
              </select>
            </label>
            <label>
              Comment
              <textarea
                rows={3}
                maxLength={2000}
                value={comment}
                onChange={(event) => setComment(event.target.value)}
                placeholder="How was the journey?"
              />
            </label>
            <button className="primary-button" type="submit" disabled={busy}>
              {busy ? 'Saving' : 'Publish feedback'}
            </button>
          </form>

          <div className="fleet-list">
            {feedback.length === 0 && <p className="empty-state">No feedback submitted yet.</p>}
            {feedback.map((item) => (
              <article className="fleet-item" key={item.id}>
                <div>
                  <strong>{'★'.repeat(item.rating)}{'☆'.repeat(5 - item.rating)}</strong>
                  <span>{item.comment ?? 'No comment'}</span>
                  <span>{item.tripId ? `Trip ${item.tripId.slice(0, 8)}` : 'General feedback'}</span>
                </div>
                <div className="fleet-meta">
                  <span className="chip chip-on">{item.status}</span>
                  <span>{formatDateTime(item.createdAt)}</span>
                </div>
              </article>
            ))}
          </div>
        </div>

        <div className="engagement-column">
          <form className="fleet-form" onSubmit={(event) => void submitLostItem(event)}>
            <h3>Report a lost item</h3>
            <label>
              Trip
              <select value={lostTripId} onChange={(event) => setLostTripId(event.target.value)}>
                <option value="">Not trip specific</option>
                {bookings.map((booking) => (
                  <option key={booking.bookingId} value={booking.tripId}>{tripLabel(booking)}</option>
                ))}
              </select>
            </label>
            <label>
              Item
              <input
                required
                maxLength={150}
                value={itemName}
                onChange={(event) => setItemName(event.target.value)}
                placeholder="Black backpack"
              />
            </label>
            <label>
              Description
              <textarea
                rows={2}
                maxLength={2000}
                value={description}
                onChange={(event) => setDescription(event.target.value)}
                placeholder="Where and when you last saw it"
              />
            </label>
            <label>
              Contact phone
              <input
                maxLength={20}
                value={contactPhone}
                onChange={(event) => setContactPhone(event.target.value)}
                placeholder="Optional"
              />
            </label>
            <button className="primary-button" type="submit" disabled={busy || !itemName.trim()}>
              {busy ? 'Saving' : 'Report lost item'}
            </button>
          </form>

          <div className="fleet-list">
            {lostItems.length === 0 && <p className="empty-state">No lost items reported.</p>}
            {lostItems.map((item) => (
              <article className="fleet-item" key={item.id}>
                <div>
                  <strong>{item.itemName}</strong>
                  <span>{item.description ?? 'No description'}</span>
                  <span>{item.tripId ? `Trip ${item.tripId.slice(0, 8)}` : 'Not trip specific'}</span>
                </div>
                <div className="fleet-meta">
                  <span className={item.status === 'REPORTED' ? 'chip' : 'chip chip-on'}>{item.status}</span>
                  <span>{formatDateTime(item.reportedAt)}</span>
                  {(item.status === 'REPORTED' || item.status === 'FOUND') && (
                    <button
                      type="button"
                      className="secondary-button small"
                      disabled={busy}
                      onClick={() => void handleClose(item.id)}
                    >
                      Close
                    </button>
                  )}
                </div>
              </article>
            ))}
          </div>
        </div>
      </div>
    </section>
  );
}
