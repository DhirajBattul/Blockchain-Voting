import { useState, type FormEvent } from "react";
import { useNavigate } from "react-router-dom";
import { createElection } from "../api/electionApi";
import { ApiError } from "../api/client";
import type { CreateElectionCandidateRequest } from "../types/api";

interface CandidateDraft {
  key: number;
  name: string;
  party: string;
  description: string;
}

let nextKey = 1;
function emptyCandidate(): CandidateDraft {
  return { key: nextKey++, name: "", party: "", description: "" };
}

export function CreateElectionPage() {
  const navigate = useNavigate();

  const [title, setTitle] = useState("");
  const [description, setDescription] = useState("");
  const [startTime, setStartTime] = useState("");
  const [endTime, setEndTime] = useState("");
  const [candidates, setCandidates] = useState<CandidateDraft[]>([emptyCandidate(), emptyCandidate()]);
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  function updateCandidate(key: number, field: keyof Omit<CandidateDraft, "key">, value: string) {
    setCandidates((prev) => prev.map((c) => (c.key === key ? { ...c, [field]: value } : c)));
  }

  function addCandidate() {
    setCandidates((prev) => [...prev, emptyCandidate()]);
  }

  function removeCandidate(key: number) {
    setCandidates((prev) => (prev.length <= 1 ? prev : prev.filter((c) => c.key !== key)));
  }

  async function handleSubmit(e: FormEvent) {
    e.preventDefault();
    setError(null);

    const cleanCandidates: CreateElectionCandidateRequest[] = candidates
      .filter((c) => c.name.trim().length > 0)
      .map((c) => ({
        name: c.name.trim(),
        party: c.party.trim() || undefined,
        description: c.description.trim() || undefined,
      }));

    if (cleanCandidates.length === 0) {
      setError("Add at least one candidate.");
      return;
    }

    setSubmitting(true);
    try {
      const election = await createElection({
        title,
        description: description.trim() || undefined,
        startTime,
        endTime,
        candidates: cleanCandidates,
      });
      navigate(`/elections/${election.electionId}`);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : "Could not create the election.");
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="page-main page-main-wide">
      <form className="card" style={{ maxWidth: 640 }} onSubmit={handleSubmit}>
        <div className="eyebrow">Admin</div>
        <h1>New election</h1>
        <p className="sub">Elections start in DRAFT — activate them once candidates are finalized.</p>

        {error && <div className="alert alert-danger">{error}</div>}

        <div className="field">
          <label htmlFor="title">Title</label>
          <input id="title" value={title} onChange={(e) => setTitle(e.target.value)} required />
        </div>

        <div className="field">
          <label htmlFor="description">Description</label>
          <textarea id="description" rows={2} value={description} onChange={(e) => setDescription(e.target.value)} />
        </div>

        <div className="field-row">
          <div className="field">
            <label htmlFor="startTime">Start time</label>
            <input
              id="startTime"
              type="datetime-local"
              value={startTime}
              onChange={(e) => setStartTime(e.target.value)}
              required
            />
          </div>
          <div className="field">
            <label htmlFor="endTime">End time</label>
            <input
              id="endTime"
              type="datetime-local"
              value={endTime}
              onChange={(e) => setEndTime(e.target.value)}
              required
            />
          </div>
        </div>

        <h2 className="section-title">Candidates</h2>
        {candidates.map((c) => (
          <div className="candidate-draft" key={c.key}>
            <div className="field-row">
              <div className="field">
                <label htmlFor={`candidate-name-${c.key}`}>Name</label>
                <input
                  id={`candidate-name-${c.key}`}
                  value={c.name}
                  onChange={(e) => updateCandidate(c.key, "name", e.target.value)}
                />
              </div>
              <div className="field">
                <label htmlFor={`candidate-party-${c.key}`}>Party</label>
                <input
                  id={`candidate-party-${c.key}`}
                  value={c.party}
                  onChange={(e) => updateCandidate(c.key, "party", e.target.value)}
                />
              </div>
            </div>
            <div className="field">
              <label htmlFor={`candidate-desc-${c.key}`}>Description</label>
              <input
                id={`candidate-desc-${c.key}`}
                value={c.description}
                onChange={(e) => updateCandidate(c.key, "description", e.target.value)}
              />
            </div>
            {candidates.length > 1 && (
              <button type="button" className="btn-link" onClick={() => removeCandidate(c.key)}>
                Remove candidate
              </button>
            )}
            <hr className="perforation" />
          </div>
        ))}

        <button type="button" className="btn-link" onClick={addCandidate} style={{ marginBottom: 24 }}>
          + Add another candidate
        </button>

        <button type="submit" className="btn btn-primary" disabled={submitting}>
          {submitting ? "Creating…" : "Create election"}
        </button>
      </form>
    </div>
  );
}