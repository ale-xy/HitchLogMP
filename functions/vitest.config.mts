import { defineConfig } from "vitest/config";

// Unit tests: pure logic and the handler with a fake billing client. No emulator.
export default defineConfig({
  test: {
    include: ["test/unit/**/*.test.ts"],
  },
});
