import { useState, type FormEvent } from "react";
import { Link, useNavigate } from "react-router-dom";
import { useAuth } from "../context/AuthContext";
import { ApiError } from "../api/client";
import { FormField } from "../components/FormField";
import { PrivateKeyReveal } from "../components/PrivateKeyReveal";
import type { RegisterResponse } from "../types/api";

export function RegisterPage() {
  const { register } = useAuth();
  const navigate = useNavigate();

  const [fullName, setFullName] = useState("");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [result, setResult] = useState<RegisterResponse | null>(null);

  async function handleSubmit(e: FormEvent) {
    e.preventDefault();
    setError(null);
    setSubmitting(true);
    try {
      const res = await register({ fullName, email, password });
      setResult(res);
    } catch (err) {
      // 409 DuplicateVoterException / 400 field validation — see
      // frontend-signing-integration-spec.md Section 6, "Registration /
      // login specific" table.
      setError(err instanceof ApiError ? err.message : "Registration failed. Please try again.");
    } finally {
      setSubmitting(false);
    }
  }

  if (result) {
    return (
      <div className="page-main">
        <PrivateKeyReveal registration={result} onAcknowledged={() => navigate("/login")} />
      </div>
    );
  }

  return (
    <div className="page-main">
      <div className="card">
        <div className="eyebrow">Voter Registration</div>
        <h1>Create your account</h1>
        <p className="sub">You'll receive a signing key on the next screen — save it, it's shown once.</p>

        {error && <div className="alert alert-danger">{error}</div>}

        <form onSubmit={handleSubmit}>
          <FormField
            id="fullName"
            label="Full name"
            value={fullName}
            onChange={setFullName}
            autoComplete="name"
          />
          <FormField
            id="email"
            label="Email"
            type="email"
            value={email}
            onChange={setEmail}
            autoComplete="email"
          />
          <FormField
            id="password"
            label="Password"
            type="password"
            value={password}
            onChange={setPassword}
            hint="At least 8 characters."
            autoComplete="new-password"
          />
          <button type="submit" className="btn btn-primary" disabled={submitting}>
            {submitting ? "Registering…" : "Register"}
          </button>
        </form>

        <div className="form-footer">
          Already registered? <Link to="/login">Sign in</Link>
        </div>
      </div>
    </div>
  );
}
