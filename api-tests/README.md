# Kakum Lodge API tests

Black-box tests for the booking API, written with REST Assured and JUnit. What they cover and why is in the
[test plan](../docs/test-plan.md).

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
