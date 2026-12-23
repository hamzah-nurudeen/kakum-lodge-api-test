package api.models;

/** The JSON body for adding or changing a cabin. */
public record CabinRequest(String name, int sleeps, double nightlyRate) {
}
