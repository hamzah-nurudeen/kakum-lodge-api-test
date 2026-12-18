package com.kakum.lodge.service.idempotency;

import com.kakum.lodge.model.Booking;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Remembers each Idempotency-Key so a retried booking request gets the original answer instead of a second booking.
 *
 * <p>The lifecycle of a key: {@link #claim} marks it IN_PROGRESS for one attempt; then either {@link #complete}
 * stores the booking, or {@link #release} forgets the key because the attempt was refused and created nothing.
 * Completed keys are kept for 24 hours, long enough for any client retry. A key left IN_PROGRESS for 30 seconds
 * belongs to an attempt that died, and can be claimed again. Expired keys are swept away every hour.
 *
 * <p>It stores the internal {@link Booking}, not the API's response type, so it is not tied to the web contract.
 */
@Component
public class IdempotencyStore {

    private static final Logger log = LoggerFactory.getLogger(IdempotencyStore.class);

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

    /**
     * The answer to {@link #claim}. {@code attempt} identifies a CLAIMED attempt and must be passed back to
     * {@link #complete} or {@link #release}; {@code original} is the booking a REPLAY returns. Each is set only for
     * its outcome.
     */
    public record Claim(Outcome outcome, long attempt, Booking original) {}

    static final Duration RETENTION = Duration.ofHours(24);
    static final Duration IN_PROGRESS_TIMEOUT = Duration.ofSeconds(30);
    /** How often expired keys are swept away, as an ISO-8601 duration. */
    private static final String SWEEP_INTERVAL = "PT1H";
    private static final long NO_ATTEMPT = 0;

    private final Map<String, IdempotencyRecord> records = new ConcurrentHashMap<>();
    private final AtomicLong attempts = new AtomicLong();
    private final Clock clock;
    private final Duration retention;
    private final Duration inProgressTimeout;

    public IdempotencyStore() { this(Clock.systemUTC(), RETENTION, IN_PROGRESS_TIMEOUT); }

    IdempotencyStore(Clock clock, Duration retention, Duration inProgressTimeout) {
        this.clock = clock;
        this.retention = retention;
        this.inProgressTimeout = inProgressTimeout;
    }

    /**
     * Atomically claims the key, or reports why it can't be claimed. Two requests with the same key arriving
     * at the same moment can't both get CLAIMED: putIfAbsent lets exactly one of them in.
     */
    public Claim claim(String key, String fingerprint) {
        Instant now = clock.instant();
        long attempt = attempts.incrementAndGet();
        IdempotencyRecord fresh = IdempotencyRecord.inProgress(fingerprint, attempt, now);
        while (true) {
            IdempotencyRecord current = records.putIfAbsent(key, fresh);
            if (current == null) {
                return new Claim(Outcome.CLAIMED, attempt, null);
            }
            if (current.isExpired(now, retention, inProgressTimeout)) {
                // Swap the stale record for ours, unless another request swapped it first; then look again.
                if (records.replace(key, current, fresh)) {
                    return new Claim(Outcome.CLAIMED, attempt, null);
                }
                continue;
            }
            if (!current.fingerprint().equals(fingerprint)) {
                return new Claim(Outcome.MISMATCH, NO_ATTEMPT, null);
            }
            if (current.isInProgress()) {
                return new Claim(Outcome.IN_PROGRESS, NO_ATTEMPT, null);
            }
            return new Claim(Outcome.REPLAY, NO_ATTEMPT, current.booking());
        }
    }

    /**
     * The booking was made: store it so retries get exactly the same answer. Ignored if the attempt timed out and
     * another took the key over in the meantime; that attempt's outcome stands.
     */
    public void complete(String key, long attempt, Booking madeBooking) {
        records.computeIfPresent(key, (ignoredKey, record) ->
                record.attempt() == attempt ? record.completed(madeBooking, clock.instant()) : record);
    }

    /**
     * The attempt was refused and created nothing: forget the key, so a retry is checked from scratch. Only the
     * attempt's own IN_PROGRESS record is removed; a completed booking, or a newer attempt's claim, is never touched.
     */
    public void release(String key, long attempt) {
        records.computeIfPresent(key, (ignoredKey, record) ->
                record.attempt() == attempt && record.isInProgress() ? null : record);
    }

    /** Drops every expired record, so keys that are never reused don't pile up. Returns how many were dropped. */
    @Scheduled(fixedDelayString = SWEEP_INTERVAL, initialDelayString = SWEEP_INTERVAL)
    public int evictExpired() {
        Instant now = clock.instant();
        AtomicInteger evicted = new AtomicInteger();
        records.forEach((key, record) -> {
            // remove(key, record) only succeeds if the record wasn't replaced since we read it.
            if (record.isExpired(now, retention, inProgressTimeout) && records.remove(key, record)) {
                evicted.incrementAndGet();
            }
        });
        log.debug("Swept {} expired idempotency keys; {} remain", evicted.get(), records.size());
        return evicted.get();
    }
}
