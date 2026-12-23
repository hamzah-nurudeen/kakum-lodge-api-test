package api.tests.bookings;

import api.base.BaseTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static api.specs.RequestSpecs.lodgeApi;
import static api.utils.TestData.day;
import static api.utils.TestData.standardStay;
import static api.utils.TestData.stayInCabin;
import static io.restassured.RestAssured.given;
import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;
import static org.hamcrest.Matchers.contains;

@Tag("bookings")
@DisplayName("Booking history")
class BookingHistoryTest extends BaseTest {

    @Test
    @DisplayName("TC-API-034: History keeps every change, even after cancelling")
    void historyKeepsEveryChange() {
        // given a booking that was made, changed and then cancelled
        long bookingId = createBooking(standardStay());
        given().spec(lodgeApi()).body(stayInCabin(cabinId, 10, 12)).put("/api/bookings/{id}", bookingId)
                .then().statusCode(200);
        given().spec(lodgeApi()).delete("/api/bookings/{id}", bookingId)
                .then().statusCode(204);

        // when its history is read, then all three steps are there, oldest first
        given()
                .spec(lodgeApi())
        .when()
                .get("/api/bookings/{id}/history", bookingId)
        .then()
                .statusCode(200)
                .body(matchesJsonSchemaInClasspath("schemas/booking-history.json"))
                .body("type", contains("CREATED", "UPDATED", "CANCELLED"))
                .body("booking.checkIn", contains(day(0), day(10), day(10)))
                .body("booking.status", contains("CONFIRMED", "CONFIRMED", "CANCELLED"));
    }

    @Test
    @DisplayName("TC-API-035: An unknown booking has no history")
    void unknownBookingHasNoHistory() {
        given()
                .spec(lodgeApi())
        .when()
                .get("/api/bookings/{id}/history", UNKNOWN_ID)
        .then()
                .statusCode(404)
                .body(matchesJsonSchemaInClasspath("schemas/error.json"));
    }
}
