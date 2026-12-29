# Pixo Backend Proxy

Zero-secret Node 22 TypeScript proxy sitting between the **Pixo Android app** and the **Google Gemini API**.

## Run locally
```bash
cp .env.example .env
npm test
npm start
```

When `GEMINI_API_KEY` is empty, the server returns deterministic dev-mock responses so the Android app can be tested offline without billing.

## Endpoints
- `GET /health`
- `GET /v1/user/quota`
- `POST /v1/screen/analyze`
- `POST /v1/action/execute`
- `POST /v1/workflow/commit` (requires `userConfirmed: true`)

## Production Checklist
1. Set `DEV_MODE=false` and `GEMINI_API_KEY=<secret>` via secret manager.
2. Complete Firebase ID token JWKS + App Check signature verification in `src/auth.ts`.
3. Swap in-memory `QuotaStore` for Redis / Firestore / Cloudflare KV.
