import { defineConfig } from "vitest/config";

export default defineConfig({
  test: {
    // All tests share one emulator database; run files one after another.
    fileParallelism: false,
    testTimeout: 15000,
  },
});
