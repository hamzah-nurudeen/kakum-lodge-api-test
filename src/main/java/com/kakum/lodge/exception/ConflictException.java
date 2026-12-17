package com.kakum.lodge.exception;

import com.kakum.lodge.dto.DateRange;

import java.util.List;

/** The request clashes with the current state: overlapping dates, or the same Idempotency-Key still in progress. */
public class ConflictException extends RuntimeException {
    private final List<DateRange> conflicts;

    public ConflictException(String message) { this(message, List.of()); }

    public ConflictException(String message, List<DateRange> conflicts) {
        super(message);
        this.conflicts = List.copyOf(conflicts);
    }

    public List<DateRange> getConflicts() { return conflicts; }
}
