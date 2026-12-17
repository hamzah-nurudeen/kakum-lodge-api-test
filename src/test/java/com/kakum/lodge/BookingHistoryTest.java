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

// GET /api/bookings/{id}/history: every change to a booking, oldest first, so a disputed stay can be reconstructed.
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class BookingHistoryTest {

    @Autowired
    private MockMvc mockMvc;

    private static final String BODY = """
            {"cabinId":3,"checkIn":"2027-01-08","checkOut":"2027-01-11","guests":4,
             "guestName":"Nana Asante","phone":"0277001122"}
            """;

    @Test
    void recordsEveryChangeInOrderWithASnapshot() throws Exception {
        mockMvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated());
        mockMvc.perform(put("/api/bookings/3").contentType(MediaType.APPLICATION_JSON)
                        .content(BODY.replace("2027-01-11", "2027-01-12")))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/bookings/3")).andExpect(status().isNoContent());

        mockMvc.perform(get("/api/bookings/3/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].type").value("CREATED"))
                .andExpect(jsonPath("$[0].at").exists())
                .andExpect(jsonPath("$[0].booking.checkOut").value("2027-01-11"))
                .andExpect(jsonPath("$[0].booking.status").value("CONFIRMED"))
                .andExpect(jsonPath("$[1].type").value("UPDATED"))
                .andExpect(jsonPath("$[1].booking.checkOut").value("2027-01-12"))
                .andExpect(jsonPath("$[2].type").value("CANCELLED"))
                .andExpect(jsonPath("$[2].booking.checkOut").value("2027-01-12"))
                .andExpect(jsonPath("$[2].booking.status").value("CANCELLED"));
    }

    @Test
    void seedBookingsStartWithACreatedEvent() throws Exception {
        mockMvc.perform(get("/api/bookings/1/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].type").value("CREATED"))
                .andExpect(jsonPath("$[0].booking.guestName").value("Efua Sarpong"));
    }

    @Test
    void refusedChangesLeaveNoTrace() throws Exception {
        mockMvc.perform(put("/api/bookings/1").contentType(MediaType.APPLICATION_JSON)
                        .content(BODY.replace("\"cabinId\":3", "\"cabinId\":99")))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/bookings/1/history"))
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void aBookingThatNeverExistedHasNoHistory() throws Exception {
        mockMvc.perform(get("/api/bookings/999/history"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Booking 999 not found"));
    }
}
