import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { getAllElections } from "../api/electionApi";
import { ApiError } from "../api/client";
import { StatusBadge } from "../components/StatusBadge";
import type { Election } from "../types/api";

const PAGE_SIZE = 10;

export function ElectionsPage() {
  const [elections, setElections] = useState<Election[]>([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setError(null);

    getAllElections(page, PAGE_SIZE)
      .then((res) => {
        if (cancelled) return;
        setElections(res.content);
        setTotalPages(res.totalPages);
      })
      .catch((err) => {
        if (cancelled) return;
        setError(err instanceof ApiError ? err.message : "Could not load elections.");
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });

    return () => {
      cancelled = true;
    };
  }, [page]);

  return (
    <div className="page-main page-main-wide">
      <div className="list-shell">
        <div className="list-header">
          <div className="eyebrow">Elections</div>
          <h1>All elections</h1>
          <p className="sub">Browse every election on the ledger, past and present.</p>
        </div>

        {error && <div className="alert alert-danger">{error}</div>}

        {loading ? (
          <div className="empty-state">Loading elections…</div>
        ) : elections.length === 0 ? (
          <div className="empty-state">No elections have been created yet.</div>
        ) : (
          <div className="election-list">
            {elections.map((election) => (
              <Link to={`/elections/${election.electionId}`} key={election.electionId} className="election-row">
                <div className="election-row-main">
                  <div className="election-row-title">{election.title}</div>
                  <div className="election-row-meta">
                    {election.candidates.length} candidate{election.candidates.length === 1 ? "" : "s"} ·{" "}
                    {election.totalVotes} vote{election.totalVotes === 1 ? "" : "s"} cast
                  </div>
                </div>
                <StatusBadge status={election.status} />
              </Link>
            ))}
          </div>
        )}

        {totalPages > 1 && (
          <div className="pagination">
            <button
              type="button"
              className="btn-link"
              disabled={page === 0}
              onClick={() => setPage((p) => Math.max(0, p - 1))}
            >
              ← Previous
            </button>
            <span className="pagination-status">
              Page {page + 1} of {totalPages}
            </span>
            <button
              type="button"
              className="btn-link"
              disabled={page >= totalPages - 1}
              onClick={() => setPage((p) => p + 1)}
            >
              Next →
            </button>
          </div>
        )}
      </div>
    </div>
  );
}