import { useState } from "react";
import { Link, useLocation, useNavigate } from "react-router-dom";
import { useAuth } from "../AuthContext.jsx";

export default function LoginPage() {
  const { login, sessionExpired, setSessionExpired } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  const from = location.state?.from;
  const redirectPath = from ? from.pathname + (from.search || "") + (from.hash || "") : null;

  async function handleSubmit(event) {
    event.preventDefault();
    setError("");
    setSessionExpired(false);
    setBusy(true);
    try {
      const user = await login(email, password);
      const defaultPath = user.role === "ADMIN" ? "/admin" : user.role === "STAFF" ? "/admin/scan" : "/";
      navigate(redirectPath || defaultPath, { replace: true });
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="mx-auto mt-8 max-w-md space-y-4">
      <form onSubmit={handleSubmit} className="card space-y-4 p-6">
        <div>
          <h1 className="text-3xl font-extrabold">Welcome back</h1>
          <p className="mt-1 text-sm text-muted">Log in to book events, manage tickets, and view payments.</p>
        </div>
        {sessionExpired && (
          <p className="notice-warn" role="status">Your session expired. Please log in again to continue.</p>
        )}
        {error && <p className="notice-bad" role="alert">{error}</p>}
        <div>
          <label className="label" htmlFor="email">Email</label>
          <input
            id="email"
            type="email"
            required
            autoComplete="email"
            className="field"
            placeholder="you@example.com"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
          />
        </div>
        <div>
          <label className="label" htmlFor="password">Password</label>
          <input
            id="password"
            type="password"
            required
            autoComplete="current-password"
            className="field"
            placeholder="••••••••"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
          />
        </div>
        <button className="btn w-full" disabled={busy}>{busy ? "Logging in..." : "Log in"}</button>
        <p className="text-center text-sm text-muted">
          New to EventEase?{" "}
          <Link to="/register" className="font-bold text-brand hover:underline">Create an account</Link>
        </p>
      </form>
    </div>
  );
}
