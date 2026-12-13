import { useEffect, useState } from "react";
import { Link, useNavigate, useParams, useSearchParams } from "react-router-dom";
import { api, formatDateTime, formatMoney } from "../api.js";

export default function CheckoutPage() {
  const { eventId } = useParams();
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();

  const initialQty = Math.max(1, Math.min(10, Number(searchParams.get("qty")) || 1));

  const [event, setEvent] = useState(null);
  const [config, setConfig] = useState(null);
  const [quantity, setQuantity] = useState(initialQty);
  const [paymentMethod, setPaymentMethod] = useState("");
  const [idempotencyKey, setIdempotencyKey] = useState(() => crypto.randomUUID());
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  useEffect(() => {
    let cancelled = false;
    Promise.all([api("/api/events/" + eventId), api("/api/payments/config")])
      .then(([ev, cfg]) => {
        if (cancelled) return;
        setEvent(ev);
        setConfig(cfg);
        if (ev.availableSeats > 0) {
          setQuantity((q) => Math.min(q, ev.availableSeats, 10));
        }
        if (cfg?.enabled) {
          if (cfg.gatewayEnabled) setPaymentMethod("RAZORPAY");
          else if (cfg.upiEnabled) setPaymentMethod("UPI");
          else if (cfg.cashEnabled) setPaymentMethod("CASH");
        }
      })
      .catch((err) => {
        if (!cancelled) setError(err.message);
      });
    return () => {
      cancelled = true;
    };
  }, [eventId]);

  if (error && !event) {
    return (
      <div className="mx-auto max-w-xl space-y-4">
        <p className="notice-bad" role="alert">{error}</p>
        <Link to="/" className="btn-outline">Back to events</Link>
      </div>
    );
  }

  if (!event || !config) {
    return <div className="card mx-auto max-w-2xl h-64 animate-pulse bg-zinc-100" />;
  }

  const isFree = Number(event.price) === 0;
  const paymentsActive = Boolean(config.enabled) && !isFree;
  const soldOut = event.availableSeats === 0;
  const maxQuantity = Math.min(10, event.availableSeats);

  const methods = [];
  if (config.gatewayEnabled) {
    methods.push({
      id: "RAZORPAY",
      title: "Online Gateway (UPI / Card / NetBanking)",
      subtitle: "Instant automated verification via Razorpay",
    });
  }
  if (config.upiEnabled) {
    methods.push({
      id: "UPI",
      title: "Direct UPI Payment (QR / App Intent)",
      subtitle: `Pay to ${config.payeeName || "Organiser"} (${config.upiId}) and submit your 12-digit UTR for verification`,
    });
  }
  if (config.cashEnabled) {
    methods.push({
      id: "CASH",
      title: "Cash on Booking",
      subtitle: "Reserve seats now and pay cash at the venue/organiser desk. Ticket is issued after admin confirmation.",
    });
  }

  function changeQty(nextQty) {
    setQuantity(nextQty);
    setIdempotencyKey(crypto.randomUUID());
  }

  function changeMethod(nextMethod) {
    setPaymentMethod(nextMethod);
    setIdempotencyKey(crypto.randomUUID());
  }

  async function handleConfirmBooking(e) {
    e.preventDefault();
    setError("");
    if (paymentsActive && !paymentMethod) {
      setError("No payment method is currently available. Please contact the organiser.");
      return;
    }

    setBusy(true);
    const body = {
      eventId: event.id,
      quantity: Number(quantity),
    };
    if (paymentsActive) {
      body.paymentMethod = paymentMethod;
    }

    try {
      const booking = await api("/api/bookings", {
        method: "POST",
        headers: { "Idempotency-Key": idempotencyKey },
        body,
      });
      setIdempotencyKey(crypto.randomUUID());

      if (booking.status === "CONFIRMED") {
        navigate("/ticket/" + booking.id, { replace: true });
      } else {
        navigate("/pay/" + booking.id, { replace: true });
      }
    } catch (err) {
      setError(err.message);
      if (err.status >= 400 && err.status < 500) {
        setIdempotencyKey(crypto.randomUUID());
      }
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="mx-auto max-w-3xl space-y-6">
      <div className="flex items-center justify-between gap-2">
        <h1 className="text-3xl font-extrabold">Checkout</h1>
        <Link to={"/events/" + event.id} className="text-sm font-bold text-muted hover:text-ink">
          ← Event details
        </Link>
      </div>

      <form onSubmit={handleConfirmBooking} className="grid gap-6 md:grid-cols-5">
        <div className="space-y-5 md:col-span-3">
          {/* Ticket quantity */}
          <section className="card space-y-3">
            <h2 className="text-lg font-bold">1. Ticket quantity</h2>
            {soldOut ? (
              <p className="notice-bad">This event is sold out.</p>
            ) : (
              <div className="flex items-center justify-between gap-4">
                <div className="flex-1">
                  <label className="label" htmlFor="checkout-qty">Number of tickets</label>
                  <select
                    id="checkout-qty"
                    className="field"
                    value={quantity}
                    onChange={(e) => changeQty(Number(e.target.value))}
                  >
                    {Array.from({ length: maxQuantity }, (_, i) => i + 1).map((n) => (
                      <option key={n} value={n}>{n} {n === 1 ? "ticket" : "tickets"}</option>
                    ))}
                  </select>
                </div>
                <div className="text-right">
                  <span className="label">Available</span>
                  <p className="text-sm font-bold text-good">{event.availableSeats} seats left</p>
                </div>
              </div>
            )}
          </section>

          {/* Payment method selection */}
          <section className="card space-y-3">
            <h2 className="text-lg font-bold">2. Payment method</h2>
            {isFree ? (
              <p className="notice-good">This is a free event. Your individual QR tickets will be issued immediately.</p>
            ) : !config.enabled ? (
              <p className="notice-warn">Online payment collection is disabled on this deployment; booking will confirm immediately.</p>
            ) : methods.length === 0 ? (
              <p className="notice-bad">
                The organiser has not enabled any payment methods (UPI or Cash) yet. Please try again later.
              </p>
            ) : (
              <div className="space-y-2.5">
                {methods.map((m) => {
                  const selected = paymentMethod === m.id;
                  return (
                    <label
                      key={m.id}
                      className={
                        "flex cursor-pointer items-start gap-3 rounded-xl border p-3.5 transition " +
                        (selected ? "border-brand bg-orange-50/60" : "border-line bg-card hover:border-ink/40")
                      }
                    >
                      <input
                        type="radio"
                        name="paymentMethod"
                        value={m.id}
                        checked={selected}
                        onChange={() => changeMethod(m.id)}
                        className="mt-1 accent-brand"
                      />
                      <div className="space-y-0.5">
                        <p className="text-sm font-bold text-ink">{m.title}</p>
                        <p className="text-xs text-muted">{m.subtitle}</p>
                      </div>
                    </label>
                  );
                })}
              </div>
            )}
          </section>
        </div>

        {/* Order summary */}
        <aside className="card flex flex-col justify-between gap-4 self-start md:col-span-2">
          <div className="space-y-3">
            <h2 className="text-lg font-bold">Order summary</h2>
            <div className="border-b border-line pb-3">
              <p className="font-bold text-ink">{event.title}</p>
              <p className="text-xs text-muted">{formatDateTime(event.startTime)}</p>
              <p className="text-xs text-muted">{event.venue}</p>
            </div>
            <dl className="space-y-2 text-sm">
              <div className="flex justify-between">
                <dt className="text-muted">Ticket price</dt>
                <dd className="tabular-nums">{isFree ? "Free" : formatMoney(event.price)}</dd>
              </div>
              <div className="flex justify-between">
                <dt className="text-muted">Quantity</dt>
                <dd className="tabular-nums">× {quantity}</dd>
              </div>
              <div className="flex justify-between border-t border-line pt-2 text-base font-extrabold">
                <dt>Total payable</dt>
                <dd className="tabular-nums">{isFree ? "Free" : formatMoney(Number(event.price) * quantity)}</dd>
              </div>
            </dl>
          </div>

          {error && <p className="notice-bad" role="alert">{error}</p>}

          <button
            type="submit"
            disabled={busy || soldOut || (paymentsActive && methods.length === 0)}
            className="btn w-full"
          >
            {busy
              ? "Reserving seats..."
              : isFree
                ? "Confirm Free Tickets"
                : paymentMethod === "CASH"
                  ? "Reserve for Cash Payment"
                  : "Proceed to Payment"}
          </button>

          <p className="text-center text-[11px] text-muted">
            Duplicate click protected · Server-verified pricing
          </p>
        </aside>
      </form>
    </div>
  );
}
