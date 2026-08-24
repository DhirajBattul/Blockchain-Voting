// Mirrors com.dhiraj.blockchain_voting.dto.* exactly.
// If a backend DTO field changes, this file must change with it — do not
// let these two silently drift apart.

export type Role = "VOTER" | "ADMIN" | "VALIDATOR";

// ── Envelope ────────────────────────────────────────────────────────────
// Every backend response is wrapped in this (see ApiResponse.java).
export interface ApiResponse<T> {
  success: boolean;
  data?: T;
  error?: string;
  path?: string;
  timestamp?: string;
}

// ── Auth: register ──────────────────────────────────────────────────────

export interface RegisterRequest {
  fullName: string;
  email: string;
  password: string;
}

export interface RegisterResponse {
  voterId: string;
  email: string;
  fullName: string;
  role: Role;
  /** Base64 PKCS8 RSA-2048 private key — delivered exactly once. */
  privateKey: string;
  /** Base64 SPKI RSA-2048 public key — reference only. */
  publicKey: string;
  message: string;
}

// ── Auth: login ──────────────────────────────────────────────────────────

export interface LoginRequest {
  email: string;
  password: string;
}

export interface LoginResponse {
  token: string;
  tokenType: string;
  voterId: string;
  email: string;
  fullName: string;
  role: Role;
}

// ── Elections ─────────────────────────────────────────────────────────────

export type ElectionStatus = "DRAFT" | "ACTIVE" | "CLOSED" | "TALLIED";

export interface Candidate {
  candidateId: string;
  name: string;
  party?: string;
  description?: string;
  voteCount: number;
}

export interface Election {
  electionId: string;
  title: string;
  description?: string;
  startTime: string;
  endTime: string;
  status: ElectionStatus;
  totalVotes: number;
  createdBy?: string;
  createdAt: string;
  candidates: Candidate[];
}

// ── Pagination ───────────────────────────────────────────────────────────

export interface PagedResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  last: boolean;
  first: boolean;
}

// ── Election creation (admin) ───────────────────────────────────────────

export interface CreateElectionCandidateRequest {
  name: string;
  party?: string;
  description?: string;
}

export interface CreateElectionRequest {
  title: string;
  description?: string;
  /** ISO local date-time, e.g. "2026-08-25T09:00:00" — matches LocalDateTime on the backend. */
  startTime: string;
  endTime: string;
  candidates: CreateElectionCandidateRequest[];
}

// ── Voting ───────────────────────────────────────────────────────────────

export interface CastVoteRequest {
  electionId: string;
  candidateId: string;
  /** Base64 RSA signature produced client-side — see src/utils/signing.ts. */
  digitalSignature: string;
}

export interface VoteResponse {
  voteId: string;
  blockId: string;
  blockIndex: number;
  blockHash: string;
  electionId: string;
  electionTitle: string;
  candidateId: string;
  candidateName: string;
  votedAt: string;
  message: string;
}

export interface VoteStatusResponse {
  electionId: string;
  voterId: string;
  hasVoted: boolean;
  /** Populated only when hasVoted = true. */
  votedAt?: string;
  blockIndex?: number;
  blockHash?: string;
}

// ── Results / tally ──────────────────────────────────────────────────────

export interface CandidateResult {
  candidateId: string;
  name: string;
  party?: string;
  description?: string;
  rank: number;
  /** Authoritative — derived by traversing the blockchain. */
  blockchainVoteCount: number;
  /** Convenience DB counter — should match blockchainVoteCount. */
  dbVoteCount: number;
  countVerified: boolean;
  votePercentage: number;
}

export interface TallyResponse {
  electionId: string;
  electionTitle: string;
  electionStatus: ElectionStatus;
  totalVotesOnChain: number;
  totalVotesInDb: number;
  /** If false, treat every result below as UNVERIFIED. */
  chainValid: boolean;
  countsMatch: boolean;
  winner?: CandidateResult;
  isTie: boolean;
  results: CandidateResult[];
  tallyComputedAt: string;
  message: string;
}

// ── Audit / chain explorer ──────────────────────────────────────────────

export interface BlockSummary {
  blockId: string;
  blockIndex: number;
  currentHash: string;
  previousHash: string;
  validatorId: string;
  createdAt: string;
  hashValid: boolean;
  /** Sanitized voteData JSON string, or "GENESIS" for the genesis block. */
  voteData: string;
}

export interface AuditResponse {
  chainValid: boolean;
  totalBlocks: number;
  totalVotes: number;
  latestBlockHash: string;
  verifiedAt: string;
  message: string;
  blocks: BlockSummary[];
}