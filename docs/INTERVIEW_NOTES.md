# Interview notes

Read the code first, then use these notes to practise explaining it in your own words.
Do not memorise them. An interviewer will ask "why", so make sure you can open the file
and point to the line.

---

## 1. Preventing overselling (most important)

**Problem.** 1 seat left. Asha and Ravi click "Book" in the same millisecond.

```
Asha:  read available = 1        Ravi:  read available = 1
Asha:  1 >= 1, OK                Ravi:  1 >= 1, OK
Asha:  write available = 0       Ravi:  write available = 0
Result: 2 bookings, 1 seat.  (Hinglish: dono ne purana number padha, dono ko ticket mil gaya.)
```

This is "check-then-act": the check and the update are two separate steps, and another
request slipped in between.

**Solution.** `EventRepository.findByIdForUpdate` runs `SELECT ... FOR UPDATE` inside the
`@Transactional` method `BookingService.createBooking`. The first transaction locks the
event row. The second one **waits** at that line until the first commits, then reads the
fresh value (0) and gets "Not enough seats" (409).

**Why this and not something else?**

| Option | Why not chosen |
|---|---|
| Optimistic lock (`@Version`) | Works, but losers get an exception and need retry code. Bad when many people hit one event. |
| `synchronized` in Java | Only works with one server; breaks with two instances. |
| Atomic `UPDATE ... SET available = available - ? WHERE available >= ?` | Good and fast, but the idempotency check and booking insert must be in the same critical section, and the lock makes that easy to read. |
| Redis / queue | Extra infrastructure, not needed at this size. |

**Proof.** `ConcurrentBookingIntegrationTest`: 20 threads, 5 seats, exactly 5 succeed.
When the lock is removed the test fails with "expected 5 but was 20" (see TEST_REPORT.md).

**Limitation.** Bookings for one event run one at a time. Fine here; a huge sale needs a queue.

**1-minute answer.** "Two requests can both read 'one seat left' before either writes.
I put the whole booking in one transaction and lock the event row with SELECT FOR UPDATE,
so the second request waits and then sees the updated count. I proved it with a test that
fires 20 threads at 5 seats, and I confirmed that the test fails if I remove the lock."

---

## 2. Idempotent booking

**Problem.** Double click, or the network drops after the server saved the booking, so the
app retries. Without protection the user pays twice.

**Solution.** The client creates a random UUID per booking attempt and sends it as the
`Idempotency-Key` header. The key is saved on the booking row. There is a unique constraint
on `(user_id, idempotency_key)`.

- Same key + same request → return the first booking again. No new row, no seats taken.
- Same key + different event/quantity → 409 (client bug).
- Two users may use the same key text; the key is scoped per user.

**Subtle point.** The duplicate check happens **after** the event row lock. Two identical
requests arriving together queue on the lock; the second one then finds the first one's
booking. If the check were before the lock, both could miss it.

**Why store it on the booking, not a separate table?** One booking per key, so a column is
enough. A separate table is useful when you must replay arbitrary responses (including
failures) or expire keys.

**Limitation.** Keys never expire. Failed requests are not remembered, only successful ones.

---

## 3. Safe cancellation

**Rules checked, in order** (`BookingService.cancelBooking`):
1. Booking exists (404).
2. It belongs to the logged-in user (403). The user comes from the JWT, never from the body.
3. It is not already cancelled (409).
4. The event has not started (400).

**Exactly once.** The booking row is locked with `findByIdForUpdate` first. Two cancel
requests queue; the second sees CANCELLED and stops. Then the event row is locked and the
seats are added back. All in one transaction: if anything fails, nothing changes.

**Proof.** 8 threads cancel the same booking: 1 success, 7 "already cancelled", seats = 10.

---

## 4. Price snapshot

**Problem.** Asha books at ₹500. The admin raises the price to ₹900. If the booking read the
price from the event, her receipt would now say ₹900.

**Solution.** `Booking.pricePerTicket` and `totalAmount` are copied at booking time and never
change. This is the same idea as an invoice line: it records what was agreed.

**Why store `totalAmount` too?** It is what the customer was charged. Storing it avoids
recalculating and makes revenue a simple SUM.

---

## 5. Audit history

`booking_audit` gets one row for CONFIRMED and one for CANCELLED: who, when, short details.
It is written in the same transaction as the change, so history cannot disagree with the
booking. It stores the email and a description only. No password, token or request body.

---

## 6. Security

- **Authentication** = who are you? (login → JWT). **Authorization** = what may you do? (roles).
- Passwords are hashed with BCrypt. The hash is slow on purpose and salted.
- JWT = header.payload.signature. The server signs it with a secret; changing the payload
  breaks the signature. It is **signed, not encrypted**, so no secrets go inside.
- Stateless: the server stores no session, so CSRF protection is disabled (no cookies).
- 401 = not logged in. 403 = logged in but not allowed.
- Login gives the same error for unknown email and wrong password, so nobody can discover
  which emails are registered.
- `UserResponse` has no password field, so the hash cannot leak by accident.

**Limitation.** A stolen token works until it expires; there is no logout on the server.

---

## 7. Transactions (ACID in one line each)

- **Atomic:** seats reduced + booking saved + audit saved, all or nothing.
- **Consistent:** `available_seats` always equals total minus confirmed tickets.
- **Isolated:** the row lock stops other transactions seeing a half-done booking.
- **Durable:** after commit it survives a crash.

`@Transactional` works through a Spring proxy: it only applies when the method is called
from **another** bean, and it rolls back on unchecked exceptions (RuntimeException).

---

## Questions to practise (answer out loud)

1. What happens, line by line, if two users book the last seat? Where does the second one wait?
2. Why is the idempotency check placed after the event lock?
3. Why BigDecimal and not double for price? (Try `0.1 + 0.2` in Java.)
4. What is the difference between 401 and 403? Give one example of each from this project.
5. What would break if `@Transactional` were removed from `cancelBooking`?
6. Why can an event with bookings not be deleted? What else could you do instead? (soft delete)
7. How would you change the design if users had to pick seat A12?
8. How would this work with two backend servers? (It still works: the lock is in the database.)
9. Why are tests run on H2, and what is the risk? (Different engine; that is why they were also run on MySQL.)
10. What are the weaknesses of this project? (See "Known limitations" in the README.)
