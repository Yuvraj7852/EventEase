
import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { api, formatDateTime, formatMoney } from "../api.js";
import { useAuth } from "../AuthContext.jsx";

const PAGE_SIZE = 6;

const EMPTY_FILTERS = {
  keyword: "",
  venue: "",
  minPrice: "",
  maxPrice: "",
  from: "",
  to: "",
};

export default function EventsPage() {
  const [filters, setFilters] = useState(EMPTY_FILTERS);
  const [applied, setApplied] = useState(EMPTY_FILTERS);
  const [page, setPage] = useState(0);
  const [result, setResult] = useState(null);
  const [error, setError] = useState("");

  async function loadEvents() {
    setError("");

    const params = new URLSearchParams({
      page: String(page),
      size: String(PAGE_SIZE),
    });

    if (applied.keyword) params.set("keyword", applied.keyword);
    if (applied.venue) params.set("venue", applied.venue);
    if (applied.minPrice) params.set("minPrice", applied.minPrice);
    if (applied.maxPrice) params.set("maxPrice", applied.maxPrice);
    if (applied.from) params.set("from", applied.from + "T00:00:00");
    if (applied.to) params.set("to", applied.to + "T23:59:59");

    try {
      setResult(await api("/api/events?" + params.toString()));
    } catch (err) {
      setError(err.message);
    }
  }

  useEffect(() => {
    loadEvents();
  }, [applied, page]);

  function handleSearch(event) {
    event.preventDefault();
    setPage(0);
    setApplied(filters);
  }

  function handleClear() {
    setFilters(EMPTY_FILTERS);
    setApplied(EMPTY_FILTERS);
    setPage(0);
  }

  function setFilter(name, value) {
    setFilters({ ...filters, [name]: value });
  }

  return (
      <div className="space-y-6">

        {/* PAGE HEADING */}
        <div>
          <h1 className="text-4xl font-extrabold sm:text-5xl">
            Upcoming events
          </h1>
          <p className="mt-1 text-muted">
            Find a show and grab your seats before they are gone.
          </p>
        </div>

        {/* SEARCH FORM */}
        <form
            onSubmit={handleSearch}
            className="card grid gap-3 sm:grid-cols-3"
        >
          <div>
            <label className="label" htmlFor="keyword">Search</label>
            <input
                id="keyword"
                className="field"
                placeholder="Rock, comedy..."
                value={filters.keyword}
                onChange={(e) => setFilter("keyword", e.target.value)}
            />
          </div>

          <div>
            <label className="label" htmlFor="venue">Venue / city</label>
            <input
                id="venue"
                className="field"
                placeholder="Pune"
                value={filters.venue}
                onChange={(e) => setFilter("venue", e.target.value)}
            />
          </div>

          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="label" htmlFor="minPrice">Min price</label>
              <input
                  id="minPrice"
                  type="number"
                  min="0"
                  className="field"
                  value={filters.minPrice}
                  onChange={(e) => setFilter("minPrice", e.target.value)}
              />
            </div>

            <div>
              <label className="label" htmlFor="maxPrice">Max price</label>
              <input
                  id="maxPrice"
                  type="number"
                  min="0"
                  className="field"
                  value={filters.maxPrice}
                  onChange={(e) => setFilter("maxPrice", e.target.value)}
              />
            </div>
          </div>

          <div>
            <label className="label" htmlFor="from">From date</label>
            <input
                id="from"
                type="date"
                className="field"
                value={filters.from}
                onChange={(e) => setFilter("from", e.target.value)}
            />
          </div>

          <div>
            <label className="label" htmlFor="to">To date</label>
            <input
                id="to"
                type="date"
                className="field"
                value={filters.to}
                onChange={(e) => setFilter("to", e.target.value)}
            />
          </div>

          <div className="flex items-end gap-2">
            <button className="btn flex-1">Search</button>
            <button
                type="button"
                className="btn-outline"
                onClick={handleClear}
            >
              Clear
            </button>
          </div>
        </form>

        {/* EVENTS */}
        {error && (
            <p className="notice-bad" role="alert">{error}</p>
        )}

        {!result && !error && (
            <p className="text-muted">Loading events...</p>
        )}

        {result && result.content.length === 0 && (
            <p className="card text-muted">
              No upcoming events match your search.
            </p>
        )}

        <div className="grid gap-4 sm:grid-cols-2">
          {result?.content.map((event) => (
              <EventCard
                  key={event.id}
                  event={event}
                  onBooked={loadEvents}
              />
          ))}
        </div>

        {/* PAGINATION */}
        {result && result.totalPages > 1 && (
            <div className="flex items-center justify-center gap-3">
              <button
                  className="btn-outline"
                  disabled={page === 0}
                  onClick={() => setPage(page - 1)}
              >
                Previous
              </button>

              <span className="text-sm text-muted">
            Page {result.page + 1} of {result.totalPages}
          </span>

              <button
                  className="btn-outline"
                  disabled={page + 1 >= result.totalPages}
                  onClick={() => setPage(page + 1)}
              >
                Next
              </button>
            </div>
        )}

        {/* FEATURES SECTION - LAST */}
        <section className="space-y-6 pt-8">

          <div>
            <p className="text-sm font-bold uppercase tracking-widest text-orange-600">
              Platform Capabilities
            </p>

            <h2 className="text-3xl font-extrabold">
              Enterprise-Grade Features
            </h2>

            <p className="mt-2 text-muted">
              Technology and protection behind the EventEase booking system.
            </p>
          </div>

          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">

            <div className="card">
              <div className="mb-3 text-4xl">⚡</div>
              <h3 className="text-lg font-bold">
                Concurrency Management
              </h3>
              <p className="mt-3 text-sm text-muted">
                Designed to protect seat availability when multiple users
                attempt to book tickets.
              </p>
              <span className="mt-4 inline-block rounded-full bg-orange-100 px-3 py-1 text-xs font-bold text-orange-800">
              Seat Management
            </span>
            </div>

            <div className="card">
              <div className="mb-3 text-4xl">🔐</div>
              <h3 className="text-lg font-bold">
                JWT Authentication
              </h3>
              <p className="mt-3 text-sm text-muted">
                Token-based authentication protects user accounts and APIs.
              </p>
              <span className="mt-4 inline-block rounded-full bg-orange-100 px-3 py-1 text-xs font-bold text-orange-800">
              Spring Security
            </span>
            </div>

            <div className="card">
              <div className="mb-3 text-4xl">🛡️</div>
              <h3 className="text-lg font-bold">
                Role-Based Access
              </h3>
              <p className="mt-3 text-sm text-muted">
                Different permissions for regular users and administrators.
              </p>
              <span className="mt-4 inline-block rounded-full bg-orange-100 px-3 py-1 text-xs font-bold text-orange-800">
              RBAC
            </span>
            </div>

            <div className="card">
              <div className="mb-3 text-4xl">🔄</div>
              <h3 className="text-lg font-bold">
                Transaction Management
              </h3>
              <p className="mt-3 text-sm text-muted">
                Transactional booking operations help maintain database
                consistency.
              </p>
              <span className="mt-4 inline-block rounded-full bg-orange-100 px-3 py-1 text-xs font-bold text-orange-800">
              @Transactional
            </span>
            </div>

            <div className="card">
              <div className="mb-3 text-4xl">🎟️</div>
              <h3 className="text-lg font-bold">
                Duplicate Booking Protection
              </h3>
              <p className="mt-3 text-sm text-muted">
                Idempotency keys help prevent duplicate bookings when
                requests are retried.
              </p>
              <span className="mt-4 inline-block rounded-full bg-orange-100 px-3 py-1 text-xs font-bold text-orange-800">
              Idempotency
            </span>
            </div>

            <div className="card">
              <div className="mb-3 text-4xl">📊</div>
              <h3 className="text-lg font-bold">
                Event Administration
              </h3>
              <p className="mt-3 text-sm text-muted">
                Admin APIs support event creation, updating and deletion.
              </p>
              <span className="mt-4 inline-block rounded-full bg-orange-100 px-3 py-1 text-xs font-bold text-orange-800">
              Admin Control
            </span>
            </div>

          </div>
        </section>

      </div>
  );
}

function EventCard({ event, onBooked }) {
  const { user } = useAuth();

  const [quantity, setQuantity] = useState(1);
  const [idempotencyKey, setIdempotencyKey] = useState(
      () => crypto.randomUUID()
  );
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");

  const soldOut = event.availableSeats === 0;
  const maxQuantity = Math.min(10, event.availableSeats);

  function changeQuantity(value) {
    setQuantity(value);
    setIdempotencyKey(crypto.randomUUID());
  }

  async function handleBook() {
    setError("");
    setSuccess("");
    setBusy(true);

    try {
      const booking = await api("/api/bookings", {
        method: "POST",
        headers: {
          "Idempotency-Key": idempotencyKey,
        },
        body: {
          eventId: event.id,
          quantity: Number(quantity),
        },
      });

      setSuccess(
          "Booked! Reference " +
          booking.bookingReference +
          " · " +
          formatMoney(booking.totalAmount)
      );

      setIdempotencyKey(crypto.randomUUID());
      setQuantity(1);
      onBooked();

    } catch (err) {
      setError(err.message);

      if (err.status >= 400 && err.status < 500) {
        setIdempotencyKey(crypto.randomUUID());
      }

    } finally {
      setBusy(false);
    }
  }

  return (
      <article className="card flex flex-col gap-3">

        <div className="flex items-start justify-between gap-3">
          <h2 className="text-2xl font-bold">{event.title}</h2>

          <span className="shrink-0 rounded-full bg-ink px-3 py-1 text-sm font-bold text-paper">
          {formatMoney(event.price)}
        </span>
        </div>

        <p className="text-sm text-muted">
          {formatDateTime(event.startTime)} · {event.venue}
        </p>

        {event.description && (
            <p className="text-sm">{event.description}</p>
        )}

        <p className={"text-sm font-bold " + (soldOut ? "text-bad" : "text-good")}>
          {soldOut
              ? "Sold out"
              : event.availableSeats + " of " + event.totalSeats + " seats left"}
        </p>

        {success && (
            <p className="notice-good" role="status">{success}</p>
        )}

        {error && (
            <p className="notice-bad" role="alert">{error}</p>
        )}

        {!user && (
            <Link to="/login" className="btn-outline mt-auto">
              Log in to book
            </Link>
        )}

        {user && !soldOut && (
            <div className="mt-auto flex items-end gap-2">
              <div className="w-24">
                <label className="label" htmlFor={"qty-" + event.id}>
                  Tickets
                </label>

                <select
                    id={"qty-" + event.id}
                    className="field"
                    value={quantity}
                    onChange={(e) => changeQuantity(e.target.value)}
                >
                  {Array.from(
                      { length: maxQuantity },
                      (_, i) => i + 1
                  ).map((n) => (
                      <option key={n} value={n}>{n}</option>
                  ))}
                </select>
              </div>

              <button
                  className="btn flex-1"
                  disabled={busy}
                  onClick={handleBook}
              >
                {busy
                    ? "Booking..."
                    : "Book · " + formatMoney(event.price * quantity)}
              </button>
            </div>
        )}

      </article>
  );
}
