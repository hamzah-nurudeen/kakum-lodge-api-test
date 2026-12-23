package api.base;

import api.models.BookingRequest;
import api.models.CabinRequest;
import io.restassured.RestAssured;
import io.restassured.response.Response;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static api.specs.RequestSpecs.lodgeApi;
import static io.restassured.RestAssured.given;

/** Every test class extends this. Each test gets its own new cabin, which is removed when the test ends. */
public abstract class BaseTest {

    protected static final long UNKNOWN_ID = 999999999;

    /** This test's own cabin: sleeps 4, 100.00 a night. */
    protected long cabinId;

    private final List<Long> cabinsToRemove = new ArrayList<>();

    @BeforeAll
    static void logFailures() {
        RestAssured.enableLoggingOfRequestAndResponseIfValidationFails();
    }

    @BeforeEach
    void setUp() {
        cabinId = createCabin();
    }

    @AfterEach
    void cleanUp() {
        for (long cabin : cabinsToRemove) {
            for (long booking : bookingIds(cabin)) {
                given().spec(lodgeApi()).delete("/api/bookings/{id}", booking);
            }
            given().spec(lodgeApi()).delete("/api/cabins/{id}", cabin);
        }
    }

    protected long createCabin() {
        long id = given()
                .spec(lodgeApi())
                .body(new CabinRequest("Test cabin", 4, 100.00))
        .when()
                .post("/api/cabins")
        .then()
                .statusCode(201)
                .extract().jsonPath().getLong("id");
        removeAfterTest(id);
        return id;
    }

    protected void removeAfterTest(long cabin) {
        cabinsToRemove.add(cabin);
    }

    /** Sends a request to book this test's cabin and returns the answer, whatever it is. */
    protected Response sendBooking(BookingRequest booking, String key) {
        return given()
                .spec(lodgeApi())
                .header("Idempotency-Key", key)
                .body(booking)
        .when()
                .post("/api/cabins/{cabinId}/bookings", cabinId);
    }

    /** Books this test's cabin and returns the booking's id. Used to set up a test. */
    protected long createBooking(BookingRequest booking) {
        return sendBooking(booking, newKey())
        .then()
                .statusCode(201)
                .extract().jsonPath().getLong("id");
    }

    protected Response getBooking(long bookingId) {
        return given().spec(lodgeApi()).get("/api/bookings/{id}", bookingId);
    }

    /** The bookings on this test's cabin. Used to prove how many were made. */
    protected List<Long> bookingIds() {
        return bookingIds(cabinId);
    }

    private List<Long> bookingIds(long cabin) {
        return given()
                .spec(lodgeApi())
                .queryParam("cabinId", cabin)
        .when()
                .get("/api/bookings")
        .then()
                .statusCode(200)
                .extract().jsonPath().getList("id", Long.class);
    }

    protected static String newKey() {
        return UUID.randomUUID().toString();
    }
}
