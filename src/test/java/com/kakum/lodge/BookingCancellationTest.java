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

// DELETE now cancels instead of removing: the record is kept, but callers see the same behaviour as before.
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class BookingCancellationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void cancellingKeepsTheRecord() throws Exception {
        mockMvc.perform(delete("/api/bookings/1")).andExpect(status().isNoContent());

        mockMvc.perform(get("/api/bookings/1/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[-1:].type").value("CANCELLED"))
                .andExpect(jsonPath("$[-1:].booking.status").value("CANCELLED"))
                .andExpect(jsonPath("$[-1:].booking.guestName").value("Efua Sarpong"));
    }

    @Test
    void aCancelledBookingIsHiddenFromTheList() throws Exception {
        mockMvc.perform(delete("/api/bookings/1")).andExpect(status().isNoContent());

        mockMvc.perform(get("/api/bookings"))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(2));
        mockMvc.perform(get("/api/bookings").param("cabinId", "2"))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void aCancelledBookingCannotBeCancelledOrUpdatedAgain() throws Exception {
        mockMvc.perform(delete("/api/bookings/1")).andExpect(status().isNoContent());

        mockMvc.perform(delete("/api/bookings/1")).andExpect(status().isNotFound());
        mockMvc.perform(put("/api/bookings/1").contentType(MediaType.APPLICATION_JSON).content("""
                        {"cabinId":2,"checkIn":"2027-02-01","checkOut":"2027-02-03","guests":2,
                         "guestName":"Efua Sarpong","phone":"0246677889"}
                        """))
                .andExpect(status().isNotFound());

        // Only CREATED and the one CANCELLED: the refused second cancel and update left no trace.
        mockMvc.perform(get("/api/bookings/1/history"))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[1].type").value("CANCELLED"));
    }

    @Test
    void responsesShowTheStatus() throws Exception {
        mockMvc.perform(get("/api/bookings/1"))
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
    }
}
