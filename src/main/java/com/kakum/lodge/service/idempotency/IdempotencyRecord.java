package com.kakum.lodge.service.idempotency;

import com.kakum.lodge.model.Booking;

import java.time.Duration;
import java.time.Instant;

/**
 * What the lodge remembers about one Idempotency-Key. Internal: never sent to clients.
 *
 * @param fingerprint which request the key was first used for (cabin plus body), to catch a key reused for another
 * @param attempt     which claim owns the record, so an attempt that timed out can't finish or release a newer one
 * @param booking     the booking as it was made, set once the attempt completes; a retry is answered from it
 * @param since       when the record reached its current state; its time limit counts from here
 */
record IdempotencyRecord(String fingerprint, long attempt, State state, Booking booking, Instant since) {

    enum State { IN_PROGRESS, COMPLETED }

    static IdempotencyRecord inProgress(String fingerprint, long attempt, Instant now) {
        return new IdempotencyRecord(fingerprint, attempt, State.IN_PROGRESS, null, now);
    }

    IdempotencyRecord completed(Booking madeBooking, Instant now) {
        return new IdempotencyRecord(fingerprint, attempt, State.COMPLETED, madeBooking, now);
    }

    boolean isInProgress() { return state == State.IN_PROGRESS; }

    /**
     * An attempt still in progress after {@code inProgressTimeout} is taken to have died, so the key frees up quickly;
     * a completed booking is remembered for the full {@code retention}.
     */
    boolean isExpired(Instant now, Duration retention, Duration inProgressTimeout) {
        Duration limit = isInProgress() ? inProgressTimeout : retention;
        return !now.isBefore(since.plus(limit));
    }
}
