package api.tests.bookings;

import api.base.BaseTest;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static api.specs.RequestSpecs.lodgeApi;
import static api.utils.TestData.standardStay;
import static api.utils.TestData.stayInCabin;
import static io.restassured.RestAssured.given;
import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.hasSize;

@Tag("bookings")
@DisplayName("Reading bookings")
class ReadBookingTest extends BaseTest {

    @Test
    @DisplayName("TC-API-020: List bookings, all and for one cabin")
    void listBookings() {
        // given a booking on this cabin and one on another cabin
        int booking = (int) createBooking(standardStay());
        int otherBooking = given()
                .spec(lodgeApi())
                .body(stayInCabin(createCabin(), 0, 3))
                .post("/api/bookings")
                .then().statusCode(201).extract().path("id");

        // when all bookings are listed, then both are there
        given()
                .spec(lodgeApi())
        .when()
                .get("/api/bookings")
        .then()
                .statusCode(200)
                .body(matchesJsonSchemaInClasspath("schemas/booking-list.json"))
                .body("id", hasItems(booking, otherBooking));

        // when only this cabin's bookings are listed, then only its own is there
        given()
                .spec(lodgeApi())
                .queryParam("cabinId", cabinId)
        .when()
                .get("/api/bookings")
        .then()
                .statusCode(200)
                .body(matchesJsonSchemaInClasspath("schemas/booking-list.json"))
                .body("id", contains(booking));
    }

    @Test
    @DisplayName("TC-API-021: A cabin with no bookings gives an empty list")
    void cabinWithNoBookingsGivesAnEmptyList() {
        given()
                .spec(lodgeApi())
                .queryParam("cabinId", cabinId)
        .when()
                .get("/api/bookings")
        .then()
                .statusCode(200)
                .body("$", hasSize(0));
    }

    @Test
    @DisplayName("TC-API-021: A cabin filter that is not a number is rejected")
    void filterThatIsNotANumberIsRejected() {
        given()
                .spec(lodgeApi())
                .queryParam("cabinId", "abc")
        .when()
                .get("/api/bookings")
        .then()
                .statusCode(400)
                .body(matchesJsonSchemaInClasspath("schemas/error.json"))
                .body("fields", hasKey("cabinId"));
    }

    @Test
    @DisplayName("TC-API-022: Read a booking")
    void readABooking() {
        // given a booking
        Response created = sendBooking(standardStay(), newKey());
        created.then().statusCode(201);

        // when it is read
        Response answer = getBooking(created.jsonPath().getLong("id"));

        // then it is the same as when it was made
        answer.then()
                .statusCode(200)
                .contentType(ContentType.JSON)
                .body(matchesJsonSchemaInClasspath("schemas/booking.json"))
                .body(equalTo(created.asString()));
    }

    @Test
    @DisplayName("TC-API-023: An unknown booking is not found")
    void unknownBookingIsNotFound() {
        getBooking(UNKNOWN_ID)
        .then()
                .statusCode(404)
                .body(matchesJsonSchemaInClasspath("schemas/error.json"))
                .body("status", equalTo(404));
    }

    @Test
    @DisplayName("TC-API-024: A booking id that is not a number is rejected")
    void idThatIsNotANumberIsRejected() {
        given()
                .spec(lodgeApi())
        .when()
                .get("/api/bookings/abc")
        .then()
                .statusCode(400)
                .body(matchesJsonSchemaInClasspath("schemas/error.json"))
                .body("fields", hasKey("id"));
    }
}
