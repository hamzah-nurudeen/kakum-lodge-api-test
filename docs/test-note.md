# Test note

How the book-a-cabin work is tested, where each requirement is proven, and what is not covered.

Run everything with `mvn test`: 83 tests, all passing. API tests drive the real application through
MockMvc (`@SpringBootTest`, real controllers, services, validation, exception handler and JSON),
with a fresh context for each test so they never share bookings. Unit tests cover the idempotency
store and the pricing policy on their own, with no Spring.

## The existing contract still holds

`BookingApiTest` (9 tests) and `CabinApiTest` (5 tests) are the starter's tests and are **unchanged**
on this branch. They pass, so every existing endpoint still behaves as the front desk expects.

## Where each requirement is proven

| Requirement | Proven by |
| --- | --- |
| A retry with the same key gets the original 201 and makes no second booking | `BookCabinTest.aRetryGetsTheOriginalResponseAndCreatesNothing`: same `Location`, identical body, `Idempotent-Replayed: true`, one booking, one history event |
| Retries that arrive together make exactly one booking | `BookCabinTest.retriesArrivingTogetherMakeExactlyOneBooking` (16 at once; every 409 must be "still in progress", never a date clash) and `IdempotencyStoreTest.retriesArrivingTogetherLetExactlyOneThrough` |
| The same key on a different request is refused | `BookCabinTest.theSameKeyOnADifferentRequestIs422` (other dates, other cabin) |
| A refused attempt frees its key | `BookCabinTest.aRefusedAttemptReleasesTheKeySoARetryIsJudgedAfresh` |
| A key whose attempt died frees up; a stale attempt can't overwrite a newer one | `IdempotencyStoreTest.anAttemptThatDiedFreesItsKeyAfter30Seconds`, `anAttemptThatWasTakenOverCannotFinishOrReleaseTheNewOne` |
| Keys are kept 24 hours, then swept | `IdempotencyStoreTest.aCompletedKeyIsKeptFor24HoursThenForgotten`, `theSweepDropsExpiredKeysAndKeepsLiveOnes` |
| No double-booking, on every route | `BookingOverlapTest.overlappingStaysAreRefused` (5 overlap shapes), `anUpdateCannotMoveOntoAnotherBooking`, `BookCabinTest.overlappingDatesAre409WithTheClashingRange` |
| Check-out day is free for the next guest | `BookingOverlapTest.backToBackStaysAreAllowed`, `CabinAvailabilityTest.checkOutDayIsFree` |
| Guests racing for the same nights get one booking | `BookingOverlapTest.guestsRacingForTheSameNightsGetExactlyOneBooking` (16 threads; fails with the write lock removed) |
| A 409 never reveals another guest | `BookingOverlapTest.theConflictNamesNoOtherGuest`, `CabinAvailabilityTest.aBookedPeriodListsTheClashingDatesButNoGuest` |
| Every status code of the new POST | `BookCabinTest`: 201, 400 (no key, invalid fields, unreadable body, check-out not after check-in, too many guests), 404, 409, 422 |
| Cancelling keeps the record and its history | `BookingCancellationTest`, `BookingHistoryTest.recordsEveryChangeInOrderWithASnapshot` |
| Refused changes leave no trace | `BookingHistoryTest.refusedChangesLeaveNoTrace`, `BookingOverlapTest.aRefusedBookingCreatesNothing` |
| Prices are stored per booking and survive rate changes | `BookingPricingTest` (5 tests), `FlatRatePricingPolicyTest` (3 tests) |
| Availability agrees with booking | `CabinAvailabilityTest.availableMeansABookingWouldSucceed`, plus its 404 and 400 cases |
| Error bodies keep one shape | `ErrorResponseTest` (handler level), and the `$.status`/`$.fields` checks in the API tests |

## How we know the tests can fail

- With the idempotency claim switched off, 4 tests in `BookCabinTest` fail (retry, replay after
  cancel, 422 and the concurrent retries).
- With the write lock removed, `guestsRacingForTheSameNightsGetExactlyOneBooking` fails.

## Dates

The new endpoint refuses a check-in in the past, so its tests date every stay from
`LocalDate.now()` instead of fixing them on the calendar; they won't expire. Tests of the
existing routes use the starter's seed bookings (December 2026), which those routes accept
whatever today's date is.

## Not covered

- Behaviour across a restart or across several instances: the store is in memory and the app
  is single-instance by design (see Known limitations in the README).
- The hourly sweep's schedule itself: `evictExpired()` is tested directly; Spring's scheduler is
  trusted to call it.
- The "still in progress" 409 over HTTP is allowed for in the concurrent test but not forced;
  the store's unit test forces it.
- Load and performance.
