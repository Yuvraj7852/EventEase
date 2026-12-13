import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { api, formatDateTime, formatMoney } from "../api.js";
import { PaymentStatusBadge } from "../components/StatusBadge.jsx";

export default function PaymentHistoryPage() {
  const [payments, setPayments] = useState(null);
  const [error, setError] = useState("");

  useEffect(() => {
    let cancelled = false;
    api("/api/payments/me")
      .then((data) => {
        if (!cancelled) setPayments(data);
      })
      .catch((err) => {
        if (!cancelled) setError(err.message);
      });
    return () => {
      cancelled = true;
    };
  }, []);

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-3xl font-extrabold sm:text-4xl">Payment History</h1>
          <p className="text-sm text-muted">All payment transactions, references, UTRs, and verification statuses.</p>
        </div>
        <Link to="/bookings" className="btn-outline">My Bookings</Link>
      </div>

      {error && <p className="notice-bad" role="alert">{error}</p>}

      {!payments && !error && (
        <div className="card h-48 animate-pulse bg-zinc-100" />
      )}

      {payments && payments.length === 0 && (
        <div className="card py-10 text-center space-y-3">
          <p className="font-bold">No payment transactions yet.</p>
          <Link to="/" className="btn">Explore Events</Link>
        </div>
      )}

      {payments && payments.length > 0 && (
        <div className="card overflow-x-auto p-0">
          <table className="w-full min-w-[700px] text-left text-sm">
            <thead className="border-b border-line bg-paper text-[11px] font-bold uppercase tracking-wider text-muted">
              <tr>
                <th className="px-4 py-3">Payment Ref</th>
                <th className="px-4 py-3">Event / Booking</th>
                <th className="px-4 py-3">Method</th>
                <th className="px-4 py-3">Reference / UTR</th>
                <th className="px-4 py-3">Amount</th>
                <th className="px-4 py-3">Status</th>
                <th className="px-4 py-3">Date</th>
                <th className="px-4 py-3 text-right">Action</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-line">
              {payments.map((p) => (
                <tr key={p.id} className="hover:bg-paper/60">
                  <td className="px-4 py-3 font-mono text-xs font-bold">{p.paymentReference}</td>
                  <td className="px-4 py-3">
                    <p className="font-bold text-ink">{p.eventTitle}</p>
                    <p className="font-mono text-xs text-muted">{p.bookingReference}</p>
                  </td>
                  <td className="px-4 py-3 text-xs font-semibold">
                    {p.paymentMethod}
                    <span className="block text-[11px] text-muted">{p.provider}</span>
                  </td>
                  <td className="px-4 py-3 font-mono text-xs">
                    {p.utr || p.gatewayPaymentId || "—"}
                    {p.failureReason && <p className="font-sans text-[11px] text-bad">{p.failureReason}</p>}
                  </td>
                  <td className="px-4 py-3 font-bold tabular-nums">{formatMoney(p.amount)}</td>
                  <td className="px-4 py-3"><PaymentStatusBadge status={p.status} /></td>
                  <td className="px-4 py-3 text-xs text-muted">{formatDateTime(p.createdAt)}</td>
                  <td className="px-4 py-3 text-right">
                    {p.status === "SUCCESS" ? (
                      <Link to={"/ticket/" + p.bookingId} className="text-xs font-bold text-brand hover:underline">
                        Tickets
                      </Link>
                    ) : (
                      <Link to={"/pay/" + p.bookingId} className="text-xs font-bold text-ink hover:underline">
                        Details
                      </Link>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
