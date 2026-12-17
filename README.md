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
  ./mvnw spring-boot:run          # API on :8080

cd ../frontend
npm ci
npm run dev                       # UI on :3000, proxies /api/* to :8080
```

## Tests

```bash
cd backend && ./mvnw verify       # needs Docker running (Testcontainers starts PostgreSQL)
cd frontend && npm test
```
