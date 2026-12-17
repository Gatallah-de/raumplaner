# Raumplaner

A room booking system for a university: find a free room, book it, see the week at a glance.

**Stack:** Spring Boot 4 (Java 21) · PostgreSQL 17 · Next.js 16 (TypeScript, Tailwind) · Docker Compose

> Work in progress. See [docs/DESIGN.md](docs/DESIGN.md) for the data model, API and milestones.

## Run locally (development)

Requirements: Java 21, Node.js 22.12+, Docker.

```bash
cp .env.example .env              # then set POSTGRES_PASSWORD (and POSTGRES_PORT if 5432 is taken)
docker compose up -d postgres     # database on localhost:${POSTGRES_PORT:-5432}

cd backend
DB_URL=jdbc:postgresql://localhost:5432/raumplaner DB_USER=raumplaner DB_PASSWORD=<your password> \
SEED_DEMO_DATA=true DEMO_PASSWORD=<pick one, 10+ characters> \
  ./mvnw spring-boot:run          # API on :8080

cd ../frontend
npm ci
npm run dev                       # UI on :3000, proxies /api/* to :8080
```

With `SEED_DEMO_DATA=true` the backend creates `student@example.com`, `staff@example.com` and
`admin@example.com`, all with `DEMO_PASSWORD`.

## Authentication

Session cookie plus CSRF token, designed for the Next.js frontend on the same origin:

1. `GET /api/auth/csrf` sets a readable `XSRF-TOKEN` cookie.
2. Every `POST`/`PUT`/`DELETE` (login included) sends that value in the `X-XSRF-TOKEN` header.
3. `POST /api/auth/login` with `{"email", "password"}` starts the session (`JSESSIONID`, HttpOnly,
   SameSite=Lax) and rotates the CSRF token.

Passwords are stored as BCrypt hashes (cost 12). Errors use RFC 9457 Problem Details with a `code`,
e.g. `{"status": 401, "code": "INVALID_CREDENTIALS", "detail": "Invalid email or password"}`.

In the frontend, `src/lib/api.ts` does all of this: it reads the cookie, sends the header, fetches
a token when there is none, retries once if the token was stale, and turns every failure (backend
error, unexpected response, server unreachable) into one `ApiError` with `code`, message and field
errors. Who is logged in comes only from `GET /api/auth/me`; hiding pages in the UI is for
convenience, the backend checks every request.

The campus time zone, opening hours, booking grid and weekly limits come from the public
`GET /api/config`; the frontend keeps no copy of them, so changing `raumplaner.campus-zone` or the
`raumplaner.booking.*` settings in the backend is enough.

## Tests

```bash
cd backend && ./mvnw verify       # needs Docker running (Testcontainers starts PostgreSQL)
cd frontend && npm test
```
