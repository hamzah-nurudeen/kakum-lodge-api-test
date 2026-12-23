package api.tests.cabins;

import api.base.BaseTest;
import api.models.CabinRequest;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import static api.specs.RequestSpecs.lodgeApi;
import static api.utils.TestData.standardStay;
import static io.restassured.RestAssured.given;
import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasKey;

@Tag("cabins")
@DisplayName("Cabins")
class CabinApiTest extends BaseTest {

    private Response getCabin(long id) {
        return given().spec(lodgeApi()).get("/api/cabins/{id}", id);
    }

    private Response changeCabin(long id, CabinRequest cabin) {
        return given()
                .spec(lodgeApi())
                .body(cabin)
        .when()
                .put("/api/cabins/{id}", id);
    }

    @Test
    @DisplayName("TC-API-042: Add a cabin")
    void addACabin() {
        // when a cabin is added
        Response answer = given()
                .spec(lodgeApi())
                .body(new CabinRequest("Lakeside", 4, 100.00))
        .when()
                .post("/api/cabins");
        answer.then().statusCode(201);
        long id = answer.jsonPath().getLong("id");
        removeAfterTest(id);

        // then the answer describes it and says where to find it
        answer.then()
                .contentType(ContentType.JSON)
                .header("Location", endsWith("/api/cabins/" + id))
                .body(matchesJsonSchemaInClasspath("schemas/cabin.json"))
                .body("name", equalTo("Lakeside"))
                .body("sleeps", equalTo(4))
                .body("nightlyRate", equalTo(100.00f));
    }

    @ParameterizedTest(name = "TC-API-043: Invalid cabin is rejected: {0}")
    @CsvFileSource(resources = "/testdata/invalid-cabins.csv", numLinesToSkip = 1)
    void invalidCabinIsRejected(String problem, String name, int sleeps, Double nightlyRate, String wrongField) {
        given()
                .spec(lodgeApi())
                .body(new CabinRequest(name, sleeps, nightlyRate))
        .when()
                .post("/api/cabins")
        .then()
                .statusCode(400)
                .body(matchesJsonSchemaInClasspath("schemas/error.json"))
                .body("fields", hasKey(wrongField));
    }

    @Test
    @DisplayName("TC-API-044: List cabins")
    void listCabins() {
        given()
                .spec(lodgeApi())
        .when()
                .get("/api/cabins")
        .then()
                .statusCode(200)
                .contentType(ContentType.JSON)
                .body(matchesJsonSchemaInClasspath("schemas/cabin-list.json"))
                .body("id", hasItem((int) cabinId));
    }

    @Test
    @DisplayName("TC-API-045: Read a cabin")
    void readACabin() {
        getCabin(cabinId)
        .then()
                .statusCode(200)
                .body(matchesJsonSchemaInClasspath("schemas/cabin.json"))
                .body("id", equalTo((int) cabinId))
                .body("name", equalTo("Test cabin"))
                .body("sleeps", equalTo(4))
                .body("nightlyRate", equalTo(100.00f));
    }

    @Test
    @DisplayName("TC-API-046: Change a cabin")
    void changeACabin() {
        // when the cabin's details are changed
        Response answer = changeCabin(cabinId, new CabinRequest("Hilltop", 6, 150.00));

        // then it has the new details
        answer.then()
                .statusCode(200)
                .body(matchesJsonSchemaInClasspath("schemas/cabin.json"))
                .body("id", equalTo((int) cabinId))
                .body("name", equalTo("Hilltop"))
                .body("sleeps", equalTo(6))
                .body("nightlyRate", equalTo(150.00f));
        getCabin(cabinId).then().body(equalTo(answer.asString()));
    }

    @ParameterizedTest(name = "TC-API-047: Invalid change to a cabin is rejected: {0}")
    @CsvFileSource(resources = "/testdata/invalid-cabins.csv", numLinesToSkip = 1)
    void invalidChangeIsRejected(String problem, String name, int sleeps, Double nightlyRate, String wrongField) {
        String before = getCabin(cabinId).asString();

        changeCabin(cabinId, new CabinRequest(name, sleeps, nightlyRate))
        .then()
                .statusCode(400)
                .body(matchesJsonSchemaInClasspath("schemas/error.json"))
                .body("fields", hasKey(wrongField));
        getCabin(cabinId).then().body(equalTo(before));
    }

    @Test
    @DisplayName("TC-API-048: A new rate does not change the price of an existing booking")
    void newRateDoesNotChangeExistingBookings() {
        // given a booking made at 100.00 a night
        long bookingId = createBooking(standardStay());

        // when the cabin's rate goes up
        changeCabin(cabinId, new CabinRequest("Test cabin", 4, 150.00)).then().statusCode(200);

        // then the booking still costs what it did
        getBooking(bookingId).then().body("totalPrice", equalTo(300.00f));
    }

    @Test
    @DisplayName("TC-API-049: Remove a cabin")
    void removeACabin() {
        given()
                .spec(lodgeApi())
        .when()
                .delete("/api/cabins/{id}", cabinId)
        .then()
                .statusCode(204)
                .body(equalTo(""));
        getCabin(cabinId).then().statusCode(404);
    }

    @Test
    @DisplayName("TC-API-050: An unknown cabin cannot be read, changed or removed")
    void unknownCabinIsNotFound() {
        getCabin(UNKNOWN_ID)
                .then().statusCode(404).body(matchesJsonSchemaInClasspath("schemas/error.json"));
        changeCabin(UNKNOWN_ID, new CabinRequest("Hilltop", 6, 150.00))
                .then().statusCode(404).body(matchesJsonSchemaInClasspath("schemas/error.json"));
        given().spec(lodgeApi()).delete("/api/cabins/{id}", UNKNOWN_ID)
                .then().statusCode(404).body(matchesJsonSchemaInClasspath("schemas/error.json"));
    }
}
