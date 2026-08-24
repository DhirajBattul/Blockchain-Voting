import { apiRequest } from "./client";
import type { CastVoteRequest, VoteResponse, VoteStatusResponse } from "../types/api";

// GET /api/v1/votes/status?electionId= — VOTER or ADMIN
// Call this before rendering the ballot so an already-voted voter sees a
// receipt instead of the candidate picker.
export function getVoteStatus(electionId: string): Promise<VoteStatusResponse> {
  return apiRequest<VoteStatusResponse>(`/votes/status?electionId=${electionId}`, { auth: true });
}

// POST /api/v1/votes — VOTER or ADMIN
// `digitalSignature` must already be computed client-side — see src/utils/signing.ts.
export function castVote(payload: CastVoteRequest): Promise<VoteResponse> {
  return apiRequest<VoteResponse>("/votes", { method: "POST", body: payload, auth: true });
}