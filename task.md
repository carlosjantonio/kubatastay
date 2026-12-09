# Phase 1 tasks

Build order for the Kubata Stay MVP. Full scope is in the [product plan](https://claude.ai/artifact/MXjmkqfCsyrxeqzzNkAENY). Guests pay the owner on arrival; paid owner subscriptions with Multicaixa Express come in phase 2.

## How to update this file

- Take the first unchecked task unless told otherwise. Work on a branch named `task/<number>-<short-name>`.
- A task is done when its scope below works end to end, backend tests pass (`cd backend && ./mvnw verify`) and the frontend builds (`cd frontend && npm run build`).
- When done, change `[ ]` to `[x]` and add a line under the task: `Done YYYY-MM-DD: <one line on what landed and anything left out>`.
- Anything left out goes under **Follow-ups** at the end, not in the task's scope.

## Tasks

- [ ] **1. Accounts and login**
  Register and sign in with email or phone and a password; JWT for the API. Roles: guest, host, property manager, admin (admin is never self-registered). Guests verify their phone with an SMS code.

- [ ] **2. Property listings**
  Owners create properties (hotel, guesthouse, home) with photos, description, amenities, house rules, location and cancellation policy (Flexible, Moderate, Strict); hotels add room types with a count. Admin approval before a listing goes live.

- [ ] **3. Calendar and pricing**
  Availability calendar per unit or room type; base price per night, weekend price, minimum stay, cleaning fee. Prices in kwanza (AOA).

- [ ] **4. Search**
  By city or neighbourhood, dates, guests, type (room or whole home) and price; list view and map view.

- [ ] **5. Booking requests with confirmation emails**
  Guest requests to book; the owner confirms or declines in the app; confirmation email to guest and owner. Unanswered requests expire after 24 hours and the guest is emailed. States: requested, confirmed, checked in, completed, declined, expired, no-show, cancelled. No double booking (date-range exclusion constraint). Owners can log WhatsApp or phone bookings themselves.

- [ ] **6. WhatsApp button**
  "Book on WhatsApp" on each listing opens a chat with the owner and a pre-filled message.

- [ ] **7. In-app messaging**
  Chat between guest and host about a listing or booking.

- [ ] **8. Reviews**
  Two-way reviews after a completed stay, 1 to 5 stars plus text, 14-day window, hidden until both submit or the window closes. Host can post one public reply.

- [ ] **9. Host dashboard**
  Owner's bookings, requests waiting for an answer, and their free trial or subscription status.

- [ ] **10. Admin**
  Approve listings, verify hosts (ID and proof of right to rent), oversee bookings, handle disputes, manage plans and trials.

- [ ] **11. Flutter app for Android and iOS**
  Native app on the same API, built last. Replaces the installable web app (PWA) idea.

## Follow-ups
