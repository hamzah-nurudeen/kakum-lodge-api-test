package api.tests.availability;

import api.base.BaseTest;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static api.specs.RequestSpecs.lodgeApi;
import static api.utils.TestData.day;
import static api.utils.TestData.standardStay;
import static io.restassured.RestAssured.given;
import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;

@Tag("availability")
@DisplayName("Checking if a cabin is free")
class AvailabilityTest extends BaseTest {

    private Response availability(long cabin, String from, String to) {
        return given()
                .spec(lodgeApi())
                .queryParam("from", from)
                .queryParam("to", to)
        .when()
                .get("/api/cabins/{cabinId}/availability", cabin);
    }

    @Test
    @DisplayName("TC-API-036: A cabin with no bookings is free")
    void cabinWithNoBookingsIsFree() {
        availability(cabinId, day(0), day(3))
        .then()
                .statusCode(200)
                .contentType(ContentType.JSON)
                .body(matchesJsonSchemaInClasspath("schemas/availability.json"))
                .body("available", equalTo(true))
                .body("bookedRanges", hasSize(0))
                .body("quote.nightlyPrices", hasSize(3))
                .body("quote.totalPrice", equalTo(300.00f));
    }

    @Test
    @DisplayName("TC-API-037: A booked cabin is not free")
    void bookedCabinIsNotFree() {
        // given the cabin is booked from day 0 to day 3
        createBooking(standardStay());

        // when one of those nights is checked
        Response answer = availability(cabinId, day(1), day(2));

        // then it is taken, showing the dates but not who booked them
        answer.then()
                .statusCode(200)
                .body(matchesJsonSchemaInClasspath("schemas/availability.json"))
                .body("available", equalTo(false))
                .body("bookedRanges", hasSize(1))
                .body("bookedRanges[0].checkIn", equalTo(day(0)))
                .body("bookedRanges[0].checkOut", equalTo(day(3)))
                .body(not(containsString("Ama Mensah")))
                .body(not(containsString("0241234567")));
    }

    @Test
    @DisplayName("TC-API-038: A cabin is free from the check-out day")
    void cabinIsFreeFromTheCheckOutDay() {
        createBooking(standardStay());

        availability(cabinId, day(3), day(5))
        .then()
                .statusCode(200)
                .body("available", equalTo(true));
    }

    @Test
    @DisplayName("TC-API-039: A missing date is rejected")
    void missingDateIsRejected() {
        given()
                .spec(lodgeApi())
                .queryParam("from", day(0))
        .when()
                .get("/api/cabins/{cabinId}/availability", cabinId)
        .then()
                .statusCode(400)
                .body(matchesJsonSchemaInClasspath("schemas/error.json"))
                .body("fields", hasKey("to"));
    }

    @Test
    @DisplayName("TC-API-039: A malformed date is rejected")
    void malformedDateIsRejected() {
        availability(cabinId, "next-week", day(3))
        .then()
                .statusCode(400)
                .body(matchesJsonSchemaInClasspath("schemas/error.json"))
                .body("fields", hasKey("from"));
    }

    @Test
    @DisplayName("TC-API-039: Reversed dates are rejected")
    void reversedDatesAreRejected() {
        availability(cabinId, day(3), day(0))
        .then()
                .statusCode(400)
                .body(matchesJsonSchemaInClasspath("schemas/error.json"));
    }

    @ParameterizedTest(name = "TC-API-040: Asking about {0} nights gives {1}")
    @CsvSource({"365, 200", "366, 400"})
    void atMost365NightsCanBeChecked(int nights, int expectedStatus) {
        availability(cabinId, day(0), day(nights))
        .then()
                .statusCode(expectedStatus);
    }

    @Test
    @DisplayName("TC-API-041: An unknown cabin is not found")
    void unknownCabinIsNotFound() {
        availability(UNKNOWN_ID, day(0), day(3))
        .then()
                .statusCode(404)
                .body(matchesJsonSchemaInClasspath("schemas/error.json"));
    }
}
