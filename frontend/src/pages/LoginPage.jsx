import { useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { useAuth } from "../AuthContext.jsx";

export default function LoginPage() {
  const { login } = useAuth();
  const navigate = useNavigate();
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  async function handleSubmit(event) {
    event.preventDefault();
    setError("");
    setBusy(true);
    try {
      const user = await login(email, password);
      navigate(user.role === "ADMIN" ? "/admin" : "/");
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <form onSubmit={handleSubmit} className="card mx-auto mt-6 max-w-md space-y-4">
      <h1 className="text-3xl font-extrabold">Log in</h1>
      {error && <p className="notice-bad" role="alert">{error}</p>}
      <div>
        <label className="label" htmlFor="email">Email</label>
        <input id="email" type="email" required className="field" value={email} onChange={(e) => setEmail(e.target.value)} />
      </div>
      <div>
        <label className="label" htmlFor="password">Password</label>
        <input id="password" type="password" required className="field" value={password} onChange={(e) => setPassword(e.target.value)} />
      </div>
      <button className="btn w-full" disabled={busy}>{busy ? "Logging in…" : "Log in"}</button>
      <p className="text-sm text-muted">
        New here? <Link to="/register" className="font-bold text-brand">Create an account</Link>
      </p>
    </form>
  );
}
