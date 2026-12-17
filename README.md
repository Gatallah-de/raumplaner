# Raumplaner

[![CI](https://github.com/Gatallah-de/raumplaner/actions/workflows/ci.yml/badge.svg)](https://github.com/Gatallah-de/raumplaner/actions/workflows/ci.yml)

A room booking system for a university: find a free room, book it, see the week at a glance.

**Stack:** Spring Boot 4 (Java 21) · PostgreSQL 17 · Next.js 16 (TypeScript, Tailwind) · Docker Compose · nginx

| Find a free room | Week view and booking |
|---|---|
| ![Search for free rooms by date, time, size and equipment](docs/screenshots/search.png) | ![Week view of a room next to the booking form](docs/screenshots/week-view.png) |
| **My bookings** | **Room management (admin)** |
| ![Upcoming bookings with a cancel button](docs/screenshots/my-bookings.png) | ![Table of all rooms with edit and deactivate](docs/screenshots/admin-rooms.png) |

## Features

- **Search** for rooms that are free in a time window, by size, room type and equipment.
- **Book** in 15-minute steps between 07:00 and 22:00 (campus time, Europe/Berlin), up to 4 hours.
  Rules from the original project: students book seminar rooms only, weekly limits per role
  (student 5, staff 20), the group must fit the room, no bookings in the past.
- **Week view** per room. Other people's bookings only show as "Booked"; admins see who and why.
- **My bookings**, upcoming and past, with cancelling.
- **Room management** for admins: create, edit, deactivate and reactivate rooms.
- **Roles:** student, staff, admin. Registration always creates a student.

## What is worth a look

- **Double bookings are impossible, even under load.** PostgreSQL enforces it with an `EXCLUDE`
  constraint on the room and time range, not an "is it free?" check before inserting. A test sends
  20 parallel requests for the same slot: exactly one wins, the others get `409 BOOKING_CONFLICT`.
- **The other race conditions are covered too:** a per-user advisory lock keeps the weekly limit
  exact under parallel requests, and row locks keep "deactivate room" and "book room" from
  interleaving. Both have concurrency tests, checked to fail without the locks.
- **One error format everywhere:** RFC 9457 Problem Details with a machine-readable `code` and
  per-field `errors`, for validation, security, bad JSON, 404/405/415 and database conflicts alike.
- **Security:** BCrypt passwords, session cookie (HttpOnly, SameSite=Lax) with CSRF protection,
  session ID renewed on login, login rate limiting per account and per IP, no secrets in the repo.
- **Time zones done properly:** UTC in the database, campus time in rules and UI, tested across
  both daylight-saving switches.
- **Tests at every level:** 131 backend tests against a real PostgreSQL (Testcontainers), 95
  frontend component tests (Vitest, Testing Library) and Playwright smoke tests against the full
  Docker stack, all in CI.

The design (data model, API, decisions) is in [docs/DESIGN.md](docs/DESIGN.md).

## Quick start (Docker)

Requirements: Docker with Compose.

```bash
git clone https://github.com/Gatallah-de/raumplaner.git && cd raumplaner
cp .env.example .env
```

In `.env`, set `POSTGRES_PASSWORD`, and for a demo `SEED_DEMO_DATA=true` with a `DEMO_PASSWORD`
of at least 10 characters. Then:

```bash
docker compose up --build --wait
```

Open <http://localhost:8000> (`APP_PORT` in `.env`) and log in as `student@example.com`,
`staff@example.com` or `admin@example.com` with your `DEMO_PASSWORD`. The demo data adds five
rooms and a few bookings in the coming days. Stop with `docker compose down` (add `-v` to delete
the database).

```
browser ──> nginx :8000 ──┬── /api/* ──> Spring Boot :8080 ──> PostgreSQL
                          └── else ────> Next.js :3000
```

Only nginx is reachable from outside; it is also what tells the backend the client's real IP for
the login rate limiting.

## Development

Requirements: Java 21, Node.js 22.12+, Docker.

```bash
cp .env.example .env              # set POSTGRES_PASSWORD (and POSTGRES_PORT if 5432 is taken)
docker compose up -d postgres     # only the database, on localhost:${POSTGRES_PORT:-5432}

cd backend
DB_URL=jdbc:postgresql://localhost:5432/raumplaner DB_USER=raumplaner DB_PASSWORD=<your password> \
SEED_DEMO_DATA=true DEMO_PASSWORD=<pick one, 10+ characters> \
  ./mvnw spring-boot:run          # API on :8080

cd ../frontend
npm ci
npm run dev                       # UI on http://localhost:3000, proxies /api/* to :8080
```

## Tests

```bash
cd backend && ./mvnw verify       # needs Docker running (Testcontainers starts PostgreSQL)

cd frontend
npm test                          # component tests
npm run lint && npm run typecheck

# Smoke tests against the full stack, started with SEED_DEMO_DATA=true:
npx playwright install chromium   # once
DEMO_PASSWORD=<your demo password> npm run e2e
```

The smoke tests log in, search, book and cancel in a real browser, and check the admin pages.
They come from one IP, so 30 failed logins across runs within 15 minutes lock that IP (five lock
an account); restarting the backend clears it.

## How it works

**Authentication.** Session cookie plus CSRF token, for a frontend on the same origin:

1. `GET /api/auth/csrf` sets a readable `XSRF-TOKEN` cookie.
2. Every `POST`/`PUT`/`DELETE`, login included, sends that value in the `X-XSRF-TOKEN` header.
3. `POST /api/auth/login` with `{"email", "password"}` starts the session (`JSESSIONID`) and
   renews the CSRF token.

Five failed logins for one account, or 30 from one IP, within 15 minutes lock that account or IP
for 15 minutes (`429 LOGIN_LOCKED` with `Retry-After`), whether or not the account exists. The IP
limit is higher because a whole campus network can share one address; [DESIGN.md](docs/DESIGN.md#trade-off-why-the-ip-limit-is-higher-than-the-account-limit)
explains the trade-off. The counters
live in memory: fine for one backend instance, but several instances would need a shared store.

**Errors.** For example `{"status": 401, "code": "INVALID_CREDENTIALS", "detail": "Invalid email
or password"}`. In the frontend, `src/lib/api.ts` handles the CSRF token and turns every failure
(backend error, unexpected response, server unreachable) into one `ApiError`, so forms show field
errors at the right field.

**Configuration.** The campus time zone, opening hours, booking grid and weekly limits are backend
settings (`raumplaner.*` in `application.yml`). The frontend loads them from the public
`GET /api/config` and keeps no copy.

## Origin

This is a rebuild of a university team project, a room booking system written with Jersey and JPA
by George Atallah, Tim Leuthardt, Iheb Abbassi and Jacob Hanika. The domain model and the
booking rules come from that project and are used with the team's permission. The architecture
and the code are new; the rebuild also fixes that project's known problems: plain-text passwords,
a shared `EntityManager`, inconsistent error responses and a conflict check that was not safe
under concurrent requests. See [docs/DESIGN.md](docs/DESIGN.md#origin) for what was carried over
and what changed.

## License

[MIT](LICENSE) © 2026 George Atallah
