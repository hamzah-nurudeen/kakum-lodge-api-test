# Book-a-Cabin: API Design Note

**Status:** draft for the design check-in. **Scope:** new endpoints only; existing routes keep their contract (see §6).

## 1. Resource model

| Resource | What it is | New or changed |
| --- | --- | --- |
| **Booking** | A stay in one cabin for `[checkIn, checkOut)` (the check-out day is free for the next guest). | Gains `status` (`CONFIRMED` / `CANCELLED`) and a **price snapshot** (`nightlyPrices[]`, `totalPrice`). These are added fields, so existing clients are unaffected. |
| **Booking event** | Append-only history entry: `CREATED`, `UPDATED` or `CANCELLED`, with a full snapshot of the booking and a timestamp. Never edited or deleted. | New |
| **Idempotency record** | `Idempotency-Key` → request fingerprint, state (`IN_PROGRESS` / `COMPLETED`), booking id and original response. Kept for 24 h. | New, internal (never exposed) |
| **Quote** | The price for a date range from a `PricingPolicy`: one rate per night, plus a total. | New, read-only |

## 2. Endpoints

| Verb and URI | Purpose | Success | Errors |
| --- | --- | --- | --- |
| `POST /api/cabins/{cabinId}/bookings` + header `Idempotency-Key` | **Book a cabin** (retry-safe) | **201**, `Location: /api/bookings/{id}`, booking body | 400, 404, 409, 422 (see §4) |
| `GET /api/bookings/{id}/history` | Reconstruct a stay, including cancelled ones | **200**, events in order | 404: the booking never existed |
| `GET /api/cabins/{cabinId}/availability?from=&to=` | *Improvement:* is the cabin free, what's booked, and what would it cost | **200** `{available, bookedRanges[], quote}` | 400 bad range, 404 unknown cabin |

The new `POST` is nested under the cabin because "book **this** cabin" is the action. The created booking still has a single canonical URI, `/api/bookings/{id}`, so the existing `GET`, `PUT` and `DELETE` work on it unchanged.

**Request body** (`BookCabinRequest`, Bean Validation): `checkIn` (`@NotNull @FutureOrPresent`), `checkOut` (`@NotNull`), `guests` (`@Min(1)`), `guestName` and `phone` (`@NotBlank`). `cabinId` comes from the path, never the body.

## 3. Retry safety: what happens when the same request arrives twice

The client generates a UUID once per booking attempt and sends it as `Idempotency-Key` on the first request **and on every retry**. The service, not the controller, does this:

1. **Claim the key atomically** (`putIfAbsent`) as `IN_PROGRESS`, along with a fingerprint of `cabinId` + body.
2. **If the key already existed:**
   - fingerprint differs → **422**: the key was reused for a different request; nothing is created.
   - still `IN_PROGRESS` → **409**: the original is still being processed; retry shortly.
   - `COMPLETED` → **replay**: return the *original* 201, with the same `Location`, the same body (the stored snapshot, price included) and the header `Idempotent-Replayed: true`. **No new booking and no new event.**
3. **Otherwise:** inside the booking write lock, check the cabin (404), dates and capacity (400), and overlap (409). Then price the stay, save the booking, append a `CREATED` event, and mark the key `COMPLETED`.
4. **If any check fails:** release the key. Nothing was created, so a later retry with the same key is evaluated fresh (for example, it may succeed if the dates have since freed up).

**State after a retry:** exactly one booking, one `CREATED` event, and one `COMPLETED` key record. The client receives an identical 201 both times.

**Why a key, not just the overlap check:** the overlap check would stop the duplicate, but the retry would get a **409**. The guest's app would then report a failure for a booking that actually exists. Deduplicating on cabin + dates + guest can't tell a retry apart from a genuine second booking.

## 4. Status codes (new `POST`)

| Code | When | Body |
| --- | --- | --- |
| 201 | Created, or the original replayed for a retry | `BookingResponse` |
| 400 | Missing `Idempotency-Key`; field validation failed (`fields` map); `checkOut` not after `checkIn`; `guests` > cabin `sleeps` | `ApiError` |
| 404 | Unknown cabin | `ApiError` |
| 409 | Dates overlap a `CONFIRMED` booking, **or** the same key is still in progress | `ApiError` + `conflicts[]` (date ranges only: no other guests' names) |
| 422 | Same key, different body | `ApiError` |

Overlap rule: same cabin, status `CONFIRMED`, and `existing.checkIn < new.checkOut && new.checkIn < existing.checkOut`.

## 5. Concurrency and history

- **Concurrency:** all booking writes (new `POST`, old `POST` and `PUT`, cancel) take **one write lock** in `BookingService`, so check-then-save happens as one step. Two guests can't both pass the overlap check for the same nights. A lodge with a handful of cabins doesn't need more throughput. Per-cabin locks would be a drop-in upgrade, and running several instances would need a database constraint instead (see the limitations in the README).
- **History is never lost:** `DELETE` becomes *cancel*. The status changes to `CANCELLED`, the record is kept, and a `CANCELLED` event is appended. `PUT` appends `UPDATED` with the new snapshot. `GET /history` returns every event.

## 6. Existing endpoints: what changes and what doesn't

| Route | Change |
| --- | --- |
| `GET /api/bookings`, `GET /api/bookings/{id}` | Cancelled bookings stay hidden (list) or return 404 (single), exactly as after today's hard delete |
| `POST /api/bookings`, `PUT /api/bookings/{id}` | **Now return 409 on overlap.** This is a deliberate bug fix: the lodge never wants a double-booking. No other change, and no header is required. |
| `DELETE /api/bookings/{id}` | Still returns 204, then 404. Internally it's now a cancel that keeps history. |
| Cabin routes | Unchanged |

**Versioning:** none needed. Every change is additive or a bug fix. A breaking change (such as making `Idempotency-Key` mandatory on the old `POST`) would go under `/api/v2`, with the old route kept and deprecated.

## 7. Ready for seasonal pricing

Price calculation goes behind a `PricingPolicy` interface: `quote(cabin, checkIn, checkOut)` returns a rate for each night plus a total. Today's implementation is a flat rate (`cabin.nightlyRate` for every night). A seasonal policy becomes a new implementation, with no change to the controller, the booking flow or the API shape, because the response **already** lists a rate per night. Each booking **stores the quote it was made at**, so changing rates never rewrites past bookings or disputed stays, and a replayed retry returns the original price.
