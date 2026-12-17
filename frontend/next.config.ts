import type { NextConfig } from "next";

// The browser only talks to Next.js. Requests to /api/* are proxied to the Spring Boot backend,
// so the session cookie stays same-origin and no CORS setup is needed.
// Note: rewrites are resolved at build time, so BACKEND_URL must be set when running `next build`.
const backendUrl = process.env.BACKEND_URL ?? "http://localhost:8080";

const nextConfig: NextConfig = {
  // Self-contained server for the Docker image (see Dockerfile). Only there: on Windows it needs
  // permission to create symlinks, which local builds should not depend on.
  output: process.env.NEXT_OUTPUT === "standalone" ? "standalone" : undefined,
  cacheComponents: true,
  partialPrefetching: true,
  turbopack: {
    rules: {
      "*.css": {
        loaders: ["@tailwindcss/turbopack"],
        as: "*.css",
      },
    },
  },
  async rewrites() {
    return [{ source: "/api/:path*", destination: `${backendUrl}/api/:path*` }];
  },
};

export default nextConfig;
