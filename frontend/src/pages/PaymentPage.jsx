import { useEffect, useState } from "react";
import { Link, useParams } from "react-router-dom";
import { QRCodeSVG } from "qrcode.react";
import { api, formatDateTime, formatMoney } from "../api.js";
import { BookingStatusBadge, PaymentStatusBadge } from "../components/StatusBadge.jsx";

function formatCountdown(expiresAt) {
  if (!expiresAt) return "";
  const diffMs = new Date(expiresAt).getTime() - Date.now();
  if (Number.isNaN(diffMs)) return "";
  if (diffMs <= 0) return "Expired";
  const totalSeconds = Math.floor(diffMs / 1000);
  const hours = Math.floor(totalSeconds / 3600);
  const minutes = Math.floor((totalSeconds % 3600) / 60);
  const seconds = totalSeconds % 60;
  if (hours > 0) {
    return `${hours}h ${String(minutes).padStart(2, "0")}m ${String(seconds).padStart(2, "0")}s`;
  }
  return `${minutes}m ${String(seconds).padStart(2, "0")}s`;
}

function loadRazorpaySdk() {
  return new Promise((resolve) => {
    if (window.Razorpay) return resolve(true);
    const script = document.createElement("script");
    script.src = "https://checkout.razorpay.com/v1/checkout.js";
    script.onload = () => resolve(true);
    script.onerror = () => resolve(false);
    document.body.appendChild(script);
  });
}

export default function PaymentPage() {
  const { bookingId } = useParams();
  const [booking, setBooking] = useState(null);
  const [config, setConfig] = useState(null);
  const [attempts, setAttempts] = useState([]);
  const [utr, setUtr] = useState("");
  const [countdown, setCountdown] = useState("");
  const [copied, setCopied] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [message, setMessage] = useState("");

  async function loadData() {
    try {
      const [bookingData, configData, paymentList] = await Promise.all([
        api("/api/bookings/" + bookingId),
        api("/api/payments/config"),
        api("/api/bookings/" + bookingId + "/payments").catch(() => []),
      ]);
      setBooking(bookingData);
      setConfig(configData);
      setAttempts(paymentList || []);
      if (bookingData.utr && !utr) {
        setUtr(bookingData.utr);
      }
    } catch (err) {
      setError(err.message);
    }
  }

  useEffect(() => {
    loadData();
  }, [bookingId]);

  useEffect(() => {
    if (!booking?.holdExpiresAt || booking.status !== "PENDING") {
      setCountdown("");
      return;
    }
    setCountdown(formatCountdown(booking.holdExpiresAt));
    const timer = setInterval(() => {
      setCountdown(formatCountdown(booking.holdExpiresAt));
    }, 1000);
    return () => clearInterval(timer);
  }, [booking?.holdExpiresAt, booking?.status]);

  // Poll every 8s while waiting for admin verification.
  useEffect(() => {
    if (booking?.status !== "PENDING" || booking?.paymentStatus !== "SUBMITTED") {
      return;
    }
    const poller = setInterval(() => {
      loadData();
    }, 8000);
    return () => clearInterval(poller);
  }, [bookingId, booking?.status, booking?.paymentStatus]);

  async function handleCopyUpi() {
    if (!config?.upiId) return;
    try {
      await navigator.clipboard.writeText(config.upiId);
      setCopied(true);
      setTimeout(() => setCopied(false), 2000);
    } catch {
      setError("Could not copy automatically. Please copy the UPI ID manually.");
    }
  }

  async function handleSubmitUtr(event) {
    event.preventDefault();
    setError("");
    setMessage("");
    const cleaned = utr.trim();
    if (!/^[0-9]{12}$/.test(cleaned)) {
      setError("Please enter a valid 12-digit UTR / UPI reference number.");
      return;
    }
    setBusy(true);
    try {
      const updated = await api("/api/bookings/" + bookingId + "/payment", {
        method: "POST",
        body: { utr: cleaned },
      });
      setBooking(updated);
      setMessage("UTR submitted! Payment status is now PENDING_VERIFICATION until reviewed by the organiser.");
      loadData();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  async function handleSwitchOrRetry(newMethod) {
    setError("");
    setMessage("");
    setBusy(true);
    try {
      const updated = await api("/api/bookings/" + bookingId + "/payment/retry", {
        method: "POST",
        body: { paymentMethod: newMethod },
      });
      setBooking(updated);
      setMessage("Payment method switched to " + newMethod + ".");
      loadData();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  async function handleGatewayPay() {
    setError("");
    setMessage("");
    setBusy(true);
    try {
      const loaded = await loadRazorpaySdk();
      if (!loaded) {
        throw new Error("Could not load Razorpay Checkout SDK. Please check your connection or use Direct UPI / Cash.");
      }
      const order = await api("/api/bookings/" + bookingId + "/payment/gateway/order", { method: "POST" });
      const options = {
        key: order.keyId,
        amount: order.amountPaise,
        currency: order.currency,
        name: "EventEase",
        description: `${order.eventTitle} (${order.bookingReference})`,
        order_id: order.orderId,
        prefill: { name: order.customerName, email: order.customerEmail },
        handler: async function (response) {
          try {
            const verified = await api("/api/bookings/" + bookingId + "/payment/gateway/verify", {
              method: "POST",
              body: {
                razorpayOrderId: response.razorpay_order_id,
                razorpayPaymentId: response.razorpay_payment_id,
                razorpaySignature: response.razorpay_signature,
              },
            });
            setBooking(verified);
            setMessage("Payment verified! Your QR tickets are ready.");
            loadData();
          } catch (verifyErr) {
            setError(verifyErr.message);
            loadData();
          }
        },
        modal: {
          ondismiss: function () {
            setBusy(false);
            loadData();
          },
        },
      };
      const rzp = new window.Razorpay(options);
      rzp.on("payment.failed", function (resp) {
        setError(resp?.error?.description || "Gateway payment failed. You can retry or switch payment methods.");
        setBusy(false);
        loadData();
      });
      rzp.open();
    } catch (err) {
      setError(err.message);
      setBusy(false);
    }
  }

  if (!booking && !error) {
    return <div className="card mx-auto max-w-2xl h-64 animate-pulse bg-zinc-100" />;
  }

  if (error && !booking) {
    return (
      <div className="mx-auto max-w-xl space-y-4">
        <p className="notice-bad" role="alert">{error}</p>
        <Link to="/bookings" className="btn-outline">Back to My Bookings</Link>
      </div>
    );
  }

  const amountStr = Number(booking.totalAmount).toFixed(2);
  const upiLink = config?.upiId
    ? `upi://pay?pa=${encodeURIComponent(config.upiId)}&pn=${encodeURIComponent(config.payeeName || "EventEase")}&am=${encodeURIComponent(amountStr)}&cu=INR&tn=${encodeURIComponent(booking.bookingReference)}`
    : "";

  const isExpiredHold = countdown === "Expired";
  const canSwitchMethod = booking.status === "PENDING" && booking.paymentStatus !== "SUBMITTED" && !isExpiredHold;

  return (
    <div className="mx-auto max-w-2xl space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h1 className="text-3xl font-extrabold">Booking Payment</h1>
        <div className="flex gap-2">
          <Link to="/bookings" className="btn-outline min-h-9 px-3 py-1.5 text-xs">My Bookings</Link>
          <Link to="/payments" className="btn-outline min-h-9 px-3 py-1.5 text-xs">Payment History</Link>
        </div>
      </div>

      {/* Booking Summary Header */}
      <section className="card space-y-3">
        <div className="flex flex-wrap items-start justify-between gap-3">
          <div>
            <p className="text-xs font-bold tracking-wider text-muted uppercase">
              Booking ID: <span className="font-mono text-ink">{booking.bookingReference}</span>
            </p>
            <h2 className="mt-1 text-xl font-extrabold">{booking.eventTitle}</h2>
            <p className="text-sm text-muted">
              {formatDateTime(booking.eventStartTime)}
              {booking.eventVenue ? " · " + booking.eventVenue : ""}
            </p>
          </div>
          <div className="text-right space-y-1">
            <span className="inline-block rounded-xl bg-ink px-3.5 py-1.5 text-base font-extrabold text-white tabular-nums">
              {formatMoney(booking.totalAmount)}
            </span>
            <div>
              <BookingStatusBadge booking={booking} />
            </div>
          </div>
        </div>

        <div className="flex flex-wrap items-center justify-between gap-2 border-t border-line pt-3 text-sm">
          <span>
            {booking.quantity} {booking.quantity === 1 ? "ticket" : "tickets"} × {formatMoney(booking.pricePerTicket)} · Method:{" "}
            <strong className="font-bold">{booking.paymentMethod}</strong>
          </span>
          {booking.status === "PENDING" && booking.holdExpiresAt && (
            <span className={"font-bold tabular-nums " + (isExpiredHold ? "text-bad" : "text-brand")}>
              {isExpiredHold ? "Reservation hold expired" : `Hold expires in ${countdown}`}
            </span>
          )}
        </div>
      </section>

      {message && <p className="notice-good" role="status">{message}</p>}
      {error && <p className="notice-bad" role="alert">{error}</p>}

      {/* Confirmed State */}
      {booking.status === "CONFIRMED" && (
        <section className="card space-y-4 border-good">
          <div className="notice-good font-bold">
            Payment confirmed! Your {booking.quantity} individual QR ticket(s) have been generated.
          </div>
          <Link to={"/ticket/" + booking.id} className="btn w-full">
            View &amp; Print QR Tickets
          </Link>
        </section>
      )}

      {/* Cancelled / Expired State */}
      {(booking.status === "CANCELLED" || booking.status === "EXPIRED") && (
        <section className="card space-y-3 border-bad">
          <p className="notice-bad font-bold">
            This booking is {booking.status.toLowerCase()}.
            {booking.paymentRejectReason ? " Reason: " + booking.paymentRejectReason : ""}
          </p>
          <div className="flex flex-wrap gap-2">
            <Link to={"/events/" + booking.eventId} className="btn">Book again</Link>
            <Link to="/" className="btn-outline">Browse events</Link>
          </div>
        </section>
      )}

      {/* CASH ON BOOKING VIEW */}
      {booking.status === "PENDING" && booking.paymentMethod === "CASH" && (
        <section className="card space-y-4">
          <div className="flex items-center justify-between">
            <h3 className="text-lg font-bold">Cash on Booking — Reservation Active</h3>
            <PaymentStatusBadge status="PENDING" />
          </div>
          <div className="notice-warn space-y-1">
            <p className="font-bold">Pay {formatMoney(booking.totalAmount)} in cash to the organiser before {formatDateTime(booking.holdExpiresAt)}.</p>
            <p className="text-xs">
              Only an administrator can confirm cash receipt. Your individual QR tickets will appear automatically once the admin marks your cash payment as received.
            </p>
          </div>
          <div className="flex flex-wrap gap-2">
            <Link to="/bookings" className="btn-outline">Go to My Bookings</Link>
          </div>
        </section>
      )}

      {/* RAZORPAY GATEWAY VIEW */}
      {booking.status === "PENDING" && booking.paymentMethod === "RAZORPAY" && (
        <section className="card space-y-4">
          <div className="flex items-center justify-between">
            <h3 className="text-lg font-bold">Online Payment Gateway (Razorpay)</h3>
            <PaymentStatusBadge status="PENDING" />
          </div>
          <p className="text-sm text-muted">
            Complete your payment of <strong>{formatMoney(booking.totalAmount)}</strong> securely via UPI, Card, or NetBanking. Tickets are issued immediately upon verified signature confirmation.
          </p>
          <button
            type="button"
            className="btn w-full"
            disabled={busy || isExpiredHold || !config?.gatewayEnabled}
            onClick={handleGatewayPay}
          >
            {busy ? "Opening Gateway..." : `Pay ${formatMoney(booking.totalAmount)} Securely`}
          </button>
        </section>
      )}

      {/* MANUAL UPI PAYMENT VIEW */}
      {booking.status === "PENDING" && booking.paymentMethod === "UPI" && (
        <>
          {booking.paymentStatus === "SUBMITTED" ? (
            <section className="card space-y-3 border-warn">
              <div className="flex items-center justify-between">
                <h3 className="text-lg font-bold">UTR Submitted</h3>
                <PaymentStatusBadge status="PENDING_VERIFICATION" />
              </div>
              <p className="notice-warn">
                Reference UTR: <span className="font-mono font-bold">{booking.utr}</span> — Waiting for organiser verification against their UPI statement.
              </p>
              <p className="text-xs text-muted">
                This page auto-refreshes every 8 seconds. Once approved by the admin, your QR ticket pass will appear here and in My Bookings.
              </p>
            </section>
          ) : (
            <section className="card space-y-4">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <h3 className="text-lg font-bold">Pay {formatMoney(booking.totalAmount)} via UPI</h3>
                <PaymentStatusBadge status="PENDING" />
              </div>

              {!config?.upiEnabled || !upiLink ? (
                <p className="notice-bad">UPI ID is currently unavailable. Please switch to another method below.</p>
              ) : (
                <>
                  <div className="notice-warn text-xs">
                    <strong>Manual Verification Workflow:</strong> Clicking &ldquo;Open UPI App&rdquo; does not mark your booking as paid. After completing the UPI transfer, enter your 12-digit UTR below so the organiser can verify and issue your QR tickets.
                  </div>

                  <div className="grid gap-4 sm:grid-cols-2 items-center">
                    <div className="flex flex-col items-center gap-2 rounded-2xl border border-line bg-white p-4">
                      <QRCodeSVG value={upiLink} size={185} />
                      <p className="text-xs text-muted">
                        Scan with GPay / PhonePe / Paytm
                      </p>
                    </div>

                    <div className="space-y-3">
                      <div className="rounded-xl border border-line bg-paper p-3 space-y-1">
                        <span className="label mb-0">Payee Name</span>
                        <p className="text-sm font-bold">{config.payeeName || "Organiser"}</p>
                        <span className="label mb-0 pt-2">UPI ID</span>
                        <div className="flex items-center justify-between gap-2">
                          <p className="truncate font-mono text-sm font-bold">{config.upiId}</p>
                          <button type="button" onClick={handleCopyUpi} className="btn-outline min-h-8 px-2.5 py-1 text-xs">
                            {copied ? "Copied" : "Copy"}
                          </button>
                        </div>
                        <span className="label mb-0 pt-2">Amount</span>
                        <p className="text-base font-extrabold text-brand tabular-nums">{formatMoney(booking.totalAmount)}</p>
                      </div>

                      <a href={upiLink} className="btn w-full">
                        Open UPI App · {formatMoney(booking.totalAmount)}
                      </a>
                    </div>
                  </div>
                </>
              )}

              <form onSubmit={handleSubmitUtr} className="space-y-3 border-t border-line pt-4">
                <div>
                  <label className="label" htmlFor="utr">Step 2: Enter 12-digit UTR / UPI Transaction ID</label>
                  <input
                    id="utr"
                    inputMode="numeric"
                    maxLength={12}
                    required
                    disabled={busy || isExpiredHold}
                    placeholder="e.g. 412345678901"
                    className="field font-mono"
                    value={utr}
                    onChange={(e) => setUtr(e.target.value.replace(/\D/g, ""))}
                  />
                </div>
                <button className="btn-dark w-full" disabled={busy || isExpiredHold}>
                  {busy ? "Submitting UTR..." : "Submit UTR for Verification"}
                </button>
              </form>
            </section>
          )}
        </>
      )}

      {/* SWITCH / RETRY PAYMENT METHOD */}
      {canSwitchMethod && (config?.upiEnabled || config?.cashEnabled || config?.gatewayEnabled) && (
        <section className="card space-y-3">
          <h3 className="text-sm font-bold uppercase tracking-wider text-muted">Switch or Retry Payment Method</h3>
          <div className="flex flex-wrap gap-2">
            {config?.gatewayEnabled && booking.paymentMethod !== "RAZORPAY" && (
              <button type="button" disabled={busy} onClick={() => handleSwitchOrRetry("RAZORPAY")} className="btn-outline">
                Switch to Online Gateway
              </button>
            )}
            {config?.upiEnabled && booking.paymentMethod !== "UPI" && (
              <button type="button" disabled={busy} onClick={() => handleSwitchOrRetry("UPI")} className="btn-outline">
                Switch to UPI QR
              </button>
            )}
            {config?.cashEnabled && booking.paymentMethod !== "CASH" && (
              <button type="button" disabled={busy} onClick={() => handleSwitchOrRetry("CASH")} className="btn-outline">
                Switch to Cash on Booking
              </button>
            )}
          </div>
        </section>
      )}

      {/* PAYMENT ATTEMPTS FOR THIS BOOKING */}
      {attempts.length > 0 && (
        <section className="card space-y-3">
          <h3 className="text-sm font-bold uppercase tracking-wider text-muted">Payment Attempt History</h3>
          <div className="space-y-2">
            {attempts.map((a) => (
              <div key={a.id} className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-line bg-paper px-3 py-2 text-xs">
                <div>
                  <span className="font-mono font-bold">{a.paymentReference}</span> · {a.paymentMethod} ({a.provider})
                  {a.utr && <span className="ml-2 font-mono">UTR: {a.utr}</span>}
                  {a.failureReason && <p className="text-bad mt-0.5">{a.failureReason}</p>}
                </div>
                <div className="flex items-center gap-2">
                  <span className="font-bold tabular-nums">{formatMoney(a.amount)}</span>
                  <PaymentStatusBadge status={a.status} />
                </div>
              </div>
            ))}
          </div>
        </section>
      )}
    </div>
  );
}
