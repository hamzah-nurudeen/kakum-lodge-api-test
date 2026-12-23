package com.kakum.lodge.apitest.smoke;

import io.restassured.http.ContentType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static com.kakum.lodge.apitest.support.RequestSpecs.lodgeApi;
import static io.restassured.RestAssured.given;

@Tag("smoke")
@DisplayName("The API is up")
class ApiIsUpTest {

    @Test
    @DisplayName("Listing the cabins answers 200 with JSON")
    void listingTheCabinsAnswers200WithJson() {
        given()
                .spec(lodgeApi())
        .when()
                .get("/api/cabins")
        .then()
                .statusCode(200)
                .contentType(ContentType.JSON);
    }
}
