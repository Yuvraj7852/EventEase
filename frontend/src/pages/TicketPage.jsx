import { useEffect, useState } from "react";
import { Link, useParams } from "react-router-dom";
import { QRCodeSVG } from "qrcode.react";
import { api, formatDateTime, formatMoney } from "../api.js";

export default function TicketPage() {
  const { bookingId } = useParams();
  const [ticket, setTicket] = useState(null);
  const [fallbackBooking, setFallbackBooking] = useState(null);
  const [error, setError] = useState("");

  useEffect(() => {
    let cancelled = false;
    api("/api/bookings/" + bookingId + "/ticket")
      .then((data) => {
        if (!cancelled) setTicket(data);
      })
      .catch(async (err) => {
        if (cancelled) return;
        if (err.status === 409) {
          try {
            const b = await api("/api/bookings/" + bookingId);
            if (!cancelled) setFallbackBooking(b);
            return;
          } catch {
            // fall through
          }
        }
        setError(err.message);
      });
    return () => {
      cancelled = true;
    };
  }, [bookingId]);

  if (!ticket && !fallbackBooking && !error) {
    return <div className="card mx-auto max-w-2xl h-64 animate-pulse bg-zinc-100" />;
  }

  if (fallbackBooking) {
    const isCancelled = fallbackBooking.status === "CANCELLED" || fallbackBooking.status === "EXPIRED";
    return (
      <div className="mx-auto max-w-lg space-y-4">
        <div className="card relative space-y-3 overflow-hidden border-bad">
          {isCancelled && (
            <div className="rounded-lg border-2 border-bad px-4 py-2 text-center text-2xl font-extrabold tracking-widest text-bad uppercase">
              {fallbackBooking.status}
            </div>
          )}
          <h1 className="text-2xl font-bold">{fallbackBooking.eventTitle}</h1>
          <p className="text-sm text-muted">
            Booking {fallbackBooking.bookingReference} · {formatDateTime(fallbackBooking.eventStartTime)}
          </p>
          <p className="notice-bad">
            {fallbackBooking.status === "PENDING"
              ? "QR tickets will be issued once payment is confirmed."
              : "This booking is " + fallbackBooking.status.toLowerCase() + ". Tickets are not valid for entry."}
          </p>
          {fallbackBooking.status === "PENDING" && (
            <Link to={"/pay/" + fallbackBooking.id} className="btn w-full">Go to Payment</Link>
          )}
        </div>
        <Link to="/bookings" className="btn-outline">Back to My Bookings</Link>
      </div>
    );
  }

  if (error) {
    return (
      <div className="mx-auto max-w-lg space-y-4">
        <p className="notice-bad" role="alert">{error}</p>
        <Link to="/bookings" className="btn-outline">Back to My Bookings</Link>
      </div>
    );
  }

  const individualTickets = ticket.tickets && ticket.tickets.length > 0
    ? ticket.tickets
    : [{
        ticketId: null,
        ticketCode: ticket.ticketCode,
        ticketNumber: 1,
        status: ticket.checkedInAt ? "USED" : "ACTIVE",
        checkedInAt: ticket.checkedInAt,
        checkedInBy: ticket.checkedInBy,
        qrSignature: null,
      }];

  return (
    <div className="mx-auto max-w-4xl space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3 print:hidden">
        <div>
          <h1 className="text-2xl font-extrabold sm:text-3xl">{ticket.eventTitle} — Entry Passes</h1>
          <p className="text-sm text-muted">
            Booking <span className="font-mono font-bold text-ink">{ticket.bookingReference}</span> ·{" "}
            {individualTickets.length} individual {individualTickets.length === 1 ? "pass" : "passes"} ·{" "}
            <strong>{ticket.checkedInCount ?? 0} of {individualTickets.length}</strong> checked in
          </p>
        </div>
        <div className="flex gap-2">
          <Link to="/bookings" className="btn-outline">My Bookings</Link>
          <button type="button" onClick={() => window.print()} className="btn">
            Print / Save PDF
          </button>
        </div>
      </div>

      <div className="grid gap-5 md:grid-cols-2">
        {individualTickets.map((item) => {
          const isUsed = item.status === "USED" || Boolean(item.checkedInAt);
          const isCancelled = item.status === "CANCELLED";
          const sigPart = item.qrSignature ? `&sig=${encodeURIComponent(item.qrSignature)}` : "";
          const eventPart = ticket.eventId ? `?eventId=${encodeURIComponent(ticket.eventId)}${sigPart}` : "";
          const verifyUrl = `${window.location.origin}/verify/${encodeURIComponent(item.ticketCode)}${eventPart}`;

          return (
            <article
              key={item.ticketCode}
              className="ticket-print-card relative flex flex-col justify-between space-y-4 rounded-2xl border-2 border-ink bg-white p-5 text-ink"
            >
              <div className="flex items-start justify-between gap-3 border-b border-line pb-3">
                <div>
                  <p className="text-[11px] font-bold tracking-widest uppercase text-muted print:text-black">
                    EventEase Pass · Ticket {item.ticketNumber} of {individualTickets.length}
                  </p>
                  <h2 className="mt-1 text-xl font-extrabold">{ticket.eventTitle}</h2>
                  <p className="mt-1 text-xs font-medium">{formatDateTime(ticket.eventStartTime)}</p>
                  <p className="text-xs font-semibold text-muted print:text-black">{ticket.eventVenue}</p>
                </div>
                <div className="shrink-0 rounded-xl border-2 border-ink px-2.5 py-1.5 text-center">
                  <span className="block text-[9px] font-bold uppercase">Admits</span>
                  <span className="text-xl font-extrabold">1</span>
                </div>
              </div>

              {isUsed ? (
                <div className="rounded-xl border-2 border-bad bg-bad-soft px-3 py-2 text-center text-xs font-extrabold text-bad">
                  ALREADY USED · Checked in {formatDateTime(item.checkedInAt)}
                </div>
              ) : isCancelled ? (
                <div className="rounded-xl border-2 border-bad bg-bad-soft px-3 py-2 text-center text-xs font-extrabold text-bad">
                  CANCELLED TICKET
                </div>
              ) : (
                <div className="rounded-xl border border-good/30 bg-good-soft px-3 py-1.5 text-center text-xs font-bold text-good">
                  VALID FOR 1 ENTRY
                </div>
              )}

              <dl className="grid grid-cols-2 gap-3 text-xs">
                <div>
                  <dt className="label mb-0.5">Attendee</dt>
                  <dd className="font-bold">{ticket.userName}</dd>
                </div>
                <div>
                  <dt className="label mb-0.5">Booking Ref</dt>
                  <dd className="font-mono font-bold">{ticket.bookingReference}</dd>
                </div>
                <div>
                  <dt className="label mb-0.5">Booking Total</dt>
                  <dd className="font-bold tabular-nums">
                    {Number(ticket.amount) === 0 ? "Free" : formatMoney(ticket.amount)}
                  </dd>
                </div>
                <div>
                  <dt className="label mb-0.5">Payment</dt>
                  <dd className="font-bold">{ticket.paymentMethod}</dd>
                </div>
              </dl>

              <div className="flex flex-col items-center gap-2 border-t border-dashed border-ink pt-4">
                <QRCodeSVG
                  value={verifyUrl}
                  size={180}
                  bgColor="#ffffff"
                  fgColor={isUsed || isCancelled ? "#9ca3af" : "#000000"}
                />
                <p className="font-mono text-xs font-bold tracking-wider">{item.ticketCode}</p>
                <p className="text-center text-[11px] text-muted print:text-black">
                  Unique pass #{item.ticketNumber}. Scanning this QR checks in only this guest.
                </p>
              </div>
            </article>
          );
        })}
      </div>
    </div>
  );
}
