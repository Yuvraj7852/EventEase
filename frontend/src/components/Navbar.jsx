import { useEffect, useState } from "react";
import { Link, NavLink, useLocation, useNavigate } from "react-router-dom";
import { api } from "../api.js";
import { useAuth } from "../AuthContext.jsx";

function navClass({ isActive }) {
  return (
    "rounded-xl px-3 py-2 text-sm font-semibold transition " +
    (isActive ? "bg-ink text-white" : "text-ink hover:bg-paper")
  );
}

export default function Navbar() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [pendingBadge, setPendingBadge] = useState(0);
  const [mobileOpen, setMobileOpen] = useState(false);

  useEffect(() => {
    setMobileOpen(false);
  }, [location.pathname]);

  useEffect(() => {
    if (user?.role !== "ADMIN") {
      setPendingBadge(0);
      return;
    }
    let cancelled = false;
    api("/api/admin/bookings/pending-count")
      .then((data) => {
        if (!cancelled) {
          setPendingBadge(data?.needsActionCount ?? data?.pendingCount ?? 0);
        }
      })
      .catch(() => {});
    return () => {
      cancelled = true;
    };
  }, [user, location.pathname]);

  function handleLogout() {
    logout();
    navigate("/");
  }

  const isAdmin = user?.role === "ADMIN";
  const canScan = user?.role === "ADMIN" || user?.role === "STAFF";

  const navLinks = (
    <>
      <NavLink to="/" end className={navClass}>Events</NavLink>
      {user && <NavLink to="/bookings" className={navClass}>My Bookings</NavLink>}
      {user && <NavLink to="/payments" className={navClass}>Payments</NavLink>}
      {isAdmin && (
        <>
          <NavLink to="/admin" end className={navClass}>Dashboard</NavLink>
          <NavLink to="/admin/payments" className={navClass}>
            Manage Payments
            {pendingBadge > 0 && (
              <span className="ml-1.5 inline-flex items-center justify-center rounded-full bg-brand px-1.5 py-0.5 text-[11px] font-bold text-on-brand">
                {pendingBadge}
              </span>
            )}
          </NavLink>
        </>
      )}
      {canScan && <NavLink to="/admin/scan" className={navClass}>Gate Scan</NavLink>}
    </>
  );

  return (
    <header className="sticky top-0 z-40 border-b border-line bg-card/95 backdrop-blur print:hidden">
      <div className="mx-auto flex max-w-6xl items-center justify-between gap-4 px-4 py-3">
        <Link to="/" className="flex items-center gap-2.5">
          <span className="flex h-9 w-9 items-center justify-center rounded-xl bg-brand font-display text-lg font-extrabold text-white">
            E
          </span>
          <span className="font-display text-xl font-extrabold tracking-tight text-ink">
            EventEase
          </span>
        </Link>

        {/* Desktop nav */}
        <nav className="hidden items-center gap-1 md:flex">
          {navLinks}
        </nav>

        <div className="hidden items-center gap-2 md:flex">
          {!user ? (
            <>
              <NavLink to="/login" className={navClass}>Log in</NavLink>
              <Link to="/register" className="btn min-h-9 px-4 py-1.5">Sign up</Link>
            </>
          ) : (
            <div className="flex items-center gap-2">
              <div className="flex items-center gap-2 rounded-xl border border-line bg-paper px-3 py-1.5 text-xs">
                <span className="font-bold text-ink">{user.name}</span>
                {user.role !== "USER" && (
                  <span className="rounded-md bg-ink px-1.5 py-0.5 text-[10px] font-bold text-white">
                    {user.role}
                  </span>
                )}
              </div>
              <button onClick={handleLogout} className="btn-outline min-h-9 px-3 py-1.5 text-xs">
                Log out
              </button>
            </div>
          )}
        </div>

        {/* Mobile menu button */}
        <button
          type="button"
          aria-label="Toggle menu"
          onClick={() => setMobileOpen((v) => !v)}
          className="inline-flex h-10 w-10 items-center justify-center rounded-xl border border-line text-ink md:hidden"
        >
          {mobileOpen ? "✕" : "☰"}
        </button>
      </div>

      {/* Mobile drawer */}
      {mobileOpen && (
        <div className="space-y-2 border-t border-line bg-card px-4 py-3 md:hidden">
          <nav className="flex flex-col gap-1">{navLinks}</nav>
          <div className="flex flex-wrap items-center gap-2 border-t border-line pt-3">
            {!user ? (
              <>
                <Link to="/login" className="btn-outline flex-1">Log in</Link>
                <Link to="/register" className="btn flex-1">Sign up</Link>
              </>
            ) : (
              <>
                <span className="text-sm font-bold text-ink">{user.name} ({user.role})</span>
                <button onClick={handleLogout} className="btn-outline ml-auto">Log out</button>
              </>
            )}
          </div>
        </div>
      )}
    </header>
  );
}
