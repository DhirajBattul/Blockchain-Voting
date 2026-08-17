# Blockchain Voting Platform — Frontend Development Plan

> **Decentralized Blockchain Voting Platform**
> This document analyzes the existing **Spring Boot backend** (in `blockchain-voting/`) and presents a complete, actionable plan for building the **frontend application** that consumes it.

---

## Table of Contents

1. [Project Overview](#1-project-overview)
2. [Backend Architecture Analysis](#2-backend-architecture-analysis)
3. [REST API Reference](#3-rest-api-reference)
4. [Core Business Rules the Frontend Must Honor](#4-core-business-rules-the-frontend-must-honor)
5. [Recommended Tech Stack](#5-recommended-tech-stack)
6. [Frontend Project Structure](#6-frontend-project-structure)
7. [Pages & User Flows](#7-pages--user-flows)
8. [State Management Design](#8-state-management-design)
9. [API Integration Layer](#9-api-integration-layer)
10. [Digital Signature Flow (Vote Casting)](#10-digital-signature-flow-vote-casting)
11. [Security Considerations](#11-security-considerations)
12. [Implementation Phases](#12-implementation-phases)
13. [Testing Strategy](#13-testing-strategy)
14. [Run Instructions](#14-run-instructions)

---

## 1. Project Overview

| Attribute | Value |
|---|---|
| **Domain** | Decentralized blockchain-based e-voting |
| **Backend** | Spring Boot 3.4.5, Java 21, Maven |
| **Database** | PostgreSQL (JPA / Hibernate, `ddl-auto=update`) |
| **Security** | Spring Security + JWT (stateless) + BCrypt |
| **Crypto** | Bouncy Castle — RSA-2048, SHA-256, AES-256-GCM |
| **Blockchain model** | Proof-of-Authority (PoA) — no mining, validator-signed blocks |
| **Frontend** | **Does not exist yet** (`static/` and `templates/` are empty) |

The platform supports **two actor types**:

- **VOTER** — can register, log in, view elections, and cast votes.
- **ADMIN** — can log in, create/activate/close elections, and create other admins.

A third internal role (`VALIDATOR`) exists in the enum but is managed server-side (the validator node signs blocks); it is **not** a frontend-facing actor.

---

## 2. Backend Architecture Analysis

### 2.1 Package Layout (`com.dhiraj.blockchain_voting`)

```
config/        → AppConfig (seed admin, validator, genesis), SecurityConfig, JacksonConfig
controller/    → AuthController, ElectionController, VoteController, AuditController, DevToolsController
dto/request/   → RegisterRequest, LoginRequest, CreateAdminRequest, CreateElectionRequest, CastVoteRequest
dto/response/  → ApiResponse, LoginResponse, RegisterResponse, ElectionResponse, VoteResponse, AuditResponse, TallyResponse
entity/        → Voter, Election, Candidate, Vote, Block, Validator, VoterEligibility
enums/         → Role (VOTER, ADMIN, VALIDATOR), ElectionStatus (DRAFT, ACTIVE, CLOSED, TALLIED)
exception/     → GlobalExceptionHandler + domain exceptions
repository/    → Spring Data JPA repositories (with pessimistic lock for duplicate-vote prevention)
security/      → JwtService, JwtAuthenticationFilter, VoterUserDetailsService, ValidatorKeyStore
service/       → AuthService, ElectionService, VotingService, BlockchainService, ConsensusService, CryptoService, AuditService, TallyService
```

### 2.2 Data Model

| Entity | Purpose | Key Fields |
|---|---|---|
| **Voter** | User accounts (voter & admin) | `voterId`, `fullName`, `email` (unique), `passwordHash`, `publicKey`, `role`, `isRegistered` |
| **Election** | Voting event | `electionId`, `title`, `description`, `startTime`, `endTime`, `status`, `createdBy`, `totalVotes` |
| **Candidate** | Contender in an election | `candidateId`, `election` (FK), `name`, `party`, `description`, `voteCount` |
| **Vote** | Cast ballot | `voteId`, `voter` (FK), `election` (FK), `candidate` (FK), `block` (FK), `digitalSignature`, `isValid` |
| **Block** | Sealed vote on the chain | `blockId`, `blockIndex`, `previousHash`, `currentHash`, `voteData` (JSON), `validatorSignature`, `validatorId` |
| **Validator** | PoA signing authority | `validatorId`, `name`, `publicKey`, `encryptedPrivateKey`, `isActive` |
| **VoterEligibility** | Duplicate-vote guard | `voter`+`election` (unique), `hasVoted`, `votedAt` |

### 2.3 Blockchain Mechanism (Important for UI messaging)

- The chain is **Proof-of-Authority**: a single server-side validator signs each block with an RSA-2048 key.
- **No mining / no nonce** — block hash = `SHA-256(blockIndex | previousHash | voteData | createdAt)`.
- A **genesis block** is created at startup.
- When a vote is cast, the vote JSON (`voteId, voterId, electionId, candidateId, signature, timestamp`) is sealed into a block.
- **Tamper evidence** = hash-chain linkage + validator's digital signature.
- **Audit endpoint is public** — anyone can verify the whole chain (transparency).

### 2.4 Election Lifecycle

```
DRAFT ──activate──▶ ACTIVE ──close──▶ CLOSED ──(tally)──▶ TALLIED
```

- Only `DRAFT` elections can be activated.
- Only `ACTIVE` elections can be closed.
- **Results are only available for `CLOSED` or `TALLIED` elections** — the frontend must not show tallies for active elections (the backend enforces this too, returning a 400).

### 2.5 Authentication Flow

1. `POST /api/v1/auth/login` → returns a **JWT Bearer token** (24h expiry) plus `voterId`, `email`, `fullName`, `role`.
2. The frontend must attach `Authorization: Bearer <token>` on all protected calls.
3. `POST /api/v1/auth/register` → creates a VOTER and returns the **RSA-2048 private key exactly once** (never stored server-side).
4. The first admin is seeded automatically (`admin@blockvote.com` / `changeme` by default — configurable via env vars).

### 2.6 Error Response Envelope

Every endpoint wraps responses in an `ApiResponse`:

```jsonc
// Success
{ "success": true, "data": { ... }, "timestamp": "2025-01-01T12:00:00" }

// Error
{ "success": false, "error": "Human readable message", "path": "...", "timestamp": "..." }
```

The frontend must **always unwrap `.data` on success** and surface `.error` to the user on failure.

---

## 3. REST API Reference

Base URL (dev): `http://localhost:8080`

### 3.1 Auth — `/api/v1/auth`

| Method | Path | Auth | Request Body | Response `data` |
|---|---|---|---|---|
| POST | `/register` | Public | `{ fullName, email, password }` | `RegisterResponse` — **includes `privateKey` (one-time)** |
| POST | `/login` | Public | `{ email, password }` | `LoginResponse` — `token`, `tokenType`, `voterId`, `email`, `fullName`, `role` |
| POST | `/admin/create` | **ADMIN** | `{ fullName, email, password }` | `RegisterResponse` |

### 3.2 Elections — `/api/v1/elections`

| Method | Path | Auth | Request Body | Response `data` |
|---|---|---|---|---|
| GET | `/` | Public | — | `ElectionResponse[]` (all elections) |
| GET | `/active` | Public | — | `ElectionResponse[]` (only `ACTIVE`) |
| GET | `/{id}` | Public | — | `ElectionResponse` |
| GET | `/{id}/results` | Public | — | `TallyResponse` (only if CLOSED/TALLIED) |
| POST | `/` | **ADMIN** | `{ title, description, startTime, endTime, candidates: [{name, party, description}] }` | `ElectionResponse` |
| PUT | `/{id}/activate` | **ADMIN** | — | `ElectionResponse` (status → ACTIVE) |
| PUT | `/{id}/close` | **ADMIN** | — | `ElectionResponse` (status → CLOSED) |

### 3.3 Votes — `/api/v1/votes`

| Method | Path | Auth | Request Body | Response `data` |
|---|---|---|---|---|
| POST | `/` | **VOTER or ADMIN** | `{ electionId, candidateId, digitalSignature }` | `VoteResponse` — `voteId`, `blockId`, `blockIndex`, `blockHash`, election/candidate info, `votedAt` |

### 3.4 Audit — `/api/v1/audit`

| Method | Path | Auth | Response `data` |
|---|---|---|---|
| GET | `/verify` | Public | `AuditResponse` — `chainValid`, `totalBlocks`, `totalVotes`, `latestBlockHash`, `verifiedAt`, `message`, `blocks[]` |

### 3.5 Dev Tools — `/api/v1/dev` (active **only** in `dev` profile)

| Method | Path | Auth | Request Body | Response `data` |
|---|---|---|---|---|
| POST | `/sign` | **VOTER or ADMIN** | `{ electionId, candidateId, base64PrivateKey }` | `{ voterId, payload, digitalSignature, readyToUse }` |

> ⚠️ The `/dev/sign` endpoint exists to help during development. A production frontend must **sign votes client-side** (see §10) so the private key never leaves the browser.

### 3.6 Response DTO Shapes (for the frontend TypeScript types)

```ts
// LoginResponse
{
  token: string;        // JWT — store securely (see §11)
  tokenType: "Bearer";
  voterId: string;      // UUID
  email: string;
  fullName: string;
  role: "VOTER" | "ADMIN" | "VALIDATOR";
}

// RegisterResponse
{
  voterId: string;
  email: string;
  fullName: string;
  role: "VOTER";
  privateKey: string;   // ⚠️ ONE-TIME — must be shown & saved by the user now
  publicKey: string;    // Base64 RSA public key
  message: string;
}

// ElectionResponse
{
  electionId: string;   // UUID
  title: string;
  description?: string;
  startTime: string;    // ISO-8601 LocalDateTime
  endTime: string;      // ISO-8601 LocalDateTime
  status: "DRAFT" | "ACTIVE" | "CLOSED" | "TALLIED";
  totalVotes: number;
  candidates: Array<{
    candidateId: string;
    name: string;
    party?: string;
    description?: string;
    voteCount: number;
  }>;
}

// VoteResponse
{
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

// TallyResponse
{
  electionId: string;
  electionTitle: string;
  electionStatus: "CLOSED" | "TALLIED";
  totalVotesOnChain: number;
  totalVotesInDb: number;
  chainValid: boolean;
  countsMatch: boolean;
  winner: CandidateResult | null;   // null on tie or no votes
  isTie: boolean;
  results: CandidateResult[];        // ranked highest → lowest
  tallyComputedAt: string;
  message: string;
  // CandidateResult: { candidateId, name, party, rank, blockchainVoteCount, dbVoteCount, countVerified, votePercentage }
}

// AuditResponse
{
  chainValid: boolean;
  totalBlocks: number;
  totalVotes: number;
  latestBlockHash: string;
  verifiedAt: string;
  message: string;
  blocks: Array<{
    blockId: string;
    blockIndex: number;
    currentHash: string;
    previousHash: string;
    validatorId: string;
    createdAt: string;
    hashValid: boolean;
  }>;
}
```

---

## 4. Core Business Rules the Frontend Must Honor

1. **Registration returns the private key exactly once.** After `register`, the UI must force the user to **download / copy the RSA private key** before continuing, with a clear warning that it will never be shown again.
2. **Casting a vote requires a digital signature** of the exact payload `voterId:electionId:candidateId`, produced with the voter's private key using **SHA256withRSA** and encoded in **Base64**. The private key must **never** be sent to the server.
3. **One vote per voter per election** — the backend rejects duplicates with `409 Conflict`. The UI should pre-empt this and show a "You have already voted" state.
4. **Election status gating:**
   - **DRAFT** → visible to admins; voters should not be able to vote.
   - **ACTIVE** → voting is open; results must **not** be shown.
   - **CLOSED / TALLIED** → voting is closed; results (tally) are available.
5. **Results endpoint returns 400 for non-closed elections.** The UI must only call `GET /elections/{id}/results` when status is `CLOSED` or `TALLIED`.
6. **Public endpoints** (`/elections`, `/elections/{id}`, `/audit/verify`) need **no token**.
7. **JWT expires after 24h.** The frontend must handle `401` responses by clearing the session and redirecting to login.

---

## 5. Recommended Tech Stack

| Concern | Recommendation | Why |
|---|---|---|
| **Framework** | **React 18 + TypeScript** (Vite build) | Fast dev server, rich ecosystem, excellent typing for the DTOs |
| **Routing** | React Router v6 | Standard SPA routing with guards |
| **State** | Zustand (or Redux Toolkit) | Lightweight global store for auth + session; Redux Toolkit if team prefers |
| **HTTP** | Axios | Interceptors for JWT injection & error unwrapping |
| **Crypto / Signing** | **Web Crypto API** (built into browsers) | Sign `voterId:electionId:candidateId` with the stored RSA private key — no dependency needed |
| **UI Kit** | Tailwind CSS + shadcn/ui (or MUI) | Rapid, professional admin & voting screens |
| **Forms** | React Hook Form + Zod | Validation matching backend constraints (email, password ≥ 8 chars) |
| **Charts** | Recharts | Vote tally bar charts |
| **Storage** | `localStorage` (JWT + RSA private key) with clear UX warnings | Persist session across reloads (see §11 caveats) |
| **Build tool** | Vite | Dev proxy to `http://localhost:8080` avoids CORS during development |

> **Alternative stack note:** If a simpler deployment is preferred, a **plain HTML/CSS/JS + Vite** SPA is also feasible. However, given the admin dashboard, multi-role views, and crypto signing flow, React + TypeScript is strongly recommended.

---

## 6. Frontend Project Structure

```
frontend/
├── index.html
├── package.json
├── vite.config.ts          # dev proxy → localhost:8080
├── tailwind.config.js
├── tsconfig.json
├── src/
│   ├── main.tsx
│   ├── App.tsx             # router + auth provider
│   ├── lib/
│   │   ├── api/
│   │   │   ├── httpClient.ts     # Axios instance + interceptors
│   │   │   ├── authApi.ts
│   │   │   ├── electionApi.ts
│   │   │   ├── voteApi.ts
│   │   │   └── auditApi.ts
│   │   ├── crypto/
│   │   │   ├── signVote.ts       # Web Crypto signing helper
│   │   │   └── keyStorage.ts     # export/import of RSA PKCS#8 Base64 keys
│   │   ├── types/
│   │   │   └── index.ts          # all DTO interfaces from §3.6
│   │   └── utils/
│   │       ├── formatDate.ts
│   │       └── statusLabels.ts
│   ├── stores/
│   │   └── authStore.ts          # Zustand store (token, user, role)
│   ├── components/
│   │   ├── layout/               # Navbar, Footer, ProtectedRoute, RoleGuard
│   │   ├── election/             # ElectionCard, CandidateCard, VoteBallot, TallyChart
│   │   ├── audit/                # ChainStatusBadge, BlockList
│   │   └── ui/                   # Button, Card, Input, Modal, Badge, Spinner
│   ├── pages/
│   │   ├── public/               # Home, Login, Register, Elections, ElectionDetail, Results, Audit, PrivateKeyRecovery
│   │   ├── voter/                # VotePage, MyVoteConfirmation
│   │   └── admin/                # Dashboard, CreateElection, ManageElection, AdminManagement
│   └── config.ts                 # API_BASE_URL, endpoints
```

---

## 7. Pages & User Flows

### 7.1 Public Pages (no auth)

| Page | Route | Description |
|---|---|---|
| **Home** | `/` | Landing page: platform intro, "Chain Verified" status card, CTA to login/register |
| **Login** | `/login` | Email + password form → stores JWT in `authStore` → redirects by role |
| **Register** | `/register` | Full name, email, password (≥8) → on success shows **one-time private key** modal → user downloads key → then auto-login or redirect to login |
| **Elections** | `/elections` | List of all elections (public) with status badges |
| **Election Detail** | `/elections/:id` | Public info: title, description, dates, candidates (no vote button unless authenticated & active) |
| **Results** | `/elections/:id/results` | Tally view (only for CLOSED/TALLIED) — ranked list, percentages, winner, chain-valid flag, tamper warnings |
| **Audit** | `/audit` | Blockchain integrity: `GET /audit/verify`, shows chain valid/invalid, block-by-block table |

### 7.2 Voter Pages (requires `ROLE_VOTER` or `ROLE_ADMIN`)

| Page | Route | Description |
|---|---|---|
| **Vote** | `/elections/:id/vote` | Active-election ballot: list candidates as radio cards → confirm modal → **client-side sign** → `POST /votes` → success screen with block info |
| **My Vote** | `/vote/confirmation` | Post-vote confirmation: block hash, block index, timestamp |

### 7.3 Admin Pages (requires `ROLE_ADMIN`)

| Page | Route | Description |
|---|---|---|
| **Dashboard** | `/admin` | Overview: all elections, status counts, quick actions |
| **Create Election** | `/admin/elections/new` | Form: title, description, start/end datetime, dynamic candidate list (add/remove rows) → `POST /elections` |
| **Manage Election** | `/admin/elections/:id` | Detail + lifecycle actions: **Activate** (DRAFT→ACTIVE), **Close** (ACTIVE→CLOSED); view live vote counts; link to results |
| **Admins** | `/admin/admins` | Create new admin (`POST /auth/admin/create`) |

### 7.4 Key User Flows

**Voter registration → private key safekeeping:**
```
Register form → POST /auth/register
  → Modal: "Your RSA private key (shown once)"
      [Copy] [Download .pem] [I have saved it — Continue]
  → Auto-login (POST /auth/login) → redirect to /elections
```

**Voter casting a vote:**
```
Elections → pick ACTIVE election → /elections/:id/vote
  → Select candidate → Confirm dialog
  → Build payload: voterId:electionId:candidateId
  → Sign with stored private key (Web Crypto, SHA256withRSA → Base64)
  → POST /votes { electionId, candidateId, digitalSignature }
  → Success screen: "Sealed in block #N — hash 0x..."
```

**Admin creating + managing an election:**
```
/admin/elections/new → fill form + candidates → POST /elections (status = DRAFT)
/admin/elections/:id → [Activate] → status ACTIVE (voting opens)
  ... later ...
/admin/elections/:id → [Close] → status CLOSED → results link appears
```

---

## 8. State Management Design

Use **Zustand** with a single `authStore` (persisted to `localStorage`):

```ts
interface AuthState {
  token: string | null;
  user: { voterId: string; email: string; fullName: string; role: Role } | null;
  privateKey: string | null;   // kept in-memory after registration, NOT auto-persisted
  login: (resp: LoginResponse) => void;
  setPrivateKey: (key: string) => void;
  logout: () => void;
}
```

- **Token & user** → persisted to `localStorage` (simple, acceptable for this project).
- **Private key** → held in memory during the current session; the user is responsible for storing it (downloaded/copied). Optionally stored in `localStorage` under a clear key with a warning banner (many e-voting prototypes do this for convenience; note the trade-off in §11).
- **Derived flags** → `isAuthenticated`, `isAdmin` getters; route guards use these.

Route guard pattern:

```
<ProtectedRoute roles={["ADMIN"]}>
  <AdminDashboard />
</ProtectedRoute>
```

---

## 9. API Integration Layer

Axios instance with interceptors:

```ts
// httpClient.ts
export const api = axios.create({ baseURL: "/api/v1" });

// Attach JWT
api.interceptors.request.use((config) => {
  const token = useAuthStore.getState().token;
  if (token) config.headers.Authorization = `Bearer ${token}`;
  return config;
});

// Unwrap ApiResponse + handle errors
api.interceptors.response.use(
  (res) => res.data?.data ?? res.data,        // unwrap { success, data }
  (err) => {
    const msg = err.response?.data?.error ?? "Network error";
    if (err.response?.status === 401) {
      useAuthStore.getState().logout();
      window.location.href = "/login";
    }
    return Promise.reject(new ApiError(msg, err.response?.status));
  }
);
```

Named API modules for each controller:
- `authApi.register(payload)`, `authApi.login(payload)`, `authApi.createAdmin(payload)`
- `electionApi.getAll()`, `getActive()`, `getById(id)`, `getResults(id)`, `create(payload)`, `activate(id)`, `close(id)`
- `voteApi.cast(payload)`
- `auditApi.verify()`

Vite dev proxy (avoids CORS):

```ts
// vite.config.ts
export default defineConfig({
  server: {
    proxy: {
      "/api": { target: "http://localhost:8080", changeOrigin: true },
    },
  },
});
```

---

## 10. Digital Signature Flow (Vote Casting)

The backend verifies the signature against the voter's **stored public key**. The frontend must reproduce the exact same signing scheme:

- **Algorithm:** RSA-2048, SHA-256 (`SHA256withRSA`)
- **Signed payload (plaintext):** `voterId:electionId:candidateId` (three UUID strings joined by `:`)
- **Output encoding:** Base64

Using the **Web Crypto API** (no external crypto library needed):

```ts
// 1. Import the Base64 PKCS#8 private key (obtained at registration)
const privateKey = await crypto.subtle.importKey(
  "pkcs8",
  base64ToArrayBuffer(base64PrivateKey),
  { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
  false,
  ["sign"]
);

// 2. Sign the exact payload
const payload = `${voterId}:${electionId}:${candidateId}`;
const signature = await crypto.subtle.sign(
  "RSASSA-PKCS1-v1_5",
  privateKey,
  new TextEncoder().encode(payload)
);

// 3. Base64-encode and send
const digitalSignature = arrayBufferToBase64(signature);
await voteApi.cast({ electionId, candidateId, digitalSignature });
```

> **Dev shortcut:** during development, the `POST /api/v1/dev/sign` endpoint can produce the same signature for testing (it accepts the private key in the request body). **Never use this in production.**

---

## 11. Security Considerations

1. **JWT storage:** Storing the token in `localStorage` exposes it to XSS. For a production-grade system, prefer `httpOnly` cookies or a memory-only store with re-login. For this project's scope, `localStorage` + careful sanitization is an acceptable trade-off — document it.
2. **RSA private key:** This is the user's identity for voting. The UI should:
   - Display it **once**, with a copy + download button.
   - Warn that it cannot be recovered.
   - Provide a **"I have saved it"** confirmation gate.
   - **Never** send it to the server (except the dev-only `/dev/sign` helper).
3. **Signature payload correctness:** The frontend must build the payload **exactly** as `voterId:electionId:candidateId` — any deviation (whitespace, order, URL-encoding) causes signature verification failure.
4. **Duplicate vote UX:** Before showing the ballot, the frontend can proactively inform a voter they've already voted (based on `VoterEligibility`; there is no public "has voted" endpoint, so handle the `409 Conflict` gracefully).
5. **Results gating:** Do not fetch `/results` for `DRAFT`/`ACTIVE` elections; the backend returns 400 — show an "Results available after closing" message instead.
6. **Admin routes:** Guard all `/admin/*` routes with a `RoleGuard` checking `role === "ADMIN"`.

---

## 12. Implementation Phases

### Phase 1 — Scaffolding (≈ 1 day)
- [ ] Initialize Vite + React + TypeScript project in `frontend/`
- [ ] Tailwind CSS + shadcn/ui setup
- [ ] Router with placeholder pages
- [ ] `httpClient.ts` with interceptors
- [ ] Vite proxy to `localhost:8080`
- [ ] TypeScript types for all DTOs (§3.6)

### Phase 2 — Auth (≈ 1–2 days)
- [ ] Login page + `authStore` + protected routes
- [ ] Register page + **one-time private key modal** (copy/download gate)
- [ ] Admin creation page
- [ ] 401 auto-logout handling

### Phase 3 — Public Election Browsing (≈ 1–2 days)
- [ ] Elections list page (status badges, date formatting)
- [ ] Election detail page
- [ ] Home page with live chain-status card (`GET /audit/verify` summary)

### Phase 4 — Voting (≈ 2 days)
- [ ] Vote page (candidate selection UI)
- [ ] Confirm dialog
- [ ] Web Crypto signing helper (`signVote.ts`) + tests
- [ ] Cast vote + success screen (block info)
- [ ] Duplicate-vote `409` handling

### Phase 5 — Admin Dashboard (≈ 2–3 days)
- [ ] Create election form (dynamic candidate rows, datetime pickers, validation)
- [ ] Election management (activate/close actions with confirmations)
- [ ] Admin dashboard overview + stats
- [ ] Results page for CLOSED/TALLIED elections with charts + tamper warnings

### Phase 6 — Audit & Polish (≈ 1–2 days)
- [ ] Audit page (full chain verification table, chain-valid badge)
- [ ] Responsive design pass
- [ ] Loading skeletons, empty states, error toasts
- [ ] Accessibility pass (keyboard nav, ARIA labels)

### Phase 7 — Testing & Deployment (≈ 2 days)
- [ ] Unit tests: crypto helper, stores, utils
- [ ] Integration tests against a running backend
- [ ] Build + preview (`npm run build`, `npm run preview`)
- [ ] Production build configuration (serve `dist/` via any static host or the Spring Boot static resources)

---

## 13. Testing Strategy

| Layer | Tool | Focus |
|---|---|---|
| **Unit** | Vitest | `signVote.ts` (correct signature round-trip), `authStore`, date/status utils |
| **Component** | React Testing Library | Login/Register forms, ballot selection, private-key modal, admin forms |
| **E2E (optional)** | Playwright | Full voter journey: register → save key → login → vote → view results |
| **Manual API tests** | cURL / Postman / Insomnia | All endpoints in §3 with the response envelope |

**Critical test cases:**
1. Signature payload exactly `voterId:electionId:candidateId` → vote accepted.
2. Wrong/tampered signature → `400 InvalidSignatureException`.
3. Double vote → `409 DuplicateVoteException`.
4. Results for ACTIVE election → `400`.
5. Unauthorized access to admin endpoints → `403`.
6. Expired/invalid JWT → `401` → redirect to login.

---

## 14. Run Instructions

### Backend (already exists)

```bash
cd blockchain-voting
# Ensure PostgreSQL is running; set env vars (or use defaults)
export DB_URL=jdbc:postgresql://localhost:5432/voting_db
export DB_USERNAME=postgres
export DB_PASSWORD=changeme
export JWT_SECRET=<64-char hex>
export VALIDATOR_KEY=$(openssl rand -hex 32)   # generate a real AES key
./mvnw spring-boot:run
```

- Backend serves on **http://localhost:8080**
- First boot seeds:
  - Default admin `admin@blockvote.com` / `changeme`
  - A validator key pair (encrypted in DB)
  - The genesis block
- Dev-only endpoints active because `spring.profiles.active=dev,local`

### Frontend (to be built — Phase 1)

```bash
cd frontend
npm install
npm run dev          # http://localhost:5173, proxies /api → localhost:8080
```

---

## Summary

The backend is a complete, secure blockchain-voting REST API. The frontend has **zero existing code**, so there is full freedom to design the UI. The two most important technical requirements for the frontend are:

1. **One-time private key delivery at registration** with a forced "save it now" UX.
2. **Client-side RSA digital signing** of the exact `voterId:electionId:candidateId` payload before every vote cast.

The plan above proposes a **React + TypeScript + Vite SPA** with Zustand state, Axios integration, Web Crypto signing, and Tailwind/shadcn UI, delivered in 7 phases. It maps every backend endpoint, enforces the election lifecycle rules, and preserves the blockchain's tamper-evidence story through public audit and tally views.

