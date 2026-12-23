package com.kakum.lodge.apitest.support;

import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.kakum.lodge.apitest.support.RequestSpecs.lodgeApi;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.anyOf;
import static org.hamcrest.Matchers.is;

/**
 * Sets up a test's own cabins and bookings through the API, and removes them after the test, pass or fail.
 * Because no two tests share a cabin, they can run in any order. Use it as a field:
 * {@code @RegisterExtension final Lodge lodge = new Lodge();}
 */
public final class Lodge implements AfterEachCallback {

    private final List<Long> cabins = new ArrayList<>();

    /** Adds the test plan's cabin C (sleeps 4, 100.00 a night) and returns its id. */
    public long addCabin() {
        Map<String, Object> cabin = Map.of(
                "name", "Test cabin " + UUID.randomUUID(), "sleeps", 4, "nightlyRate", 100.00);
        long id = given().spec(lodgeApi()).body(cabin)
                .when().post("/api/cabins")
                .then().statusCode(201).extract().jsonPath().getLong("id");
        removeAfterTest(id);
        return id;
    }

    /** Books a stay as a precondition and returns the booking's id. */
    public long addBooking(long cabinId, Map<String, Object> stay) {
        return given().spec(lodgeApi()).header("Idempotency-Key", newKey()).body(stay)
                .when().post("/api/cabins/{cabinId}/bookings", cabinId)
                .then().statusCode(201).extract().jsonPath().getLong("id");
    }

    /** The ids of the cabin's live bookings: how a test proves what was, or was not, created. */
    public List<Long> bookingIds(long cabinId) {
        return given().spec(lodgeApi()).queryParam("cabinId", cabinId)
                .when().get("/api/bookings")
                .then().statusCode(200).extract().jsonPath().getList("id", Long.class);
    }

    /** For a cabin the test created itself: remove it, and any bookings on it, when the test ends. */
    public void removeAfterTest(long cabinId) { cabins.add(cabinId); }

    public static String newKey() { return UUID.randomUUID().toString(); }

    @Override
    public void afterEach(ExtensionContext context) {
        for (long cabinId : cabins) {
            bookingIds(cabinId).forEach(id -> delete("/api/bookings/{id}", id));
            delete("/api/cabins/{id}", cabinId);
        }
        cabins.clear();
    }

    /** 404 is fine: the test may have deleted it already. */
    private static void delete(String path, long id) {
        given().spec(lodgeApi()).when().delete(path, id).then().statusCode(anyOf(is(204), is(404)));
    }
}
