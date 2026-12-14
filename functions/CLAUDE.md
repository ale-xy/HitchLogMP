# Cloud Functions

**Cloud Functions:** `functions/` — TypeScript, firebase-functions v2, Node.js 24, region `europe-west1` (details: `functions/README.md`). `billingKillSwitch` (Pub/Sub `billing-alerts`: unlinks billing at 100% of the budget; runs as `billing-kill-switch@<project>`), `publishChronicles` (hourly; skeleton, not exported/deployed until stage 2). Params live in `functions/.env.<projectId>` (no secrets) and must match `scripts/firebase-setup/env/*.conf`. Billing API is behind `BillingClient`; the emulator uses a fake, never the real API.

## Commands from the repository root

- `cd functions && npm install && npm run lint && npm run build && npm test` — lint, build, unit tests
- `cd functions && npm run test:emulator` — kill switch end-to-end on the emulator (demo project, Java 21+)
- CI deploys to dev on pushes to `develop`. For manual deployment use `firebase deploy --only functions --project dev`. Verify in dev before deploying manually with `--project prod`. Test the kill switch for real only in dev, never in prod.
