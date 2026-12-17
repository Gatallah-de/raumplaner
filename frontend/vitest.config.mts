import { defineConfig } from "vitest/config";
import react from "@vitejs/plugin-react";

export default defineConfig({
  plugins: [react()],
  resolve: { tsconfigPaths: true },
  test: {
    environment: "jsdom",
    setupFiles: ["./vitest.setup.ts"],
    // e2e/ holds the Playwright tests, run separately against the full stack (npm run e2e).
    exclude: ["node_modules/**", "e2e/**"],
  },
});
