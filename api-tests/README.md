# Kakum Lodge API tests

Black-box tests for the booking API, written with REST Assured and JUnit. What they cover and why is in the
[test plan](../docs/test-plan.md).

## What each folder holds

| Folder | Holds |
| --- | --- |
| `src/test/java/api/base` | `BaseTest`: gives each test its own cabin and cleans up |
| `src/test/java/api/specs` | `RequestSpecs`: the settings every request shares |
| `src/test/java/api/models` | The JSON bodies the tests send |
| `src/test/java/api/tests` | The tests, one folder per feature |
| `src/test/java/api/utils` | `TestData`: dates and standard bookings |
| `src/test/resources/schemas` | The shape each response must have |
| `src/test/resources/testdata` | Overlaps and invalid inputs, one per line |
| `docker` | Runs the API and the tests in containers |
| `postman` | A collection for exploring the API by hand |

## Running them

Needs JDK 21 or newer. The Maven wrapper downloads Maven itself.

1. Start the API from the repository root: `api-tests/mvnw spring-boot:run`
2. In a second terminal, from `api-tests/`: `./mvnw clean test`

On Windows PowerShell, use `api-tests\mvnw.cmd` and `.\mvnw.cmd`.

The suite calls `http://localhost:8080`. To test another address, set `BASE_URL`:

```bash
BASE_URL=http://localhost:9090 ./mvnw test
```
```powershell
$env:BASE_URL = "http://localhost:9090"; .\mvnw.cmd test
```

## Running everything in Docker

Needs only Docker. From `api-tests/`:

```bash
docker compose -f docker/docker-compose.yml up --build --exit-code-from tests
docker compose -f docker/docker-compose.yml down
```

The first command starts the API, runs the tests against it and saves the report as `reports/allure-report.html`.
It ends with an error if any test failed. The second removes the containers.

## In the pipeline

[`.github/workflows/api-tests.yml`](../.github/workflows/api-tests.yml) runs the same Docker command on every push
and pull request. A failed test fails the run. To read the report, open the run on GitHub's **Actions** tab and
download **allure-report** under Artifacts; it is there for failed runs too.

## The report

After a run, passed or failed:

```bash
./mvnw allure:report
```

Then open `target/allure-report/index.html`. It is one file, so it can be sent to anyone. **Suites** lists every
test case; a failed one shows what was expected, what came back, and each request and response.

`clean` in the test command clears the last run's results. Without it, the report counts both runs.

## Exploring by hand with Postman

1. Start the API fresh, as in "Running them".
2. In Postman, choose **Import** and pick `postman/kakum-lodge.postman_collection.json`.
3. Send the requests from top to bottom. Each name ends with the status to expect, and its description says what to
   look for.

To go through it again, restart the API first, so the ids start over. The stays are in June to September 2027; move
the dates once those have passed.
