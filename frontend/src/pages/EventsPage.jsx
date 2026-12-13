import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { api, formatDateTime, formatMoney } from "../api.js";

const PAGE_SIZE = 6;
const CATEGORIES = ["ALL", "MUSIC", "TECH", "COMEDY", "WORKSHOP", "SPORTS", "ARTS", "GENERAL"];

const EMPTY_FILTERS = {
  keyword: "",
  venue: "",
  category: "ALL",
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
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [showAdvanced, setShowAdvanced] = useState(false);

  async function loadEvents() {
    setError("");
    setLoading(true);

    const params = new URLSearchParams({
      page: String(page),
      size: String(PAGE_SIZE),
    });

    if (applied.keyword) params.set("keyword", applied.keyword);
    if (applied.venue) params.set("venue", applied.venue);
    if (applied.category && applied.category !== "ALL") params.set("category", applied.category);
    if (applied.minPrice) params.set("minPrice", applied.minPrice);
    if (applied.maxPrice) params.set("maxPrice", applied.maxPrice);
    if (applied.from) params.set("from", applied.from + "T00:00:00");
    if (applied.to) params.set("to", applied.to + "T23:59:59");

    try {
      setResult(await api("/api/events?" + params.toString()));
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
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

  function handleCategoryClick(cat) {
    const next = { ...filters, category: cat };
    setFilters(next);
    setApplied(next);
    setPage(0);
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
    <div className="space-y-8">
      {/* HERO BANNER */}
      <section className="relative overflow-hidden rounded-3xl border border-line bg-ink px-6 py-10 text-white sm:px-10 sm:py-12">
        <div className="max-w-2xl space-y-4">
          <span className="inline-flex items-center gap-2 rounded-full bg-white/10 px-3 py-1 text-xs font-bold tracking-wider text-orange-200 uppercase">
            Live Events · Verified QR Tickets
          </span>
          <h1 className="text-4xl font-extrabold tracking-tight sm:text-5xl">
            Discover experiences worth showing up for.
          </h1>
          <p className="text-base text-zinc-300 sm:text-lg">
            Browse upcoming concerts, workshops, comedy nights, and conferences. Book seats in seconds with instant UPI or Cash on Booking and individual QR entry passes.
          </p>
        </div>
      </section>

      {/* SEARCH & CATEGORY FILTERS */}
      <section className="card space-y-4">
        <div className="flex flex-wrap items-center gap-2">
          {CATEGORIES.map((cat) => (
            <button
              key={cat}
              type="button"
              onClick={() => handleCategoryClick(cat)}
              className={
                "cursor-pointer rounded-full px-3.5 py-1.5 text-xs font-bold transition " +
                (applied.category === cat
                  ? "bg-ink text-white"
                  : "border border-line bg-paper text-ink hover:border-ink")
              }
            >
              {cat === "ALL" ? "All categories" : cat.charAt(0) + cat.slice(1).toLowerCase()}
            </button>
          ))}
        </div>

        <form onSubmit={handleSearch} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-4">
            <div className="sm:col-span-2">
              <label className="label" htmlFor="keyword">Search events</label>
              <input
                id="keyword"
                className="field"
                placeholder="Search by title, artist, or topic..."
                value={filters.keyword}
                onChange={(e) => setFilter("keyword", e.target.value)}
              />
            </div>
            <div>
              <label className="label" htmlFor="venue">City or venue</label>
              <input
                id="venue"
                className="field"
                placeholder="Pune, Mumbai, Bangalore..."
                value={filters.venue}
                onChange={(e) => setFilter("venue", e.target.value)}
              />
            </div>
            <div className="flex items-end gap-2">
              <button className="btn flex-1">Search</button>
              <button
                type="button"
                className="btn-outline"
                onClick={() => setShowAdvanced((v) => !v)}
              >
                {showAdvanced ? "Less" : "Filters"}
              </button>
            </div>
          </div>

          {showAdvanced && (
            <div className="grid gap-3 border-t border-line pt-3 sm:grid-cols-5">
              <div>
                <label className="label" htmlFor="minPrice">Min price (₹)</label>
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
                <label className="label" htmlFor="maxPrice">Max price (₹)</label>
                <input
                  id="maxPrice"
                  type="number"
                  min="0"
                  className="field"
                  value={filters.maxPrice}
                  onChange={(e) => setFilter("maxPrice", e.target.value)}
                />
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
              <div className="flex items-end">
                <button type="button" className="btn-outline w-full" onClick={handleClear}>
                  Reset all
                </button>
              </div>
            </div>
          )}
        </form>
      </section>

      {/* RESULTS */}
      {error && <p className="notice-bad" role="alert">{error}</p>}

      {loading && !result && (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {[1, 2, 3].map((i) => (
            <div key={i} className="card h-64 animate-pulse bg-zinc-100" />
          ))}
        </div>
      )}

      {result && result.content.length === 0 && (
        <div className="card py-12 text-center space-y-3">
          <p className="text-lg font-bold">No upcoming events match your search</p>
          <p className="text-sm text-muted">Try adjusting your category, city, or price range filters.</p>
          <button type="button" onClick={handleClear} className="btn-outline">
            Clear filters
          </button>
        </div>
      )}

      <div className="grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
        {result?.content.map((event) => {
          const soldOut = event.availableSeats === 0;
          const lowSeats = !soldOut && event.availableSeats <= Math.max(5, Math.ceil(event.totalSeats * 0.15));
          return (
            <article key={event.id} className="card flex flex-col justify-between gap-4 transition hover:border-ink/40 hover:shadow-md">
              <div className="space-y-3">
                <div className="flex items-center justify-between gap-2">
                  <span className="rounded-full bg-paper px-2.5 py-1 text-[11px] font-bold tracking-wide text-muted uppercase">
                    {event.category || "GENERAL"}
                  </span>
                  <span className="rounded-full bg-ink px-3 py-1 text-xs font-bold text-white tabular-nums">
                    {Number(event.price) === 0 ? "Free" : formatMoney(event.price)}
                  </span>
                </div>

                <div>
                  <h2 className="text-xl font-bold leading-snug text-ink">
                    <Link to={"/events/" + event.id} className="hover:text-brand">
                      {event.title}
                    </Link>
                  </h2>
                  <p className="mt-1 text-xs font-medium text-muted">
                    {formatDateTime(event.startTime)}
                  </p>
                  <p className="text-xs font-semibold text-ink/80">{event.venue}</p>
                </div>

                {event.description && (
                  <p className="line-clamp-2 text-sm text-muted">{event.description}</p>
                )}
              </div>

              <div className="space-y-3 border-t border-line pt-3">
                <div className="flex items-center justify-between text-xs font-bold">
                  <span className={soldOut ? "text-bad" : lowSeats ? "text-warn" : "text-good"}>
                    {soldOut
                      ? "Sold out"
                      : lowSeats
                        ? `Only ${event.availableSeats} seats left`
                        : `${event.availableSeats} of ${event.totalSeats} seats left`}
                  </span>
                  <span className="text-muted tabular-nums">
                    {Math.round(((event.totalSeats - event.availableSeats) / Math.max(1, event.totalSeats)) * 100)}% booked
                  </span>
                </div>

                <div className="flex gap-2">
                  <Link to={"/events/" + event.id} className="btn-outline flex-1">
                    Details
                  </Link>
                  {!soldOut ? (
                    <Link to={"/checkout/" + event.id} className="btn flex-1">
                      Book now
                    </Link>
                  ) : (
                    <button disabled className="btn flex-1">Sold out</button>
                  )}
                </div>
              </div>
            </article>
          );
        })}
      </div>

      {/* PAGINATION */}
      {result && result.totalPages > 1 && (
        <div className="flex items-center justify-center gap-3 pt-2">
          <button
            className="btn-outline"
            disabled={page === 0}
            onClick={() => setPage(page - 1)}
          >
            Previous
          </button>
          <span className="text-sm font-semibold text-muted tabular-nums">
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

      {/* TRUST & HOW IT WORKS STRIP */}
      <section className="grid gap-4 border-t border-line pt-6 sm:grid-cols-3">
        <div className="card space-y-1.5">
          <p className="text-xs font-bold tracking-wider text-brand uppercase">1. Instant Seat Lock</p>
          <h3 className="text-base font-bold">Zero overselling</h3>
          <p className="text-sm text-muted">Seats are reserved atomically while you complete your UPI or cash booking.</p>
        </div>
        <div className="card space-y-1.5">
          <p className="text-xs font-bold tracking-wider text-brand uppercase">2. Verified Payments</p>
          <h3 className="text-base font-bold">UPI &amp; Cash on Booking</h3>
          <p className="text-sm text-muted">Pay via any UPI app with reference tracking or reserve for cash payment at the venue.</p>
        </div>
        <div className="card space-y-1.5">
          <p className="text-xs font-bold tracking-wider text-brand uppercase">3. Individual QR Passes</p>
          <p className="text-base font-bold font-display">1 QR per attendee</p>
          <p className="text-sm text-muted">Group bookings issue separate QR tickets so guests can check in independently.</p>
        </div>
      </section>
    </div>
  );
}
