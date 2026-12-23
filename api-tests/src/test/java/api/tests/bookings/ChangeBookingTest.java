package api.tests.bookings;

import api.base.BaseTest;
import api.models.BookingRequest;
import io.restassured.response.Response;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import static api.specs.RequestSpecs.lodgeApi;
import static api.utils.TestData.day;
import static api.utils.TestData.dayOrNothing;
import static api.utils.TestData.standardStay;
import static api.utils.TestData.stay;
import static api.utils.TestData.stayInCabin;
import static io.restassured.RestAssured.given;
import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;

@Tag("bookings")
@DisplayName("Changing a booking")
class ChangeBookingTest extends BaseTest {

    private Response change(long bookingId, BookingRequest booking) {
        return given()
                .spec(lodgeApi())
                .body(booking)
        .when()
                .put("/api/bookings/{id}", bookingId);
    }

    @Test
    @DisplayName("TC-API-025: Change the dates and guest details")
    void changeDatesAndGuestDetails() {
        // given a booking
        long bookingId = createBooking(standardStay());

        // when its dates and guest details are changed
        Response answer = change(bookingId,
                new BookingRequest(cabinId, day(10), day(12), 3, "Kofi Boateng", "0209876543"));

        // then the booking has the new details and a new price
        answer.then()
                .statusCode(200)
                .body(matchesJsonSchemaInClasspath("schemas/booking.json"))
                .body("id", equalTo((int) bookingId))
                .body("checkIn", equalTo(day(10)))
                .body("checkOut", equalTo(day(12)))
                .body("guests", equalTo(3))
                .body("guestName", equalTo("Kofi Boateng"))
                .body("phone", equalTo("0209876543"))
                .body("totalPrice", equalTo(200.00f));
        getBooking(bookingId).then().body(equalTo(answer.asString()));
    }

    @Test
    @DisplayName("TC-API-026: A booking can move within its own dates")
    void bookingCanMoveWithinItsOwnDates() {
        long bookingId = createBooking(standardStay());

        change(bookingId, stayInCabin(cabinId, 1, 4))
        .then()
                .statusCode(200)
                .body("checkIn", equalTo(day(1)))
                .body("checkOut", equalTo(day(4)));
    }

    @Test
    @DisplayName("TC-API-027: A booking cannot move onto another booking")
    void bookingCannotMoveOntoAnother() {
        // given two bookings on the cabin
        long bookingId = createBooking(standardStay());
        createBooking(stay(5, 8));
        String before = getBooking(bookingId).asString();

        // when the first is moved onto the second
        Response answer = change(bookingId, stayInCabin(cabinId, 5, 8));

        // then it is refused and stays as it was
        answer.then()
                .statusCode(409)
                .body(matchesJsonSchemaInClasspath("schemas/error.json"))
                .body("conflicts[0].checkIn", equalTo(day(5)))
                .body("conflicts[0].checkOut", equalTo(day(8)));
        getBooking(bookingId).then().body(equalTo(before));
    }

    @ParameterizedTest(name = "TC-API-028: Invalid change is rejected: {0}")
    @CsvFileSource(resources = "/testdata/invalid-booking-fields.csv", numLinesToSkip = 1)
    void invalidChangeIsRejected(String problem, boolean hasCabin, Integer checkInDay, Integer checkOutDay,
                                 int guests, String guestName, String phone, String wrongField) {
        // given a booking
        long bookingId = createBooking(standardStay());
        String before = getBooking(bookingId).asString();

        // when it is changed with one wrong field
        Response answer = change(bookingId, new BookingRequest(hasCabin ? cabinId : null, dayOrNothing(checkInDay),
                dayOrNothing(checkOutDay), guests, guestName, phone));

        // then it is refused and stays as it was
        answer.then()
                .statusCode(400)
                .body(matchesJsonSchemaInClasspath("schemas/error.json"))
                .body("fields", hasKey(wrongField));
        getBooking(bookingId).then().body(equalTo(before));
    }

    @Test
    @DisplayName("TC-API-028: Check-out before check-in is rejected")
    void checkOutBeforeCheckInIsRejected() {
        long bookingId = createBooking(standardStay());
        String before = getBooking(bookingId).asString();

        change(bookingId, stayInCabin(cabinId, 0, -1))
        .then()
                .statusCode(400)
                .body(matchesJsonSchemaInClasspath("schemas/error.json"));
        getBooking(bookingId).then().body(equalTo(before));
    }

    @Test
    @DisplayName("TC-API-029: An unknown booking cannot be changed")
    void unknownBookingCannotBeChanged() {
        change(UNKNOWN_ID, stayInCabin(cabinId, 0, 3))
        .then()
                .statusCode(404)
                .body(matchesJsonSchemaInClasspath("schemas/error.json"));
    }

    @Test
    @DisplayName("TC-API-030: A booking cannot move to an unknown cabin")
    void bookingCannotMoveToAnUnknownCabin() {
        long bookingId = createBooking(standardStay());
        String before = getBooking(bookingId).asString();

        change(bookingId, stayInCabin(UNKNOWN_ID, 0, 3))
        .then()
                .statusCode(404)
                .body(matchesJsonSchemaInClasspath("schemas/error.json"));
        getBooking(bookingId).then().body(equalTo(before));
    }
}
