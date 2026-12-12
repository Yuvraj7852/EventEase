import { useEffect, useState } from "react";
import { api, formatDateTime, formatMoney } from "../api.js";

export default function MyBookingsPage() {
  const [bookings, setBookings] = useState(null);
  const [error, setError] = useState("");

  async function loadBookings() {
    try {
      setBookings(await api("/api/bookings/me"));
    } catch (err) {
      setError(err.message);
    }
  }

  useEffect(() => {
    loadBookings();
  }, []);

  return (
    <div className="space-y-4">
      <h1 className="text-4xl font-extrabold">My bookings</h1>
      {error && <p className="notice-bad" role="alert">{error}</p>}
      {!bookings && !error && <p className="text-muted">Loading…</p>}
      {bookings && bookings.length === 0 && <p className="card text-muted">You have not booked anything yet.</p>}
      {bookings?.map((booking) => (
        <BookingCard key={booking.id} booking={booking} onChanged={loadBookings} />
      ))}
    </div>
  );
}

function BookingCard({ booking, onChanged }) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [history, setHistory] = useState(null);

  const cancelled = booking.status === "CANCELLED";
  const eventStarted = new Date(booking.eventStartTime) <= new Date();

  async function handleCancel() {
    if (!window.confirm("Cancel this booking? Your seats will be released.")) return;
    setError("");
    setBusy(true);
    try {
      await api("/api/bookings/" + booking.id + "/cancel", { method: "POST" });
      setHistory(null);
      onChanged();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  async function toggleHistory() {
    if (history) {
      setHistory(null);
      return;
    }
    try {
      setHistory(await api("/api/bookings/" + booking.id + "/history"));
    } catch (err) {
      setError(err.message);
    }
  }

  return (
    <article className="card space-y-3">
      <div className="flex flex-wrap items-start justify-between gap-2">
        <div>
          <h2 className="text-xl font-bold">{booking.eventTitle}</h2>
          <p className="text-sm text-muted">{formatDateTime(booking.eventStartTime)}</p>
        </div>
        <span className={"rounded-full px-3 py-1 text-xs font-bold " + (cancelled ? "bg-bad-soft text-bad" : "bg-good-soft text-good")}>
          {booking.status}
        </span>
      </div>
      <dl className="grid grid-cols-2 gap-x-4 gap-y-2 text-sm sm:grid-cols-4">
        <div><dt className="label">Reference</dt><dd className="font-bold">{booking.bookingReference}</dd></div>
        <div><dt className="label">Tickets</dt><dd>{booking.quantity}</dd></div>
        <div><dt className="label">Price each</dt><dd>{formatMoney(booking.pricePerTicket)}</dd></div>
        <div><dt className="label">Total paid</dt><dd className="font-bold">{formatMoney(booking.totalAmount)}</dd></div>
      </dl>
      {error && <p className="notice-bad" role="alert">{error}</p>}
      <div className="flex flex-wrap gap-2">
        {!cancelled && !eventStarted && (
          <button className="btn-outline" disabled={busy} onClick={handleCancel}>{busy ? "Cancelling…" : "Cancel booking"}</button>
        )}
        <button className="btn-outline" onClick={toggleHistory}>{history ? "Hide history" : "Show history"}</button>
      </div>
      {history && (
        <ol className="space-y-1 border-t border-line pt-3 text-sm">
          {history.map((entry, index) => (
            <li key={index}>
              <span className="font-bold">{entry.action}</span> · {formatDateTime(entry.createdAt)} · {entry.details}
            </li>
          ))}
        </ol>
      )}
    </article>
  );
}
