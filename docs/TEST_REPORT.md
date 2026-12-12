# Test report

These are the runs that were actually executed while this project was generated
(12 Dec 2026, Linux sandbox, OpenJDK 17.0.21, Maven 3.9.12). Re-run `mvn test` on your own
machine and replace this file with your own output before submitting.

## Run 1 — `mvn test` on H2 (in-memory, MySQL mode)

| Test class | Tests | Failures | Errors |
|---|---|---|---|
| AuthIntegrationTest | 8 | 0 | 0 |
| BookingIntegrationTest | 17 | 0 | 0 |
| ConcurrentBookingIntegrationTest | 4 | 0 | 0 |
| EventIntegrationTest | 12 | 0 | 0 |
| JwtServiceTest | 5 | 0 | 0 |
| AuthServiceTest | 5 | 0 | 0 |
| BookingServiceTest | 16 | 0 | 0 |
| EventServiceTest | 8 | 0 | 0 |
| **Total** | **75** | **0** | **0** |

Result: `BUILD SUCCESS`

## Run 2 — the same 75 tests on real MySQL 8.4.11

`DB_URL=jdbc:mysql://127.0.0.1:3307/ticket_test mvn test`

Result: `Tests run: 75, Failures: 0, Errors: 0, Skipped: 0` — `BUILD SUCCESS`

## Run 3 — proving the concurrency tests can fail

The `@Lock(PESSIMISTIC_WRITE)` annotations were temporarily removed from `EventRepository`
and `BookingRepository`, and `ConcurrentBookingIntegrationTest` was run again (H2):

```
Tests run: 4, Failures: 3, Errors: 1
twentyUsersFightForFiveSeatsAndExactlyFiveWin   expected: <5> but was: <20>
mixedQuantitiesNeverExceedCapacity              expected: <5> but was: <24>
cancellingTheSameBookingFromManyThreadsRestoresSeatsOnce   expected: <1> but was: <8>
```

So without the lock, 20 people got tickets for 5 seats. The locks were then restored and
runs 1 and 2 above were executed with the locks in place.

## Run 4 — manual end-to-end check in a browser

Backend on MySQL 8.4.11 plus the React app, driven by an automated browser:

1. Admin logged in and created "Rock Night" (5 seats, ₹500).
2. A new user registered, booked 3 tickets: reference shown, total ₹1,500.00, "2 of 5 seats left".
3. The user cancelled: status CANCELLED, history showed CONFIRMED then CANCELLED.
4. The events page showed "5 of 5 seats left" again.

## Not tested

- Load / performance testing (only small thread-based concurrency tests).
- Automated frontend tests (only the manual browser check above).
- Admin screens for edit, delete, capacity and stats in the browser (covered by API tests only).
- Windows or macOS.
