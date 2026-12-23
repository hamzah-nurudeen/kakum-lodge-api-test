package api.tests.bookings;

import api.base.BaseTest;
import io.restassured.response.Response;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static api.specs.RequestSpecs.lodgeApi;
import static api.utils.TestData.standardStay;
import static io.restassured.RestAssured.given;
import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertEquals;

@Tag("bookings")
@DisplayName("Cancelling a booking")
class CancelBookingTest extends BaseTest {

    private Response cancel(long bookingId) {
        return given()
                .spec(lodgeApi())
        .when()
                .delete("/api/bookings/{id}", bookingId);
    }

    @Test
    @DisplayName("TC-API-031: Cancel a booking")
    void cancelABooking() {
        // given a booking
        long bookingId = createBooking(standardStay());

        // when it is cancelled
        Response answer = cancel(bookingId);

        // then it can no longer be read or listed
        answer.then()
                .statusCode(204)
                .body(equalTo(""));
        getBooking(bookingId).then().statusCode(404);
        assertEquals(0, bookingIds().size(), "bookings on the cabin");
    }

    @Test
    @DisplayName("TC-API-032: Cancelled dates can be booked again")
    void cancelledDatesCanBeBookedAgain() {
        // given a cancelled booking
        cancel(createBooking(standardStay())).then().statusCode(204);

        // when the same dates are booked again
        Response answer = sendBooking(standardStay(), newKey());

        // then the booking is accepted
        answer.then().statusCode(201);
    }

    @Test
    @DisplayName("TC-API-033: An unknown booking cannot be cancelled")
    void unknownBookingCannotBeCancelled() {
        cancel(UNKNOWN_ID)
        .then()
                .statusCode(404)
                .body(matchesJsonSchemaInClasspath("schemas/error.json"));
    }

    @Test
    @DisplayName("TC-API-033: A booking cannot be cancelled twice")
    void bookingCannotBeCancelledTwice() {
        long bookingId = createBooking(standardStay());
        cancel(bookingId).then().statusCode(204);

        cancel(bookingId)
        .then()
                .statusCode(404)
                .body(matchesJsonSchemaInClasspath("schemas/error.json"));
    }
}
