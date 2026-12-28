# Kubata Stay

Booking platform for hotels, guesthouses and short-stay homes in Angola. Owners list rooms and homes, set prices and confirm requests in the app; guests pay the owner on arrival. Portuguese (pt-AO) first, English second.

## Structure

```
backend/    Java 25 + Spring Boot 4.2 REST API (Maven)
frontend/   React + TypeScript (Vite), pt-AO and en
docs/       Product and technical notes
e2e/        Browser tests of the whole app (Playwright)
compose.yaml  PostgreSQL 18 and Mailpit for local development
```

Backend modules live under `backend/src/main/java/ao/kubatastay/`, one package per feature:
`auth`, `user`, `property`, `availability`, `search`, `booking`, `review`, `messaging`, `subscription`, `verification`, `dispute`, `notification`, `admin`, `common`.
Database migrations are in `backend/src/main/resources/db/migration` (Flyway).

Frontend features live under `frontend/src/features/` (`search`, `listing`, `booking`, `host`, `admin`, `auth`); shared code is in `frontend/src/shared/`, translations in `frontend/src/locales/`.

## Run locally

Requirements: Java 25, Node 22+, Docker.

```bash
docker compose up -d
```

If port 5432 is already taken, run `POSTGRES_PORT=5433 docker compose up -d` and start the backend with `DB_URL=jdbc:postgresql://localhost:5433/kubatastay`.

```bash
cd backend && ./mvnw spring-boot:run
```

```bash
cd frontend && npm install && npm run dev
```

The app runs at http://localhost:5173, the API at http://localhost:8080 (`GET /api/v1/public/ping`), and captured emails at http://localhost:8025.

## Accounts

- `POST /api/v1/auth/register` and `POST /api/v1/auth/login` (email or phone) return a JWT; send it as `Authorization: Bearer <token>`.
- `GET /api/v1/me` returns the signed-in user. `POST /api/v1/me/phone/send-code` and `POST /api/v1/me/phone/verify` confirm the phone by SMS.
- No SMS provider is set up yet: in development the code is written to the backend log ("SMS not sent").
- Admins cannot sign up. Set `ADMIN_EMAIL`, `ADMIN_PHONE` and `ADMIN_PASSWORD` (12+ characters) to create the first admin on startup.
- Set `JWT_SECRET` (32+ bytes) outside development.
- `/account` lets people change their name, email language, email, phone and password (`PUT /api/v1/me/profile`, `/email`, `/phone`, `/password`). Email, phone and password need the current password, and each change is confirmed by email; the email change goes to the old address. A new phone has to be confirmed by SMS again. Owners whose ID an admin approved can't change their own name. Admin passwords need 12+ characters.

## Listings

- Owners (`HOST` or `PROPERTY_MANAGER`) manage listings under `/api/v1/host/properties`: create a draft, add room types (hotels and guesthouses), upload photos, then `POST /{id}/submit`.
- Admins review them under `/api/v1/admin/properties` (`/approve`, `/reject` with a reason, `/pause` and `/resume` for live ones). Approval needs a verified owner.
- `GET /api/v1/public/properties/{id}` shows live listings; photos are served from `/api/v1/public/photos/{id}`.
- Photos are stored on disk in `PHOTO_DIR` (default `./data/photos`).

## Calendar and prices

- Prices are whole kwanza, set per room type, or once for a whole home (leave out `roomTypeId`).
- Owners: `PUT /api/v1/host/properties/{id}/pricing` sets the normal prices, `GET .../calendar?from=&to=` reads nights, `PUT .../calendar` changes a range of nights (`SET_PRICE`, `SET_AVAILABILITY`, `RESET`).
- Guests, live listings only: `GET /api/v1/public/properties/{id}/calendar?from=&to=` and `/quote?roomTypeId=&checkIn=&checkOut=&rooms=&guests=`.
- The weekend price applies to Friday and Saturday nights. "Today" is the date in Luanda.

## Search

- `GET /api/v1/public/search` finds live listings. All parameters are optional: `q` (city, neighbourhood or province, commas between parts), `checkIn` and `checkOut` (both or neither), `guests`, `type` (`ROOM` or `HOME`), `minPrice` and `maxPrice` (per night, for all rooms the guests need), `page`, `size`.
- The map uses Leaflet with OpenStreetMap's public tiles and needs internet access. Pins are rounded to about 1 km.

## Bookings

- A guest's request (`POST /api/v1/bookings`) holds no rooms. When the owner confirms, the rooms leave the calendar. The table `booked_rooms` has an exclusion constraint, so PostgreSQL itself refuses two stays in one room on the same night.
- Unanswered requests lapse after `kubatastay.booking.request-expiry-hours` (24), or at the end of the arrival day if that comes first. A job checks every minute.
- The guest sees the address and the owner's phone, and the owner the guest's, only once the booking is confirmed.
- Owners write down WhatsApp and phone bookings with `POST /api/v1/host/properties/{id}/bookings`.
- "Book on WhatsApp" uses the listing's own `whatsapp` number, which is public. Such a booking is only known to the app once the owner writes it down.
- Emails are sent in the background after the change is saved. Set `MAIL_HOST`, `MAIL_PORT` and `MAIL_FROM` outside development. The texts are in `backend/src/main/resources/i18n/`.

## Messages

- A guest and an owner share one conversation per listing (`/api/v1/conversations`). Guests start it from a live listing and need a verified phone; either side can open it from a booking.
- Open chats check for new messages every 4 seconds. A message unread for `MESSAGE_EMAIL_DELAY` (2 minutes) causes one email, and no further ones until the reader opens the chat.

## Reviews

- For 14 days after a stay is completed, the guest reviews the stay and the owner reviews the guest. Reviews stay hidden until both are written or the 14 days are over, and cannot be changed.
- The database view `visible_reviews` decides what others may see. Read from it, never from the `reviews` table, for anything shown to other people.

## Free trial

Every owner gets `kubatastay.subscription.trial-months` (3) free months from the day their first listing goes live (`owner_trials`). The dashboard shows what is left, and the numbers future plans will be limited by. Nothing is blocked when it ends.

## Admin

- **Documents:** owners send an ID (BI or passport) and proof that they may rent the place out to `/api/v1/host/verification`. Nothing goes live before an admin approves both. The files are in `DOCUMENT_DIR` (default `./data/documents`), which must stay private; only admins can open them, every look is logged, and rejected ones are deleted.
- **Problems:** guests report one on the day of arrival or the day after. The owner and all admins get an email, an admin can pause the listing meanwhile, and the decision goes to both sides.
- **Pausing** hides a listing and stops new confirmations. Bookings that are already confirmed stay.
- **Also:** search all bookings and owners, move the end of an owner's free trial, and remove reviews that break the rules (the listing says how many were removed).

## Tests

Quick tests with mocks, no database or Docker needed:

```bash
cd backend && ./mvnw test -DexcludedGroups=db
```

All tests, including the ones tagged `db` that start PostgreSQL 18 with Testcontainers (Docker must be running):

```bash
cd backend && ./mvnw verify
```

Frontend logic and translations, in under a second:

```bash
cd frontend && npm test
```

The whole app in a real browser, with its own empty database and mail catcher (Docker must be running). See [e2e/README.md](e2e/README.md):

```bash
cd e2e && npm ci && npm test
```

GitHub runs all of them on every pull request, and again on `main` after a merge (`.github/workflows/tests.yml`). When a browser test fails, the run's page has a `browser-report` to download: `npx playwright show-report <folder>` shows what happened.
