# Raumplaner – Design

A room booking system for a university: find a free room, book it, see the week at a glance.
Spring Boot (Java 21) + PostgreSQL backend, Next.js frontend, Docker Compose.

## Origin

The domain model and business rules come from an earlier team project (Jersey/JPA) by George
Atallah, Tim Leuthardt, Iheb Abbassi and Jacob Hanika, used here with the team's permission. The architecture is new, and it avoids that project's known problems:
plain-text passwords, a shared `EntityManager`, inconsistent error responses and a conflict check
that was not safe under concurrent requests.

| Carried over | Changed |
|---|---|
| Entities: User, Room, Equipment (was Material), Booking (was Reservation) | No separate TimeSlot table: start/end live on the booking |
| Rules: max. 4h per booking, not in the past, end after start, weekly limit per role (student 5, staff 20, admin unlimited), students may only book seminar rooms, attendees must fit the capacity, only owner or admin may cancel | Professor → Staff. Recurring bookings and PDF analytics are not part of the MVP |

## Data model (PostgreSQL, Flyway migrations)

```
users           id, email (citext, unique), password_hash (BCrypt), display_name,
                role STUDENT|STAFF|ADMIN, created_at
rooms           id, name (unique), building, capacity CHECK > 0, type LECTURE|SEMINAR|LAB,
                active (soft delete), created_at, updated_at
equipment       id, code (unique, e.g. PROJECTOR), name
room_equipment  room_id, equipment_id, quantity            PK (room_id, equipment_id)
bookings        id, room_id, user_id, title, attendees, start_at, end_at (timestamptz),
                period tstzrange GENERATED ALWAYS AS (tstzrange(start_at, end_at, '[)')) STORED,
                status ACTIVE|CANCELLED, created_at, cancelled_at
                CHECK (start_at < end_at)
                EXCLUDE USING gist (room_id WITH =, period WITH &&) WHERE (status = 'ACTIVE')
```

- **Overlaps are rejected by the database.** The `EXCLUDE` constraint (with `btree_gist`) blocks
  overlapping active bookings for the same room even when requests arrive at the same moment.
  The API maps SQLSTATE `23P01` to `409 BOOKING_CONFLICT`.
- **Back-to-back bookings are allowed:** ranges are half-open (`[)`), so 10:00–11:00 and
  11:00–12:00 do not overlap.
- **Cancelled bookings are kept** as history; their slot can be booked again.
- **Rooms are never deleted**, only deactivated, so past bookings keep their room. Deactivated rooms
  are invisible to non-admins. Room names are unique ignoring case (unique index on `lower(name)`).
- **Equipment** is reference data seeded by a migration; it is not editable through the API.
- **Weekly limit under concurrency:** a per-user transaction lock (`pg_advisory_xact_lock(user_id)`)
  is held while the limit is checked and the booking inserted.
- **Deactivating a room with upcoming bookings is refused** (`409 ROOM_HAS_FUTURE_BOOKINGS`); the
  admin cancels them first. To make this race-free, creating a booking locks the room row with
  `FOR SHARE` and deactivating (or editing) a room locks it with `FOR UPDATE`. Bookings of one room
  therefore don't block each other, but a deactivation waits for bookings in progress (and then
  counts them), and a booking waits for a deactivation in progress (and then sees an inactive room).
- **Booking rules** (ported from the earlier project): end after start, not in the past, at most
  4 hours, on the 15-minute grid, within opening hours on one day, attendees ≤ capacity (attendees
  include the person booking), students only in seminar rooms, at most 5 (student) / 20 (staff)
  active bookings per campus week (Monday–Sunday); admins have no limit. Each rule violation has its
  own error code (e.g. `422 WEEKLY_LIMIT_REACHED`). Limits and hours are configurable.
- **Time:** stored in UTC. Week view and opening hours use the campus time zone (`Europe/Berlin`,
  configurable). Bookings start and end on 15-minute steps between 07:00 and 22:00 (configurable).

## API

All errors use **RFC 9457 Problem Details** plus `code` and, for validation errors, `errors`:

```json
{ "type": "about:blank", "title": "Booking conflict", "status": 409,
  "detail": "Room A-101 is already booked 10:00–11:00", "code": "BOOKING_CONFLICT",
  "errors": [ { "field": "attendees", "message": "must be ≤ 30" } ] }
```

| Method | Path | Access |
|---|---|---|
| POST | `/api/auth/register` (always creates a STUDENT) | public |
| POST | `/api/auth/login` · `/api/auth/logout` – 5 failed logins for one account, or 30 from one IP, within 15 min lock it for 15 min (429 `LOGIN_LOCKED`, `Retry-After`) | public / logged in |
| GET | `/api/auth/me` | logged in |
| GET | `/api/auth/csrf` – sets the `XSRF-TOKEN` cookie, returns header name and token | public |
| GET | `/api/rooms?date=&from=&to=&minCapacity=&equipment=PROJECTOR,WHITEBOARD&type=` – active rooms; all filters optional; `date`+`from`+`to` (campus time, `HH:mm`) go together and keep only rooms free in that window; equipment = must have all | logged in |
| GET | `/api/rooms/{id}` · `/api/equipment` | logged in |
| GET | `/api/config` – campus time zone, opening hours, slot size, max duration, weekly limits (the frontend keeps no copy of these) | public |
| GET | `/api/rooms/{id}/week?start=YYYY-MM-DD` – the Monday–Sunday campus week containing `start` (default: this week); for other people's bookings only the times are shown, unless admin | logged in |
| POST | `/api/bookings` | logged in |
| GET | `/api/bookings/mine?scope=upcoming\|past` | logged in |
| DELETE | `/api/bookings/{id}` (cancel) | owner or admin |
| GET | `/api/admin/rooms` – all rooms, including deactivated ones | admin |
| POST/PUT/DELETE | `/api/admin/rooms[/{id}]` (PUT replaces all fields incl. equipment; DELETE = deactivate) | admin |
| POST | `/api/admin/rooms/{id}/reactivate` | admin |
| GET | `/actuator/health` – inside the Compose network only; the proxy does not forward it | public |

## Authentication

- Spring Security, BCrypt (cost 12).
- Session cookie (HttpOnly, SameSite=Lax) with Spring's cookie-based CSRF token.
- Next.js proxies `/api/*` to the backend, so the browser sees one origin and no CORS is needed.
- Roles are enforced in URL rules and `@PreAuthorize`; ownership is checked in the service layer.
- Login rate limiting: 5 failed attempts for one account, or 30 from one client IP, within 15
  minutes lock that account or IP for 15 minutes, even for the correct password, and for unknown
  accounts alike (so the lock reveals nothing). A success clears the account's counter, not the
  IP's. In memory, so per backend instance and reset by a restart. The client IP comes from
  `X-Real-IP`, which the nginx proxy overwrites and the backend trusts only from internal
  addresses. The limits are settings (`raumplaner.login.*`).

### Trade-off: why the IP limit is higher than the account limit

On a campus, hundreds of people can share one public IP (eduroam, the library, a NAT). With 5 per
IP, five mistyped passwords anywhere on that network would lock everyone there out for 15
minutes, and anyone could do that on purpose. So the two limits do different jobs:

- **Per account (5):** stops guessing one person's password. Five guesses per 15 minutes is about
  480 a day, far too few for any reasonable password. The cost: anyone who knows an email address
  can lock that account for 15 minutes by failing five times. It unlocks by itself, there is no
  admin step, and the attacker has to keep it up to keep the person out.
- **Per IP (30):** stops trying many accounts from one place (password spraying), e.g. one common
  password against every account. 30 allows about six people on one network to each mistype their
  password four times in 15 minutes without anyone being locked out. The cost: an attacker on a
  single IP gets 30 guesses per 15 minutes spread over different accounts, and an attacker with
  many IPs (a botnet) is only slowed down by the account limit.

Stronger protection would need things beyond this project's scope: CAPTCHAs or growing delays
instead of hard locks, checking passwords against breach lists, or single sign-on through the
university's identity provider, which would replace this login entirely.
- Demo data (users for each role, five rooms, a few bookings) is seeded only when
  `SEED_DEMO_DATA=true`; the demo password comes from the environment.

## Project structure

```
raumplaner/
├─ backend/    Spring Boot, Maven, Java 21, package-by-feature
│   └─ src/main/java/dev/raumplaner/{auth,user,room,booking,demo,common/{error,config,validation}}
│      src/main/resources/db/migration/V*__*.sql
├─ frontend/   Next.js (App Router, TypeScript, Tailwind)
│   ├─ src/app/{login,register,rooms/[id],bookings,admin/rooms}
│   ├─ src/{components,lib}
│   └─ e2e/    Playwright smoke tests
├─ deploy/nginx.conf   the single entry point in Compose: /api/* → backend, the rest → frontend
├─ docker-compose.yml · .env.example · README.md · LICENSE · docs/ · .github/workflows/ci.yml
```

## Testing

- Backend: JUnit 5 with Testcontainers PostgreSQL (H2 cannot run the `EXCLUDE` constraint).
- Frontend: Vitest + Testing Library.
- End to end: Playwright smoke tests against the full Compose stack, also in CI.

## Milestones

| # | Milestone | Done when |
|---|---|---|
| M0 | Skeleton: monorepo, Boot app with Flyway and health check, Postgres in Compose, Next.js shell, CI | Context test on Testcontainers passes; frontend builds and its test passes |
| M1 | Errors and auth: Problem Details, validation, users, BCrypt, register/login/logout/me, CSRF, roles, demo seed | Hashed passwords, 401/403/400 behaviour tested |
| M2 | Rooms and equipment, admin room management | Admin CRUD, 403 for non-admins, 409 for duplicate names |
| M3 | Bookings with EXCLUDE constraint, ported rules, create/cancel/mine | Rule tests pass; 20 parallel requests for one slot → exactly 1 succeeds |
| M4 | Free-room search and week view API | Filter, edge and DST-week tests |
| M5 | Frontend auth: login/register, role-aware navigation, API client, error display | Component tests |
| M6 | Frontend search, week view, booking form | Component tests |
| M7 | Frontend "my bookings" and admin room screens | Component tests |
| M8 | Full stack in Compose behind nginx, seed data, login rate limiting, Playwright smoke tests (also in CI), README, license | `docker compose up` works; e2e passes |
