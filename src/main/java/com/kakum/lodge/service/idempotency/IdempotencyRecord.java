package com.kakum.lodge.service.idempotency;

import com.kakum.lodge.dto.BookingResponse;

import java.time.Duration;
import java.time.Instant;

/**
 * What the lodge remembers about one Idempotency-Key. Internal: never sent to clients.
 *
 * @param fingerprint which request the key was first used for (cabin plus body), to catch a key reused for another
 * @param response    the original 201 body, set once the booking is made; replayed as-is on a retry
 * @param since       when the record reached its current state; the 24-hour retention counts from here
 */
record IdempotencyRecord(String fingerprint, State state, BookingResponse response, Instant since) {

    enum State { IN_PROGRESS, COMPLETED }

    static IdempotencyRecord inProgress(String fingerprint, Instant now) {
        return new IdempotencyRecord(fingerprint, State.IN_PROGRESS, null, now);
    }

    IdempotencyRecord completed(BookingResponse response, Instant now) {
        return new IdempotencyRecord(fingerprint, State.COMPLETED, response, now);
    }

    boolean isExpired(Instant now, Duration retention) {
        return !now.isBefore(since.plus(retention));
    }
}
