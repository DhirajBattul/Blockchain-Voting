import { useEffect, useState } from "react";
import { Link, useParams } from "react-router-dom";
import { getElectionResults } from "../api/electionApi";
import { ApiError } from "../api/client";
import type { TallyResponse } from "../types/api";

export function ResultsPage() {
  const { id } = useParams<{ id: string }>();
  const [tally, setTally] = useState<TallyResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!id) return;
    let cancelled = false;
    setLoading(true);
    setError(null);

    getElectionResults(id)
      .then((res) => {
        if (!cancelled) setTally(res);
      })
      .catch((err) => {
        if (!cancelled) {
          setError(err instanceof ApiError ? err.message : "Could not load results for this election.");
        }
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });

    return () => {
      cancelled = true;
    };
  }, [id]);

  if (loading) {
    return (
      <div className="page-main">
        <div className="empty-state">Computing results from the ledger…</div>
      </div>
    );
  }

  if (error || !tally) {
    return (
      <div className="page-main">
        <div className="alert alert-danger">{error ?? "Results are not available."}</div>
      </div>
    );
  }

  const maxCount = Math.max(1, ...tally.results.map((r) => r.blockchainVoteCount));

  return (
    <div className="page-main page-main-wide">
      <div className="detail-shell">
        <div className="detail-header">
          <div>
            <div className="eyebrow">Results</div>
            <h1>{tally.electionTitle}</h1>
          </div>
          <Link to={`/elections/${tally.electionId}`} className="btn-link">
            Back to election
          </Link>
        </div>

        <div className={`integrity-banner ${tally.chainValid ? "integrity-ok" : "integrity-bad"}`}>
          {tally.chainValid
            ? "Chain integrity verified — these results are cryptographically confirmed."
            : "Chain integrity check FAILED — these results are UNVERIFIED. Do not treat them as final."}
        </div>

        {!tally.countsMatch && (
          <div className="alert alert-danger">
            The blockchain vote count and the database counter disagree for at least one candidate. This is
            flagged for investigation.
          </div>
        )}

        {tally.winner && (
          <div className="winner-card">
            <div className="stub-row-label">Winner{tally.isTie ? " (tie)" : ""}</div>
            <div className="winner-name">{tally.winner.name}</div>
            {tally.winner.party && <div className="candidate-party">{tally.winner.party}</div>}
          </div>
        )}

        <div className="results-list">
          {tally.results.map((r) => (
            <div className="result-row" key={r.candidateId}>
              <div className="result-row-header">
                <span className="result-rank">#{r.rank}</span>
                <span className="result-name">{r.name}</span>
                <span className="result-count">
                  {r.blockchainVoteCount} vote{r.blockchainVoteCount === 1 ? "" : "s"} ·{" "}
                  {r.votePercentage.toFixed(1)}%
                </span>
              </div>
              <div className="result-bar-track">
                <div className="result-bar-fill" style={{ width: `${(r.blockchainVoteCount / maxCount) * 100}%` }} />
              </div>
              {!r.countVerified && (
                <div className="result-mismatch">
                  ⚠ On-chain count ({r.blockchainVoteCount}) does not match the DB counter ({r.dbVoteCount})
                </div>
              )}
            </div>
          ))}
        </div>

        <div className="results-footer">
          Computed {new Date(tally.tallyComputedAt).toLocaleString()} · {tally.totalVotesOnChain} total votes on
          chain
        </div>
      </div>
    </div>
  );
}