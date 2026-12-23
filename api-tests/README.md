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

## Running them

Needs JDK 21 or newer. The Maven wrapper downloads Maven itself.

1. Start the API from the repository root: `api-tests/mvnw spring-boot:run`
2. In a second terminal, from `api-tests/`: `./mvnw test`

On Windows PowerShell, use `api-tests\mvnw.cmd` and `.\mvnw.cmd`.

The suite calls `http://localhost:8080`. To test another address, set `BASE_URL`:

```bash
BASE_URL=http://localhost:9090 ./mvnw test
```
```powershell
$env:BASE_URL = "http://localhost:9090"; .\mvnw.cmd test
```
