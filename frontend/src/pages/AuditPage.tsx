import { useEffect, useState } from "react";
import { verifyChain } from "../api/auditApi";
import { ApiError } from "../api/client";
import type { AuditResponse } from "../types/api";

export function AuditPage() {
  const [audit, setAudit] = useState<AuditResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setError(null);

    verifyChain()
      .then((res) => {
        if (!cancelled) setAudit(res);
      })
      .catch((err) => {
        if (!cancelled) {
          setError(err instanceof ApiError ? err.message : "Could not verify the chain.");
        }
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });

    return () => {
      cancelled = true;
    };
  }, []);

  return (
    <div className="page-main page-main-wide">
      <div className="detail-shell">
        <div className="detail-header">
          <div>
            <div className="eyebrow">Public Ledger Audit</div>
            <h1>Chain verification</h1>
            <p className="sub">Every block is re-hashed and its validator signature re-checked, live, right now.</p>
          </div>
        </div>

        {loading && <div className="empty-state">Verifying every block…</div>}
        {error && <div className="alert alert-danger">{error}</div>}

        {audit && (
          <>
            <div className={`integrity-banner ${audit.chainValid ? "integrity-ok" : "integrity-bad"}`}>
              {audit.chainValid
                ? "Chain integrity verified — hash, signature, and linkage checks all passed."
                : "Chain integrity check FAILED — see the block below where verification broke."}
            </div>

            <div className="audit-stats">
              <div>
                <div className="stub-row-label">Total blocks</div>
                <div className="audit-stat-value">{audit.totalBlocks}</div>
              </div>
              <div>
                <div className="stub-row-label">Total votes</div>
                <div className="audit-stat-value">{audit.totalVotes}</div>
              </div>
              <div>
                <div className="stub-row-label">Verified at</div>
                <div className="audit-stat-value">{new Date(audit.verifiedAt).toLocaleTimeString()}</div>
              </div>
            </div>

            <h2 className="section-title">Block explorer</h2>
            <div className="block-list">
              {audit.blocks.map((b) => (
                <div className={`block-row ${b.hashValid ? "" : "block-row-invalid"}`} key={b.blockId}>
                  <div className="block-row-index">#{b.blockIndex}</div>
                  <div className="block-row-body">
                    <div className="stub-row-value block-hash">{b.currentHash}</div>
                    <div className="block-row-meta">
                      {new Date(b.createdAt).toLocaleString()} ·{" "}
                      {b.voteData === "GENESIS" ? "Genesis block" : b.voteData}
                    </div>
                  </div>
                  <div className="block-row-status">{b.hashValid ? "✓ valid" : "✗ invalid"}</div>
                </div>
              ))}
            </div>
          </>
        )}
      </div>
    </div>
  );
}