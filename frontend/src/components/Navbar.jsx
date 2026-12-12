import { Link, NavLink, useNavigate } from "react-router-dom";
import { useAuth } from "../AuthContext.jsx";

function navClass({ isActive }) {
  return "rounded-full px-3 py-2 text-sm font-bold " + (isActive ? "bg-ink text-paper" : "text-ink hover:bg-line");
}

export default function Navbar() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();

  function handleLogout() {
    logout();
    navigate("/");
  }

  return (
    <header className="border-b border-line bg-card">
      <div className="mx-auto flex max-w-5xl flex-wrap items-center justify-between gap-2 px-4 py-3">
        <Link to="/" className="font-display text-2xl font-extrabold text-brand">
          Stagepass
        </Link>
        <nav className="flex flex-wrap items-center gap-1">
          <NavLink to="/" end className={navClass}>Events</NavLink>
          {user && <NavLink to="/bookings" className={navClass}>My bookings</NavLink>}
          {user?.role === "ADMIN" && <NavLink to="/admin" className={navClass}>Admin</NavLink>}
          {!user && <NavLink to="/login" className={navClass}>Log in</NavLink>}
          {!user && <NavLink to="/register" className={navClass}>Sign up</NavLink>}
          {user && (
            <button onClick={handleLogout} className="cursor-pointer rounded-full px-3 py-2 text-sm font-bold text-muted hover:bg-line">
              Log out ({user.name})
            </button>
          )}
        </nav>
      </div>
    </header>
  );
}
