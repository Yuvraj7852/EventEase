# Event Ticket Booking System

A REST API (Java 17 + Spring Boot + MySQL) with a React + Tailwind frontend where users
find events and book tickets, and admins manage events.

The hard part of this project is **correctness when seats are limited**: never sell more
tickets than exist, never create a duplicate booking on a double click, and never give
seats back twice.

> **AI disclosure.** The code, tests and documents in this folder were generated with an AI
> assistant (Lovable) in a single session, on 12 Dec 2026, from the prompt in `prompts/`.
> Tests and code were written in the same session; the project does **not** have a
> step-by-step Red → Green → Refactor commit history. Please read `prompts/README.md`
> before submitting.

## What is inside

```
backend/     Spring Boot API (controller, service, repository, entity, dto, security, exception)
frontend/    React + Tailwind app (Vite)
docs/        schema.sql, API.md, TEST_REPORT.md, INTERVIEW_NOTES.md
prompts/     AI conversation export goes here
```

## Features

| Area | What it does |
|---|---|
| Accounts | Register, log in, JWT token, USER, STAFF, and ADMIN roles |
| Events | Admin creates, updates, deletes with categories; anyone searches upcoming events with category/price/date filters |
| Booking | Book 1–10 tickets via dedicated detail & checkout pages; blocked when seats are short or event has started |
| Overselling | Database row lock (`SELECT ... FOR UPDATE`) inside one transaction |
| Double click / retry | `Idempotency-Key` header; the same request returns the first booking |
| Cancellation | Owner only, before the event starts, seats restored and tickets cancelled atomically |
| Price snapshot | The booking stores the ticket price at booking time |
| Reference | Unique reference such as `BK-488BF0C753` and payment reference `PAY-...` |
| Audit history | A record for each booking, payment, retry, failure, expiry, cancellation, and gate check-in |
| Admin dashboard | Verified revenue KPIs, cash pending totals, event-wise sales & check-in stats, user/staff roles, payment toggles |
| Payments & holds | `PAYMENTS_ENABLED=true` default: Admin-toggled UPI (manual UTR verification or Razorpay gateway/webhook) & Cash on Booking |
| QR tickets & gate | Individual `TK-...` HMAC-signed QR ticket per attendee; single-ticket check-in & wrong-event detection |

## Run the backend

You need Java 17, Maven and MySQL 8.

```bash
cd backend

# 1. Settings (see .env.example). JWT_SECRET is required and must be 32+ characters.
export DB_URL="jdbc:mysql://localhost:3306/ticket_booking?createDatabaseIfNotExist=true&serverTimezone=UTC"
export DB_USERNAME=root
export DB_PASSWORD=your-mysql-password
export JWT_SECRET="replace-with-a-long-random-string-of-at-least-32-characters"
export ADMIN_EMAIL=admin@example.com      # optional: creates the first admin at startup
export ADMIN_PASSWORD=choose-a-strong-password
export PAYMENTS_ENABLED=false             # flip to true after running docs/migration_payments.sql
export UPI_ID=                            # optional seed UPI VPA (e.g. events@okaxis)
export UPI_PAYEE_NAME=                    # optional seed payee name
export UPI_HOLD_MINUTES=15                # default 15
export CASH_HOLD_HOURS=24                 # default 24 (capped at event start)
export VERIFY_HOLD_HOURS=24               # default 24 after UTR submission
export EXPIRY_JOB_ENABLED=true            # default true (set false in tests)

# 2. Start
mvn spring-boot:run
```

The API runs on `http://localhost:8080`. Tables are created automatically.
On Windows PowerShell use `$env:JWT_SECRET="..."` instead of `export`.

## Run the frontend

You need Node.js 18+.

```bash
cd frontend
npm install
npm run dev        # opens on http://localhost:5173
```

If the backend is not on port 8080, copy `.env.example` to `.env` and change `VITE_API_URL`.

## Run the tests

```bash
cd backend
mvn test
```

Tests use an in-memory H2 database in MySQL mode, so no setup is needed.
To run the same tests on real MySQL:

```bash
DB_URL="jdbc:mysql://localhost:3306/ticket_test" DB_USERNAME=root DB_PASSWORD=... mvn test
```

(Create the empty `ticket_test` database first. The tests drop and recreate its tables.)

See `docs/TEST_REPORT.md` for the results of the runs that were actually executed.

## Main design decisions

- **Pessimistic lock on the event row.** Booking, cancelling and capacity changes all lock
  the event row first, so they happen one at a time per event. Simple to reason about and
  correct. The alternative (optimistic locking with `@Version`) needs retry code and makes
  many users fail and retry when a popular event opens.
- **Seat counter on the event** (`available_seats`), not one row per seat, because users do
  not choose specific seats.
- **Idempotency key stored on the booking** with a unique constraint on
  `(user_id, idempotency_key)`. No extra table is needed, and the database is the final guard.
- **Money is `BigDecimal` / `DECIMAL(10,2)`**, never `double`.
- **Roles come from the JWT**; registration can never create an admin.

## Production deployment & rollback (Payments & QR Tickets)

1. **Back up** the production MySQL database.
2. Run [`docs/migration_payments.sql`](docs/migration_payments.sql) on production (converts `status`/`action` enums to `VARCHAR(30)`, adds nullable payment/ticket columns and unique indexes, creates `app_settings`, and backfills legacy `CONFIRMED` rows).
3. Deploy the backend with `PAYMENTS_ENABLED=false` and verify the existing site works as before.
4. Deploy the frontend (includes `vercel.json` SPA rewrites; works seamlessly with the flag off).
5. Log in as Admin, open **Payments**, and set your **UPI ID** and **Payee name**.
6. Set `PAYMENTS_ENABLED=true` and restart the backend. Run a real ₹1 smoke test: UPI booking → submit 12-digit UTR → approve in Admin → open ticket & print preview → scan QR as Admin → verify second scan is blocked as `ALREADY_USED`.
7. **Rollback**: set `PAYMENTS_ENABLED=false` and restart. Legacy instant-confirm behavior returns immediately; the new nullable columns are harmless and no data needs to be deleted.

## Known limitations

- A JWT cannot be revoked before it expires (60 minutes). No refresh tokens.
- The token is kept in the browser's `localStorage`, which is simple but readable by any
  script on the page.
- **Direct UPI payments have no automatic webhook confirmation.** Paying directly to a UPI ID
  means the server cannot verify funds automatically; the organiser must check the submitted
  12-digit UTR against their own bank/UPI app history and approve/reject in the Admin panel.
  Integrating a payment gateway (e.g. Razorpay / Cashfree) would enable automatic verification later.
  Note that some UPI apps restrict prefilled-amount `upi://pay` links on personal VPAs, so a
  merchant/business VPA is recommended.
- Refunds are tracked (`REFUND_DUE` / `REFUNDED`) for manual payout outside the app; the app does
  not move money.
- Idempotency keys never expire.
- The pessimistic lock serialises bookings per event; a very large sale would need a queue.
- Date-times are stored without a time zone (server local time).
- No login rate limiting.
