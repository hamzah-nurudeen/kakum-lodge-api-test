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
import org.junit.jupiter.params.provider.ValueSource;

import static api.specs.RequestSpecs.lodgeApi;
import static api.utils.TestData.day;
import static api.utils.TestData.standardStay;
import static io.restassured.RestAssured.given;
import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;

@Tag("bookings")
@DisplayName("Booking a cabin")
class BookCabinTest extends BaseTest {

    @Test
    @DisplayName("TC-API-001: Book a free cabin")
    void bookAFreeCabin() {
        // when a free cabin is booked for three nights
        Response answer = sendBooking(standardStay(), newKey());

        // then the answer describes the booking
        answer.then()
                .statusCode(201)
                .contentType(ContentType.JSON)
                .header("Location", endsWith("/api/bookings/" + answer.jsonPath().getLong("id")))
                .header("Idempotent-Replayed", nullValue())
                .body(matchesJsonSchemaInClasspath("schemas/booking.json"))
                .body("cabinId", equalTo((int) cabinId))
                .body("checkIn", equalTo(day(0)))
                .body("checkOut", equalTo(day(3)))
                .body("guests", equalTo(2))
                .body("guestName", equalTo("Ama Mensah"))
                .body("phone", equalTo("0241234567"))
                .body("status", equalTo("CONFIRMED"))
                .body("nightlyPrices", hasSize(3))
                .body("nightlyPrices.price", everyItem(equalTo(100.00f)))
                .body("totalPrice", equalTo(300.00f));

        // and its Location leads to the same booking
        given()
                .spec(lodgeApi())
        .when()
                .get(answer.header("Location"))
        .then()
                .statusCode(200)
                .body(equalTo(answer.asString()));
    }

    @Test
    @DisplayName("TC-API-009: A missing key is rejected")
    void missingKeyIsRejected() {
        given()
                .spec(lodgeApi())
                .body(standardStay())
        .when()
                .post("/api/cabins/{cabinId}/bookings", cabinId)
        .then()
                .statusCode(400)
                .body(matchesJsonSchemaInClasspath("schemas/error.json"))
                .body("message", containsString("Idempotency-Key"));
        assertEquals(0, bookingIds().size(), "bookings on the cabin");
    }

    @Test
    @DisplayName("TC-API-009: A blank key is rejected")
    void blankKeyIsRejected() {
        sendBooking(standardStay(), "")
        .then()
                .statusCode(400)
                .body(matchesJsonSchemaInClasspath("schemas/error.json"))
                .body("message", containsString("Idempotency-Key"));
        assertEquals(0, bookingIds().size(), "bookings on the cabin");
    }

    @ParameterizedTest(name = "TC-API-010: Invalid booking is rejected: {0}")
    @CsvFileSource(resources = "/testdata/invalid-bookings.csv", numLinesToSkip = 1)
    void invalidBookingIsRejected(String problem, Integer checkInDay, Integer checkOutDay, int guests,
                                  String guestName, String phone, String wrongField) {
        // given a booking with one wrong field (an empty day in the file means the date is left out)
        String checkIn = checkInDay == null ? null : day(checkInDay);
        String checkOut = checkOutDay == null ? null : day(checkOutDay);
        BookingRequest booking = new BookingRequest(null, checkIn, checkOut, guests, guestName, phone);

        // when it is sent
        Response answer = sendBooking(booking, newKey());

        // then it is refused, and the error names the wrong field
        answer.then()
                .statusCode(400)
                .body(matchesJsonSchemaInClasspath("schemas/error.json"))
                .body("status", equalTo(400))
                .body("fields", hasKey(wrongField));
        assertEquals(0, bookingIds().size(), "bookings on the cabin");
    }

    @ParameterizedTest(name = "TC-API-011: Unreadable body is rejected: {0}")
    @ValueSource(strings = {"{\"checkIn\": ", "{\"checkIn\": \"next-week\"}"})
    void unreadableBodyIsRejected(String body) {
        given()
                .spec(lodgeApi())
                .header("Idempotency-Key", newKey())
                .body(body)
        .when()
                .post("/api/cabins/{cabinId}/bookings", cabinId)
        .then()
                .statusCode(400)
                .body(matchesJsonSchemaInClasspath("schemas/error.json"));
        assertEquals(0, bookingIds().size(), "bookings on the cabin");
    }

    @ParameterizedTest(name = "TC-API-012: {0} guests in a cabin for 4 gives {1}")
    @CsvSource({"4, 201", "5, 400"})
    void guestsMustFitTheCabin(int guests, int expectedStatus) {
        BookingRequest booking = new BookingRequest(null, day(0), day(3), guests, "Ama Mensah", "0241234567");

        sendBooking(booking, newKey())
        .then()
                .statusCode(expectedStatus);
    }

    @Test
    @DisplayName("TC-API-013: An unknown cabin cannot be booked")
    void unknownCabinCannotBeBooked() {
        given()
                .spec(lodgeApi())
                .header("Idempotency-Key", newKey())
                .body(standardStay())
        .when()
                .post("/api/cabins/{cabinId}/bookings", UNKNOWN_ID)
        .then()
                .statusCode(404)
                .body(matchesJsonSchemaInClasspath("schemas/error.json"))
                .body("status", equalTo(404));
    }
}
