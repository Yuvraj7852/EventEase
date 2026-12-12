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
| Accounts | Register, log in, JWT token, USER and ADMIN roles |
| Events | Admin creates, updates, deletes; anyone searches upcoming events with filters and pages |
| Booking | Book 1–10 tickets; blocked when seats are short or the event has started |
| Overselling | Database row lock (`SELECT ... FOR UPDATE`) inside one transaction |
| Double click / retry | `Idempotency-Key` header; the same request returns the first booking |
| Cancellation | Owner only, before the event starts, seats restored exactly once |
| Price snapshot | The booking stores the ticket price at booking time |
| Reference | Unique reference such as `BK-488BF0C753` |
| Audit history | A record for each confirmation and cancellation |
| Admin extras | Increase seat capacity; per-event stats (tickets sold, revenue) |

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

## Known limitations

- A JWT cannot be revoked before it expires (60 minutes). No refresh tokens.
- The token is kept in the browser's `localStorage`, which is simple but readable by any
  script on the page.
- No payments. "Revenue" is the sum of confirmed booking totals.
- Idempotency keys never expire.
- The pessimistic lock serialises bookings per event; a very large sale would need a queue.
- Date-times are stored without a time zone (server local time).
- No login rate limiting.
