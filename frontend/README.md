# BlockVote — Frontend

Implements **Sections 1–2 only** of `frontend-signing-integration-spec.md`:
registration (with the one-time private-key certificate) and login. Voting,
election browsing, and admin screens are intentionally not built yet.

## What's here

```
src/
├── types/api.ts          — TS types mirroring the backend DTOs exactly
├── api/client.ts          — fetch wrapper, error handling, auth token
├── api/authApi.ts         — register() / login()
├── context/AuthContext.tsx — JWT + voter identity, in-memory only
├── components/
│   ├── FormField.tsx
│   └── PrivateKeyReveal.tsx  — one-time key certificate (Section 3 of the spec)
└── pages/
    ├── RegisterPage.tsx
    ├── LoginPage.tsx
    └── DashboardPage.tsx     — placeholder, proves auth works end-to-end
```

## Setup

You need Node.js installed locally (this was scaffolded without running
`npm install` — no network access in the environment that generated it, so
this is the one step you need to do yourself):

```bash
cd frontend
npm install
cp .env.example .env.local   # only needed if your backend isn't on :8080
npm run dev
```

Opens at `http://localhost:5173` — matches the backend's default CORS
allow-list (`CorsConfig` already permits this origin).

## Before you run it

**Start the backend first.** This frontend makes real API calls — there's
no mocked data. Run `blockchain-voting` locally (see its own README), then
run this.

## What to actually test

1. Go to `/register`, fill the form, submit.
2. You should land on the certificate screen showing your voter ID and
   private key. Click **Download key file** — a `.txt` file should download.
   The **Continue** button stays disabled until you've downloaded it AND
   checked the acknowledgment box — this is deliberate, matches Section 3
   of the spec (don't let someone skip past an irrecoverable-key warning).
3. Click continue, land on `/login`, sign in with the same email/password.
4. You should land on `/dashboard` showing your name, email, role, and
   voter ID pulled from the real `LoginResponse`.

If any of these steps fails, check:
- Backend actually running on `:8080`
- Browser console / Network tab for the actual response — the error
  message shown in the UI comes directly from the backend's `ApiResponse.error`
  field (see `client.ts`), so whatever you see in the UI is what the backend
  actually said.

## Design notes

Visual identity is intentionally "civic document," not generic dashboard —
ink navy + oxblood seal accent on a paper ground, serif headings, monospace
for anything cryptographic (voter ID, keys). The private-key reveal is
styled as a certificate/ballot-stub rather than a form field on purpose:
it's not data to fill in, it's a document to keep.

## Next steps (not built yet)

- Election browsing (`GET /elections`, `/elections/active`, `/elections/{id}`)
- Vote status check + candidate selection + signing (Sections 4–5b of the
  spec — this is the highest-stakes part, get Sections 1–2 solid first)
- Results page, admin election management
