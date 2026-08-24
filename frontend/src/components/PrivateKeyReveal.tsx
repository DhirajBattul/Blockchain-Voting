import { useState } from "react";
import type { RegisterResponse } from "../types/api";

interface PrivateKeyRevealProps {
  registration: RegisterResponse;
  onAcknowledged: () => void;
}

/**
 * Shown exactly once, immediately after registration.
 *
 * This is the moment the spec is most emphatic about (Section 1 + 3 of
 * frontend-signing-integration-spec.md): the private key is never stored
 * server-side and cannot be recovered if lost. It's styled as a
 * certificate/ballot stub rather than a form field on purpose — it's not
 * data you fill in, it's a document you keep.
 */
export function PrivateKeyReveal({ registration, onAcknowledged }: PrivateKeyRevealProps) {
  const [downloaded, setDownloaded] = useState(false);
  const [acknowledged, setAcknowledged] = useState(false);

  function downloadKeyFile() {
    const blob = new Blob([registration.privateKey], { type: "text/plain" });
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url;
    a.download = `voter-${registration.email}-private-key.txt`;
    document.body.appendChild(a);
    a.click();
    a.remove();
    URL.revokeObjectURL(url);
    setDownloaded(true);
  }

  return (
    <div className="stub">
      <div className="stub-band">
        <span className="stub-label">Voter Enrollment Certificate</span>
        <span className="stub-seal">BlockVote</span>
      </div>

      <div className="stub-body">
        <h2>You're registered, {registration.fullName.split(" ")[0]}.</h2>
        <p className="sub">
          This is your one-time signing key. It proves your vote is yours — the server never
          sees it and cannot recover it for you.
        </p>

        <div className="stub-warning">
          <strong>This key is shown once and never again.</strong>
          Download it now. If you lose it, there is no reset — you will not be able to sign a
          vote in any election.
        </div>

        <div className="stub-row">
          <div className="stub-row-label">Voter ID</div>
          <div className="stub-row-value">{registration.voterId}</div>
        </div>

        <div className="stub-row">
          <div className="stub-row-label">Private signing key (base64)</div>
          <div className="stub-row-value">{registration.privateKey}</div>
        </div>

        <hr className="perforation" />

        <div className="stub-actions" style={{ marginBottom: 16 }}>
          <button type="button" className="btn btn-seal" onClick={downloadKeyFile}>
            {downloaded ? "Downloaded ✓ — download again" : "Download key file"}
          </button>
        </div>

        <label
          style={{
            display: "flex",
            alignItems: "flex-start",
            gap: 8,
            fontSize: 12.5,
            color: "var(--color-ink-soft)",
            marginBottom: 20,
          }}
        >
          <input
            type="checkbox"
            checked={acknowledged}
            onChange={(e) => setAcknowledged(e.target.checked)}
            style={{ marginTop: 2 }}
          />
          I've saved this key somewhere safe. I understand it cannot be recovered.
        </label>

        <button
          type="button"
          className="btn btn-primary"
          disabled={!downloaded || !acknowledged}
          onClick={onAcknowledged}
        >
          Continue to sign in
        </button>
      </div>
    </div>
  );
}
