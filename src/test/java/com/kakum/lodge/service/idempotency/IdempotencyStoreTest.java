package com.kakum.lodge.service.idempotency;

import com.kakum.lodge.model.Booking;
import com.kakum.lodge.service.idempotency.IdempotencyStore.Outcome;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

// A plain unit test: no Spring, just the key lifecycle (claim, then complete or release; time limits; clean-up).
class IdempotencyStoreTest {

    private static final String KEY = "retry-booking-nana-1";
    private static final String REQUEST_A = "cabin=3|2027-01-08|2027-01-11|4|Nana Asante|0277001122";
    private static final String REQUEST_B = "cabin=3|2027-01-08|2027-01-12|4|Nana Asante|0277001122";

    private final MovableClock clock = new MovableClock(Instant.parse("2027-01-01T10:00:00Z"));
    private final IdempotencyStore store = new IdempotencyStore(clock, Duration.ofHours(24), Duration.ofSeconds(30));

    private static final Booking BOOKED = new Booking(3L, 3L,
            LocalDate.parse("2027-01-08"), LocalDate.parse("2027-01-11"), 4, "Nana Asante", "0277001122");

    /** Claims the key for REQUEST_A and returns the attempt, as the booking flow does. */
    private long claimA() {
        IdempotencyStore.Claim claim = store.claim(KEY, REQUEST_A);
        assertThat(claim.outcome()).isEqualTo(Outcome.CLAIMED);
        return claim.attempt();
    }

    @Test
    void theFirstUseOfAKeyClaimsIt() {
        assertThat(store.claim(KEY, REQUEST_A).outcome()).isEqualTo(Outcome.CLAIMED);
    }

    @Test
    void aRetryWhileTheFirstIsStillRunningIsToldToWait() {
        claimA();

        assertThat(store.claim(KEY, REQUEST_A).outcome()).isEqualTo(Outcome.IN_PROGRESS);
    }

    @Test
    void aRetryAfterTheBookingWasMadeGetsTheOriginalResponse() {
        store.complete(KEY, claimA(), BOOKED);

        IdempotencyStore.Claim retry = store.claim(KEY, REQUEST_A);
        assertThat(retry.outcome()).isEqualTo(Outcome.REPLAY);
        assertThat(retry.original()).isSameAs(BOOKED);
        // And again: every retry gets the same answer.
        assertThat(store.claim(KEY, REQUEST_A).original()).isSameAs(BOOKED);
    }

    @Test
    void reusingAKeyForADifferentRequestIsAMismatch() {
        long attempt = claimA();
        assertThat(store.claim(KEY, REQUEST_B).outcome()).isEqualTo(Outcome.MISMATCH);

        store.complete(KEY, attempt, BOOKED);
        assertThat(store.claim(KEY, REQUEST_B).outcome()).isEqualTo(Outcome.MISMATCH);
    }

    @Test
    void aReleasedKeyCanBeClaimedAgain() {
        store.release(KEY, claimA());

        assertThat(store.claim(KEY, REQUEST_A).outcome()).isEqualTo(Outcome.CLAIMED);
    }

    @Test
    void releasingNeverForgetsACompletedBooking() {
        long attempt = claimA();
        store.complete(KEY, attempt, BOOKED);
        store.release(KEY, attempt);

        assertThat(store.claim(KEY, REQUEST_A).outcome()).isEqualTo(Outcome.REPLAY);
    }

    @Test
    void aCompletedKeyIsKeptFor24HoursThenForgotten() {
        store.complete(KEY, claimA(), BOOKED);

        clock.advance(Duration.ofHours(24).minusSeconds(1));
        assertThat(store.claim(KEY, REQUEST_A).outcome()).isEqualTo(Outcome.REPLAY);

        clock.advance(Duration.ofSeconds(1));
        assertThat(store.claim(KEY, REQUEST_B).outcome()).isEqualTo(Outcome.CLAIMED);
    }

    @Test
    void anAttemptThatDiedFreesItsKeyAfter30Seconds() {
        claimA();

        clock.advance(Duration.ofSeconds(29));
        assertThat(store.claim(KEY, REQUEST_A).outcome()).isEqualTo(Outcome.IN_PROGRESS);

        clock.advance(Duration.ofSeconds(1));
        assertThat(store.claim(KEY, REQUEST_A).outcome()).isEqualTo(Outcome.CLAIMED);
    }

    @Test
    void anAttemptThatWasTakenOverCannotFinishOrReleaseTheNewOne() {
        long stale = claimA();
        clock.advance(Duration.ofSeconds(30));
        long current = claimA();

        store.release(KEY, stale);
        assertThat(store.claim(KEY, REQUEST_A).outcome()).isEqualTo(Outcome.IN_PROGRESS);
        store.complete(KEY, stale, BOOKED);
        assertThat(store.claim(KEY, REQUEST_A).outcome()).isEqualTo(Outcome.IN_PROGRESS);

        store.complete(KEY, current, BOOKED);
        assertThat(store.claim(KEY, REQUEST_A).outcome()).isEqualTo(Outcome.REPLAY);
    }

    @Test
    void theSweepDropsExpiredKeysAndKeepsLiveOnes() {
        store.complete("booked-yesterday", store.claim("booked-yesterday", REQUEST_A).attempt(), BOOKED);
        store.claim("died-mid-flight", REQUEST_A);
        clock.advance(Duration.ofHours(23));
        store.complete(KEY, claimA(), BOOKED);
        clock.advance(Duration.ofHours(1));

        assertThat(store.evictExpired()).isEqualTo(2);
        assertThat(store.claim(KEY, REQUEST_A).outcome()).isEqualTo(Outcome.REPLAY);
        assertThat(store.evictExpired()).isZero();
    }

    @Test
    void differentKeysDoNotAffectEachOther() {
        claimA();

        assertThat(store.claim("another-key", REQUEST_A).outcome()).isEqualTo(Outcome.CLAIMED);
    }

    @Test
    void retriesArrivingTogetherLetExactlyOneThrough() throws Exception {
        int retries = 16;
        ExecutorService pool = Executors.newFixedThreadPool(retries);
        CountDownLatch startTogether = new CountDownLatch(1);
        List<Future<Outcome>> claims = new ArrayList<>();
        for (int i = 0; i < retries; i++) {
            claims.add(pool.submit(() -> {
                startTogether.await();
                return store.claim(KEY, REQUEST_A).outcome();
            }));
        }
        startTogether.countDown();

        List<Outcome> outcomes = new ArrayList<>();
        try {
            for (Future<Outcome> claim : claims) {
                outcomes.add(claim.get());
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(outcomes).filteredOn(o -> o == Outcome.CLAIMED).hasSize(1);
        assertThat(outcomes).filteredOn(o -> o == Outcome.IN_PROGRESS).hasSize(retries - 1);
    }

    /** A clock the test moves by hand. */
    private static final class MovableClock extends Clock {
        private Instant now;

        MovableClock(Instant start) { this.now = start; }

        void advance(Duration by) { now = now.plus(by); }

        @Override public Instant instant() { return now; }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
    }
}
