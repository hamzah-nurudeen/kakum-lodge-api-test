# Kakum Lodge booking API: test plan

Version 1.0 · Last updated: 23 Dec 2026 · Owner: Hamzah Nurudeen

## 1. Introduction

Kakum Lodge's front desk uses this API every day to list cabins and to make, change and cancel bookings.
An untested change once double-booked a guest. This plan describes the automated suite that must catch that
kind of failure on every push, before a release reaches the front desk.

Sources for the expected results: [`openapi.json`](openapi.json), the [README](../README.md) and the
[design note](design-note.md). Where they disagree, see the defect log in section 8.

**The two tests that matter most**

| Guarantee | Proven by |
| --- | --- |
| Creating a booking is safe under retry | **TC-API-002** (retry in sequence) and TC-API-003 (retries at the same moment) |
| An overlapping booking is rejected | **TC-API-004** (every overlap shape) and TC-API-005 (guests racing for the same nights) |

## 2. Scope and objectives

**In scope:** every endpoint in section 4: status codes, relevant headers, response bodies, and the state
left behind (a refused request must create nothing).

**Out of scope:** load and performance, security testing (the API has no authentication), behaviour across a
restart or several instances (data is in memory), the 24-hour expiry of idempotency keys, and seasonal pricing.

**Done means:** every case in section 5 is automated and passing in the pipeline, or its failure is in the
defect log. The API's source is never changed to make a test pass.

## 3. Test approach and technique

- **Black box.** The suite is a separate Maven project that calls the running API over HTTP only.
- **Positive, negative and edge cases**, using boundary values (cabin capacity, back-to-back dates, 365 nights)
  and equivalence classes (the five ways two stays can overlap).
- **Given / when / then** structure in every test.
- **Independent tests.** Each test creates its own cabin, books only that cabin, and cleans up afterwards.
  No test relies on the seed data, on another test, or on running order.
- **Dates are relative to today**, so the suite does not expire.
- **Body checks in two layers.** Exact values for the fields the contract promises, plus a JSON schema for the
  whole body that requires those fields and their types. Extra fields are allowed, so seasonal pricing can add
  fields without breaking unrelated tests.
- **Data-driven.** Invalid inputs and overlap shapes are read from data files by parameterised tests.

## 4. Endpoints

| Method | Path | Test cases |
| --- | --- | --- |
| POST | `/api/cabins/{cabinId}/bookings` | 001 to 013 |
| POST | `/api/bookings` | 014 to 019 |
| GET | `/api/bookings` | 020, 021 |
| GET | `/api/bookings/{id}` | 022 to 024 |
| PUT | `/api/bookings/{id}` | 025 to 030 |
| DELETE | `/api/bookings/{id}` | 031 to 033 |
| GET | `/api/bookings/{id}/history` | 034, 035 |
| GET | `/api/cabins/{cabinId}/availability` | 036 to 041 |
| GET, POST, PUT, DELETE | `/api/cabins` and `/api/cabins/{id}` | 042 to 050 |

## 5. Test cases

Unless a row says otherwise:

- **Cabin C** is created for the test: sleeps 4, nightly rate 100.00.
- **D** is today + 30 days. **The standard stay** is `checkIn` D, `checkOut` D+3, `guests` 2,
  `guestName` "Ama Mensah", `phone` "0241234567". It costs 300.00.
- Requests with a body send `Content-Type: application/json`. Case 001 to 013 bookings send a new UUID as `Idempotency-Key`.
- **Unknown id** is 999999999.
- **Error body** means `timestamp`, `status` (equal to the HTTP status), `error`, `message` and `fields`,
  as JSON. `conflicts` is present only when dates clash.

### Book a cabin: `POST /api/cabins/{cabinId}/bookings`

| ID | Scenario | Type | Precondition | Request data | Expected result |
| --- | --- | --- | --- | --- | --- |
| TC-API-001 | Book a free cabin | Positive | C is free | Standard stay | **201**, `Location` ends `/api/bookings/{id}` and a GET on it returns the same booking. Body echoes the request, `status` CONFIRMED, 3 `nightlyPrices` of 100.00, `totalPrice` 300.00. No `Idempotent-Replayed` header |
| TC-API-002 | **Repeat a create request** | Positive | Standard stay booked with key K | Same body, same key K | **201**, same `Location` and body as the first answer, `Idempotent-Replayed: true`. C still has exactly **one** booking |
| TC-API-003 | Same request sent 10 times at once | Edge | C is free | Standard stay, one key for all | Every answer is 201 or 409, at least one is 201, and every 201 has the same `id`. C has exactly **one** booking |
| TC-API-004 | **Overlapping dates** (5 shapes: identical, inside, around, overlaps start, overlaps end) | Negative | Standard stay booked | Overlapping stay, new key | **409**, error body, `conflicts` lists D to D+3 and no guest name or phone. C still has exactly **one** booking |
| TC-API-005 | 10 guests race for the same nights | Edge | C is free | Standard stay, a different key each | Exactly **one** 201 and nine 409s. C has exactly one booking |
| TC-API-006 | Back-to-back stays | Edge | Standard stay booked | D+3 to D+5, and D-2 to D | **201** for both: check-out day is free |
| TC-API-007 | Key reused for a different request | Negative | Standard stay booked with key K | Key K, dates D+10 to D+12 | **422**, error body. C still has one booking |
| TC-API-008 | Key works again after a refusal | Edge | Standard stay booked; key K refused with 409; the first booking is then cancelled | Same body, key K | **201**, no `Idempotent-Replayed` header |
| TC-API-009 | Missing or blank key | Negative | C is free | No `Idempotency-Key`; then a blank one | **400**, error body, `message` names `Idempotency-Key`. Nothing is booked |
| TC-API-010 | Invalid field (missing or past `checkIn`, missing `checkOut`, `checkOut` equal to or before `checkIn`, `guests` 0, blank `guestName`, blank `phone`) | Negative | C is free | Standard stay with one field changed | **400**, error body, `fields` names that field. Nothing is booked |
| TC-API-011 | Unreadable body (broken JSON, `checkIn` "next-week") | Negative | C is free | As described | **400**, error body. Nothing is booked |
| TC-API-012 | Guests at and over capacity | Edge | C sleeps 4 | `guests` 4; then `guests` 5 on other dates | 4 gives **201**; 5 gives **400**, error body |
| TC-API-013 | Unknown cabin | Negative | None | Standard stay, unknown cabin id | **404**, error body |

### Make a booking: `POST /api/bookings`

| ID | Scenario | Type | Precondition | Request data | Expected result |
| --- | --- | --- | --- | --- | --- |
| TC-API-014 | Book a free cabin | Positive | C is free | Standard stay with `cabinId` C | **201**, `Location` ends `/api/bookings/{id}`, body as in 001 |
| TC-API-015 | Repeat the same request | Negative | Standard stay booked | Same body | **409** with `conflicts`. C still has exactly one booking |
| TC-API-016 | Overlapping dates | Negative | Standard stay booked | D+1 to D+4 | **409**, `conflicts` lists D to D+3. C still has one booking |
| TC-API-017 | Invalid field (missing `cabinId`, `checkIn` or `checkOut`, `guests` 0, blank `guestName`, blank `phone`) | Negative | C is free | Standard stay with one field changed | **400**, error body, `fields` names that field |
| TC-API-018 | Check-out before check-in | Negative | C is free | `checkOut` D-1 | **400**, error body |
| TC-API-019 | Unknown cabin | Negative | None | `cabinId` unknown | **404**, error body |

### Read bookings: `GET /api/bookings`, `GET /api/bookings/{id}`

| ID | Scenario | Type | Precondition | Request data | Expected result |
| --- | --- | --- | --- | --- | --- |
| TC-API-020 | List bookings, with and without a filter | Positive | One booking on C, one on a second cabin | No filter; then `?cabinId=C` | **200**. Unfiltered contains both; filtered contains only C's |
| TC-API-021 | Filter by a cabin with no bookings, and by text | Edge | C is free | `?cabinId=C`; then `?cabinId=abc` | **200** with `[]`; then **400**, `fields` names `cabinId` |
| TC-API-022 | Read a booking | Positive | Standard stay booked | Its id | **200**, same body as when it was created |
| TC-API-023 | Unknown booking | Negative | None | Unknown id | **404**, error body |
| TC-API-024 | Id is not a number | Negative | None | `abc` | **400**, `fields` names `id` |

### Change a booking: `PUT /api/bookings/{id}`

| ID | Scenario | Type | Precondition | Request data | Expected result |
| --- | --- | --- | --- | --- | --- |
| TC-API-025 | Change dates and guest details | Positive | Standard stay booked | D+10 to D+12, `guests` 3, new name and phone | **200**, same `id`, new values, `totalPrice` 200.00. A later GET agrees |
| TC-API-026 | Move within its own dates | Edge | Standard stay booked | D+1 to D+4 | **200**: a booking does not clash with itself |
| TC-API-027 | Move onto another booking | Negative | Two bookings on C | The other booking's dates | **409**, `conflicts` lists the other stay. A later GET shows the booking unchanged |
| TC-API-028 | Invalid field, and check-out before check-in | Negative | Standard stay booked | As in 017 and 018 | **400**, error body. The booking is unchanged |
| TC-API-029 | Unknown booking | Negative | None | Unknown id, valid body | **404**, error body |
| TC-API-030 | Unknown cabin | Negative | Standard stay booked | `cabinId` unknown | **404**, error body. The booking is unchanged |

### Cancel a booking: `DELETE /api/bookings/{id}`

| ID | Scenario | Type | Precondition | Request data | Expected result |
| --- | --- | --- | --- | --- | --- |
| TC-API-031 | Cancel a booking | Positive | Standard stay booked | Its id | **204**, empty body. A later GET returns 404 and it leaves the list |
| TC-API-032 | Cancelled dates can be booked again | Edge | Standard stay booked, then cancelled | Standard stay, new key | **201** |
| TC-API-033 | Unknown or already cancelled booking | Negative | One cancelled booking | Unknown id; then the cancelled id | **404**, error body, for both |

### Booking history: `GET /api/bookings/{id}/history`

| ID | Scenario | Type | Precondition | Request data | Expected result |
| --- | --- | --- | --- | --- | --- |
| TC-API-034 | History survives cancellation | Positive | Booking created, changed, then cancelled | Its id | **200**: CREATED, UPDATED, CANCELLED in that order, each with `at` and the booking as it stood |
| TC-API-035 | Unknown booking | Negative | None | Unknown id | **404**, error body |

### Availability: `GET /api/cabins/{cabinId}/availability`

| ID | Scenario | Type | Precondition | Request data | Expected result |
| --- | --- | --- | --- | --- | --- |
| TC-API-036 | Cabin is free | Positive | C is free | D to D+3 | **200**, `available` true, `bookedRanges` empty, quote total 300.00 |
| TC-API-037 | Cabin is taken | Positive | Standard stay booked | D+1 to D+2 | **200**, `available` false, `bookedRanges` lists D to D+3 and no guest details |
| TC-API-038 | From the check-out day | Edge | Standard stay booked | D+3 to D+5 | **200**, `available` true |
| TC-API-039 | Missing, malformed or reversed dates | Negative | C exists | No `to`; `from=next-week`; `to` before `from` | **400**, error body. `fields` names the missing or malformed parameter |
| TC-API-040 | Longest period | Edge | C is free | 365 nights; then 366 | 365 gives **200**; 366 gives **400** |
| TC-API-041 | Unknown cabin | Negative | None | Unknown cabin id | **404**, error body |

### Cabins: `/api/cabins`

| ID | Scenario | Type | Precondition | Request data | Expected result |
| --- | --- | --- | --- | --- | --- |
| TC-API-042 | Add a cabin | Positive | None | `POST` name, `sleeps` 4, `nightlyRate` 100.00 | **201**, `Location` ends `/api/cabins/{id}`, body echoes the request |
| TC-API-043 | Add an invalid cabin (blank `name`, `sleeps` 0, negative or missing `nightlyRate`) | Negative | None | `POST` with one field changed | **400**, `fields` names that field |
| TC-API-044 | List cabins | Positive | C exists | `GET /api/cabins` | **200**, contains C |
| TC-API-045 | Read a cabin | Positive | C exists | `GET` its id | **200**, id, name, sleeps and rate match |
| TC-API-046 | Change a cabin | Positive | C exists | `PUT` new name, `sleeps` 6, rate 150.00 | **200**, new values. A later GET agrees |
| TC-API-047 | Change a cabin to invalid values | Negative | C exists | `PUT` as in 043 | **400**, `fields` names that field. C is unchanged |
| TC-API-048 | A rate change leaves past prices alone | Edge | Standard stay booked at 100.00 | `PUT` C with rate 150.00 | **200**, and the booking's `totalPrice` is still 300.00 |
| TC-API-049 | Remove a cabin | Positive | C exists, no bookings | `DELETE` its id | **204**, empty body. A later GET returns 404 |
| TC-API-050 | Unknown cabin | Negative | None | `GET`, `PUT` and `DELETE` an unknown id | **404**, error body, for all three |

**Actual result and Pass/Fail** are recorded per run in the Allure report, where each test carries its ID from
this table.

## 6. Environment and tools

| Tool | Used for |
| --- | --- |
| Postman | Exploring the endpoints and sanity checks by hand; the collection is kept in the repository |
| REST Assured, JUnit, Maven, Java 21 | The automated suite, in `api-tests/`, with every version pinned |
| Docker | Running the suite, and the API it tests, the same way on every machine |
| GitHub Actions | Running the suite on every push and pull request; any failure fails the build |
| Allure | The report the manager reads, published as a pipeline artifact |

The API's address comes from the `BASE_URL` environment variable and defaults to `http://localhost:8080`.
The API needs no credentials and starts from its seed data each time.

**To run a case by hand:** start the API with `mvn spring-boot:run`, create cabin C with `POST /api/cabins`,
then follow the case's row using Postman.

## 7. Deliverables

- This test plan and the test cases in section 5
- The REST Assured project and the Postman collection
- The Dockerfile and the GitHub Actions workflow
- A sample Allure report
- The defect log (section 8)
- A test note with the rationale, results and sign-off summary

## 8. Defect log

Found on 23 Dec 2026 by calling the running API while writing this plan (commit `e5446e3`). They are reported
here, not fixed, because the API's source is out of bounds for this lab.

| ID | Finding | Effect on the suite |
| --- | --- | --- |
| DEF-001 | `openapi.json` says 200 for `POST /api/bookings`, `POST /api/cabins` and both `DELETE`s. The API returns 201 and 204, and its own existing tests expect that | Tests expect 201 and 204 |
| DEF-002 | `openapi.json` describes error bodies with the success schema, has no error schema, and lists no error responses for most endpoints | Error bodies are checked against a schema written from the README and the API's real error shape |
| DEF-003 | `POST /api/bookings` accepts more guests than the cabin sleeps (70 in a cabin for 6) and stays in the past. The newer booking endpoint refuses both | Not asserted, pending a decision from the lodge |
| DEF-004 | A cabin with a confirmed booking can be deleted, leaving a booking for a cabin that no longer exists | Not asserted, pending a decision from the lodge |
| DEF-005 | Leaving out `guests` returns a 400 that blames the JSON format and does not name the field. `openapi.json` does not mark `guests` as required | Tests use `guests` 0, which is reported correctly |
