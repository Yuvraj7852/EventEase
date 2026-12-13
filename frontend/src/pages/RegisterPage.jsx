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
    <div className="mx-auto mt-8 max-w-md">
      <form onSubmit={handleSubmit} className="card space-y-4 p-6">
        <div>
          <h1 className="text-3xl font-extrabold">Create account</h1>
          <p className="mt-1 text-sm text-muted">Join EventEase to reserve seats and get instant QR passes.</p>
        </div>
        {error && <p className="notice-bad" role="alert">{error}</p>}
        <div>
          <label className="label" htmlFor="name">Full Name</label>
          <input id="name" required maxLength={100} className="field" placeholder="Asha Patil" value={name} onChange={(e) => setName(e.target.value)} />
        </div>
        <div>
          <label className="label" htmlFor="email">Email</label>
          <input id="email" type="email" required className="field" placeholder="asha@example.com" value={email} onChange={(e) => setEmail(e.target.value)} />
        </div>
        <div>
          <label className="label" htmlFor="password">Password (at least 8 characters)</label>
          <input id="password" type="password" required minLength={8} className="field" placeholder="••••••••" value={password} onChange={(e) => setPassword(e.target.value)} />
        </div>
        <button className="btn w-full" disabled={busy}>{busy ? "Creating account..." : "Sign up"}</button>
        <p className="text-center text-sm text-muted">
          Already have an account?{" "}
          <Link to="/login" className="font-bold text-brand hover:underline">Log in</Link>
        </p>
      </form>
    </div>
  );
}
