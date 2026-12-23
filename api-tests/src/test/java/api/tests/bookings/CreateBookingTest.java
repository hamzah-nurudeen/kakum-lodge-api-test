package api.tests.bookings;

import api.base.BaseTest;
import api.models.BookingRequest;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import org.junit.jupiter.params.provider.CsvSource;

import static api.specs.RequestSpecs.lodgeApi;
import static api.utils.TestData.day;
import static api.utils.TestData.dayOrNothing;
import static api.utils.TestData.stayInCabin;
import static io.restassured.RestAssured.given;
import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;

@Tag("bookings")
@DisplayName("Making a booking with POST /api/bookings")
class CreateBookingTest extends BaseTest {

    private Response create(BookingRequest booking) {
        return given()
                .spec(lodgeApi())
                .body(booking)
        .when()
                .post("/api/bookings");
    }

    @Test
    @DisplayName("TC-API-014: Book a free cabin")
    void bookAFreeCabin() {
        // when a free cabin is booked for three nights
        Response answer = create(stayInCabin(cabinId, 0, 3));

        // then the answer describes the booking
        answer.then()
                .statusCode(201)
                .contentType(ContentType.JSON)
                .header("Location", endsWith("/api/bookings/" + answer.jsonPath().getLong("id")))
                .body(matchesJsonSchemaInClasspath("schemas/booking.json"))
                .body("cabinId", equalTo((int) cabinId))
                .body("checkIn", equalTo(day(0)))
                .body("checkOut", equalTo(day(3)))
                .body("guests", equalTo(2))
                .body("guestName", equalTo("Ama Mensah"))
                .body("phone", equalTo("0241234567"))
                .body("status", equalTo("CONFIRMED"))
                .body("nightlyPrices", hasSize(3))
                .body("totalPrice", equalTo(300.00f));
        assertEquals(1, bookingIds().size(), "bookings on the cabin");
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({
            "TC-API-015: Repeating the same request is rejected, 0, 3",
            "TC-API-016: Overlapping dates are rejected,         1, 4"})
    void takenDatesAreRejected(String testCase, int checkInDay, int checkOutDay) {
        // given the cabin is booked from day 0 to day 3
        create(stayInCabin(cabinId, 0, 3)).then().statusCode(201);

        // when dates that clash with it are requested
        Response answer = create(stayInCabin(cabinId, checkInDay, checkOutDay));

        // then the request is refused and shows the taken dates
        answer.then()
                .statusCode(409)
                .body(matchesJsonSchemaInClasspath("schemas/error.json"))
                .body("conflicts", hasSize(1))
                .body("conflicts[0].checkIn", equalTo(day(0)))
                .body("conflicts[0].checkOut", equalTo(day(3)));
        assertEquals(1, bookingIds().size(), "bookings on the cabin");
    }

    @ParameterizedTest(name = "TC-API-017: Invalid booking is rejected: {0}")
    @CsvFileSource(resources = "/testdata/invalid-booking-fields.csv", numLinesToSkip = 1)
    void invalidBookingIsRejected(String problem, boolean hasCabin, Integer checkInDay, Integer checkOutDay,
                                  int guests, String guestName, String phone, String wrongField) {
        // given a booking with one wrong field
        BookingRequest booking = new BookingRequest(hasCabin ? cabinId : null, dayOrNothing(checkInDay),
                dayOrNothing(checkOutDay), guests, guestName, phone);

        // when it is sent
        Response answer = create(booking);

        // then it is refused, and the error names the wrong field
        answer.then()
                .statusCode(400)
                .body(matchesJsonSchemaInClasspath("schemas/error.json"))
                .body("fields", hasKey(wrongField));
        assertEquals(0, bookingIds().size(), "bookings on the cabin");
    }

    @Test
    @DisplayName("TC-API-018: Check-out before check-in is rejected")
    void checkOutBeforeCheckInIsRejected() {
        create(stayInCabin(cabinId, 0, -1))
        .then()
                .statusCode(400)
                .body(matchesJsonSchemaInClasspath("schemas/error.json"))
                .body("message", equalTo("Check-out must be after check-in"));
        assertEquals(0, bookingIds().size(), "bookings on the cabin");
    }

    @Test
    @DisplayName("TC-API-019: An unknown cabin cannot be booked")
    void unknownCabinCannotBeBooked() {
        create(stayInCabin(UNKNOWN_ID, 0, 3))
        .then()
                .statusCode(404)
                .body(matchesJsonSchemaInClasspath("schemas/error.json"))
                .body("status", equalTo(404));
    }
}
