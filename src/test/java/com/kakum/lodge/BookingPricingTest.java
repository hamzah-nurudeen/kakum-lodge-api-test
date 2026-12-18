package com.kakum.lodge;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Each booking stores the price it was made at, so a rate change never rewrites what a past stay cost.
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class BookingPricingTest {

    @Autowired
    private MockMvc mockMvc;

    // Cabin 3, Forest Family, 1200.00 a night: three nights.
    private static final String BODY = """
            {"cabinId":3,"checkIn":"2027-01-08","checkOut":"2027-01-11","guests":4,
             "guestName":"Nana Asante","phone":"0277001122"}
            """;

    private static final String RAISE_CABIN_3_RATE = """
            {"name":"Forest Family","sleeps":6,"nightlyRate":1500.00}
            """;

    @Test
    void aNewBookingIsPricedNightByNight() throws Exception {
        mockMvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nightlyPrices.length()").value(3))
                .andExpect(jsonPath("$.nightlyPrices[0].night").value("2027-01-08"))
                .andExpect(jsonPath("$.nightlyPrices[0].price").value(1200.00))
                .andExpect(jsonPath("$.nightlyPrices[2].night").value("2027-01-10"))
                .andExpect(jsonPath("$.totalPrice").value(3600.00));
    }

    @Test
    void seedBookingsArePricedToo() throws Exception {
        // Booking 1: cabin 2, Riverside, 900.00 a night, 20 to 23 December.
        mockMvc.perform(get("/api/bookings/1"))
                .andExpect(jsonPath("$.nightlyPrices.length()").value(3))
                .andExpect(jsonPath("$.totalPrice").value(2700.00));
    }

    @Test
    void aRateChangeDoesNotRewriteAnExistingBooking() throws Exception {
        mockMvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated());
        mockMvc.perform(put("/api/cabins/3").contentType(MediaType.APPLICATION_JSON).content(RAISE_CABIN_3_RATE))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/bookings/3"))
                .andExpect(jsonPath("$.nightlyPrices[0].price").value(1200.00))
                .andExpect(jsonPath("$.totalPrice").value(3600.00));
    }

    @Test
    void changingTheDatesRepricesAtTodaysRateAndHistoryKeepsTheOldPrice() throws Exception {
        mockMvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated());
        mockMvc.perform(put("/api/cabins/3").contentType(MediaType.APPLICATION_JSON).content(RAISE_CABIN_3_RATE))
                .andExpect(status().isOk());

        // Four nights at the new rate.
        mockMvc.perform(put("/api/bookings/3").contentType(MediaType.APPLICATION_JSON)
                        .content(BODY.replace("2027-01-11", "2027-01-12")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nightlyPrices.length()").value(4))
                .andExpect(jsonPath("$.totalPrice").value(6000.00));

        mockMvc.perform(get("/api/bookings/3/history"))
                .andExpect(jsonPath("$[0].booking.totalPrice").value(3600.00))
                .andExpect(jsonPath("$[1].booking.totalPrice").value(6000.00));
    }

    @Test
    void aCancelledBookingKeepsItsPriceInHistory() throws Exception {
        mockMvc.perform(delete("/api/bookings/1")).andExpect(status().isNoContent());

        mockMvc.perform(get("/api/bookings/1/history"))
                .andExpect(jsonPath("$[1].type").value("CANCELLED"))
                .andExpect(jsonPath("$[1].booking.totalPrice").value(2700.00));
    }
}
