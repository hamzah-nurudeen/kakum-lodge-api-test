package com.kakum.lodge.controller;

import com.kakum.lodge.dto.AvailabilityResponse;
import com.kakum.lodge.dto.BookCabinRequest;
import com.kakum.lodge.dto.BookingResponse;
import com.kakum.lodge.service.BookingService;
import com.kakum.lodge.service.BookingService.Booked;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

/**
 * Booking from a cabin's point of view: is it free, and book it. Booking is safely retryable: the client sends the
 * same Idempotency-Key on the first attempt and every retry, and gets the same 201 each time, with one booking made.
 */
@RestController
@RequestMapping("/api/cabins/{cabinId}")
public class CabinBookingController {

    static final String REPLAYED = "Idempotent-Replayed";

    private final BookingService service;

    public CabinBookingController(BookingService service) { this.service = service; }

    @Operation(summary = "Is the cabin free, what's booked, and what would it cost",
            description = "Checks the nights from `from` up to, not including, `to` (at most 365). `bookedRanges` "
                    + "lists overlapping confirmed stays as dates only.")
    @ApiResponse(responseCode = "200", description = "The answer, whether or not the cabin is free")
    @ApiResponse(responseCode = "400", description = "A date is missing or malformed, `to` is not after `from`, "
            + "or the period is longer than 365 nights")
    @ApiResponse(responseCode = "404", description = "No such cabin")
    @GetMapping("/availability")
    public AvailabilityResponse availability(@PathVariable Long cabinId,
                                             @RequestParam @DateTimeFormat(iso = ISO.DATE) LocalDate from,
                                             @RequestParam @DateTimeFormat(iso = ISO.DATE) LocalDate to) {
        return service.availability(cabinId, from, to);
    }

    @Operation(summary = "Book a cabin, safely retryable",
            description = "Send a new `Idempotency-Key` for each booking attempt and the same key on every retry of "
                    + "it. A retry gets the original 201 back and creates nothing.")
    @ApiResponse(responseCode = "201", description = "Booked, or the original booking returned for a retry",
            headers = {
                    @Header(name = "Location", description = "The booking's address: /api/bookings/{id}"),
                    @Header(name = REPLAYED, description = "`true` when this is a retry given the original answer")})
    @ApiResponse(responseCode = "400", description = "No Idempotency-Key, invalid fields, check-out not after "
            + "check-in, or more guests than the cabin sleeps")
    @ApiResponse(responseCode = "404", description = "No such cabin")
    @ApiResponse(responseCode = "409", description = "The dates overlap a confirmed booking (`conflicts` lists them), "
            + "or the first attempt with this key is still running")
    @ApiResponse(responseCode = "422", description = "This key was already used for a different request")
    @PostMapping("/bookings")
    public ResponseEntity<BookingResponse> book(@PathVariable Long cabinId,
                                                @Parameter(in = ParameterIn.HEADER, name = "Idempotency-Key",
                                                        required = true, example = "nana-asante-jan-stay-1",
                                                        description = "One per booking attempt, the same on retries")
                                                @RequestHeader(name = "Idempotency-Key", required = false) String key,
                                                @Valid @RequestBody BookCabinRequest request) {
        // Optional here on purpose: the service enforces the key, so a missing one is a normal ApiError 400.
        Booked booked = service.book(cabinId, key, request);
        // The booking's one canonical address, so the existing GET, PUT and DELETE work on it.
        ResponseEntity.BodyBuilder created = ResponseEntity.created(ResourceLocations.booking(booked.booking().id()));
        if (booked.replayed()) {
            created.header(REPLAYED, "true");
        }
        return created.body(booked.booking());
    }
}
