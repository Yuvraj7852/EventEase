import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { api, formatDateTime, formatMoney } from "../api.js";
import ConfirmModal from "../components/ConfirmModal.jsx";
import { BookingStatusBadge } from "../components/StatusBadge.jsx";

const FILTERS = [
  { id: "ALL", label: "All" },
  { id: "CONFIRMED", label: "Confirmed" },
  { id: "PENDING", label: "Pending" },
  { id: "CLOSED", label: "Cancelled / Expired" },
];

export default function MyBookingsPage() {
  const [bookings, setBookings] = useState(null);
  const [filter, setFilter] = useState("ALL");
  const [error, setError] = useState("");
  const [cancelTarget, setCancelTarget] = useState(null);
  const [cancelling, setCancelling] = useState(false);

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

  async function confirmCancel() {
    if (!cancelTarget) return;
    setCancelling(true);
    setError("");
    try {
      await api("/api/bookings/" + cancelTarget.id + "/cancel", { method: "POST" });
      setCancelTarget(null);
      await loadBookings();
    } catch (err) {
      setError(err.message);
      setCancelTarget(null);
    } finally {
      setCancelling(false);
    }
  }

  const filtered = (bookings || []).filter((b) => {
    if (filter === "ALL") return true;
    if (filter === "CONFIRMED") return b.status === "CONFIRMED";
    if (filter === "PENDING") return b.status === "PENDING";
    return b.status === "CANCELLED" || b.status === "EXPIRED";
  });

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-3xl font-extrabold sm:text-4xl">My Bookings</h1>
          <p className="text-sm text-muted">Track reservations, complete pending payments, and access individual QR tickets.</p>
        </div>
        <Link to="/payments" className="btn-outline">View Payment History</Link>
      </div>

      <div className="flex flex-wrap gap-2">
        {FILTERS.map((f) => (
          <button
            key={f.id}
            type="button"
            onClick={() => setFilter(f.id)}
            className={
              "cursor-pointer rounded-full px-4 py-1.5 text-xs font-bold transition " +
              (filter === f.id ? "bg-ink text-white" : "border border-line bg-card text-ink hover:border-ink")
            }
          >
            {f.label}
          </button>
        ))}
      </div>

      {error && <p className="notice-bad" role="alert">{error}</p>}

      {!bookings && !error && (
        <div className="space-y-3">
          {[1, 2].map((i) => <div key={i} className="card h-36 animate-pulse bg-zinc-100" />)}
        </div>
      )}

      {bookings && filtered.length === 0 && (
        <div className="card py-10 text-center space-y-3">
          <p className="font-bold">No bookings found in this view.</p>
          <Link to="/" className="btn">Browse Events</Link>
        </div>
      )}

      <div className="space-y-4">
        {filtered.map((booking) => (
          <BookingCard key={booking.id} booking={booking} onRequestCancel={setCancelTarget} />
        ))}
      </div>

      <ConfirmModal
        open={Boolean(cancelTarget)}
        title="Cancel booking?"
        description={
          cancelTarget
            ? `Cancel booking ${cancelTarget.bookingReference} (${cancelTarget.quantity} ticket(s) for ${cancelTarget.eventTitle})? Seats will be released immediately.`
            : ""
        }
        confirmLabel="Yes, Cancel Booking"
        confirmVariant="btn-danger"
        busy={cancelling}
        onConfirm={confirmCancel}
        onCancel={() => setCancelTarget(null)}
      />
    </div>
  );
}

function BookingCard({ booking, onRequestCancel }) {
  const [error, setError] = useState("");
  const [history, setHistory] = useState(null);

  const canCancel = (booking.status === "CONFIRMED" || booking.status === "PENDING")
    && new Date(booking.eventStartTime) > new Date();
  const isPaid = booking.paymentStatus === "PAID"
    || !booking.paymentMethod
    || booking.paymentMethod === "LEGACY"
    || booking.paymentMethod === "FREE";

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
          <p className="text-sm text-muted">
            {formatDateTime(booking.eventStartTime)}
            {booking.eventVenue ? " · " + booking.eventVenue : ""}
          </p>
        </div>
        <BookingStatusBadge booking={booking} />
      </div>

      <dl className="grid grid-cols-2 gap-x-4 gap-y-2 text-sm sm:grid-cols-5">
        <div><dt className="label">Reference</dt><dd className="font-mono font-bold">{booking.bookingReference}</dd></div>
        <div><dt className="label">Tickets</dt><dd className="font-bold tabular-nums">{booking.quantity}</dd></div>
        <div><dt className="label">Price each</dt><dd className="tabular-nums">{formatMoney(booking.pricePerTicket)}</dd></div>
        <div><dt className="label">{isPaid ? "Total paid" : "Payable"}</dt><dd className="font-bold tabular-nums">{formatMoney(booking.totalAmount)}</dd></div>
        <div><dt className="label">Method</dt><dd className="font-semibold">{booking.paymentMethod || "LEGACY"}</dd></div>
      </dl>

      {booking.status === "PENDING" && booking.holdExpiresAt && (
        <p className="text-xs text-muted">
          Hold valid till <strong>{formatDateTime(booking.holdExpiresAt)}</strong>
          {booking.utr ? " · UTR: " + booking.utr : ""}
        </p>
      )}
      {booking.paymentStatus === "REJECTED" && booking.paymentRejectReason && (
        <p className="notice-bad">Rejection reason: {booking.paymentRejectReason}</p>
      )}
      {booking.paymentStatus === "REFUND_DUE" && (
        <p className="notice-warn text-xs font-bold">
          Refund due: please contact the organiser for your manual refund.
        </p>
      )}
      {error && <p className="notice-bad" role="alert">{error}</p>}

      <div className="flex flex-wrap gap-2 pt-1">
        {booking.status === "PENDING" && (
          <Link to={"/pay/" + booking.id} className="btn">
            {booking.paymentMethod === "CASH"
              ? "View Cash Instructions / Switch"
              : booking.paymentStatus === "SUBMITTED"
                ? "View Verification Status"
                : "Complete Payment"}
          </Link>
        )}
        {booking.status === "CONFIRMED" && (
          <Link to={"/ticket/" + booking.id} className="btn">
            View QR Tickets ({booking.quantity})
          </Link>
        )}
        {canCancel && (
          <button className="btn-outline" onClick={() => onRequestCancel(booking)}>
            Cancel Booking
          </button>
        )}
        <button className="btn-outline" onClick={toggleHistory}>
          {history ? "Hide History" : "Audit History"}
        </button>
      </div>

      {history && (
        <ol className="space-y-1.5 border-t border-line pt-3 text-xs text-muted">
          {history.map((entry, index) => (
            <li key={index} className="flex flex-wrap gap-1.5">
              <span className="font-bold text-ink">{entry.action}</span>
              <span>· {formatDateTime(entry.createdAt)}</span>
              <span>· {entry.details}</span>
            </li>
          ))}
        </ol>
      )}
    </article>
  );
}
