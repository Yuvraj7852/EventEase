import { useEffect, useState } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import { api, formatDateTime, formatMoney } from "../api.js";
import { useAuth } from "../AuthContext.jsx";

export default function EventDetailPage() {
  const { eventId } = useParams();
  const { user } = useAuth();
  const navigate = useNavigate();
  const [event, setEvent] = useState(null);
  const [quantity, setQuantity] = useState(1);
  const [error, setError] = useState("");

  useEffect(() => {
    let cancelled = false;
    api("/api/events/" + eventId)
      .then((data) => {
        if (!cancelled) setEvent(data);
      })
      .catch((err) => {
        if (!cancelled) setError(err.message);
      });
    return () => {
      cancelled = true;
    };
  }, [eventId]);

  if (error) {
    return (
      <div className="mx-auto max-w-2xl space-y-4">
        <p className="notice-bad" role="alert">{error}</p>
        <Link to="/" className="btn-outline">Back to events</Link>
      </div>
    );
  }

  if (!event) {
    return <div className="card mx-auto max-w-4xl h-72 animate-pulse bg-zinc-100" />;
  }

  const soldOut = event.availableSeats === 0;
  const maxQuantity = Math.min(10, event.availableSeats);
  const bookedPct = Math.round(((event.totalSeats - event.availableSeats) / Math.max(1, event.totalSeats)) * 100);
  const isStarted = new Date(event.startTime) <= new Date();

  function handleProceed() {
    if (!user) {
      navigate("/login", { state: { from: { pathname: `/checkout/${event.id}`, search: `?qty=${quantity}` } } });
      return;
    }
    navigate(`/checkout/${event.id}?qty=${quantity}`);
  }

  return (
    <div className="mx-auto max-w-4xl space-y-6">
      <div className="flex items-center justify-between gap-2">
        <Link to="/" className="text-sm font-bold text-muted hover:text-ink">
          ← Back to events
        </Link>
        <span className="rounded-full bg-paper px-3 py-1 text-xs font-bold uppercase text-muted border border-line">
          {event.category || "GENERAL"}
        </span>
      </div>

      <div className="grid gap-6 lg:grid-cols-3">
        {/* Left: Event Info */}
        <section className="card space-y-5 lg:col-span-2">
          <div className="space-y-2 border-b border-line pb-4">
            <h1 className="text-3xl font-extrabold sm:text-4xl">{event.title}</h1>
            <div className="flex flex-wrap gap-x-5 gap-y-1 text-sm text-muted">
              <span>📅 {formatDateTime(event.startTime)}</span>
              <span>📍 {event.venue}</span>
            </div>
          </div>

          <div className="space-y-2">
            <h2 className="text-lg font-bold">About this event</h2>
            <p className="whitespace-pre-line text-sm leading-relaxed text-ink/85">
              {event.description || "Join us for this upcoming event at " + event.venue + "."}
            </p>
          </div>

          <div className="space-y-2 rounded-xl border border-line bg-paper p-4">
            <div className="flex items-center justify-between text-xs font-bold">
              <span>Seat availability</span>
              <span className="tabular-nums">{event.availableSeats} / {event.totalSeats} available</span>
            </div>
            <div className="h-2.5 overflow-hidden rounded-full bg-line">
              <div
                className={"h-full rounded-full transition-all " + (soldOut ? "bg-bad" : "bg-brand")}
                style={{ width: `${bookedPct}%` }}
              />
            </div>
            <p className="text-xs text-muted">
              Each ticket in your booking generates an individual QR code for single-person entry at the gate.
            </p>
          </div>
        </section>

        {/* Right: Booking Card */}
        <aside className="card flex flex-col justify-between gap-5 self-start">
          <div className="space-y-4">
            <div className="flex items-baseline justify-between border-b border-line pb-3">
              <span className="text-sm font-bold text-muted">Ticket price</span>
              <span className="text-2xl font-extrabold text-ink tabular-nums">
                {Number(event.price) === 0 ? "Free" : formatMoney(event.price)}
              </span>
            </div>

            {isStarted ? (
              <p className="notice-bad">This event has already started. Ticket sales are closed.</p>
            ) : soldOut ? (
              <p className="notice-bad">All seats for this event have been booked.</p>
            ) : (
              <>
                <div>
                  <label className="label" htmlFor="detail-qty">Select quantity (max 10)</label>
                  <select
                    id="detail-qty"
                    className="field"
                    value={quantity}
                    onChange={(e) => setQuantity(Number(e.target.value))}
                  >
                    {Array.from({ length: maxQuantity }, (_, i) => i + 1).map((n) => (
                      <option key={n} value={n}>{n} {n === 1 ? "ticket" : "tickets"}</option>
                    ))}
                  </select>
                </div>

                <div className="space-y-1.5 rounded-xl bg-paper p-3 text-sm">
                  <div className="flex justify-between">
                    <span className="text-muted">Subtotal ({quantity} × {formatMoney(event.price)})</span>
                    <span className="font-bold tabular-nums">{formatMoney(Number(event.price) * quantity)}</span>
                  </div>
                  <div className="flex justify-between border-t border-line pt-1.5 font-extrabold">
                    <span>Total payable</span>
                    <span className="tabular-nums">{formatMoney(Number(event.price) * quantity)}</span>
                  </div>
                </div>
              </>
            )}
          </div>

          <button
            type="button"
            disabled={soldOut || isStarted}
            onClick={handleProceed}
            className="btn w-full"
          >
            {isStarted
              ? "Booking Closed"
              : soldOut
                ? "Sold Out"
                : user
                  ? "Continue to Checkout"
                  : "Log in to Book"}
          </button>
        </aside>
      </div>
    </div>
  );
}
