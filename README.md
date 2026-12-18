# Kakum Lodge: Cabins API

Starter repository for the **Spring Web Fundamentals** applied lab. Read the lab
brief alongside this repository; it explains the business, what you must deliver,
and how your work is assessed.

## What this is

The working, layered Spring Boot API (Spring Boot 4.1, JDK 21) that Kakum Lodge's front
desk uses today to list cabins and manage bookings: controller, service and repository
layers, request and response DTOs with validation, and a global error handler. It stores
data in memory.

## Running it

Needs JDK 21 and Maven.

```bash
mvn spring-boot:run      # starts the API on http://localhost:8080
mvn test                 # runs the tests
```

The API description is at `http://localhost:8080/swagger-ui.html`.

## The endpoints

| Method | Path | What it does |
| --- | --- | --- |
| GET | `/api/cabins` | List the cabins |
| GET | `/api/cabins/{id}` | Fetch one cabin |
| POST | `/api/cabins` | Add a cabin |
| PUT | `/api/cabins/{id}` | Change a cabin |
| DELETE | `/api/cabins/{id}` | Remove a cabin |
| GET | `/api/cabins/{cabinId}/availability?from=&to=` | **New.** Is the cabin free, what's booked, and what would it cost |
| POST | `/api/cabins/{cabinId}/bookings` | **New.** Book a cabin, safely retryable (needs an `Idempotency-Key` header) |
| GET | `/api/bookings` | List bookings (optional `?cabinId=`) |
| GET | `/api/bookings/{id}` | Fetch one booking |
| GET | `/api/bookings/{id}/history` | **New.** Every change to a booking, oldest first, including after it was cancelled |
| POST | `/api/bookings` | Make a booking |
| PUT | `/api/bookings/{id}` | Change a booking |
| DELETE | `/api/bookings/{id}` | Cancel a booking |

The front desk depends on these endpoints, and the existing tests describe how they
behave today. Both still hold. The design behind the new endpoints is in
[`docs/design-note.md`](docs/design-note.md).

### What changed for existing clients

Everything below is additive, or a fix the lodge wants; no existing route was removed or renamed.

- **Bookings carry a status and a price.** Each booking has `status` (`CONFIRMED` or `CANCELLED`),
  `nightlyPrices[]` and `totalPrice`. The price is stored when the booking is made, so later rate
  changes never alter what a past booking cost.
- **A cabin can't be double-booked.** `POST` and `PUT /api/bookings` return **409** when the dates
  overlap a confirmed booking for the same cabin. The body lists the clashing date ranges only, never
  who holds them. Check-out day is free for the next guest.
- **`DELETE` cancels instead of deleting.** It still returns 204, and the booking then answers 404 and
  drops out of the list, as before. The record is kept, so its history survives.
- **Bad query parameters get the usual error body.** A missing or malformed parameter is a 400 in the
  same `ApiError` shape as every other error, with the parameter named in `fields`.

## Booking a cabin

```http
POST /api/cabins/3/bookings
Idempotency-Key: nana-asante-jan-stay-1
Content-Type: application/json

{"checkIn":"2027-01-08","checkOut":"2027-01-11","guests":4,
 "guestName":"Nana Asante","phone":"0277001122"}
```

The client makes up one key per booking attempt (a UUID is ideal) and sends the **same key on
every retry** of that attempt. A retry then can't make a second booking:

| What arrives | Answer |
| --- | --- |
| A key seen for the first time | The booking is checked and made: **201** with `Location: /api/bookings/{id}` |
| The same key and request again, after the booking was made | The original **201** again, same `Location` and body, plus `Idempotent-Replayed: true`. Nothing new is created |
| The same key and request while the first attempt is still running | **409**: retry shortly |
| The same key with a different request (other cabin, dates or details) | **422**: a key belongs to one request |
| No `Idempotency-Key` header | **400** |

Other answers: **400** for invalid fields, check-out not after check-in, or more guests than the
cabin sleeps; **404** for an unknown cabin; **409** with the clashing dates when the cabin is taken.
If an attempt is refused, the key is released, so a retry is judged afresh (for example, it succeeds
once the dates free up).

Use `GET /api/cabins/{cabinId}/availability?from=2027-01-08&to=2027-01-11` first to see whether the
cabin is free and what the stay would cost. It answers `{available, bookedRanges[], quote}` for up to
365 nights at a time.

## Known limitations

- **Everything lives in memory.** Cabins, bookings, history and idempotency keys are lost when the
  app restarts; the app starts again from its seed data. Bookings and their keys go together, so a
  retry sent across a restart is simply a new booking request.
- **One instance only.** Double-booking is prevented by a single write lock inside the app. Two
  copies of the app behind a load balancer would each have their own lock and their own data; that
  needs a database with a uniqueness or exclusion constraint, and a shared idempotency store.
- **One lock for all cabins.** Bookings are made one at a time across the whole lodge. That is plenty
  for a lodge with a handful of cabins; a lock per cabin would be a drop-in change if it ever isn't.
- **Idempotency keys are kept for 24 hours**, counted from when the booking was made. A retry later
  than that is treated as a new request. Expired keys are replaced when reused but never swept, so the
  store grows with traffic until the next restart; a scheduled clean-up would fix that.
- **A replay returns the booking as it was made.** If it was changed or cancelled since, the retry
  still gets the original 201; `GET /api/bookings/{id}` shows its current state.
- **Prices are a flat rate per cabin.** Seasonal pricing is a new `PricingPolicy` implementation;
  the API already returns a price for each night, so its shape won't change.
- **No authentication.** Anyone who can reach the API can book, change or cancel, as before.

## What to hand in

See the lab brief. You will talk through your work in a live review.
