export function PaymentStatusBadge({ status }) {
  const map = {
    SUCCESS: { label: "Success", cls: "bg-good-soft text-good" },
    PAID: { label: "Paid", cls: "bg-good-soft text-good" },
    PENDING_VERIFICATION: { label: "Pending Verification", cls: "bg-warn-soft text-warn" },
    SUBMITTED: { label: "Pending Verification", cls: "bg-warn-soft text-warn" },
    PENDING: { label: "Pending", cls: "bg-warn-soft text-warn" },
    NOT_STARTED: { label: "Pending", cls: "bg-warn-soft text-warn" },
    FAILED: { label: "Failed", cls: "bg-bad-soft text-bad" },
    REJECTED: { label: "Rejected", cls: "bg-bad-soft text-bad" },
    REFUND_DUE: { label: "Refund Due", cls: "bg-bad-soft text-bad" },
    REFUNDED: { label: "Refunded", cls: "bg-zinc-200 text-zinc-800" },
    NOT_REQUIRED: { label: "Free / N/A", cls: "bg-zinc-100 text-zinc-700" },
  };
  const info = map[status] || { label: status || "Unknown", cls: "bg-zinc-100 text-zinc-700" };
  return (
    <span className={"inline-flex items-center rounded-full px-2.5 py-0.5 text-xs font-bold " + info.cls}>
      {info.label}
    </span>
  );
}

export function BookingStatusBadge({ booking }) {
  if (booking.status === "CONFIRMED") {
    return <span className="inline-flex items-center rounded-full bg-good-soft px-3 py-1 text-xs font-bold text-good">Confirmed</span>;
  }
  if (booking.status === "PENDING") {
    if (booking.paymentStatus === "SUBMITTED") {
      return <span className="inline-flex items-center rounded-full bg-warn-soft px-3 py-1 text-xs font-bold text-warn">Pending Verification</span>;
    }
    if (booking.paymentMethod === "CASH") {
      return <span className="inline-flex items-center rounded-full bg-warn-soft px-3 py-1 text-xs font-bold text-warn">Cash Pending</span>;
    }
    return <span className="inline-flex items-center rounded-full bg-warn-soft px-3 py-1 text-xs font-bold text-warn">Awaiting Payment</span>;
  }
  if (booking.status === "EXPIRED") {
    return <span className="inline-flex items-center rounded-full bg-bad-soft px-3 py-1 text-xs font-bold text-bad">Expired</span>;
  }
  if (booking.paymentStatus === "REJECTED") {
    return <span className="inline-flex items-center rounded-full bg-bad-soft px-3 py-1 text-xs font-bold text-bad">Payment Rejected</span>;
  }
  if (booking.paymentStatus === "REFUND_DUE") {
    return <span className="inline-flex items-center rounded-full bg-bad-soft px-3 py-1 text-xs font-bold text-bad">Cancelled · Refund Due</span>;
  }
  if (booking.paymentStatus === "REFUNDED") {
    return <span className="inline-flex items-center rounded-full bg-zinc-200 px-3 py-1 text-xs font-bold text-zinc-800">Cancelled · Refunded</span>;
  }
  return <span className="inline-flex items-center rounded-full bg-bad-soft px-3 py-1 text-xs font-bold text-bad">Cancelled</span>;
}
