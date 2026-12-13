import { useEffect, useState } from "react";
import { Link, useParams, useSearchParams } from "react-router-dom";
import { api, formatDateTime, formatMoney } from "../api.js";

export default function VerifyTicketPage() {
  const { code } = useParams();
  const [searchParams] = useSearchParams();
  const eventId = searchParams.get("eventId");
  const sig = searchParams.get("sig");

  const [ticket, setTicket] = useState(null);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const [checkInMsg, setCheckInMsg] = useState("");

  async function scan(doCheckIn) {
    setError("");
    if (doCheckIn) setBusy(true);
    try {
      const data = await api("/api/admin/tickets/scan", {
        method: "POST",
        body: {
          ticketCode: code,
          eventId: eventId ? Number(eventId) : null,
          signature: sig || null,
          checkIn: doCheckIn,
        },
      });
      setTicket(data);
      if (doCheckIn && data.checkedInAt) {
        setCheckInMsg("Checked in successfully! Sibling tickets in this booking remain active.");
      }
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  useEffect(() => {
    setCheckInMsg("");
    scan(false);
  }, [code, eventId, sig]);

  const isValid = ticket?.state === "VALID";

  return (
    <div className="mx-auto max-w-lg space-y-5">
      <div className="flex items-center justify-between gap-2">
        <h1 className="text-3xl font-extrabold">Gate Ticket Check</h1>
        <Link to="/admin/scan" className="btn-outline">Back to Scanner</Link>
      </div>

      {!ticket && !error && <div className="card h-48 animate-pulse bg-zinc-100" />}

      {error && !ticket && (
        <section className="card space-y-3 border-2 border-bad bg-bad-soft text-bad">
          <p className="text-2xl font-extrabold">INVALID TICKET</p>
          <p className="text-sm font-bold">{error}</p>
        </section>
      )}

      {ticket && (
        <section
          className={
            "card space-y-4 border-2 " +
            (isValid ? "border-good bg-good-soft/40" : "border-bad bg-bad-soft/40")
          }
        >
          <div
            className={
              "rounded-xl px-4 py-4 text-center " +
              (isValid ? "bg-good text-white" : "bg-bad text-white")
            }
          >
            <p className="text-2xl font-extrabold">{ticket.resultLabel || ticket.state}</p>
            <p className="mt-1 text-sm font-medium">{ticket.message}</p>
          </div>

          {checkInMsg && <p className="notice-good font-bold">{checkInMsg}</p>}
          {error && <p className="notice-bad font-bold">{error}</p>}

          {ticket.bookingReference && (
            <dl className="grid grid-cols-2 gap-3 text-sm">
              <div>
                <dt className="label">Event</dt>
                <dd className="font-bold">{ticket.eventTitle}</dd>
              </div>
              <div>
                <dt className="label">Starts</dt>
                <dd>{formatDateTime(ticket.eventStartTime)}</dd>
              </div>
              <div>
                <dt className="label">Attendee</dt>
                <dd className="font-bold">{ticket.userName}</dd>
              </div>
              <div>
                <dt className="label">Booking Ref</dt>
                <dd className="font-mono font-bold">{ticket.bookingReference}</dd>
              </div>
              <div>
                <dt className="label">Ticket #</dt>
                <dd className="font-bold">
                  {ticket.ticketNumber || 1} of {ticket.totalTicketsInBooking || ticket.quantity} (Admits 1)
                </dd>
              </div>
              <div>
                <dt className="label">Payment</dt>
                <dd>{formatMoney(ticket.amount)} · {ticket.paymentMethod}</dd>
              </div>
            </dl>
          )}

          {ticket.checkedInAt && (
            <p className="text-sm font-bold text-ink">
              Checked in at {formatDateTime(ticket.checkedInAt)}
              {ticket.checkedInBy ? ` by ${ticket.checkedInBy}` : ""}
            </p>
          )}

          {isValid && !ticket.checkedInAt && (
            <button
              type="button"
              className="btn w-full"
              disabled={busy}
              onClick={() => scan(true)}
            >
              {busy ? "Checking in..." : `Mark Ticket #${ticket.ticketNumber || 1} as Entered`}
            </button>
          )}
        </section>
      )}
    </div>
  );
}
