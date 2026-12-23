# API test note

Prepared by Hamzah Nurudeen · 23 Dec 2026 · Covers the suite in [`api-tests/`](../api-tests/README.md), planned in the
[test plan](test-plan.md)

## Result

**All 50 planned test cases pass.** They run as 86 tests, because each line of a data file counts as one.

| What the lodge needs | Proven by | Result |
| --- | --- | --- |
| A repeated request never makes a second booking | TC-API-002, and 003 for ten at once | Pass |
| Overlapping dates are refused | TC-API-004, and 005 for ten guests at once | Pass |
| Every endpoint keeps to its contract | The other 46 cases | Pass |

Sample reports (download, then open in a browser):

- [`passed-run.html`](sample-report/passed-run.html): the suite against the real API
- [`failed-run.html`](sample-report/failed-run.html): the suite against a copy of the API broken on purpose, to show
  what the manager sees when something goes wrong

## Can the tests fail?

A test that never fails proves nothing, so I ran the suite against copies of the API that I broke on purpose. The
copies are not in this repository.

| What was broken | Tests that failed |
| --- | --- |
| The retry key is ignored | 3, including TC-API-002 |
| The overlap check is skipped for new bookings | 9, including all of TC-API-004 |
| The overlap check is skipped when changing a booking, and the cabin filter is ignored | 2: TC-API-027 and 020 |

The pipeline was checked the same way: [a run with one wrong test](https://github.com/hamzah-nurudeen/kakum-lodge-api-test/actions/runs/51456172198)
failed, and still published its report.

## Why it is built this way

- **Each test makes its own cabin and removes it.** Tests cannot affect each other, and order does not matter.
- **Dates count from today.** The booking endpoint refuses past dates, so fixed dates would break the suite one day.
- **Bodies are checked twice.** Exact values for what the test is about, and a schema for the whole body. The schemas
  allow extra fields, so seasonal pricing can add some without breaking unrelated tests.
- **Refused requests are followed by a look at the data.** A 409 alone does not prove that nothing was booked.
- **Two tests send ten requests at once.** Double bookings happen when two people act at the same moment, and requests
  sent one after another cannot show that.
- **The pipeline uses the same Docker command as a laptop**, so a failure there can be repeated here.
- **Postman is for exploring by hand; REST Assured is what runs on every push.**

## Problems found in the API

None were fixed, because the API's source is out of bounds. Details are in the [defect log](test-plan.md#8-defect-log).

| ID | Problem |
| --- | --- |
| DEF-001 | The OpenAPI file gives the wrong success codes (200 instead of 201 or 204) for some endpoints |
| DEF-002 | The OpenAPI file describes errors with the wrong shape, or not at all |
| DEF-003 | `POST /api/bookings` accepts too many guests, and stays in the past |
| DEF-004 | A cabin that still has a booking can be deleted |
| DEF-005 | Leaving out `guests` gives an error that does not name the field |

## What is not covered

- DEF-003 and DEF-004 have no tests, because the lodge has not said what should happen.
- The schemas were written by hand from the OpenAPI file. If that file changes, they must be updated by hand.
- The tests that send ten requests at once make a timing fault likely to show, but cannot prove there is none.
- Load, security, restarts, and the 24-hour life of a retry key.

## Sign-off summary

The two guarantees the manager asked about hold, and every endpoint behaves as expected. DEF-003 and DEF-004 need a
decision from the lodge: both can leave the front desk with a booking it cannot honour.
