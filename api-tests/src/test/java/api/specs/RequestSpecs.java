package api.specs;

import io.restassured.builder.RequestSpecBuilder;
import io.restassured.http.ContentType;
import io.restassured.specification.RequestSpecification;

/** The settings every request shares: the API's address and JSON in and out. */
public class RequestSpecs {

    public static RequestSpecification lodgeApi() {
        return new RequestSpecBuilder()
                .setBaseUri(baseUrl())
                .setContentType(ContentType.JSON)
                .setAccept(ContentType.JSON)
                .build();
    }

    /** Set the BASE_URL environment variable to test another address. */
    private static String baseUrl() {
        String url = System.getenv("BASE_URL");
        return url == null ? "http://localhost:8080" : url;
    }
}
