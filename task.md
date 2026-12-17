# Phase 1 tasks

Build order for the Kubata Stay MVP. Full scope is in the [product plan](https://claude.ai/artifact/MXjmkqfCsyrxeqzzNkAENY). Guests pay the owner on arrival; paid owner subscriptions with Multicaixa Express come in phase 2.

## How to update this file

- Take the first unchecked task unless told otherwise. Work on a branch named `task/<number>-<short-name>`.
- A task is done when its scope below works end to end, backend tests pass (mock tests: `cd backend && ./mvnw test -DexcludedGroups=db`; all tests: `./mvnw verify`, needs Docker) and the frontend builds (`cd frontend && npm run build`).
- When done, change `[ ]` to `[x]` and add a line under the task: `Done YYYY-MM-DD: <one line on what landed and anything left out>`.
- Anything left out goes under **Follow-ups** at the end, not in the task's scope.

## Tasks

- [x] **1. Accounts and login**
  Register and sign in with email or phone and a password; JWT for the API. Roles: guest, host, property manager, admin (admin is never self-registered). Guests verify their phone with an SMS code.
  Done 2026-12-09: register, login, /me, SMS phone verification (6-digit code, 10 min, 5 tries), first admin from env vars; sign-up, login and verify pages in pt-AO and en. 41 backend tests (31 mock, 10 with database). SMS provider and password reset are follow-ups.

- [x] **2. Property listings**
  Owners create properties (hotel, guesthouse, home) with photos, description, amenities, house rules, location and cancellation policy (Flexible, Moderate, Strict); hotels add room types with a count. Admin approval before a listing goes live.
  Done 2026-12-09: draft → in review → live (or rejected with a reason) flow; room types for hotels and guesthouses; 3 to 20 photos (JPEG/PNG/WebP, 10 MB, checked by content) on local disk; 17 amenities; public page hides the street address and rounds the map pin to about 1 km. Owner editor, admin review page and public listing page. 77 backend tests (65 mock, 12 with database).

- [x] **3. Calendar and pricing**
  Availability calendar per unit or room type; base price per night, weekend price, minimum stay, cleaning fee. Prices in kwanza (AOA).
  Done 2026-12-10: prices per room type or whole home (base, Friday and Saturday, minimum stay, cleaning fee once per stay); special prices, closed nights and rooms for sale per night, up to two years ahead; owner calendar page; guests see free nights and the total for their dates on the listing. 98 backend tests (84 mock, 14 with database). Bookings do not take rooms off the calendar until task 5.

- [x] **4. Search**
  By city or neighbourhood, dates, guests, type (room or whole home) and price; list view and map view.
  Done 2026-12-10: search by place (accents and case ignored), dates, guests, room or whole home, and price per night; cheapest first, 20 per page; works out how many rooms a group needs and shows the total for the dates; list and map (Leaflet with OpenStreetMap); the search lives in the address bar and carries its dates and guests to the listing. 110 backend tests (92 mock, 18 with database).

- [x] **5. Booking requests with confirmation emails**
  Guest requests to book; the owner confirms or declines in the app; confirmation email to guest and owner. Unanswered requests expire after 24 hours and the guest is emailed. States: requested, confirmed, checked in, completed, declined, expired, no-show, cancelled. No double booking (date-range exclusion constraint). Owners can log WhatsApp or phone bookings themselves.
  Done 2026-12-10: request from the listing page (sign-up and phone check on the way keep the chosen stay); owners confirm, decline, cancel, check in, mark no-shows and end stays; requests lapse after 24 hours or at the end of the arrival day, whichever is first; emails in the background for each step; address and phone numbers shared only once confirmed; confirmed stays leave the calendar and search; PostgreSQL refuses two stays in one room. Pages for guests and owners. 141 backend tests (117 mock, 24 with database).

- [x] **6. WhatsApp button**
  "Book on WhatsApp" on each listing opens a chat with the owner and a pre-filled message.
  Done 2026-12-10: optional WhatsApp number per listing, filled in with the owner's phone on new listings and checked for a valid format; without one there is no button. The message names the listing, room, dates, guests and total chosen so far, and links to the listing. No account needed. 142 backend tests (118 mock, 24 with database).

- [x] **7. In-app messaging**
  Chat between guest and host about a listing or booking.
  Done 2026-12-10: one conversation per guest and listing, opened from the listing (phone check first) or from a booking by either side; bookings shown on top; new messages appear within a few seconds on an open chat; unread count in the menu; one email when a message stays unread for 2 minutes, and no more until it is read. 155 backend tests (127 mock, 28 with database).

- [x] **8. Reviews**
  Two-way reviews after a completed stay, 1 to 5 stars plus text, 14-day window, hidden until both submit or the window closes. Host can post one public reply.
  Done 2026-12-10: guest and owner review each other for 14 days after check-out, from the booking; neither sees the other's review until both have written or the time is up; the owner replies once in public; ratings show on the listing and in search, and owners see how other owners rated a guest who asks for a room; both get an email inviting them to review. 169 backend tests (136 mock, 33 with database).

- [x] **9. Host dashboard**
  Owner's bookings, requests waiting for an answer, and their free trial or subscription status.
  Done 2026-12-10: dashboard with requests to answer (first to lapse on top), today's arrivals and departures, who is staying and who comes in the next 7 days, all answered in place; guests to review; listings; a 3-month free trial that starts with the owner's first live listing, with days left, live listings and bookings confirmed this month. Nothing is blocked when a trial ends, because paid plans come in phase 2. 175 backend tests (140 mock, 35 with database).

- [x] **10. Admin**
  Approve listings, verify hosts (ID and proof of right to rent), oversee bookings, handle disputes, manage plans and trials.
  Done 2026-12-10: owners send an ID and proof of right to rent, and no listing goes live before an admin approves them; guests report a problem on the arrival day or the day after, and an admin can pause the listing and sends the decision to both sides; search over all bookings and owners; free trials can be moved; reviews that break the rules can be removed with a visible note. Managing paid plans waits for phase 2, when they exist. 195 backend tests (156 mock, 39 with database).

- [ ] **11. Flutter app for Android and iOS**
  Native app on the same API, built last. Replaces the installable web app (PWA) idea.

## Follow-ups

- Pick an SMS provider for Angola and replace the logging SmsSender (task 1).
- Password reset by email or SMS (task 1).
- Refresh tokens, needed for the Flutter app (task 1, before task 11). Tokens currently last 7 days.
- Rate-limit login and registration attempts per IP (task 1).
- Move photos to S3-compatible storage and resize them for slow networks (task 2).
- Decide whether edits to a live listing go back to review; today they stay live (task 2).
- Adding or removing a room type or photo in the listing editor discards unsaved changes in the form above it (task 2).
- Listings can go live without prices; guests then see "no prices yet". Decide whether prices are required before review (task 3).
- Choose a map tile provider before launch; OpenStreetMap's public tiles are for light use only (task 4).
- Group map pins that overlap (task 4).
- Search prices every live listing in the chosen place on each request; move that into SQL if it gets slow with thousands of listings (task 4).
- Let owners pick their location on a map instead of typing coordinates; listings without them are missing from the map (task 4).
- Pick an email provider and sending domain before launch; emails go to Mailpit for now (task 5).
- An email that fails to send is only logged; add retries (task 5).
- The site's language doesn't follow the account's email language after login; people switch it in the header (account settings).
- Changing the password doesn't end sessions on other devices; their tokens work until they expire (account settings).
- A booking keeps the guest's phone and email from when it was made, so the owner doesn't see a phone or email the guest changed later (account settings).
- Listings made before task 6 have no WhatsApp number until their owner adds one (task 6).
- Email owners before their free trial ends, once there are plans to choose (task 9, phase 2).
- Enforce the plan limits (confirmed bookings per month, number of listings) when paid plans arrive (task 9, phase 2).
- Decide how long to keep approved ID documents, and encrypt them where they are stored, before launch (task 10).
- Owners whose listings went live before task 10 were never asked for documents; only their next listing needs them (task 10).
- Let owners send new documents when their ID expires or they add a place with different papers; one approval covers all their listings today (task 10).
- Keep a history of admin decisions; only the latest one is stored (task 10).
- Let people block or report someone in a chat, and limit how many messages one person can send (task 7, before launch).
- Open chats ask the server for news every 4 seconds; move to push (WebSocket or server-sent events) if many people chat at once (task 7).
- Cancelling ignores the cancellation policy, because nothing is paid through the app yet (task 5).
