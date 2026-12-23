package com.kakum.lodge.apitest.support;

import io.restassured.module.jsv.JsonSchemaValidator;
import org.hamcrest.Matcher;

/**
 * Checks a whole response body against a schema in {@code src/test/resources/schemas}. The schemas require every
 * field the contract promises, with its type, and allow extra ones, so a new field never fails an unrelated test.
 */
public final class Schemas {

    private Schemas() {}

    /** For example {@code body(matchesSchema("booking"))}. */
    public static Matcher<?> matchesSchema(String name) {
        return JsonSchemaValidator.matchesJsonSchemaInClasspath("schemas/" + name + ".json");
    }
}
