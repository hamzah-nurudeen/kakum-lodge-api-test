package com.kakum.lodge.apitest.support;

import io.restassured.builder.RequestSpecBuilder;
import io.restassured.config.LogConfig;
import io.restassured.config.RestAssuredConfig;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;

import static io.restassured.config.JsonConfig.jsonConfig;
import static io.restassured.common.config.NumberReturnType.BIG_DECIMAL;

/** The one place that says how every request is sent. Tests start with {@code given().spec(lodgeApi())}. */
public final class RequestSpecs {

    private static final RestAssuredConfig CONFIG = RestAssuredConfig.config()
            // Print the request and response of a failed check only, so a passing run stays quiet.
            .logConfig(LogConfig.logConfig().enableLoggingOfRequestAndResponseIfValidationFails())
            // Read prices exactly: as floats, 0.1 + 0.2 is not 0.3.
            .jsonConfig(jsonConfig().numberReturnType(BIG_DECIMAL));

    private RequestSpecs() {}

    /** The API's address, JSON in and out, no credentials (the API has none). */
    public static RequestSpecification lodgeApi() {
        return new RequestSpecBuilder()
                .setBaseUri(ApiConfig.baseUrl())
                .setContentType(ContentType.JSON)
                .setAccept(ContentType.JSON)
                .setConfig(CONFIG)
                .build();
    }
}
