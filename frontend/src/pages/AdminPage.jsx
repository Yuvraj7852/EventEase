import { useEffect, useState } from "react";
import { api, formatDateTime, formatMoney } from "../api.js";

const EMPTY_FORM = { title: "", description: "", venue: "", startTime: "", price: "", totalSeats: "" };

export default function AdminPage() {
  const [events, setEvents] = useState(null);
  const [form, setForm] = useState(EMPTY_FORM);
  const [editingId, setEditingId] = useState(null);
  const [error, setError] = useState("");
  const [message, setMessage] = useState("");
  const [busy, setBusy] = useState(false);

  async function loadEvents() {
    try {
      const page = await api("/api/events?size=50");
      setEvents(page.content);
    } catch (err) {
      setError(err.message);
    }
  }

  useEffect(() => {
    loadEvents();
  }, []);

  function setField(name, value) {
    setForm({ ...form, [name]: value });
  }

  function startEditing(event) {
    setEditingId(event.id);
    setForm({
      title: event.title,
      description: event.description || "",
      venue: event.venue,
      startTime: event.startTime.slice(0, 16),
      price: String(event.price),
      totalSeats: String(event.totalSeats),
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
    const body = {
      title: form.title,
      description: form.description,
      venue: form.venue,
      startTime: form.startTime + ":00",
      price: form.price,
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
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="space-y-6">
      <h1 className="text-4xl font-extrabold">Admin</h1>

      <form onSubmit={handleSubmit} className="card grid gap-3 sm:grid-cols-2">
        <h2 className="text-2xl font-bold sm:col-span-2">{editingId ? "Edit event" : "Create event"}</h2>
        {error && <p className="notice-bad sm:col-span-2" role="alert">{error}</p>}
        {message && <p className="notice-good sm:col-span-2" role="status">{message}</p>}
        <div>
          <label className="label" htmlFor="title">Title</label>
          <input id="title" required maxLength={150} className="field" value={form.title} onChange={(e) => setField("title", e.target.value)} />
        </div>
        <div>
          <label className="label" htmlFor="venue">Venue</label>
          <input id="venue" required maxLength={150} className="field" value={form.venue} onChange={(e) => setField("venue", e.target.value)} />
        </div>
        <div className="sm:col-span-2">
          <label className="label" htmlFor="description">Description</label>
          <input id="description" maxLength={1000} className="field" value={form.description} onChange={(e) => setField("description", e.target.value)} />
        </div>
        <div>
          <label className="label" htmlFor="startTime">Starts at</label>
          <input id="startTime" type="datetime-local" required className="field" value={form.startTime} onChange={(e) => setField("startTime", e.target.value)} />
        </div>
        <div className="grid grid-cols-2 gap-3">
          <div>
            <label className="label" htmlFor="price">Ticket price</label>
            <input id="price" type="number" min="0" step="0.01" required className="field" value={form.price} onChange={(e) => setField("price", e.target.value)} />
          </div>
          <div>
            <label className="label" htmlFor="totalSeats">Total seats</label>
            <input id="totalSeats" type="number" min="1" required disabled={Boolean(editingId)} className="field disabled:opacity-50" value={form.totalSeats} onChange={(e) => setField("totalSeats", e.target.value)} />
          </div>
        </div>
        <div className="flex gap-2 sm:col-span-2">
          <button className="btn" disabled={busy}>{editingId ? "Save changes" : "Create event"}</button>
          {editingId && <button type="button" className="btn-outline" onClick={stopEditing}>Cancel edit</button>}
        </div>
      </form>

      <h2 className="text-2xl font-bold">Upcoming events</h2>
      {!events && <p className="text-muted">Loading…</p>}
      {events && events.length === 0 && <p className="card text-muted">No upcoming events yet.</p>}
      {events?.map((event) => (
        <AdminEventRow key={event.id} event={event} onEdit={() => startEditing(event)} onChanged={loadEvents} />
      ))}
    </div>
  );
}

function AdminEventRow({ event, onEdit, onChanged }) {
  const [error, setError] = useState("");
  const [stats, setStats] = useState(null);
  const [newCapacity, setNewCapacity] = useState("");

  async function handleDelete() {
    if (!window.confirm('Delete "' + event.title + '"?')) return;
    setError("");
    try {
      await api("/api/events/" + event.id, { method: "DELETE" });
      onChanged();
    } catch (err) {
      setError(err.message);
    }
  }

  async function handleCapacity(submitEvent) {
    submitEvent.preventDefault();
    setError("");
    try {
      await api("/api/admin/events/" + event.id + "/capacity", { method: "PATCH", body: { totalSeats: Number(newCapacity) } });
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
          <h3 className="text-xl font-bold">{event.title}</h3>
          <p className="text-sm text-muted">{formatDateTime(event.startTime)} · {event.venue} · {formatMoney(event.price)}</p>
          <p className="text-sm font-bold">{event.availableSeats} of {event.totalSeats} seats left</p>
        </div>
        <div className="flex flex-wrap gap-2">
          <button className="btn-outline" onClick={onEdit}>Edit</button>
          <button className="btn-outline" onClick={toggleStats}>{stats ? "Hide stats" : "Stats"}</button>
          <button className="btn-outline" onClick={handleDelete}>Delete</button>
        </div>
      </div>
      {error && <p className="notice-bad" role="alert">{error}</p>}
      <form onSubmit={handleCapacity} className="flex flex-wrap items-end gap-2">
        <div className="w-40">
          <label className="label" htmlFor={"capacity-" + event.id}>New total seats</label>
          <input id={"capacity-" + event.id} type="number" min={event.totalSeats + 1} required className="field" value={newCapacity} onChange={(e) => setNewCapacity(e.target.value)} />
        </div>
        <button className="btn-outline">Increase capacity</button>
      </form>
      {stats && (
        <dl className="grid grid-cols-2 gap-x-4 gap-y-2 border-t border-line pt-3 text-sm sm:grid-cols-4">
          <div><dt className="label">Tickets sold</dt><dd className="font-bold">{stats.ticketsSold}</dd></div>
          <div><dt className="label">Confirmed bookings</dt><dd>{stats.confirmedBookings}</dd></div>
          <div><dt className="label">Cancelled bookings</dt><dd>{stats.cancelledBookings}</dd></div>
          <div><dt className="label">Revenue</dt><dd className="font-bold">{formatMoney(stats.revenue)}</dd></div>
        </dl>
      )}
    </article>
  );
}
