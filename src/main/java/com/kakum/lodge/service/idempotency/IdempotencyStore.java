package com.kakum.lodge.service.idempotency;

import com.kakum.lodge.dto.BookingResponse;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Remembers each Idempotency-Key so a retried booking request gets the original answer instead of a second booking.
 *
 * <p>The lifecycle of a key: {@link #claim} marks it IN_PROGRESS; then either {@link #complete} stores the 201,
 * or {@link #release} forgets it because the attempt was refused and created nothing. Completed keys are kept
 * for 24 hours, long enough for any client retry; after that the key can be used afresh.
 */
@Component
public class IdempotencyStore {

    /** What a request carrying a key should do next. */
    public enum Outcome {
        /** First time this key is seen (or its record expired): go ahead and try to book. */
        CLAIMED,
        /** Same key, same request, already booked: return the original response; create nothing. */
        REPLAY,
        /** Same key, same request, the first attempt hasn't finished: 409, retry shortly. */
        IN_PROGRESS,
        /** Same key, different request: the client reused a key by mistake. 422. */
        MISMATCH
    }

    /** {@code original} is set only for {@link Outcome#REPLAY}. */
    public record Claim(Outcome outcome, BookingResponse original) {}

    static final Duration RETENTION = Duration.ofHours(24);

    private final Map<String, IdempotencyRecord> records = new ConcurrentHashMap<>();
    private final Clock clock;
    private final Duration retention;

    public IdempotencyStore() { this(Clock.systemUTC(), RETENTION); }

    IdempotencyStore(Clock clock, Duration retention) {
        this.clock = clock;
        this.retention = retention;
    }

    /**
     * Atomically claims the key, or reports why it can't be claimed. Two requests with the same key arriving
     * at the same moment can't both get CLAIMED: putIfAbsent lets exactly one of them in.
     */
    public Claim claim(String key, String fingerprint) {
        Instant now = clock.instant();
        IdempotencyRecord fresh = IdempotencyRecord.inProgress(fingerprint, now);
        while (true) {
            IdempotencyRecord current = records.putIfAbsent(key, fresh);
            if (current == null) {
                return new Claim(Outcome.CLAIMED, null);
            }
            if (current.isExpired(now, retention)) {
                // Swap the stale record for ours, unless another request swapped it first; then look again.
                if (records.replace(key, current, fresh)) {
                    return new Claim(Outcome.CLAIMED, null);
                }
                continue;
            }
            if (!current.fingerprint().equals(fingerprint)) {
                return new Claim(Outcome.MISMATCH, null);
            }
            if (current.state() == IdempotencyRecord.State.IN_PROGRESS) {
                return new Claim(Outcome.IN_PROGRESS, null);
            }
            return new Claim(Outcome.REPLAY, current.response());
        }
    }

    /** The booking was made: store its 201 body so retries get exactly the same answer. */
    public void complete(String key, BookingResponse response) {
        records.computeIfPresent(key, (k, r) -> r.completed(response, clock.instant()));
    }

    /** The attempt was refused and created nothing: forget the key, so a retry is checked from scratch. */
    public void release(String key) {
        records.computeIfPresent(key, (k, r) -> r.state() == IdempotencyRecord.State.IN_PROGRESS ? null : r);
    }
}
