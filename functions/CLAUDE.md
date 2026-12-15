# Cloud Functions

**Cloud Functions:** `functions/` — TypeScript, firebase-functions v2, Node.js 24, region `europe-west1` (details in `functions/README.md`). `billingKillSwitch` unlinks billing at 100% of the budget, listens to Pub/Sub `billing-alerts` and runs as `billing-kill-switch@<project>`. `publishChronicles` runs hourly as `publish-chronicles@<project>` and publishes race chronicles once the latest crew deadline passes. Params live in `functions/.env.<projectId>` (no secrets) and must match `scripts/firebase-setup/env/*.conf`. The billing emulator uses a fake `BillingClient`.

## Commands from the repository root

- `cd functions && npm install && npm run lint && npm run build && npm test` — lint, build, unit tests
- `cd functions && npm run test:emulator` — kill switch and chronicle publication on emulators (demo project, Java 21+)
- CI deploys to dev on pushes to `develop`. For manual deployment use `firebase deploy --only functions --project dev`. Verify in dev before deploying manually with `--project prod`. Test the kill switch for real only in dev, never in prod.
