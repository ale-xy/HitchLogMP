import { defineConfig } from "vitest/config";

// Run through `npm run test:emulator` (firebase emulators:exec): needs the functions, pubsub and
// firestore emulators of project demo-hitchlogmp.
export default defineConfig({
  test: {
    include: ["test/emulator/**/*.test.ts"],
    testTimeout: 60_000,
    hookTimeout: 60_000,
    fileParallelism: false,
  },
});
