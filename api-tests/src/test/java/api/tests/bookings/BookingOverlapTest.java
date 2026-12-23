package api.tests.bookings;

import api.base.BaseTest;
import api.utils.SendTogether;
import io.restassured.response.Response;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.util.List;

import static api.utils.TestData.day;
import static api.utils.TestData.standardStay;
import static api.utils.TestData.stay;
import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;

@Tag("bookings")
@DisplayName("Booking a cabin: no double booking")
class BookingOverlapTest extends BaseTest {

    @ParameterizedTest(name = "TC-API-004: Overlapping dates are rejected: {0}")
    @CsvFileSource(resources = "/testdata/overlapping-stays.csv", numLinesToSkip = 1)
    void overlappingDatesAreRejected(String overlap, int checkInDay, int checkOutDay) {
        // given the cabin is booked from day 0 to day 3
        createBooking(standardStay());

        // when another guest asks for overlapping dates
        Response answer = sendBooking(stay(checkInDay, checkOutDay), newKey());

        // then it is refused, showing the taken dates but not who booked them
        answer.then()
                .statusCode(409)
                .body(matchesJsonSchemaInClasspath("schemas/error.json"))
                .body("status", equalTo(409))
                .body("conflicts", hasSize(1))
                .body("conflicts[0].checkIn", equalTo(day(0)))
                .body("conflicts[0].checkOut", equalTo(day(3)))
                .body(not(containsString("Ama Mensah")))
                .body(not(containsString("0241234567")));
        assertEquals(1, bookingIds().size(), "bookings on the cabin");
    }

    @Test
    @DisplayName("TC-API-005: Ten guests race for the same nights and one gets them")
    void tenGuestsRaceAndOneGetsTheCabin() throws Exception {
        // when ten guests, each with their own key, ask for the same nights at once
        List<Response> answers = SendTogether.tenTimes(() -> sendBooking(standardStay(), newKey()));

        // then one is booked and nine are refused
        int booked = 0;
        for (Response answer : answers) {
            if (answer.statusCode() == 201) {
                booked++;
            } else {
                answer.then().statusCode(409).body("conflicts", hasSize(1));
            }
        }
        assertEquals(1, booked, "guests who got the cabin");
        assertEquals(1, bookingIds().size(), "bookings on the cabin");
    }

    @Test
    @DisplayName("TC-API-006: A stay can start or end on the day another ends or starts")
    void backToBackStaysAreAllowed() {
        // given the cabin is booked from day 0 to day 3
        createBooking(standardStay());

        // when stays are booked right after and right before it
        Response after = sendBooking(stay(3, 5), newKey());
        Response before = sendBooking(stay(-2, 0), newKey());

        // then both are accepted
        after.then().statusCode(201);
        before.then().statusCode(201);
        assertEquals(3, bookingIds().size(), "bookings on the cabin");
    }
}
