package com.kakum.lodge;

import com.kakum.lodge.dto.DateRange;
import com.kakum.lodge.exception.ConflictException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// The shape of error bodies, through the real exception handler and JSON setup. A stub controller throws each error
// so its body can be checked in isolation. The real flows that produce them are tested end to end elsewhere:
// overlapping dates (409) in BookingOverlapTest and BookCabinTest; a retry replayed with one booking made, and a
// key reused for a different request (422), in BookCabinTest.
@SpringBootTest
@AutoConfigureMockMvc
@Import(ErrorResponseTest.ThrowingController.class)
class ErrorResponseTest {

    @Autowired
    private MockMvc mockMvc;

    @TestConfiguration
    @RestController
    static class ThrowingController {
        @GetMapping("/test/conflict")
        void conflict() {
            throw new ConflictException("Cabin 1 is already booked for those dates",
                    List.of(new DateRange(LocalDate.parse("2027-01-08"), LocalDate.parse("2027-01-11"))));
        }

        @GetMapping("/test/conflict-without-ranges")
        void conflictWithoutRanges() {
            throw new ConflictException("A request with this Idempotency-Key is still in progress");
        }
    }

    @Test
    void aConflictIsA409ThatListsTheClashingDates() throws Exception {
        mockMvc.perform(get("/test/conflict"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message").value("Cabin 1 is already booked for those dates"))
                .andExpect(jsonPath("$.conflicts[0].checkIn").value("2027-01-08"))
                .andExpect(jsonPath("$.conflicts[0].checkOut").value("2027-01-11"));
    }

    @Test
    void aConflictWithoutDatesLeavesConflictsOut() throws Exception {
        mockMvc.perform(get("/test/conflict-without-ranges"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.conflicts").doesNotExist());
    }

    @Test
    void existingErrorsKeepTheirShape() throws Exception {
        mockMvc.perform(get("/api/bookings/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.fields").isMap())
                .andExpect(jsonPath("$.conflicts").doesNotExist());
    }
}
