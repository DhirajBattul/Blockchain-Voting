import { apiRequest } from "./client";
import type { CreateElectionRequest, Election, PagedResponse, TallyResponse } from "../types/api";

// GET /api/v1/elections?page=&size= — public
export function getAllElections(page = 0, size = 10): Promise<PagedResponse<Election>> {
  return apiRequest<PagedResponse<Election>>(`/elections?page=${page}&size=${size}`);
}

// GET /api/v1/elections/active — public
export function getActiveElections(): Promise<Election[]> {
  return apiRequest<Election[]>("/elections/active");
}

// GET /api/v1/elections/{id} — public
export function getElection(id: string): Promise<Election> {
  return apiRequest<Election>(`/elections/${id}`);
}

// GET /api/v1/elections/{id}/results — public, 400 unless CLOSED/TALLIED
export function getElectionResults(id: string): Promise<TallyResponse> {
  return apiRequest<TallyResponse>(`/elections/${id}/results`);
}

// POST /api/v1/elections — ADMIN only
export function createElection(payload: CreateElectionRequest): Promise<Election> {
  return apiRequest<Election>("/elections", { method: "POST", body: payload, auth: true });
}

// PUT /api/v1/elections/{id}/activate — ADMIN only
export function activateElection(id: string): Promise<Election> {
  return apiRequest<Election>(`/elections/${id}/activate`, { method: "PUT", auth: true });
}

// PUT /api/v1/elections/{id}/close — ADMIN only
export function closeElection(id: string): Promise<Election> {
  return apiRequest<Election>(`/elections/${id}/close`, { method: "PUT", auth: true });
}