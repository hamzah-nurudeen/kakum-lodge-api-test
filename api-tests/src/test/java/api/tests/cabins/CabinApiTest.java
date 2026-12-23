package api.tests.cabins;

import api.base.BaseTest;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static api.specs.RequestSpecs.lodgeApi;
import static io.restassured.RestAssured.given;
import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;
import static org.hamcrest.Matchers.hasItem;

@Tag("cabins")
@DisplayName("Cabins")
class CabinApiTest extends BaseTest {

    @Test
    @DisplayName("TC-API-044: List cabins")
    void listCabins() {
        given()
                .spec(lodgeApi())
        .when()
                .get("/api/cabins")
        .then()
                .statusCode(200)
                .contentType(ContentType.JSON)
                .body(matchesJsonSchemaInClasspath("schemas/cabin-list.json"))
                .body("id", hasItem((int) cabinId));
    }
}
