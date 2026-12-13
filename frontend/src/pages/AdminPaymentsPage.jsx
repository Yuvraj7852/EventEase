import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { QRCodeSVG } from "qrcode.react";
import { api, formatDateTime, formatMoney } from "../api.js";
import ConfirmModal from "../components/ConfirmModal.jsx";
import { BookingStatusBadge, PaymentStatusBadge } from "../components/StatusBadge.jsx";

const TABS = [
  { id: "NEEDS_ACTION", label: "Needs Action" },
  { id: "CONFIRMED", label: "Confirmed" },
  { id: "CLOSED", label: "Rejected / Expired / Cancelled" },
  { id: "TRANSACTIONS", label: "Payment Transactions" },
];

export default function AdminPaymentsPage() {
  const [tab, setTab] = useState("NEEDS_ACTION");
  const [search, setSearch] = useState("");
  const [appliedSearch, setAppliedSearch] = useState("");
  const [methodFilter, setMethodFilter] = useState("");
  const [page, setPage] = useState(0);
  const [pageData, setPageData] = useState(null);
  const [pendingCounts, setPendingCounts] = useState({ pendingCount: 0, needsActionCount: 0 });
  const [error, setError] = useState("");
  const [actionMessage, setActionMessage] = useState("");

  // Settings state
  const [upiId, setUpiId] = useState("");
  const [payeeName, setPayeeName] = useState("");
  const [upiEnabled, setUpiEnabled] = useState(true);
  const [cashEnabled, setCashEnabled] = useState(true);
  const [gatewayConfigured, setGatewayConfigured] = useState(false);
  const [settingsMsg, setSettingsMsg] = useState("");
  const [settingsErr, setSettingsErr] = useState("");
  const [savingSettings, setSavingSettings] = useState(false);

  // Modal state
  const [modalState, setModalState] = useState(null);
  const [rejectReason, setRejectReason] = useState("");
  const [modalBusy, setModalBusy] = useState(false);

  async function loadSettings() {
    try {
      const s = await api("/api/admin/settings/payment");
      setUpiId(s.upiId || "");
      setPayeeName(s.payeeName || "");
      setUpiEnabled(Boolean(s.upiEnabled));
      setCashEnabled(s.cashEnabled !== false);
      setGatewayConfigured(Boolean(s.gatewayConfigured));
    } catch (err) {
      setSettingsErr(err.message);
    }
  }

  async function loadData() {
    setError("");
    try {
      const countsPromise = api("/api/admin/bookings/pending-count");
      let listPromise;

      if (tab === "TRANSACTIONS") {
        const params = new URLSearchParams({ page: String(page), size: "15" });
        if (methodFilter) params.set("paymentMethod", methodFilter);
        listPromise = api("/api/admin/payments?" + params.toString());
      } else {
        const params = new URLSearchParams({ page: String(page), size: "15" });
        if (tab === "NEEDS_ACTION") params.set("status", "PENDING");
        else if (tab === "CONFIRMED") params.set("status", "CONFIRMED");
        else if (tab === "CLOSED") params.set("status", "CANCELLED");
        if (methodFilter) params.set("paymentMethod", methodFilter);
        if (appliedSearch) params.set("search", appliedSearch);
        listPromise = api("/api/admin/bookings?" + params.toString());
      }

      const [counts, data] = await Promise.all([countsPromise, listPromise]);
      setPendingCounts(counts);
      setPageData(data);
    } catch (err) {
      setError(err.message);
    }
  }

  useEffect(() => {
    loadSettings();
  }, []);

  useEffect(() => {
    loadData();
  }, [tab, methodFilter, appliedSearch, page]);

  async function handleSaveSettings(event) {
    event.preventDefault();
    setSettingsErr("");
    setSettingsMsg("");
    const trimmedUpi = upiId.trim();
    const trimmedName = payeeName.trim();

    if ((upiEnabled || trimmedUpi) && !/^[a-zA-Z0-9._-]{2,256}@[a-zA-Z]{2,64}$/.test(trimmedUpi)) {
      setSettingsErr("Invalid UPI ID format (example: myevent@okaxis).");
      return;
    }
    if ((upiEnabled || trimmedUpi) && (!trimmedName || trimmedName.length > 100)) {
      setSettingsErr("Payee name is required when UPI is enabled (max 100 chars).");
      return;
    }

    setSavingSettings(true);
    try {
      const saved = await api("/api/admin/settings/payment", {
        method: "PUT",
        body: {
          upiId: trimmedUpi,
          payeeName: trimmedName,
          upiEnabled,
          cashEnabled,
        },
      });
      setUpiId(saved.upiId);
      setPayeeName(saved.payeeName);
      setUpiEnabled(saved.upiEnabled);
      setCashEnabled(saved.cashEnabled);
      setSettingsMsg("Payment settings saved and active immediately.");
    } catch (err) {
      setSettingsErr(err.message);
    } finally {
      setSavingSettings(false);
    }
  }

  async function executeModalAction() {
    if (!modalState) return;
    setModalBusy(true);
    setError("");
    setActionMessage("");
    try {
      const body = modalState.requireReason ? { reason: rejectReason.trim() } : undefined;
      await api(modalState.path, { method: "POST", body });
      setActionMessage(modalState.successText);
      setModalState(null);
      setRejectReason("");
      await loadData();
    } catch (err) {
      setError(err.message);
      setModalState(null);
    } finally {
      setModalBusy(false);
    }
  }

  const previewUpiLink = /^[a-zA-Z0-9._-]{2,256}@[a-zA-Z]{2,64}$/.test(upiId.trim())
    ? `upi://pay?pa=${encodeURIComponent(upiId.trim())}&pn=${encodeURIComponent(payeeName.trim() || "EventEase")}&am=1.00&cu=INR&tn=TEST`
    : "";

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-3xl font-extrabold sm:text-4xl">Payment Controls &amp; Verification</h1>
          <p className="text-sm text-muted">
            Configure UPI &amp; Cash on Booking, verify submitted UTRs, confirm cash receipts, and inspect the transaction ledger.
          </p>
        </div>
        <div className="flex gap-2">
          <Link to="/admin" className="btn-outline">Dashboard</Link>
          <Link to="/admin/scan" className="btn">Gate Scan</Link>
        </div>
      </div>

      {/* PAYMENT CONFIGURATION */}
      <section className="card grid gap-5 lg:grid-cols-3">
        <form onSubmit={handleSaveSettings} className="space-y-4 lg:col-span-2">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <h2 className="text-xl font-bold">Checkout Payment Settings</h2>
            <span className={"rounded-full px-3 py-1 text-xs font-bold " + (gatewayConfigured ? "bg-good-soft text-good" : "bg-warn-soft text-warn")}>
              {gatewayConfigured ? "Razorpay Gateway Connected" : "Gateway Keys Not Set (Manual UPI + Cash)"}
            </span>
          </div>

          {settingsErr && <p className="notice-bad" role="alert">{settingsErr}</p>}
          {settingsMsg && <p className="notice-good" role="status">{settingsMsg}</p>}

          <div className="grid gap-3 sm:grid-cols-2">
            <label className="flex cursor-pointer items-center justify-between rounded-xl border border-line bg-paper p-3">
              <div>
                <p className="text-sm font-bold">Enable UPI Payments</p>
                <p className="text-xs text-muted">Show UPI QR &amp; intent at checkout</p>
              </div>
              <input
                type="checkbox"
                className="h-5 w-5 accent-brand"
                checked={upiEnabled}
                onChange={(e) => setUpiEnabled(e.target.checked)}
              />
            </label>

            <label className="flex cursor-pointer items-center justify-between rounded-xl border border-line bg-paper p-3">
              <div>
                <p className="text-sm font-bold">Enable Cash on Booking</p>
                <p className="text-xs text-muted">Allow seat reservation for desk cash payment</p>
              </div>
              <input
                type="checkbox"
                className="h-5 w-5 accent-brand"
                checked={cashEnabled}
                onChange={(e) => setCashEnabled(e.target.checked)}
              />
            </label>
          </div>

          <div className="grid gap-3 sm:grid-cols-2">
            <div>
              <label className="label" htmlFor="admin-upi-id">Organiser UPI ID (VPA)</label>
              <input
                id="admin-upi-id"
                className="field font-mono"
                placeholder="organiser@okaxis"
                value={upiId}
                onChange={(e) => setUpiId(e.target.value)}
              />
            </div>
            <div>
              <label className="label" htmlFor="admin-payee-name">Payee Display Name</label>
              <input
                id="admin-payee-name"
                maxLength={100}
                className="field"
                placeholder="EventEase Events"
                value={payeeName}
                onChange={(e) => setPayeeName(e.target.value)}
              />
            </div>
          </div>

          <button className="btn" disabled={savingSettings}>
            {savingSettings ? "Saving..." : "Save Payment Settings"}
          </button>
        </form>

        <div className="flex flex-col items-center justify-center rounded-2xl border border-line bg-paper p-4">
          {previewUpiLink ? (
            <>
              <QRCodeSVG value={previewUpiLink} size={140} />
              <span className="mt-2 text-xs font-semibold text-muted">₹1.00 Live UPI Preview</span>
            </>
          ) : (
            <p className="text-center text-xs text-muted">Enter a valid UPI ID to preview dynamic QR</p>
          )}
        </div>
      </section>

      {/* TABS & SEARCH/FILTERS */}
      <div className="space-y-3">
        <div className="flex flex-wrap gap-2">
          {TABS.map((t) => (
            <button
              key={t.id}
              type="button"
              onClick={() => {
                setTab(t.id);
                setPage(0);
              }}
              className={
                "cursor-pointer rounded-full px-4 py-2 text-xs font-bold transition " +
                (tab === t.id ? "bg-ink text-white" : "border border-line bg-card text-ink hover:border-ink")
              }
            >
              {t.label}
              {t.id === "NEEDS_ACTION" && pendingCounts.pendingCount > 0
                ? ` (${pendingCounts.needsActionCount}/${pendingCounts.pendingCount})`
                : ""}
            </button>
          ))}
        </div>

        <div className="card flex flex-wrap items-center gap-3 p-3">
          {tab !== "TRANSACTIONS" && (
            <form
              onSubmit={(e) => {
                e.preventDefault();
                setPage(0);
                setAppliedSearch(search.trim());
              }}
              className="flex flex-1 min-w-52 gap-2"
            >
              <input
                className="field min-h-10"
                placeholder="Search booking ref, email, name, event, or UTR..."
                value={search}
                onChange={(e) => setSearch(e.target.value)}
              />
              <button className="btn min-h-10">Filter</button>
            </form>
          )}
          <select
            className="field w-44 min-h-10"
            value={methodFilter}
            onChange={(e) => {
              setMethodFilter(e.target.value);
              setPage(0);
            }}
          >
            <option value="">All methods</option>
            <option value="UPI">UPI</option>
            <option value="CASH">CASH</option>
            <option value="RAZORPAY">RAZORPAY</option>
            <option value="FREE">FREE</option>
          </select>
        </div>
      </div>

      {actionMessage && <p className="notice-good" role="status">{actionMessage}</p>}
      {error && <p className="notice-bad" role="alert">{error}</p>}

      {!pageData && !error && <div className="card h-40 animate-pulse bg-zinc-100" />}

      {pageData && pageData.content.length === 0 && (
        <div className="card py-8 text-center text-sm text-muted">No records match this filter.</div>
      )}

      {/* TRANSACTIONS TABLE VIEW */}
      {tab === "TRANSACTIONS" && pageData && pageData.content.length > 0 && (
        <div className="card overflow-x-auto p-0">
          <table className="w-full min-w-[750px] text-left text-sm">
            <thead className="border-b border-line bg-paper text-[11px] font-bold uppercase tracking-wider text-muted">
              <tr>
                <th className="px-4 py-3">Payment Ref</th>
                <th className="px-4 py-3">Customer</th>
                <th className="px-4 py-3">Event / Booking</th>
                <th className="px-4 py-3">Method</th>
                <th className="px-4 py-3">UTR / Gateway ID</th>
                <th className="px-4 py-3">Amount</th>
                <th className="px-4 py-3">Status</th>
                <th className="px-4 py-3">Confirmed By</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-line">
              {pageData.content.map((p) => (
                <tr key={p.id} className="hover:bg-paper/60">
                  <td className="px-4 py-3 font-mono text-xs font-bold">{p.paymentReference}</td>
                  <td className="px-4 py-3 text-xs">
                    <p className="font-bold">{p.userName}</p>
                    <p className="text-muted">{p.userEmail}</p>
                  </td>
                  <td className="px-4 py-3 text-xs">
                    <p className="font-bold">{p.eventTitle}</p>
                    <p className="font-mono text-muted">{p.bookingReference}</p>
                  </td>
                  <td className="px-4 py-3 text-xs font-semibold">{p.paymentMethod}</td>
                  <td className="px-4 py-3 font-mono text-xs">{p.utr || p.gatewayPaymentId || "—"}</td>
                  <td className="px-4 py-3 font-bold tabular-nums">{formatMoney(p.amount)}</td>
                  <td className="px-4 py-3"><PaymentStatusBadge status={p.status} /></td>
                  <td className="px-4 py-3 text-xs text-muted">
                    {p.confirmedBy || "—"}
                    {p.confirmedAt && <span className="block">{formatDateTime(p.confirmedAt)}</span>}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {/* BOOKINGS ACTION LIST */}
      {tab !== "TRANSACTIONS" && pageData && (
        <div className="space-y-3">
          {pageData.content.map((b) => (
            <article key={b.id} className="card space-y-3">
              <div className="flex flex-wrap items-start justify-between gap-2">
                <div>
                  <h3 className="text-lg font-bold">
                    {b.eventTitle} · <span className="font-mono text-sm">{b.bookingReference}</span>
                  </h3>
                  <p className="text-sm text-muted">
                    {b.userName} ({b.userEmail}) · {b.quantity} ticket(s) ·{" "}
                    <strong className="text-ink tabular-nums">{formatMoney(b.totalAmount)}</strong>
                  </p>
                  <p className="text-xs text-muted">
                    Created: {formatDateTime(b.createdAt)}
                    {b.paymentSubmittedAt ? " · Submitted: " + formatDateTime(b.paymentSubmittedAt) : ""}
                    {b.paymentVerifiedBy ? ` · Verified by ${b.paymentVerifiedBy} at ${formatDateTime(b.paymentVerifiedAt)}` : ""}
                  </p>
                </div>
                <div className="flex flex-col items-end gap-1">
                  <BookingStatusBadge booking={b} />
                  <span className="text-xs font-bold text-muted">{b.paymentMethod || "LEGACY"}</span>
                </div>
              </div>

              {b.utr && (
                <p className="rounded-xl bg-paper px-3 py-2 font-mono text-sm">
                  Submitted UTR: <span className="font-bold">{b.utr}</span>
                </p>
              )}
              {b.paymentRejectReason && (
                <p className="notice-bad text-xs">Rejected: {b.paymentRejectReason}</p>
              )}

              <div className="flex flex-wrap gap-2">
                {b.status === "PENDING" && b.paymentMethod === "UPI" && b.paymentStatus === "SUBMITTED" && (
                  <button
                    className="btn"
                    onClick={() =>
                      setModalState({
                        title: "Approve UPI Payment?",
                        description: `Confirm you received ${formatMoney(b.totalAmount)} (UTR ${b.utr}) for ${b.bookingReference}. Individual QR tickets will be issued.`,
                        confirmLabel: "Approve & Issue Tickets",
                        confirmVariant: "btn",
                        path: `/api/admin/bookings/${b.id}/approve`,
                        successText: `Approved ${b.bookingReference} and issued ${b.quantity} QR ticket(s).`,
                      })
                    }
                  >
                    Approve UPI Payment
                  </button>
                )}

                {b.status === "PENDING" && b.paymentMethod === "CASH" && (
                  <button
                    className="btn"
                    onClick={() =>
                      setModalState({
                        title: "Confirm Cash Received?",
                        description: `Confirm ${formatMoney(b.totalAmount)} cash was collected from ${b.userName} for ${b.bookingReference}.`,
                        confirmLabel: "Confirm Cash Received",
                        confirmVariant: "btn",
                        path: `/api/admin/bookings/${b.id}/cash-received`,
                        successText: `Cash confirmed for ${b.bookingReference}. QR tickets issued.`,
                      })
                    }
                  >
                    Mark Cash Received
                  </button>
                )}

                {b.status === "PENDING" && (
                  <button
                    className="btn-danger"
                    onClick={() => {
                      setRejectReason("");
                      setModalState({
                        title: "Reject Payment?",
                        description: `Reject ${b.bookingReference} and immediately release ${b.quantity} reserved seat(s)?`,
                        confirmLabel: "Reject & Release Seats",
                        confirmVariant: "btn-danger",
                        requireReason: true,
                        reasonLabel: "Rejection Reason",
                        reasonPlaceholder: "e.g. UTR not found in bank statement / cash not received",
                        path: `/api/admin/bookings/${b.id}/reject`,
                        successText: `Rejected ${b.bookingReference} and released seats.`,
                      });
                    }}
                  >
                    Reject
                  </button>
                )}

                {b.status === "CANCELLED" && b.paymentStatus === "REFUND_DUE" && (
                  <button
                    className="btn"
                    onClick={() =>
                      setModalState({
                        title: "Mark Refund Completed?",
                        description: `Confirm manual refund of ${formatMoney(b.totalAmount)} has been sent to ${b.userName}.`,
                        confirmLabel: "Mark Refunded",
                        confirmVariant: "btn",
                        path: `/api/admin/bookings/${b.id}/refunded`,
                        successText: `Marked ${b.bookingReference} as refunded.`,
                      })
                    }
                  >
                    Mark Refunded
                  </button>
                )}
              </div>
            </article>
          ))}
        </div>
      )}

      {/* PAGINATION */}
      {pageData && pageData.totalPages > 1 && (
        <div className="flex items-center justify-center gap-3">
          <button className="btn-outline" disabled={page === 0} onClick={() => setPage(page - 1)}>
            Previous
          </button>
          <span className="text-sm text-muted tabular-nums">
            Page {pageData.page + 1} of {pageData.totalPages}
          </span>
          <button
            className="btn-outline"
            disabled={page + 1 >= pageData.totalPages}
            onClick={() => setPage(page + 1)}
          >
            Next
          </button>
        </div>
      )}

      <ConfirmModal
        open={Boolean(modalState)}
        title={modalState?.title || ""}
        description={modalState?.description || ""}
        confirmLabel={modalState?.confirmLabel || "Confirm"}
        confirmVariant={modalState?.confirmVariant || "btn"}
        requireReason={Boolean(modalState?.requireReason)}
        reasonLabel={modalState?.reasonLabel}
        reasonPlaceholder={modalState?.reasonPlaceholder}
        reason={rejectReason}
        onReasonChange={setRejectReason}
        busy={modalBusy}
        onConfirm={executeModalAction}
        onCancel={() => {
          setModalState(null);
          setRejectReason("");
        }}
      />
    </div>
  );
}
