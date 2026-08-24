import { Navigate } from "react-router-dom";
import { useAuth } from "../context/AuthContext";

/**
 * Placeholder landing page after login — proves the auth flow works
 * end-to-end. Election listing, voting, and results screens are out of
 * scope for this pass (frontend-signing-integration-spec.md covers
 * Sections 1–2 only: registration and login).
 */
export function DashboardPage() {
  const { user, isAuthenticated, logout } = useAuth();

  if (!isAuthenticated || !user) {
    return <Navigate to="/login" replace />;
  }

  return (
    <div className="page-main">
      <div className="card" style={{ maxWidth: 480 }}>
        <div className="eyebrow">Signed In</div>
        <h1>Welcome, {user.fullName.split(" ")[0]}.</h1>
        <p className="sub" style={{ marginBottom: 8 }}>
          {user.email} · role {user.role}
        </p>
        <div className="stub-row" style={{ marginBottom: 24 }}>
          <div className="stub-row-label">Voter ID</div>
          <div className="stub-row-value">{user.voterId}</div>
        </div>
        <button type="button" className="btn btn-primary" onClick={logout}>
          Sign out
        </button>
      </div>
    </div>
  );
}
