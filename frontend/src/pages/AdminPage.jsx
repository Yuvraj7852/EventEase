import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { api, formatDateTime, formatMoney } from "../api.js";
import ConfirmModal from "../components/ConfirmModal.jsx";
import { BookingStatusBadge, PaymentStatusBadge } from "../components/StatusBadge.jsx";

const CATEGORIES = ["GENERAL", "MUSIC", "TECH", "COMEDY", "WORKSHOP", "SPORTS", "ARTS"];
const EMPTY_FORM = { title: "", description: "", venue: "", startTime: "", price: "", totalSeats: "", category: "GENERAL" };

const ADMIN_TABS = [
  { id: "OVERVIEW", label: "Dashboard Overview" },
  { id: "EVENTS", label: "Events Management" },
  { id: "USERS", label: "Users & Gate Staff" },
];

export default function AdminPage() {
  const [activeTab, setActiveTab] = useState("OVERVIEW");
  const [overview, setOverview] = useState(null);
  const [events, setEvents] = useState(null);
  const [usersPage, setUsersPage] = useState(null);
  const [userPageNum, setUserPageNum] = useState(0);

  const [form, setForm] = useState(EMPTY_FORM);
  const [editingId, setEditingId] = useState(null);
  const [error, setError] = useState("");
  const [message, setMessage] = useState("");
  const [busy, setBusy] = useState(false);

  const [deleteTarget, setDeleteTarget] = useState(null);
  const [deleting, setDeleting] = useState(false);

  async function loadOverview() {
    try {
      setOverview(await api("/api/admin/dashboard/overview"));
    } catch (err) {
      setError(err.message);
    }
  }

  async function loadEvents() {
    try {
      setEvents(await api("/api/admin/events"));
    } catch (err) {
      setError(err.message);
    }
  }

  async function loadUsers(pageNum = userPageNum) {
    try {
      setUsersPage(await api(`/api/admin/users?page=${pageNum}&size=15`));
    } catch (err) {
      setError(err.message);
    }
  }

  useEffect(() => {
    loadOverview();
    loadEvents();
  }, []);

  useEffect(() => {
    if (activeTab === "USERS") {
      loadUsers(userPageNum);
    }
  }, [activeTab, userPageNum]);

  function setField(name, value) {
    setForm({ ...form, [name]: value });
  }

  function startEditing(event) {
    setActiveTab("EVENTS");
    setEditingId(event.id);
    setForm({
      title: event.title,
      description: event.description || "",
      venue: event.venue,
      startTime: event.startTime.slice(0, 16),
      price: String(event.price),
      totalSeats: String(event.totalSeats),
      category: event.category || "GENERAL",
    });
    setError("");
    setMessage("");
    window.scrollTo({ top: 0, behavior: "smooth" });
  }

  function stopEditing() {
    setEditingId(null);
    setForm(EMPTY_FORM);
  }

  async function handleSubmit(submitEvent) {
    submitEvent.preventDefault();
    setError("");
    setMessage("");
    setBusy(true);
    const normalizedTime = form.startTime.length === 16 ? form.startTime + ":00" : form.startTime;
    const body = {
      title: form.title,
      description: form.description,
      venue: form.venue,
      startTime: normalizedTime,
      price: form.price,
      category: form.category,
    };
    try {
      if (editingId) {
        await api("/api/events/" + editingId, { method: "PUT", body });
        setMessage("Event updated.");
      } else {
        await api("/api/events", { method: "POST", body: { ...body, totalSeats: Number(form.totalSeats) } });
        setMessage("Event created.");
      }
      stopEditing();
      loadEvents();
      loadOverview();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  async function confirmDeleteEvent() {
    if (!deleteTarget) return;
    setDeleting(true);
    setError("");
    try {
      await api("/api/events/" + deleteTarget.id, { method: "DELETE" });
      setDeleteTarget(null);
      loadEvents();
      loadOverview();
    } catch (err) {
      setError(err.message);
      setDeleteTarget(null);
    } finally {
      setDeleting(false);
    }
  }

  async function handleRoleChange(userId, newRole) {
    setError("");
    setMessage("");
    try {
      await api(`/api/admin/users/${userId}/role`, {
        method: "PATCH",
        body: { role: newRole },
      });
      setMessage("User role updated to " + newRole);
      loadUsers(userPageNum);
    } catch (err) {
      setError(err.message);
    }
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-3xl font-extrabold sm:text-4xl">Admin Control Center</h1>
          <p className="text-sm text-muted">
            Monitor verified revenue, ticket check-ins, events, payment verification, and gate staff access.
          </p>
        </div>
        <div className="flex flex-wrap gap-2">
          <Link to="/admin/payments" className="btn-outline">Payments &amp; UPI Settings</Link>
          <Link to="/admin/scan" className="btn">Gate QR Scanner</Link>
        </div>
      </div>

      {/* Navigation Tabs */}
      <div className="flex flex-wrap gap-2 border-b border-line pb-3">
        {ADMIN_TABS.map((t) => (
          <button
            key={t.id}
            type="button"
            onClick={() => setActiveTab(t.id)}
            className={
              "cursor-pointer rounded-xl px-4 py-2 text-sm font-bold transition " +
              (activeTab === t.id ? "bg-ink text-white" : "bg-card border border-line text-ink hover:border-ink")
            }
          >
            {t.label}
          </button>
        ))}
      </div>

      {error && <p className="notice-bad" role="alert">{error}</p>}
      {message && <p className="notice-good" role="status">{message}</p>}

      {/* OVERVIEW TAB */}
      {activeTab === "OVERVIEW" && (
        <div className="space-y-6">
          {!overview ? (
            <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
              {[1, 2, 3, 4].map((i) => <div key={i} className="card h-28 animate-pulse bg-zinc-100" />)}
            </div>
          ) : (
            <>
              {/* KPI Grid */}
              <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
                <KpiCard
                  label="Verified Revenue"
                  value={formatMoney(overview.totalVerifiedRevenue)}
                  sub={`${overview.successfulPaymentsCount} successful payment(s)`}
                  accent="text-good"
                />
                <KpiCard
                  label="Confirmed Bookings"
                  value={`${overview.confirmedBookings} / ${overview.totalBookings}`}
                  sub={`${overview.pendingBookings} pending · ${overview.cancelledBookings} cancelled`}
                />
                <KpiCard
                  label="Pending Payments"
                  value={String(overview.pendingPaymentsCount + overview.pendingVerificationCount)}
                  sub={`${overview.pendingVerificationCount} UPI awaiting verification`}
                  accent="text-warn"
                />
                <KpiCard
                  label="Cash Pending"
                  value={formatMoney(overview.cashPendingAmount)}
                  sub={`${overview.cashPendingCount} cash booking(s) awaiting receipt`}
                  accent="text-brand"
                />
                <KpiCard
                  label="Total Users"
                  value={String(overview.totalUsers)}
                  sub="Registered accounts"
                />
                <KpiCard
                  label="Total Events"
                  value={String(overview.totalEvents)}
                  sub="Created events"
                />
                <KpiCard
                  label="Tickets Checked In"
                  value={String(overview.totalCheckedInTickets)}
                  sub={`${overview.totalActiveTickets} active un-scanned passes`}
                />
                <KpiCard
                  label="Failed Payments"
                  value={String(overview.failedPaymentsCount)}
                  sub="Rejected / expired / failed"
                />
              </div>

              {/* Event-wise Sales & Check-in Analytics Chart + Table */}
              <section className="card space-y-4">
                <div className="flex items-center justify-between">
                  <h2 className="text-xl font-bold">Event-wise Sales &amp; Check-in Statistics</h2>
                  <button type="button" onClick={loadOverview} className="btn-outline min-h-9 px-3 py-1 text-xs">
                    Refresh
                  </button>
                </div>

                {overview.eventStats.length === 0 ? (
                  <p className="text-sm text-muted">No events created yet.</p>
                ) : (
                  <div className="overflow-x-auto">
                    <table className="w-full min-w-[700px] text-left text-sm">
                      <thead className="border-b border-line bg-paper text-[11px] font-bold uppercase tracking-wider text-muted">
                        <tr>
                          <th className="px-3 py-2.5">Event</th>
                          <th className="px-3 py-2.5">Seats Sold</th>
                          <th className="px-3 py-2.5">Occupancy</th>
                          <th className="px-3 py-2.5">Checked In</th>
                          <th className="px-3 py-2.5">Bookings</th>
                          <th className="px-3 py-2.5 text-right">Revenue</th>
                        </tr>
                      </thead>
                      <tbody className="divide-y divide-line">
                        {overview.eventStats.map((es) => {
                          const soldPct = Math.min(100, Math.round((es.ticketsSold / Math.max(1, es.totalSeats)) * 100));
                          return (
                            <tr key={es.eventId} className="hover:bg-paper/60">
                              <td className="px-3 py-2.5 font-bold">{es.title}</td>
                              <td className="px-3 py-2.5 tabular-nums">{es.ticketsSold} / {es.totalSeats}</td>
                              <td className="px-3 py-2.5 w-40">
                                <div className="flex items-center gap-2">
                                  <div className="h-2 flex-1 overflow-hidden rounded-full bg-line">
                                    <div className="h-full bg-brand" style={{ width: `${soldPct}%` }} />
                                  </div>
                                  <span className="text-xs font-bold tabular-nums">{soldPct}%</span>
                                </div>
                              </td>
                              <td className="px-3 py-2.5 tabular-nums">
                                <span className="font-bold text-good">{es.checkedInTickets}</span> / {es.checkedInTickets + es.activeTickets}
                              </td>
                              <td className="px-3 py-2.5 text-xs tabular-nums">
                                {es.confirmedBookings} conf · {es.cancelledBookings} canc
                              </td>
                              <td className="px-3 py-2.5 text-right font-bold tabular-nums">{formatMoney(es.revenue)}</td>
                            </tr>
                          );
                        })}
                      </tbody>
                    </table>
                  </div>
                )}
              </section>

              {/* Recent Transactions & Recent Bookings */}
              <div className="grid gap-5 lg:grid-cols-2">
                <section className="card space-y-3">
                  <div className="flex items-center justify-between">
                    <h2 className="text-lg font-bold">Recent Transactions</h2>
                    <Link to="/admin/payments" className="text-xs font-bold text-brand hover:underline">View all</Link>
                  </div>
                  {overview.recentTransactions.length === 0 ? (
                    <p className="text-sm text-muted">No transactions recorded yet.</p>
                  ) : (
                    <div className="space-y-2">
                      {overview.recentTransactions.map((tx) => (
                        <div key={tx.id} className="flex items-center justify-between gap-2 rounded-xl border border-line bg-paper px-3 py-2 text-xs">
                          <div className="min-w-0">
                            <p className="truncate font-bold">{tx.eventTitle}</p>
                            <p className="truncate text-muted">
                              <span className="font-mono">{tx.paymentReference}</span> · {tx.paymentMethod} · {tx.userEmail}
                            </p>
                          </div>
                          <div className="shrink-0 text-right space-y-0.5">
                            <p className="font-bold tabular-nums">{formatMoney(tx.amount)}</p>
                            <PaymentStatusBadge status={tx.status} />
                          </div>
                        </div>
                      ))}
                    </div>
                  )}
                </section>

                <section className="card space-y-3">
                  <div className="flex items-center justify-between">
                    <h2 className="text-lg font-bold">Recent Bookings</h2>
                    <Link to="/admin/payments" className="text-xs font-bold text-brand hover:underline">Manage</Link>
                  </div>
                  {overview.recentBookings.length === 0 ? (
                    <p className="text-sm text-muted">No bookings yet.</p>
                  ) : (
                    <div className="space-y-2">
                      {overview.recentBookings.map((b) => (
                        <div key={b.id} className="flex items-center justify-between gap-2 rounded-xl border border-line bg-paper px-3 py-2 text-xs">
                          <div className="min-w-0">
                            <p className="truncate font-bold">{b.bookingReference} · {b.eventTitle}</p>
                            <p className="truncate text-muted">{b.userName} · {b.quantity} ticket(s) · {formatDateTime(b.createdAt)}</p>
                          </div>
                          <div className="shrink-0 text-right space-y-0.5">
                            <p className="font-bold tabular-nums">{formatMoney(b.totalAmount)}</p>
                            <BookingStatusBadge booking={b} />
                          </div>
                        </div>
                      ))}
                    </div>
                  )}
                </section>
              </div>

              {/* Recent Gate Scans */}
              <section className="card space-y-3">
                <h2 className="text-lg font-bold">Recent Gate Scan Audit Log</h2>
                {overview.recentScans.length === 0 ? (
                  <p className="text-sm text-muted">No QR scans logged yet.</p>
                ) : (
                  <div className="overflow-x-auto">
                    <table className="w-full min-w-[650px] text-left text-xs">
                      <thead className="border-b border-line bg-paper font-bold uppercase text-muted">
                        <tr>
                          <th className="px-3 py-2">Time</th>
                          <th className="px-3 py-2">Ticket Code</th>
                          <th className="px-3 py-2">Action</th>
                          <th className="px-3 py-2">Result</th>
                          <th className="px-3 py-2">Staff</th>
                          <th className="px-3 py-2">Details</th>
                        </tr>
                      </thead>
                      <tbody className="divide-y divide-line">
                        {overview.recentScans.map((s) => (
                          <tr key={s.id}>
                            <td className="px-3 py-2 text-muted">{formatDateTime(s.scannedAt)}</td>
                            <td className="px-3 py-2 font-mono font-bold">{s.ticketCode}</td>
                            <td className="px-3 py-2">{s.actionType}</td>
                            <td className="px-3 py-2 font-bold">{s.resultState}</td>
                            <td className="px-3 py-2">{s.scannedBy}</td>
                            <td className="px-3 py-2 text-muted">{s.details}</td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                )}
              </section>
            </>
          )}
        </div>
      )}

      {/* EVENTS MANAGEMENT TAB */}
      {activeTab === "EVENTS" && (
        <div className="space-y-6">
          <form onSubmit={handleSubmit} className="card grid gap-3 sm:grid-cols-2">
            <h2 className="text-2xl font-bold sm:col-span-2">{editingId ? "Edit Event" : "Create New Event"}</h2>
            <div>
              <label className="label" htmlFor="title">Title</label>
              <input id="title" required maxLength={150} className="field" value={form.title} onChange={(e) => setField("title", e.target.value)} />
            </div>
            <div>
              <label className="label" htmlFor="venue">Venue</label>
              <input id="venue" required maxLength={150} className="field" value={form.venue} onChange={(e) => setField("venue", e.target.value)} />
            </div>
            <div>
              <label className="label" htmlFor="category">Category</label>
              <select id="category" className="field" value={form.category} onChange={(e) => setField("category", e.target.value)}>
                {CATEGORIES.map((c) => <option key={c} value={c}>{c}</option>)}
              </select>
            </div>
            <div>
              <label className="label" htmlFor="startTime">Starts at</label>
              <input id="startTime" type="datetime-local" required className="field" value={form.startTime} onChange={(e) => setField("startTime", e.target.value)} />
            </div>
            <div className="sm:col-span-2">
              <label className="label" htmlFor="description">Description</label>
              <input id="description" maxLength={1000} className="field" value={form.description} onChange={(e) => setField("description", e.target.value)} />
            </div>
            <div className="grid grid-cols-2 gap-3 sm:col-span-2">
              <div>
                <label className="label" htmlFor="price">Ticket price (₹)</label>
                <input id="price" type="number" min="0" step="0.01" required className="field" value={form.price} onChange={(e) => setField("price", e.target.value)} />
              </div>
              <div>
                <label className="label" htmlFor="totalSeats">Total seats</label>
                <input id="totalSeats" type="number" min="1" required disabled={Boolean(editingId)} className="field disabled:opacity-50" value={form.totalSeats} onChange={(e) => setField("totalSeats", e.target.value)} />
              </div>
            </div>
            <div className="flex gap-2 sm:col-span-2">
              <button className="btn" disabled={busy}>{editingId ? "Save Changes" : "Create Event"}</button>
              {editingId && <button type="button" className="btn-outline" onClick={stopEditing}>Cancel Edit</button>}
            </div>
          </form>

          <div className="space-y-3">
            <h2 className="text-2xl font-bold">All Events</h2>
            {!events && <div className="card h-32 animate-pulse bg-zinc-100" />}
            {events && events.length === 0 && <p className="card text-muted">No events created yet.</p>}
            {events?.map((event) => (
              <AdminEventRow
                key={event.id}
                event={event}
                onEdit={() => startEditing(event)}
                onRequestDelete={() => setDeleteTarget(event)}
                onChanged={() => {
                  loadEvents();
                  loadOverview();
                }}
              />
            ))}
          </div>
        </div>
      )}

      {/* USERS & STAFF MANAGEMENT TAB */}
      {activeTab === "USERS" && (
        <section className="space-y-4">
          <div className="card space-y-2">
            <h2 className="text-xl font-bold">Users &amp; Gate Staff Access</h2>
            <p className="text-sm text-muted">
              Promote trusted team members to <strong>STAFF</strong> so they can log in and use the Gate QR Scanner without accessing revenue or payment settings.
            </p>
          </div>

          {usersPage && (
            <div className="card overflow-x-auto p-0">
              <table className="w-full min-w-[600px] text-left text-sm">
                <thead className="border-b border-line bg-paper text-[11px] font-bold uppercase tracking-wider text-muted">
                  <tr>
                    <th className="px-4 py-3">Name</th>
                    <th className="px-4 py-3">Email</th>
                    <th className="px-4 py-3">Joined</th>
                    <th className="px-4 py-3">Role</th>
                    <th className="px-4 py-3 text-right">Assign Role</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-line">
                  {usersPage.content.map((u) => (
                    <tr key={u.id}>
                      <td className="px-4 py-3 font-bold">{u.name}</td>
                      <td className="px-4 py-3 text-muted">{u.email}</td>
                      <td className="px-4 py-3 text-xs text-muted">{formatDateTime(u.createdAt)}</td>
                      <td className="px-4 py-3">
                        <span className="rounded-full bg-paper border border-line px-2.5 py-0.5 text-xs font-bold">
                          {u.role}
                        </span>
                      </td>
                      <td className="px-4 py-3 text-right">
                        <select
                          aria-label={`Role for ${u.email}`}
                          className="field inline-block w-32 min-h-9 py-1 text-xs"
                          value={u.role}
                          onChange={(e) => handleRoleChange(u.id, e.target.value)}
                        >
                          <option value="USER">USER</option>
                          <option value="STAFF">STAFF</option>
                          <option value="ADMIN">ADMIN</option>
                        </select>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}

          {usersPage && usersPage.totalPages > 1 && (
            <div className="flex items-center justify-center gap-3">
              <button className="btn-outline" disabled={userPageNum === 0} onClick={() => setUserPageNum(userPageNum - 1)}>
                Previous
              </button>
              <span className="text-sm text-muted">
                Page {usersPage.page + 1} of {usersPage.totalPages}
              </span>
              <button
                className="btn-outline"
                disabled={userPageNum + 1 >= usersPage.totalPages}
                onClick={() => setUserPageNum(userPageNum + 1)}
              >
                Next
              </button>
            </div>
          )}
        </section>
      )}

      <ConfirmModal
        open={Boolean(deleteTarget)}
        title="Delete event?"
        description={deleteTarget ? `Permanently delete "${deleteTarget.title}"? Events with existing bookings cannot be deleted.` : ""}
        confirmLabel="Delete Event"
        confirmVariant="btn-danger"
        busy={deleting}
        onConfirm={confirmDeleteEvent}
        onCancel={() => setDeleteTarget(null)}
      />
    </div>
  );
}

function KpiCard({ label, value, sub, accent = "text-ink" }) {
  return (
    <div className="card space-y-1">
      <p className="label mb-0">{label}</p>
      <p className={"text-2xl font-extrabold tabular-nums " + accent}>{value}</p>
      {sub && <p className="text-xs text-muted">{sub}</p>}
    </div>
  );
}

function AdminEventRow({ event, onEdit, onRequestDelete, onChanged }) {
  const [error, setError] = useState("");
  const [stats, setStats] = useState(null);
  const [newCapacity, setNewCapacity] = useState("");

  async function handleCapacity(submitEvent) {
    submitEvent.preventDefault();
    setError("");
    try {
      await api("/api/admin/events/" + event.id + "/capacity", {
        method: "PATCH",
        body: { totalSeats: Number(newCapacity) },
      });
      setNewCapacity("");
      setStats(null);
      onChanged();
    } catch (err) {
      setError(err.message);
    }
  }

  async function toggleStats() {
    if (stats) {
      setStats(null);
      return;
    }
    try {
      setStats(await api("/api/admin/events/" + event.id + "/stats"));
    } catch (err) {
      setError(err.message);
    }
  }

  return (
    <article className="card space-y-3">
      <div className="flex flex-wrap items-start justify-between gap-2">
        <div>
          <div className="flex items-center gap-2">
            <h3 className="text-xl font-bold">{event.title}</h3>
            <span className="rounded-full bg-paper px-2.5 py-0.5 text-[10px] font-bold uppercase text-muted border border-line">
              {event.category || "GENERAL"}
            </span>
          </div>
          <p className="text-sm text-muted">
            {formatDateTime(event.startTime)} · {event.venue} · {formatMoney(event.price)}
          </p>
          <p className="text-sm font-bold">{event.availableSeats} of {event.totalSeats} seats left</p>
        </div>
        <div className="flex flex-wrap gap-2">
          <button className="btn-outline min-h-9 px-3 py-1 text-xs" onClick={onEdit}>Edit</button>
          <button className="btn-outline min-h-9 px-3 py-1 text-xs" onClick={toggleStats}>
            {stats ? "Hide Stats" : "Stats"}
          </button>
          <button className="btn-danger min-h-9 px-3 py-1 text-xs" onClick={onRequestDelete}>Delete</button>
        </div>
      </div>

      {error && <p className="notice-bad" role="alert">{error}</p>}

      <form onSubmit={handleCapacity} className="flex flex-wrap items-end gap-2">
        <div className="w-40">
          <label className="label" htmlFor={"capacity-" + event.id}>Increase total seats</label>
          <input
            id={"capacity-" + event.id}
            type="number"
            min={event.totalSeats + 1}
            required
            className="field min-h-9"
            value={newCapacity}
            onChange={(e) => setNewCapacity(e.target.value)}
          />
        </div>
        <button className="btn-outline min-h-9">Update Capacity</button>
      </form>

      {stats && (
        <dl className="grid grid-cols-2 gap-x-4 gap-y-2 border-t border-line pt-3 text-sm sm:grid-cols-5">
          <div><dt className="label">Tickets sold</dt><dd className="font-bold tabular-nums">{stats.ticketsSold}</dd></div>
          <div><dt className="label">Confirmed</dt><dd className="tabular-nums">{stats.confirmedBookings}</dd></div>
          <div><dt className="label">Cancelled</dt><dd className="tabular-nums">{stats.cancelledBookings}</dd></div>
          <div><dt className="label">Checked in</dt><dd className="font-bold text-good tabular-nums">{stats.checkedInTickets} / {stats.checkedInTickets + stats.activeTickets}</dd></div>
          <div><dt className="label">Revenue</dt><dd className="font-bold tabular-nums">{formatMoney(stats.revenue)}</dd></div>
        </dl>
      )}
    </article>
  );
}
