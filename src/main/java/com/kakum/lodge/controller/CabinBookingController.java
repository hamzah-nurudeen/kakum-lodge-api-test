package com.kakum.lodge.controller;

import com.kakum.lodge.dto.AvailabilityResponse;
import com.kakum.lodge.dto.BookCabinRequest;
import com.kakum.lodge.exception.BadRequestException;
import com.kakum.lodge.service.BookingService;
import com.kakum.lodge.service.BookingService.Booked;
import com.kakum.lodge.dto.BookingResponse;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.time.LocalDate;

/**
 * Booking from a cabin's point of view: is it free, and book it. Booking is safely retryable: the client sends the
 * same Idempotency-Key on the first attempt and every retry, and gets the same 201 each time, with one booking made.
 */
@RestController
@RequestMapping("/api/cabins/{cabinId}")
public class CabinBookingController {

    static final String IDEMPOTENCY_KEY = "Idempotency-Key";
    static final String REPLAYED = "Idempotent-Replayed";

    private final BookingService service;

    public CabinBookingController(BookingService service) { this.service = service; }

    @GetMapping("/availability")
    public AvailabilityResponse availability(@PathVariable Long cabinId,
                                             @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                             @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return service.availability(cabinId, from, to);
    }

    @PostMapping("/bookings")
    public ResponseEntity<BookingResponse> book(@PathVariable Long cabinId,
                                                @RequestHeader(name = IDEMPOTENCY_KEY, required = false) String key,
                                                @Valid @RequestBody BookCabinRequest request) {
        // Checked here, not by required = true, so a missing key gets the same ApiError body as every other 400.
        if (key == null || key.isBlank()) {
            throw new BadRequestException("The " + IDEMPOTENCY_KEY + " header is required");
        }
        Booked booked = service.book(cabinId, key, request);
        // The booking's one canonical address, so the existing GET, PUT and DELETE work on it.
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/bookings/{id}").buildAndExpand(booked.booking().id()).toUri();
        ResponseEntity.BodyBuilder created = ResponseEntity.created(location);
        if (booked.replayed()) {
            created.header(REPLAYED, "true");
        }
        return created.body(booked.booking());
    }
}
