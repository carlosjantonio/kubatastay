# Browser tests

These use the site the way people do, in a real browser, with the real backend, PostgreSQL and a mail catcher. Everything is started empty on its own ports and removed afterwards, so your development data and the test server are never touched.

Requirements: Java 25, Node 22+, Docker running, Google Chrome.

First time:

```bash
npm --prefix frontend ci && npm --prefix e2e ci
```

Run everything:

```bash
npm --prefix e2e test
```

Inside `e2e/`: `npx playwright test booking` runs one file, `npm run test:ui` shows the tests step by step, and `npm run report` opens the last report, with a screenshot and a recording ("trace") of every failure.

## What is covered

| File | What it tests |
| --- | --- |
| `auth` | Sign-up as guest, owner and manager, SMS code, login, logout, going back to the page someone wanted |
| `account` | Name, language, email, phone and password |
| `home`, `search` | Languages, photos of Angola, search by place, dates, guests, type and price, pages, map |
| `verification` | Sending documents, an admin refusing and approving them |
| `listings` | Creating, reviewing, refusing, pausing and deleting listings; rooms and photos |
| `calendar`, `stay` | Prices, closed nights, totals, minimum stay, WhatsApp button |
| `booking` | From visitor to confirmed booking, decline, withdraw, cancel, arrival, no-show, expiry, double booking, bookings by WhatsApp |
| `messages` | Chat, unread counts, earlier messages, the email about an unread message |
| `reviews`, `problems` | Hidden and public reviews, replies, removal; reporting and settling a problem |
| `dashboard`, `admin` | What an owner has to do, free trial, admin search, email settings |
| `access` | Who may see what: visitors, guests, owners and admins |
| `phone` | The menu, a booking, and that no page is wider than a phone |

Emails are checked in the mail catcher. There is no SMS provider yet, so codes are read from the backend's log (`.work/backend.log`).

## Adding a test

- `support/world.ts` makes people, listings and bookings through the API. Every test makes its own, because they run at the same time on one database.
- Take texts from `t('booking.confirm')`, not from the screen, so rewording a translation breaks nothing.
- `as(person)` opens a browser where that person is signed in.
- A test also fails when a page throws an error nobody handled.
