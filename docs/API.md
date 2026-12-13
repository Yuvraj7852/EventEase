# API reference

Base URL: `http://localhost:8080`. Send `Authorization: Bearer <token>` on protected calls.
Errors always look like: `{ "status": 409, "error": "Conflict", "message": "...", "details": [] }`

| Method | Path | Who | Purpose | Success |
|---|---|---|---|---|
| POST | `/api/auth/register` | anyone | Create a USER account | 201 |
| POST | `/api/auth/login` | anyone | Get a JWT | 200 |
| GET | `/api/events` | anyone | Search upcoming events (`keyword`, `venue`, `category`, `from`, `to`, `minPrice`, `maxPrice`, `page`, `size`) | 200 |
| GET | `/api/events/{id}` | anyone | One event | 200 |
| POST | `/api/events` | ADMIN | Create event | 201 |
| PUT | `/api/events/{id}` | ADMIN | Update details, category, and price (not seats) | 200 |
| DELETE | `/api/events/{id}` | ADMIN | Delete (only if it has no bookings) | 204 |
| PATCH | `/api/admin/events/{id}/capacity` | ADMIN | Increase total seats | 200 |
| GET | `/api/admin/events` | ADMIN | List all events for admin dashboard | 200 |
| GET | `/api/admin/events/{id}/stats` | ADMIN | Tickets sold, check-in count, revenue | 200 |
| POST | `/api/bookings` | logged in | Book tickets (needs `Idempotency-Key` header; `paymentMethod`: `UPI`, `CASH`, or `RAZORPAY`) | 201 |
| GET | `/api/bookings/me` | logged in | My bookings | 200 |
| GET | `/api/bookings/{id}` | owner or ADMIN | Single booking details | 200 |
| POST | `/api/bookings/{id}/cancel` | owner | Cancel a booking & release seats | 200 |
| GET | `/api/bookings/{id}/history` | owner or ADMIN | Audit history | 200 |
| GET | `/api/payments/config` | anyone | Enabled payment methods (`upiEnabled`, `cashEnabled`, `gatewayEnabled`), UPI ID & payee name | 200 |
| GET | `/api/payments/me` | logged in | Current user's full payment transaction history | 200 |
| GET | `/api/bookings/{id}/payments` | owner or ADMIN | Payment attempts for a booking | 200 |
| POST | `/api/bookings/{id}/payment` | owner | Submit 12-digit UPI UTR for manual verification (`PENDING_VERIFICATION`) | 200 |
| POST | `/api/bookings/{id}/payment/retry` | owner | Retry or switch payment method while booking is pending | 200 |
| POST | `/api/bookings/{id}/payment/gateway/order` | owner | Create Razorpay order on server | 200 |
| POST | `/api/bookings/{id}/payment/gateway/verify` | owner | Verify Razorpay HMAC signature & issue tickets | 200 |
| POST | `/api/payments/webhook/razorpay` | Razorpay | Verified server-to-server webhook (`X-Razorpay-Signature`) | 200 |
| GET | `/api/bookings/{id}/ticket` | owner or ADMIN | Confirmed booking with list of individual QR tickets & signatures | 200 |
| GET | `/api/admin/dashboard/overview` | ADMIN | Complete dashboard KPIs, verified revenue, event stats, recent bookings/payments/scans | 200 |
| GET | `/api/admin/users` | ADMIN | Paginated user list | 200 |
| PATCH | `/api/admin/users/{id}/role` | ADMIN | Update user role (`USER`, `STAFF`, `ADMIN`) | 200 |
| GET | `/api/admin/bookings` | ADMIN | Paged bookings (`status`, `paymentMethod`, `search`, `page`, `size`) | 200 |
| GET | `/api/admin/payments` | ADMIN | Paged payment transactions (`status`, `paymentMethod`, `page`, `size`) | 200 |
| GET | `/api/admin/bookings/pending-count` | ADMIN | Pending / needs-action booking counts | 200 |
| POST | `/api/admin/bookings/{id}/approve` | ADMIN | Approve submitted UPI payment & issue individual tickets | 200 |
| POST | `/api/admin/bookings/{id}/reject` | ADMIN | Reject pending payment & release seats (`{ reason }`) | 200 |
| POST | `/api/admin/bookings/{id}/cash-received` | ADMIN | Confirm cash collected & issue individual tickets | 200 |
| POST | `/api/admin/bookings/{id}/refunded` | ADMIN | Mark manual refund completed for cancelled paid booking | 200 |
| GET | `/api/admin/settings/payment` | ADMIN | Get UPI ID, payee name, and UPI/Cash toggle settings | 200 |
| PUT | `/api/admin/settings/payment` | ADMIN | Update UPI ID, payee name, `upiEnabled`, `cashEnabled` | 200 |
| GET | `/api/admin/tickets/{ticketCode}` | ADMIN or STAFF | Verify single ticket (`?eventId=&sig=`) | 200 |
| POST | `/api/admin/tickets/{ticketCode}/check-in` | ADMIN or STAFF | Mark single ticket checked in once (`?eventId=&sig=`) | 200 |
| POST | `/api/admin/tickets/scan` | ADMIN or STAFF | Unified gate scan & atomic single-ticket check-in | 200 |
| GET | `/api/admin/scans` | ADMIN | Paginated gate scan audit log | 200 |
