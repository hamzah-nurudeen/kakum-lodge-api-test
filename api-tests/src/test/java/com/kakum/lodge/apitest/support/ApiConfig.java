package com.kakum.lodge.apitest.support;

/** Where the API under test is. Set {@code BASE_URL} to point the suite at another environment. */
public final class ApiConfig {

    private static final String DEFAULT_BASE_URL = "http://localhost:8080";

    private ApiConfig() {}

    public static String baseUrl() {
        String fromEnvironment = System.getenv("BASE_URL");
        return fromEnvironment == null || fromEnvironment.isBlank() ? DEFAULT_BASE_URL : fromEnvironment;
    }
}
