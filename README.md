# Kubata Stay

Booking platform for hotels, guesthouses and short-stay homes in Angola. Owners list rooms and homes, set prices and confirm requests in the app; guests pay the owner on arrival. Portuguese (pt-AO) first, English second.

## Structure

```
backend/    Java 25 + Spring Boot 4.2 REST API (Maven)
frontend/   React + TypeScript (Vite), pt-AO and en
docs/       Product and technical notes
compose.yaml  PostgreSQL 18 and Mailpit for local development
```

Backend modules live under `backend/src/main/java/ao/kubatastay/`, one package per feature:
`auth`, `user`, `property`, `availability`, `booking`, `review`, `messaging`, `subscription`, `notification`, `admin`, `common`.
Database migrations are in `backend/src/main/resources/db/migration` (Flyway).

Frontend features live under `frontend/src/features/` (`search`, `listing`, `booking`, `host`, `admin`, `auth`); shared code is in `frontend/src/shared/`, translations in `frontend/src/locales/`.

## Run locally

Requirements: Java 25, Node 22+, Docker.

```bash
docker compose up -d
```

```bash
cd backend && ./mvnw spring-boot:run
```

```bash
cd frontend && npm install && npm run dev
```

The app runs at http://localhost:5173, the API at http://localhost:8080 (`GET /api/v1/public/ping`), and captured emails at http://localhost:8025.

## Tests

```bash
cd backend && ./mvnw verify
```

Backend tests start PostgreSQL 18 with Testcontainers, so Docker must be running.
