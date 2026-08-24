import type { ApiResponse } from "../types/api";

// Backend runs on :8080 by default (server.port in application.properties),
// no context-path — every endpoint is under /api/v1.
const API_BASE_URL = import.meta.env.VITE_API_BASE_URL ?? "http://localhost:8080/api/v1";

/**
 * Thrown for any non-2xx response. Carries the backend's own `error`
 * message (from ApiResponse.error) whenever the backend provided one —
 * see the "Error handling map" in frontend-signing-integration-spec.md
 * for what each status actually means here.
 */
export class ApiError extends Error {
  status: number;
  constructor(status: number, message: string) {
    super(message);
    this.status = status;
    this.name = "ApiError";
  }
}

let authToken: string | null = null;

/** Called by AuthContext after login so every subsequent request is authenticated. */
export function setAuthToken(token: string | null) {
  authToken = token;
}

export async function apiRequest<T>(
  path: string,
  options: { method?: string; body?: unknown; auth?: boolean } = {}
): Promise<T> {
  const { method = "GET", body, auth = false } = options;

  const headers: Record<string, string> = {
    "Content-Type": "application/json",
  };
  if (auth) {
    if (!authToken) {
      throw new ApiError(401, "Not authenticated");
    }
    headers.Authorization = `Bearer ${authToken}`;
  }

  const res = await fetch(`${API_BASE_URL}${path}`, {
    method,
    headers,
    body: body !== undefined ? JSON.stringify(body) : undefined,
  });

  // Spring's error envelope is JSON too (ApiResponse.error(...)) for
  // everything except a totally unhandled failure, so we can usually
  // parse the body even on non-2xx responses.
  let envelope: ApiResponse<T> | null = null;
  try {
    envelope = (await res.json()) as ApiResponse<T>;
  } catch {
    // Response wasn't JSON at all — fall through to the generic message below.
  }

  if (!res.ok) {
    const message = envelope?.error ?? defaultMessageFor(res.status);
    throw new ApiError(res.status, message);
  }

  if (!envelope || envelope.data === undefined) {
    throw new ApiError(res.status, "Malformed response from server");
  }

  return envelope.data;
}

// Fallback text only used if the backend response genuinely has no `error`
// field to show — matches the status→cause mapping in the integration spec.
function defaultMessageFor(status: number): string {
  switch (status) {
    case 400:
      return "The request was invalid. Check the form and try again.";
    case 401:
      return "Invalid email or password.";
    case 403:
      return "You don't have permission to do that.";
    case 404:
      return "Not found.";
    case 409:
      return "That conflicts with existing data.";
    default:
      return "Something went wrong. Please try again.";
  }
}
