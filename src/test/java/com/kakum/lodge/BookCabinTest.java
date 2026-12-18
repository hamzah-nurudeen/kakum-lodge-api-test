package com.kakum.lodge;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// POST /api/cabins/{cabinId}/bookings with an Idempotency-Key: a retried request gets the original 201, never a
// second booking. Cabin 3 (Forest Family) sleeps 6 at 1200.00 a night; seed booking 1 holds cabin 2 for 20-23 Dec 2026.
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class BookCabinTest {

    private static final String KEY = "retry-booking-nana-1";

    private static final String BODY = """
            {"checkIn":"2027-01-08","checkOut":"2027-01-11","guests":4,
             "guestName":"Nana Asante","phone":"0277001122"}
            """;

    @Autowired
    private MockMvc mockMvc;

    private ResultActions book(long cabinId, String key, String body) throws Exception {
        var request = post("/api/cabins/{cabinId}/bookings", cabinId)
                .contentType(MediaType.APPLICATION_JSON).content(body);
        if (key != null) request.header("Idempotency-Key", key);
        return mockMvc.perform(request);
    }

    @Test
    void bookingACabinReturns201WithItsCanonicalAddress() throws Exception {
        book(3, KEY, BODY)
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/api/bookings/3"))
                .andExpect(header().doesNotExist("Idempotent-Replayed"))
                .andExpect(jsonPath("$.id").value(3))
                .andExpect(jsonPath("$.cabinId").value(3))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.nightlyPrices.length()").value(3))
                .andExpect(jsonPath("$.totalPrice").value(3600.00));

        // The existing routes work on it unchanged.
        mockMvc.perform(get("/api/bookings/3")).andExpect(status().isOk())
                .andExpect(jsonPath("$.guestName").value("Nana Asante"));
    }

    @Test
    void aRetryGetsTheOriginalResponseAndCreatesNothing() throws Exception {
        MockHttpServletResponse first = book(3, KEY, BODY).andReturn().getResponse();

        book(3, KEY, BODY)
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", first.getHeader("Location")))
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(content().json(first.getContentAsString(), true));

        mockMvc.perform(get("/api/bookings").param("cabinId", "3")).andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(get("/api/bookings/3/history")).andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(get("/api/bookings/4")).andExpect(status().isNotFound());
    }

    @Test
    void aRetryAfterCancellingStillGetsTheOriginalAnswer() throws Exception {
        book(3, KEY, BODY).andExpect(status().isCreated());
        mockMvc.perform(delete("/api/bookings/3")).andExpect(status().isNoContent());

        // A retry is the same request, so it gets the same 201; it must not book the cabin again.
        book(3, KEY, BODY)
                .andExpect(status().isCreated())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(jsonPath("$.id").value(3));
        mockMvc.perform(get("/api/bookings").param("cabinId", "3")).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void theSameKeyOnADifferentRequestIs422() throws Exception {
        book(3, KEY, BODY).andExpect(status().isCreated());

        book(3, KEY, BODY.replace("2027-01-11", "2027-01-12"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.message").value(
                        "This Idempotency-Key was already used for a different booking request"));
        // Another cabin is a different request too.
        book(1, KEY, BODY.replace("\"guests\":4", "\"guests\":2")).andExpect(status().isUnprocessableContent());

        mockMvc.perform(get("/api/bookings")).andExpect(jsonPath("$.length()").value(3));
    }

    @Test
    void differentKeysAreDifferentBookings() throws Exception {
        book(3, "key-one", BODY).andExpect(status().isCreated());
        book(3, "key-two", BODY.replace("2027-01", "2027-02")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(4));
    }

    @Test
    void aMissingKeyIs400() throws Exception {
        book(3, null, BODY)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The Idempotency-Key header is required"))
                .andExpect(jsonPath("$.fields").isMap());
        book(3, "  ", BODY).andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/bookings").param("cabinId", "3")).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void invalidFieldsAre400WithTheFieldsNamed() throws Exception {
        book(3, KEY, """
                {"checkIn":"2020-01-01","checkOut":"2027-01-11","guests":0,"guestName":"","phone":"0277001122"}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.checkIn").exists())
                .andExpect(jsonPath("$.fields.guests").exists())
                .andExpect(jsonPath("$.fields.guestName").exists());
    }

    @Test
    void checkOutMustBeAfterCheckIn() throws Exception {
        book(3, KEY, BODY.replace("2027-01-11", "2027-01-08"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Check-out must be after check-in"));
    }

    @Test
    void moreGuestsThanTheCabinSleepsIs400() throws Exception {
        // Cabin 1 (Canopy) sleeps 2.
        book(1, KEY, BODY)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Cabin 1 sleeps 2, not 4"));
    }

    @Test
    void anUnknownCabinIs404() throws Exception {
        book(99, KEY, BODY)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Cabin 99 not found"));
    }

    @Test
    void overlappingDatesAre409WithTheClashingRange() throws Exception {
        book(2, KEY, BODY.replace("2027-01-08", "2026-12-21").replace("2027-01-11", "2026-12-24"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.conflicts.length()").value(1))
                .andExpect(jsonPath("$.conflicts[0].checkIn").value("2026-12-20"))
                .andExpect(jsonPath("$.conflicts[0].checkOut").value("2026-12-23"))
                .andExpect(jsonPath("$..guestName").isEmpty());
    }

    @Test
    void aRefusedAttemptReleasesTheKeySoARetryIsJudgedAfresh() throws Exception {
        String overlapping = BODY.replace("2027-01-08", "2026-12-21").replace("2027-01-11", "2026-12-24");
        book(2, KEY, overlapping).andExpect(status().isConflict());

        // The nights free up; the same retry now succeeds instead of replaying the 409.
        mockMvc.perform(delete("/api/bookings/1")).andExpect(status().isNoContent());
        book(2, KEY, overlapping)
                .andExpect(status().isCreated())
                .andExpect(header().doesNotExist("Idempotent-Replayed"));
    }

    @Test
    void retriesArrivingTogetherMakeExactlyOneBooking() throws Exception {
        int retries = 16;
        ExecutorService pool = Executors.newFixedThreadPool(retries);
        CountDownLatch startTogether = new CountDownLatch(1);
        List<Future<MockHttpServletResponse>> attempts = new ArrayList<>();
        for (int i = 0; i < retries; i++) {
            attempts.add(pool.submit(() -> {
                startTogether.await();
                return book(3, KEY, BODY).andReturn().getResponse();
            }));
        }
        startTogether.countDown();

        List<MockHttpServletResponse> responses = new ArrayList<>();
        for (Future<MockHttpServletResponse> attempt : attempts) responses.add(attempt.get());
        pool.shutdown();

        // Each retry either got the booking (made or replayed) or was told the first attempt is still running.
        assertThat(responses).allSatisfy(r -> assertThat(r.getStatus()).isIn(201, 409));
        // A 409 here must be "still in progress", never a date clash: a retry must not be mistaken for a double-booking.
        assertThat(responses).filteredOn(r -> r.getStatus() == 409)
                .allSatisfy(r -> assertThat(r.getContentAsString()).contains("still in progress")
                        .doesNotContain("conflicts"));
        assertThat(responses).filteredOn(r -> r.getStatus() == 201)
                .allSatisfy(r -> assertThat(r.getHeader("Location")).isEqualTo("http://localhost/api/bookings/3"));
        assertThat(responses).filteredOn(r -> r.getStatus() == 201 && r.getHeader("Idempotent-Replayed") == null)
                .hasSize(1);
        mockMvc.perform(get("/api/bookings").param("cabinId", "3")).andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(get("/api/bookings/3/history")).andExpect(jsonPath("$.length()").value(1));
    }
}
