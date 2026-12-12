# API reference

Base URL: `http://localhost:8080`. Send `Authorization: Bearer <token>` on protected calls.
Errors always look like: `{ "status": 409, "error": "Conflict", "message": "...", "details": [] }`

| Method | Path | Who | Purpose | Success |
|---|---|---|---|---|
| POST | `/api/auth/register` | anyone | Create a USER account | 201 |
| POST | `/api/auth/login` | anyone | Get a JWT | 200 |
| GET | `/api/events` | anyone | Search upcoming events | 200 |
| GET | `/api/events/{id}` | anyone | One event | 200 |
| POST | `/api/events` | ADMIN | Create event | 201 |
| PUT | `/api/events/{id}` | ADMIN | Update details and price (not seats) | 200 |
| DELETE | `/api/events/{id}` | ADMIN | Delete (only if it has no bookings) | 204 |
| PATCH | `/api/admin/events/{id}/capacity` | ADMIN | Increase total seats | 200 |
| GET | `/api/admin/events/{id}/stats` | ADMIN | Tickets sold, revenue | 200 |
| POST | `/api/bookings` | logged in | Book tickets (needs `Idempotency-Key` header) | 201 |
| GET | `/api/bookings/me` | logged in | My bookings | 200 |
| POST | `/api/bookings/{id}/cancel` | owner | Cancel a booking | 200 |
| GET | `/api/bookings/{id}/history` | owner or ADMIN | Audit history | 200 |

## Search parameters (`GET /api/events`)

`keyword`, `venue`, `from`, `to` (ISO date-time, e.g. `2027-03-20T00:00:00`), `minPrice`,
`maxPrice`, `page` (default 0), `size` (default 10, max 50). Results are sorted by start time.

## Examples

```bash
# Register
curl -X POST localhost:8080/api/auth/register -H "Content-Type: application/json" \
  -d '{"name":"Asha","email":"asha@example.com","password":"secret123"}'

# Log in (copy the token from the response)
curl -X POST localhost:8080/api/auth/login -H "Content-Type: application/json" \
  -d '{"email":"asha@example.com","password":"secret123"}'

# Create an event (admin token)
curl -X POST localhost:8080/api/events -H "Authorization: Bearer $ADMIN_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"title":"Rock Night","description":"Live bands","venue":"Pune","startTime":"2027-03-20T19:30:00","price":"500.00","totalSeats":100}'

# Book 2 tickets
curl -X POST localhost:8080/api/bookings -H "Authorization: Bearer $TOKEN" \
  -H "Idempotency-Key: 3f1c9a52-7d2e-4a6b-9c1d-000000000001" -H "Content-Type: application/json" \
  -d '{"eventId":1,"quantity":2}'
```

## Status codes used

| Code | Meaning here |
|---|---|
| 400 | Invalid input, missing `Idempotency-Key`, event already started |
| 401 | Not logged in, bad token, wrong email or password |
| 403 | Logged in but not allowed (not admin, or not your booking) |
| 404 | Event or booking not found |
| 409 | Not enough seats, email already used, already cancelled, key reused for a different request, event has bookings |
