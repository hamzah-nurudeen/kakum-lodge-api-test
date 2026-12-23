package com.kakum.lodge;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDate;

import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// GET /api/cabins/{cabinId}/availability?from=&to=: is the cabin free, what's booked, and what would it cost.
// Seed booking 1 holds cabin 2 (Riverside, 900.00 a night) from 20 to 23 December 2026; check-out day is free.
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class CabinAvailabilityTest {

    @Autowired
    private MockMvc mockMvc;

    private ResultActions availability(long cabinId, String from, String to) throws Exception {
        return mockMvc.perform(get("/api/cabins/{cabinId}/availability", cabinId).param("from", from).param("to", to));
    }

    @Test
    void aFreePeriodIsAvailableWithItsPrice() throws Exception {
        availability(2, "2027-01-08", "2027-01-11")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(true))
                .andExpect(jsonPath("$.bookedRanges").isEmpty())
                .andExpect(jsonPath("$.quote.nightlyPrices.length()").value(3))
                .andExpect(jsonPath("$.quote.nightlyPrices[0].night").value("2027-01-08"))
                .andExpect(jsonPath("$.quote.nightlyPrices[0].price").value(900.00))
                .andExpect(jsonPath("$.quote.totalPrice").value(2700.00));
    }

    @Test
    void aBookedPeriodListsTheClashingDatesButNoGuest() throws Exception {
        availability(2, "2026-12-18", "2026-12-22")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(false))
                .andExpect(jsonPath("$.bookedRanges.length()").value(1))
                .andExpect(jsonPath("$.bookedRanges[0].checkIn").value("2026-12-20"))
                .andExpect(jsonPath("$.bookedRanges[0].checkOut").value("2026-12-23"))
                .andExpect(jsonPath("$.quote.totalPrice").value(3600.00))
                .andExpect(jsonPath("$..guestName").isEmpty())
                .andExpect(jsonPath("$..phone").isEmpty());
    }

    @Test
    void checkOutDayIsFree() throws Exception {
        availability(2, "2026-12-23", "2026-12-26").andExpect(jsonPath("$.available").value(true));
        availability(2, "2026-12-17", "2026-12-20").andExpect(jsonPath("$.available").value(true));
    }

    @Test
    void bookedRangesAreListedEarliestFirst() throws Exception {
        String later = """
                {"cabinId":2,"checkIn":"2027-01-10","checkOut":"2027-01-12","guests":2,
                 "guestName":"Ama Mensah","phone":"0244112233"}
                """;
        String earlier = later.replace("2027-01-10", "2027-01-02").replace("2027-01-12", "2027-01-04");
        mockMvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON).content(later))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON).content(earlier))
                .andExpect(status().isCreated());

        availability(2, "2026-12-01", "2027-02-01")
                .andExpect(jsonPath("$.bookedRanges[*].checkIn")
                        .value(contains("2026-12-20", "2027-01-02", "2027-01-10")));
    }

    @Test
    void cancelledBookingsDoNotBlock() throws Exception {
        mockMvc.perform(delete("/api/bookings/1")).andExpect(status().isNoContent());

        availability(2, "2026-12-20", "2026-12-23")
                .andExpect(jsonPath("$.available").value(true))
                .andExpect(jsonPath("$.bookedRanges").isEmpty());
    }

    @Test
    void availableMeansABookingWouldSucceed() throws Exception {
        // Booking refuses a check-in in the past, so this stay is dated from today.
        String from = LocalDate.now().plusMonths(2).toString();
        String to = LocalDate.now().plusMonths(2).plusDays(3).toString();
        availability(3, from, to).andExpect(jsonPath("$.available").value(true));
        mockMvc.perform(post("/api/cabins/3/bookings").header("Idempotency-Key", "avail-check-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"checkIn":"%s","checkOut":"%s","guests":4,
                                 "guestName":"Nana Asante","phone":"0277001122"}
                                """.formatted(from, to)))
                .andExpect(status().isCreated());

        availability(3, from, to).andExpect(jsonPath("$.available").value(false));
    }

    @Test
    void anUnknownCabinIs404() throws Exception {
        availability(99, "2027-01-08", "2027-01-11")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Cabin 99 not found"));
    }

    @Test
    void toMustBeAfterFrom() throws Exception {
        availability(2, "2027-01-08", "2027-01-08")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("'to' must be after 'from'"));
        availability(2, "2027-01-08", "2027-01-01").andExpect(status().isBadRequest());
    }

    @Test
    void aPeriodLongerThanAYearIs400() throws Exception {
        availability(2, "2027-01-01", "2028-01-01").andExpect(status().isOk());
        availability(2, "2027-01-01", "2028-01-02")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Ask about at most 365 nights at a time"));
    }

    @Test
    void missingOrMalformedDatesAre400WithTheParameterNamed() throws Exception {
        mockMvc.perform(get("/api/cabins/2/availability").param("from", "2027-01-08"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.to").value("is required"));
        availability(2, "next-week", "2027-01-11")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.from").value("must be a date (YYYY-MM-DD)"));
    }
}
