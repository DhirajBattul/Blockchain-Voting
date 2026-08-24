import { useCallback, useEffect, useState, type FormEvent } from "react";
import { Link, useParams } from "react-router-dom";
import { useAuth } from "../context/AuthContext";
import { ApiError } from "../api/client";
import { activateElection, closeElection, getElection } from "../api/electionApi";
import { castVote, getVoteStatus } from "../api/voteApi";
import { buildVotePayload, signVotePayload, SigningError } from "../utils/signing";
import { StatusBadge } from "../components/StatusBadge";
import type { Election, VoteResponse, VoteStatusResponse } from "../types/api";

export function ElectionDetailPage() {
  const { id } = useParams<{ id: string }>();
  const { user, isAuthenticated } = useAuth();

  const [election, setElection] = useState<Election | null>(null);
  const [voteStatus, setVoteStatus] = useState<VoteStatusResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);

  const [selectedCandidateId, setSelectedCandidateId] = useState<string | null>(null);
  const [privateKey, setPrivateKey] = useState("");
  const [signing, setSigning] = useState(false);
  const [voteError, setVoteError] = useState<string | null>(null);
  const [receipt, setReceipt] = useState<VoteResponse | null>(null);

  const [lifecycleBusy, setLifecycleBusy] = useState(false);
  const [lifecycleError, setLifecycleError] = useState<string | null>(null);

  const load = useCallback(() => {
    if (!id) return;
    setLoading(true);
    setLoadError(null);

    const requests: Promise<unknown>[] = [getElection(id)];
    if (isAuthenticated) {
      requests.push(getVoteStatus(id));
    }

    Promise.all(requests)
      .then(([electionRes, statusRes]) => {
        setElection(electionRes as Election);
        if (statusRes) setVoteStatus(statusRes as VoteStatusResponse);
      })
      .catch((err) => {
        setLoadError(err instanceof ApiError ? err.message : "Could not load this election.");
      })
      .finally(() => setLoading(false));
  }, [id, isAuthenticated]);

  useEffect(() => {
    load();
  }, [load]);

  async function handleVote(e: FormEvent) {
    e.preventDefault();
    if (!election || !user || !selectedCandidateId) return;

    setVoteError(null);
    setSigning(true);
    try {
      const payload = buildVotePayload(user.voterId, election.electionId, selectedCandidateId);
      const digitalSignature = await signVotePayload(payload, privateKey);
      const res = await castVote({
        electionId: election.electionId,
        candidateId: selectedCandidateId,
        digitalSignature,
      });
      setReceipt(res);
      setPrivateKey(""); // never keep the key around longer than the signing step needs
    } catch (err) {
      if (err instanceof SigningError || err instanceof ApiError) {
        setVoteError(err.message);
      } else {
        setVoteError("Something went wrong while casting your vote.");
      }
    } finally {
      setSigning(false);
    }
  }

  async function handleActivate() {
    if (!election) return;
    setLifecycleError(null);
    setLifecycleBusy(true);
    try {
      setElection(await activateElection(election.electionId));
    } catch (err) {
      setLifecycleError(err instanceof ApiError ? err.message : "Could not activate this election.");
    } finally {
      setLifecycleBusy(false);
    }
  }

  async function handleClose() {
    if (!election) return;
    setLifecycleError(null);
    setLifecycleBusy(true);
    try {
      setElection(await closeElection(election.electionId));
    } catch (err) {
      setLifecycleError(err instanceof ApiError ? err.message : "Could not close this election.");
    } finally {
      setLifecycleBusy(false);
    }
  }

  if (loading) {
    return (
      <div className="page-main">
        <div className="empty-state">Loading election…</div>
      </div>
    );
  }

  if (loadError || !election) {
    return (
      <div className="page-main">
        <div className="alert alert-danger">{loadError ?? "Election not found."}</div>
      </div>
    );
  }

  const alreadyVoted = voteStatus?.hasVoted ?? false;
  const votingOpen = election.status === "ACTIVE";
  const isAdmin = user?.role === "ADMIN";

  return (
    <div className="page-main page-main-wide">
      <div className="detail-shell">
        <div className="detail-header">
          <div>
            <div className="eyebrow">Election</div>
            <h1>{election.title}</h1>
            {election.description && <p className="sub">{election.description}</p>}
          </div>
          <StatusBadge status={election.status} />
        </div>

        <div className="detail-meta-row">
          <div>
            <div className="stub-row-label">Opens</div>
            <div>{new Date(election.startTime).toLocaleString()}</div>
          </div>
          <div>
            <div className="stub-row-label">Closes</div>
            <div>{new Date(election.endTime).toLocaleString()}</div>
          </div>
          <div>
            <div className="stub-row-label">Votes cast</div>
            <div>{election.totalVotes}</div>
          </div>
        </div>

        {(election.status === "CLOSED" || election.status === "TALLIED") && (
          <Link to={`/elections/${election.electionId}/results`} className="btn btn-primary results-link">
            View results
          </Link>
        )}

        {isAdmin && (
          <div className="admin-controls">
            {lifecycleError && <div className="alert alert-danger">{lifecycleError}</div>}
            {election.status === "DRAFT" && (
              <button type="button" className="btn btn-seal" disabled={lifecycleBusy} onClick={handleActivate}>
                {lifecycleBusy ? "Activating…" : "Activate election"}
              </button>
            )}
            {election.status === "ACTIVE" && (
              <button type="button" className="btn btn-seal" disabled={lifecycleBusy} onClick={handleClose}>
                {lifecycleBusy ? "Closing…" : "Close election"}
              </button>
            )}
          </div>
        )}

        <h2 className="section-title">Candidates</h2>
        <div className="candidate-list">
          {election.candidates.map((c) => (
            <div className="candidate-card" key={c.candidateId}>
              <div className="candidate-name">{c.name}</div>
              {c.party && <div className="candidate-party">{c.party}</div>}
              {c.description && <div className="candidate-desc">{c.description}</div>}
            </div>
          ))}
        </div>

        {!isAuthenticated && votingOpen && (
          <div className="card vote-card">
            <p className="sub">Sign in to cast your vote in this election.</p>
            <Link to="/login" className="btn btn-primary">
              Sign in
            </Link>
          </div>
        )}

        {isAuthenticated && receipt && (
          <div className="stub vote-receipt">
            <div className="stub-band">
              <span className="stub-label">Vote Receipt</span>
              <span className="stub-seal">Block #{receipt.blockIndex}</span>
            </div>
            <div className="stub-body">
              <h2>Your vote is sealed.</h2>
              <p className="sub">{receipt.message}</p>
              <div className="stub-row">
                <div className="stub-row-label">Candidate</div>
                <div className="stub-row-value">{receipt.candidateName}</div>
              </div>
              <div className="stub-row">
                <div className="stub-row-label">Block hash</div>
                <div className="stub-row-value">{receipt.blockHash}</div>
              </div>
              <div className="stub-row">
                <div className="stub-row-label">Cast at</div>
                <div className="stub-row-value">{new Date(receipt.votedAt).toLocaleString()}</div>
              </div>
            </div>
          </div>
        )}

        {isAuthenticated && !receipt && alreadyVoted && voteStatus && (
          <div className="stub vote-receipt">
            <div className="stub-band">
              <span className="stub-label">Vote Receipt</span>
              {voteStatus.blockIndex != null && <span className="stub-seal">Block #{voteStatus.blockIndex}</span>}
            </div>
            <div className="stub-body">
              <h2>You already voted in this election.</h2>
              {voteStatus.votedAt && (
                <div className="stub-row">
                  <div className="stub-row-label">Cast at</div>
                  <div className="stub-row-value">{new Date(voteStatus.votedAt).toLocaleString()}</div>
                </div>
              )}
              {voteStatus.blockHash && (
                <div className="stub-row">
                  <div className="stub-row-label">Block hash</div>
                  <div className="stub-row-value">{voteStatus.blockHash}</div>
                </div>
              )}
            </div>
          </div>
        )}

        {isAuthenticated &&
          !receipt &&
          !alreadyVoted &&
          (votingOpen ? (
            <form className="card vote-card" onSubmit={handleVote}>
              <h2 className="section-title" style={{ marginTop: 0 }}>
                Cast your vote
              </h2>

              {voteError && <div className="alert alert-danger">{voteError}</div>}

              <div className="candidate-select-list">
                {election.candidates.map((c) => (
                  <label
                    key={c.candidateId}
                    className={`candidate-select ${
                      selectedCandidateId === c.candidateId ? "candidate-select-active" : ""
                    }`}
                  >
                    <input
                      type="radio"
                      name="candidate"
                      value={c.candidateId}
                      checked={selectedCandidateId === c.candidateId}
                      onChange={() => setSelectedCandidateId(c.candidateId)}
                    />
                    <div>
                      <div className="candidate-name">{c.name}</div>
                      {c.party && <div className="candidate-party">{c.party}</div>}
                    </div>
                  </label>
                ))}
              </div>

              <div className="field" style={{ marginTop: 20 }}>
                <label htmlFor="privateKey">Your private signing key</label>
                <textarea
                  id="privateKey"
                  rows={3}
                  value={privateKey}
                  onChange={(e) => setPrivateKey(e.target.value)}
                  placeholder="Paste the base64 key from your registration certificate"
                  required
                />
                <div className="hint">
                  Signed entirely in your browser — your key is never sent to the server, and this field is
                  cleared the moment your vote is cast.
                </div>
              </div>

              <button
                type="submit"
                className="btn btn-primary"
                disabled={!selectedCandidateId || !privateKey || signing}
              >
                {signing ? "Signing & casting…" : "Sign and cast vote"}
              </button>
            </form>
          ) : (
            <div className="alert alert-danger" style={{ marginTop: 24 }}>
              This election is not currently open for voting.
            </div>
          ))}
      </div>
    </div>
  );
}