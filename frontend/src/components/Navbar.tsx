import { Link, useNavigate } from "react-router-dom";
import { useAuth } from "../context/AuthContext";

export function Navbar() {
  const { user, isAuthenticated, logout } = useAuth();
  const navigate = useNavigate();

  function handleLogout() {
    logout();
    navigate("/login");
  }

  return (
    <header className="site-header">
      <Link to="/elections" className="mark-link">
        <span className="mark">BlockVote</span>
        <span className="tagline">tamper-evident e-voting</span>
      </Link>

      <nav className="site-nav">
        <Link to="/elections">Elections</Link>
        <Link to="/audit">Audit</Link>
        {isAuthenticated && user?.role === "ADMIN" && <Link to="/admin/elections/new">New election</Link>}
      </nav>

      <div className="site-header-user">
        {isAuthenticated && user ? (
          <>
            <span className="site-header-name">{user.fullName.split(" ")[0]}</span>
            <button type="button" className="btn-link" onClick={handleLogout}>
              Sign out
            </button>
          </>
        ) : (
          <Link to="/login" className="btn-link">
            Sign in
          </Link>
        )}
      </div>
    </header>
  );
}