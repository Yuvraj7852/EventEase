import { useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { useAuth } from "../AuthContext.jsx";

export default function RegisterPage() {
  const { register } = useAuth();
  const navigate = useNavigate();
  const [name, setName] = useState("");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  async function handleSubmit(event) {
    event.preventDefault();
    setError("");
    setBusy(true);
    try {
      await register(name, email, password);
      navigate("/");
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <form onSubmit={handleSubmit} className="card mx-auto mt-6 max-w-md space-y-4">
      <h1 className="text-3xl font-extrabold">Create account</h1>
      {error && <p className="notice-bad" role="alert">{error}</p>}
      <div>
        <label className="label" htmlFor="name">Name</label>
        <input id="name" required maxLength={100} className="field" value={name} onChange={(e) => setName(e.target.value)} />
      </div>
      <div>
        <label className="label" htmlFor="email">Email</label>
        <input id="email" type="email" required className="field" value={email} onChange={(e) => setEmail(e.target.value)} />
      </div>
      <div>
        <label className="label" htmlFor="password">Password (at least 8 characters)</label>
        <input id="password" type="password" required minLength={8} className="field" value={password} onChange={(e) => setPassword(e.target.value)} />
      </div>
      <button className="btn w-full" disabled={busy}>{busy ? "Creating…" : "Sign up"}</button>
      <p className="text-sm text-muted">
        Already have an account? <Link to="/login" className="font-bold text-brand">Log in</Link>
      </p>
    </form>
  );
}
