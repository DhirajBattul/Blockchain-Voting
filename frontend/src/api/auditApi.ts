import { apiRequest } from "./client";
import type { AuditResponse } from "../types/api";

// GET /api/v1/audit/verify — public, no auth. Transparency is the point.
export function verifyChain(): Promise<AuditResponse> {
  return apiRequest<AuditResponse>("/audit/verify");
}