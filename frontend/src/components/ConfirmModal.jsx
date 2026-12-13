import { useEffect } from "react";

export default function ConfirmModal({
  open,
  title,
  description,
  confirmLabel = "Confirm",
  confirmVariant = "btn",
  requireReason = false,
  reasonLabel = "Reason",
  reasonPlaceholder = "Enter reason...",
  reason = "",
  onReasonChange,
  busy = false,
  onConfirm,
  onCancel,
}) {
  useEffect(() => {
    if (!open) return;
    function onKey(e) {
      if (e.key === "Escape" && !busy) onCancel();
    }
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [open, busy, onCancel]);

  if (!open) return null;

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4 backdrop-blur-[1px]">
      <div
        role="dialog"
        aria-modal="true"
        className="w-full max-w-md space-y-4 rounded-2xl border border-line bg-card p-6 shadow-xl"
      >
        <h2 className="text-xl font-extrabold text-ink">{title}</h2>
        {description && <p className="text-sm text-muted">{description}</p>}

        {requireReason && (
          <div>
            <label className="label" htmlFor="modal-reason">{reasonLabel}</label>
            <textarea
              id="modal-reason"
              rows={3}
              className="field min-h-20"
              placeholder={reasonPlaceholder}
              value={reason}
              onChange={(e) => onReasonChange?.(e.target.value)}
              disabled={busy}
            />
          </div>
        )}

        <div className="flex flex-wrap justify-end gap-2 pt-2">
          <button type="button" className="btn-outline" disabled={busy} onClick={onCancel}>
            Cancel
          </button>
          <button
            type="button"
            className={confirmVariant}
            disabled={busy || (requireReason && !reason.trim())}
            onClick={onConfirm}
          >
            {busy ? "Processing..." : confirmLabel}
          </button>
        </div>
      </div>
    </div>
  );
}
