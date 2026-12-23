package api.tests.bookings;

import api.base.BaseTest;
import api.utils.SendTogether;
import io.restassured.response.Response;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static api.specs.RequestSpecs.lodgeApi;
import static api.utils.TestData.standardStay;
import static api.utils.TestData.stay;
import static io.restassured.RestAssured.given;
import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;

@Tag("bookings")
@DisplayName("Booking a cabin: safe to retry")
class BookingRetryTest extends BaseTest {

    @Test
    @DisplayName("TC-API-002: Repeating a create request never makes a second booking")
    void repeatingARequestMakesNoSecondBooking() {
        // given a booking made with a key
        String key = newKey();
        Response first = sendBooking(standardStay(), key);
        first.then().statusCode(201);

        // when the same request is sent again with the same key
        Response retry = sendBooking(standardStay(), key);

        // then the answer is the original booking, and there is still only one
        retry.then()
                .statusCode(201)
                .header("Idempotent-Replayed", "true")
                .header("Location", first.header("Location"))
                .body(matchesJsonSchemaInClasspath("schemas/booking.json"))
                .body(equalTo(first.asString()));
        assertEquals(1, bookingIds().size(), "bookings on the cabin");
    }

    @Test
    @DisplayName("TC-API-003: The same request sent ten times at once makes one booking")
    void sameRequestTenTimesAtOnceMakesOneBooking() throws Exception {
        // given one key
        String key = newKey();

        // when the same request is sent ten times at once
        List<Response> answers = SendTogether.tenTimes(() -> sendBooking(standardStay(), key));

        // then each answer is the one booking (201) or "still in progress" (409)
        Set<Long> ids = new HashSet<>();
        for (Response answer : answers) {
            if (answer.statusCode() == 201) {
                ids.add(answer.jsonPath().getLong("id"));
            } else {
                // "conflicts" would mean the retry was treated as a new booking for taken dates
                answer.then().statusCode(409).body("$", not(hasKey("conflicts")));
            }
        }
        assertEquals(1, ids.size(), "different bookings returned");
        assertEquals(1, bookingIds().size(), "bookings on the cabin");
    }

    @Test
    @DisplayName("TC-API-007: A key cannot be reused for a different request")
    void keyCannotBeReusedForADifferentRequest() {
        // given a booking made with a key
        String key = newKey();
        sendBooking(standardStay(), key).then().statusCode(201);

        // when the key is sent with other dates
        Response answer = sendBooking(stay(10, 12), key);

        // then it is refused and nothing is booked
        answer.then()
                .statusCode(422)
                .body(matchesJsonSchemaInClasspath("schemas/error.json"))
                .body("status", equalTo(422));
        assertEquals(1, bookingIds().size(), "bookings on the cabin");
    }

    @Test
    @DisplayName("TC-API-008: A refused request can be retried with the same key")
    void refusedRequestCanBeRetriedWithTheSameKey() {
        // given a request refused because the cabin was taken, and the cabin is now free
        long otherBooking = createBooking(standardStay());
        String key = newKey();
        sendBooking(standardStay(), key).then().statusCode(409);
        given().spec(lodgeApi()).delete("/api/bookings/{id}", otherBooking).then().statusCode(204);

        // when it is sent again with the same key
        Response retry = sendBooking(standardStay(), key);

        // then it makes a new booking
        retry.then()
                .statusCode(201)
                .header("Idempotent-Replayed", nullValue());
        assertEquals(1, bookingIds().size(), "bookings on the cabin");
    }
}
