package com.kakum.lodge.apitest.smoke;

import com.kakum.lodge.apitest.support.ApiConfig;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;

@Tag("smoke")
@DisplayName("The API is up")
class ApiIsUpTest {

    @Test
    @DisplayName("Listing the cabins answers 200 with JSON")
    void listingTheCabinsAnswers200WithJson() {
        given()
                .baseUri(ApiConfig.baseUrl())
                .accept(ContentType.JSON)
        .when()
                .get("/api/cabins")
        .then()
                .log().ifValidationFails()
                .statusCode(200)
                .contentType(ContentType.JSON);
    }
}
