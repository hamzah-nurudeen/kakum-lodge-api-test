package api.models;

import com.fasterxml.jackson.annotation.JsonInclude;

/** The JSON body for adding or changing a cabin. A field that is null is left out of the JSON. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CabinRequest(String name, int sleeps, Double nightlyRate) {
}
