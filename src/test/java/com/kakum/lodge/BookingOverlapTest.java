package com.kakum.lodge;

import com.kakum.lodge.dto.BookingRequest;
import com.kakum.lodge.exception.ConflictException;
import com.kakum.lodge.service.BookingService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// A cabin can't be double-booked: overlapping dates get a clean 409 on the existing POST and PUT.
// Seed booking 1 holds cabin 2 (Riverside) from 20 to 23 December 2026; check-out day is free.
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class BookingOverlapTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private BookingService service;

    private ResultActions bookCabin2(String checkIn, String checkOut) throws Exception {
        return mockMvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                .content(cabin2(checkIn, checkOut)));
    }

    private static String cabin2(String checkIn, String checkOut) {
        return """
                {"cabinId":2,"checkIn":"%s","checkOut":"%s","guests":2,
                 "guestName":"Ama Mensah","phone":"0244112233"}
                """.formatted(checkIn, checkOut);
    }

    @ParameterizedTest(name = "{0}: {1} to {2}")
    @CsvSource({
            "ends the day booking 1 starts,  2026-12-17, 2026-12-20",
            "starts the day booking 1 ends,  2026-12-23, 2026-12-26",
    })
    void backToBackStaysAreAllowed(String why, String checkIn, String checkOut) throws Exception {
        bookCabin2(checkIn, checkOut).andExpect(status().isCreated());
    }

    @ParameterizedTest(name = "{0}: {1} to {2}")
    @CsvSource({
            "same dates,                 2026-12-20, 2026-12-23",
            "starts inside,              2026-12-22, 2026-12-25",
            "ends inside,                2026-12-18, 2026-12-21",
            "covers it,                  2026-12-19, 2026-12-24",
            "sits within it,             2026-12-21, 2026-12-22",
    })
    void overlappingStaysAreRefused(String why, String checkIn, String checkOut) throws Exception {
        bookCabin2(checkIn, checkOut)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.conflicts.length()").value(1))
                .andExpect(jsonPath("$.conflicts[0].checkIn").value("2026-12-20"))
                .andExpect(jsonPath("$.conflicts[0].checkOut").value("2026-12-23"));
    }

    @Test
    void theConflictNamesNoOtherGuest() throws Exception {
        mockMvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                        .content(cabin2("2026-12-20", "2026-12-23")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$..guestName").isEmpty())
                .andExpect(jsonPath("$..phone").isEmpty());
    }

    @Test
    void aRefusedBookingCreatesNothing() throws Exception {
        mockMvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                        .content(cabin2("2026-12-21", "2026-12-22")))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/bookings")).andExpect(jsonPath("$.length()").value(2));
        mockMvc.perform(get("/api/bookings/3")).andExpect(status().isNotFound());
    }

    @Test
    void theSameDatesInAnotherCabinAreFine() throws Exception {
        mockMvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                        .content(cabin2("2026-12-20", "2026-12-23").replace("\"cabinId\":2", "\"cabinId\":3")))
                .andExpect(status().isCreated());
    }

    @Test
    void aBookingCanBeChangedWithinItsOwnDates() throws Exception {
        mockMvc.perform(put("/api/bookings/1").contentType(MediaType.APPLICATION_JSON)
                        .content(cabin2("2026-12-21", "2026-12-23")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.checkIn").value("2026-12-21"));
    }

    @Test
    void anUpdateCannotMoveOntoAnotherBooking() throws Exception {
        // Booking 2 is in cabin 1; moving it into cabin 2 on booking 1's nights must fail.
        mockMvc.perform(put("/api/bookings/2").contentType(MediaType.APPLICATION_JSON)
                        .content(cabin2("2026-12-21", "2026-12-22")))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/bookings/2")).andExpect(jsonPath("$.cabinId").value(1));
        mockMvc.perform(get("/api/bookings/2/history")).andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void cancellingFreesTheDates() throws Exception {
        mockMvc.perform(delete("/api/bookings/1")).andExpect(status().isNoContent());

        mockMvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                        .content(cabin2("2026-12-20", "2026-12-23")))
                .andExpect(status().isCreated());
    }

    @Test
    void guestsRacingForTheSameNightsGetExactlyOneBooking() throws Exception {
        int guests = 16;
        ExecutorService pool = Executors.newFixedThreadPool(guests);
        CountDownLatch startTogether = new CountDownLatch(1);
        List<Future<Boolean>> attempts = new ArrayList<>();
        for (int i = 0; i < guests; i++) {
            BookingRequest request = new BookingRequest(3L, LocalDate.parse("2027-03-01"),
                    LocalDate.parse("2027-03-04"), 2, "Guest " + i, "0200000000");
            Callable<Boolean> attempt = () -> {
                startTogether.await();
                try {
                    service.create(request);
                    return true;
                } catch (ConflictException refused) {
                    return false;
                }
            };
            attempts.add(pool.submit(attempt));
        }
        startTogether.countDown();

        int booked = 0;
        try {
            for (Future<Boolean> attempt : attempts) {
                if (attempt.get()) {
                    booked++;
                }
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(booked).isEqualTo(1);
        assertThat(service.list(3L)).hasSize(1);
    }
}
