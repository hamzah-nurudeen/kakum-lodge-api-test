package api.models;

import com.fasterxml.jackson.annotation.JsonInclude;

/** The JSON body for making or changing a booking. A field that is null is left out of the JSON. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record BookingRequest(Long cabinId, String checkIn, String checkOut,
                             int guests, String guestName, String phone) {
}
