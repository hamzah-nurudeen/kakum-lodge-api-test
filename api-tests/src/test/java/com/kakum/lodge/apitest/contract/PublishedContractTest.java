package com.kakum.lodge.apitest.contract;

import io.restassured.path.json.JsonPath;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

import static com.kakum.lodge.apitest.support.RequestSpecs.lodgeApi;
import static io.restassured.RestAssured.given;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;

/**
 * Ties the suite's schemas to the OpenAPI document the API publishes: every field a schema requires must be one the
 * contract promises. The error schema is not here, because the contract does not describe errors (DEF-002).
 */
@Tag("contract")
@DisplayName("The published OpenAPI contract")
class PublishedContractTest {

    @ParameterizedTest(name = "{1} promises every field the {0} schema requires")
    @CsvSource({
            "booking,       BookingResponse",
            "cabin,         CabinResponse",
            "availability,  AvailabilityResponse",
            "booking-event, BookingEventResponse"})
    void promisesEveryFieldTheSchemaRequires(String schema, String component) {
        List<String> required = JsonPath.from(getClass().getResource("/schemas/" + schema + ".json"))
                .getList("required", String.class);
        assertThat(required, not(empty()));

        JsonPath contract =
                given().spec(lodgeApi())
                .when().get("/v3/api-docs")
                .then().statusCode(200).extract().jsonPath();

        for (String field : required) {
            assertThat(contract.getMap("components.schemas." + component + ".properties"), hasKey(field));
        }
    }
}
