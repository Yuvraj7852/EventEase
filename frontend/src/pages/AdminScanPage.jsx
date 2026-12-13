import { useEffect, useRef, useState } from "react";
import { Link } from "react-router-dom";
import { Html5Qrcode } from "html5-qrcode";
import { api, formatDateTime, formatMoney } from "../api.js";

function parseQrPayload(decodedText) {
  const trimmed = (decodedText || "").trim();
  const match = trimmed.match(/\/verify\/([^/?#\s]+)(?:\?([^#\s]+))?/);
  if (match && match[1]) {
    const code = decodeURIComponent(match[1]);
    const params = new URLSearchParams(match[2] || "");
    return {
      ticketCode: code,
      sig: params.get("sig") || null,
      qrEventId: params.get("eventId") ? Number(params.get("eventId")) : null,
    };
  }
  return { ticketCode: trimmed, sig: null, qrEventId: null };
}

function getBannerStyle(state) {
  if (state === "VALID") {
    return { border: "border-good bg-good-soft/40", header: "bg-good text-white" };
  }
  if (state === "ALREADY_USED" || state === "WRONG_EVENT" || state === "NOT_PAID" || state === "EVENT_OVER") {
    return { border: "border-warn bg-warn-soft/40", header: "bg-warn text-white" };
  }
  return { border: "border-bad bg-bad-soft/40", header: "bg-bad text-white" };
}

export default function AdminScanPage() {
  const scannerRef = useRef(null);
  const [events, setEvents] = useState([]);
  const [selectedEventId, setSelectedEventId] = useState("");
  const [scanning, setScanning] = useState(false);
  const [cameraError, setCameraError] = useState("");
  const [manualCode, setManualCode] = useState("");
  const [result, setResult] = useState(null);
  const [lastPayload, setLastPayload] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  useEffect(() => {
    api("/api/events?size=50")
      .then((page) => setEvents(page?.content || []))
      .catch(() => {});
    return () => {
      stopScanner();
    };
  }, []);

  async function stopScanner() {
    if (scannerRef.current) {
      try {
        if (scannerRef.current.isScanning) {
          await scannerRef.current.stop();
        }
        scannerRef.current.clear();
      } catch {
        // ignore cleanup errors
      }
      scannerRef.current = null;
    }
    setScanning(false);
  }

  async function performScan(payload, checkIn) {
    setBusy(true);
    setError("");
    try {
      const res = await api("/api/admin/tickets/scan", {
        method: "POST",
        body: {
          ticketCode: payload.ticketCode,
          eventId: selectedEventId ? Number(selectedEventId) : null,
          signature: payload.sig || null,
          checkIn,
        },
      });
      setResult(res);
      setLastPayload(payload);
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  async function startScanner() {
    setCameraError("");
    setError("");
    try {
      const qr = new Html5Qrcode("qr-reader");
      scannerRef.current = qr;
      setScanning(true);
      await qr.start(
        { facingMode: "environment" },
        { fps: 10, qrbox: { width: 240, height: 240 } },
        async (decodedText) => {
          const parsed = parseQrPayload(decodedText);
          await stopScanner();
          await performScan(parsed, false);
        },
        () => {}
      );
    } catch {
      setScanning(false);
      setCameraError("Camera access failed (HTTPS is required on mobile browsers). Use manual verification below.");
    }
  }

  async function handleManualSubmit(event) {
    event.preventDefault();
    const parsed = parseQrPayload(manualCode);
    if (!parsed.ticketCode) return;
    await performScan(parsed, false);
  }

  async function handleConfirmCheckIn() {
    if (!lastPayload) return;
    await performScan(lastPayload, true);
  }

  const banner = result ? getBannerStyle(result.state) : null;

  return (
    <div className="mx-auto max-w-3xl space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-3xl font-extrabold">Gate Ticket Scanner</h1>
          <p className="text-sm text-muted">
            Verify individual attendee QR passes. Multi-ticket bookings check in one guest per QR scan.
          </p>
        </div>
        <Link to="/admin" className="btn-outline">Dashboard</Link>
      </div>

      {/* Active Event Selector */}
      <section className="card space-y-2">
        <label className="label" htmlFor="gate-event">Gate Active Event (for Wrong Event protection)</label>
        <select
          id="gate-event"
          className="field"
          value={selectedEventId}
          onChange={(e) => setSelectedEventId(e.target.value)}
        >
          <option value="">All Upcoming Events (no event restriction)</option>
          {events.map((ev) => (
            <option key={ev.id} value={ev.id}>
              {ev.title} — {formatDateTime(ev.startTime)} ({ev.venue})
            </option>
          ))}
        </select>
      </section>

      <div className="grid gap-5 md:grid-cols-2">
        {/* Camera Scanner */}
        <section className="card space-y-4">
          <h2 className="text-lg font-bold">Camera QR Scanner</h2>
          <div id="qr-reader" className="min-h-48 overflow-hidden rounded-xl border border-line bg-paper" />
          {cameraError && <p className="notice-bad text-xs">{cameraError}</p>}
          <div className="flex gap-2">
            {!scanning ? (
              <button type="button" className="btn flex-1" onClick={startScanner}>
                Start Camera
              </button>
            ) : (
              <button type="button" className="btn-outline flex-1" onClick={stopScanner}>
                Stop Camera
              </button>
            )}
          </div>
        </section>

        {/* Manual Code Entry */}
        <form onSubmit={handleManualSubmit} className="card flex flex-col justify-between space-y-4">
          <div className="space-y-3">
            <h2 className="text-lg font-bold">Manual Ticket Verification</h2>
            <p className="text-xs text-muted">
              Enter the ticket ID (e.g. <span className="font-mono">TK-...</span>) or paste the QR URL.
            </p>
            <div>
              <label className="label" htmlFor="manual-code">Ticket ID / QR Code</label>
              <input
                id="manual-code"
                required
                className="field font-mono"
                placeholder="TK-..."
                value={manualCode}
                onChange={(e) => setManualCode(e.target.value)}
              />
            </div>
          </div>
          <button className="btn-dark w-full" disabled={busy}>
            {busy ? "Verifying..." : "Verify Ticket"}
          </button>
        </form>
      </div>

      {error && <p className="notice-bad" role="alert">{error}</p>}

      {/* Scan Result Display */}
      {result && banner && (
        <section className={"card space-y-4 border-2 " + banner.border}>
          <div className={"rounded-xl px-4 py-4 text-center " + banner.header}>
            <p className="text-2xl font-extrabold tracking-wide">{result.resultLabel}</p>
            <p className="mt-1 text-sm font-medium">{result.message}</p>
          </div>

          {result.bookingReference && (
            <dl className="grid grid-cols-2 gap-3 text-sm sm:grid-cols-3">
              <div>
                <dt className="label">Event</dt>
                <dd className="font-bold">{result.eventTitle}</dd>
              </div>
              <div>
                <dt className="label">Attendee</dt>
                <dd className="font-bold">{result.userName}</dd>
              </div>
              <div>
                <dt className="label">Ticket #</dt>
                <dd className="font-bold">
                  {result.ticketNumber || 1} of {result.totalTicketsInBooking || result.quantity} (Admits 1)
                </dd>
              </div>
              <div>
                <dt className="label">Booking Ref</dt>
                <dd className="font-mono font-bold">{result.bookingReference}</dd>
              </div>
              <div>
                <dt className="label">Ticket Code</dt>
                <dd className="font-mono text-xs font-bold">{result.ticketCode}</dd>
              </div>
              <div>
                <dt className="label">Payment</dt>
                <dd>{formatMoney(result.amount)} · {result.paymentMethod}</dd>
              </div>
            </dl>
          )}

          {result.checkedInAt && (
            <p className="rounded-lg bg-white/80 px-3 py-2 text-xs font-bold text-ink">
              Checked in at {formatDateTime(result.checkedInAt)}
              {result.checkedInBy ? ` by ${result.checkedInBy}` : ""}
            </p>
          )}

          {result.state === "VALID" && !result.checkedInAt && (
            <button
              type="button"
              className="btn w-full"
              disabled={busy}
              onClick={handleConfirmCheckIn}
            >
              {busy ? "Checking in..." : `Check In Ticket #${result.ticketNumber || 1} (Admits 1)`}
            </button>
          )}
        </section>
      )}
    </div>
  );
}
