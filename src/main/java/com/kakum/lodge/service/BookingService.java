package com.kakum.lodge.service;

import com.kakum.lodge.dto.AvailabilityResponse;
import com.kakum.lodge.dto.BookCabinRequest;
import com.kakum.lodge.dto.BookingEventResponse;
import com.kakum.lodge.dto.BookingRequest;
import com.kakum.lodge.dto.BookingResponse;
import com.kakum.lodge.dto.DateRange;
import com.kakum.lodge.dto.NightlyPriceResponse;
import com.kakum.lodge.dto.QuoteResponse;
import com.kakum.lodge.exception.BadRequestException;
import com.kakum.lodge.exception.ConflictException;
import com.kakum.lodge.exception.NotFoundException;
import com.kakum.lodge.exception.UnprocessableException;
import com.kakum.lodge.model.Booking;
import com.kakum.lodge.model.BookingEvent;
import com.kakum.lodge.model.BookingEventType;
import com.kakum.lodge.model.Cabin;
import com.kakum.lodge.model.Quote;
import com.kakum.lodge.repository.BookingEventRepository;
import com.kakum.lodge.repository.BookingRepository;
import com.kakum.lodge.repository.CabinRepository;
import com.kakum.lodge.service.idempotency.IdempotencyStore;
import com.kakum.lodge.service.pricing.PricingPolicy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/**
 * Bookings: create, change, cancel, history and availability. Logs every write and every refusal by booking id,
 * cabin and dates only; guest names and phone numbers never reach the logs.
 */
@Service
public class BookingService {

    private static final Logger log = LoggerFactory.getLogger(BookingService.class);

    /** The longest period availability answers for, so one request can't ask for a price for every night for years. */
    static final int MAX_AVAILABILITY_NIGHTS = 365;

    private final BookingRepository bookings;
    private final CabinRepository cabins;
    private final BookingEventRepository events;
    private final PricingPolicy pricing;
    private final IdempotencyStore idempotency;
    private final ReentrantLock writeLock = new ReentrantLock();

    public BookingService(BookingRepository bookings, CabinRepository cabins, BookingEventRepository events,
                          PricingPolicy pricing, IdempotencyStore idempotency) {
        this.bookings = bookings;
        this.cabins = cabins;
        this.events = events;
        this.pricing = pricing;
        this.idempotency = idempotency;
        // The seed bookings exist before pricing and the log do: price each one, then give it a CREATED entry,
        // so every booking has a stored price and a history.
        for (Booking seed : bookings.findAll()) {
            Booking priced = seed.getQuote() != null ? seed : bookings.save(seed.priced(quote(seed)));
            if (events.findByBookingId(priced.getId()).isEmpty()) {
                record(BookingEventType.CREATED, priced);
            }
        }
    }

    public List<BookingResponse> list(Long cabinId) {
        List<Booking> found = cabinId == null ? bookings.findAll() : bookings.findByCabinId(cabinId);
        return found.stream().filter(Booking::isConfirmed).map(BookingService::toResponse).toList();
    }

    public BookingResponse get(Long id) { return toResponse(find(id)); }

    public BookingResponse create(BookingRequest request) {
        return toResponse(underWriteLock(() -> createChecked(request, checkRequest(request))));
    }

    /** A booking from the new endpoint, and whether it is a retry being given the original answer. */
    public record Booked(BookingResponse booking, boolean replayed) {}

    /**
     * Books a cabin once per Idempotency-Key. A retry of a booking already made gets the original response back and
     * creates nothing; the same key on a different request is refused (422); a retry that overtakes the first
     * attempt is told to wait (409). If the attempt is refused, the key is released, so a later retry is judged afresh.
     * Without a key a retry can't be recognised, so the key is required (400).
     */
    public Booked book(Long cabinId, String key, BookCabinRequest body) {
        if (key == null || key.isBlank()) {
            // Many of these in a row point to a client retrying without a key, the case idempotency can't protect.
            log.debug("Refused a booking for cabin {}: no Idempotency-Key", cabinId);
            throw new BadRequestException("The Idempotency-Key header is required");
        }
        BookingRequest request = body.forCabin(cabinId);
        IdempotencyStore.Claim claim = idempotency.claim(key, fingerprint(request));
        switch (claim.outcome()) {
            case REPLAY -> {
                log.info("Replayed booking {} for a retried request", claim.original().getId());
                return new Booked(toResponse(claim.original()), true);
            }
            case IN_PROGRESS -> {
                log.info("Told a retry for cabin {} to wait: its first attempt is still running", cabinId);
                throw new ConflictException("A request with this Idempotency-Key is still in progress; retry shortly");
            }
            case MISMATCH -> {
                log.warn("Refused a booking for cabin {}: Idempotency-Key reused for a different request", cabinId);
                throw new UnprocessableException(
                        "This Idempotency-Key was already used for a different booking request");
            }
            case CLAIMED -> { }
        }
        boolean booked = false;
        try {
            Booking created = underWriteLock(() -> {
                Cabin cabin = checkRequest(request);
                if (request.guests() > cabin.getSleeps()) {
                    log.info("Refused a booking for cabin {}: {} guests, sleeps {}",
                            cabinId, request.guests(), cabin.getSleeps());
                    throw new BadRequestException(
                            "Cabin " + cabinId + " sleeps " + cabin.getSleeps() + ", not " + request.guests());
                }
                return createChecked(request, cabin);
            });
            idempotency.complete(key, claim.attempt(), created);
            booked = true;
            return new Booked(toResponse(created), false);
        } finally {
            // Whatever stopped the attempt, it created nothing: free the key so a retry is judged afresh.
            if (!booked) {
                idempotency.release(key, claim.attempt());
            }
        }
    }

    /** Overlap check, then save with its price and a CREATED event. The caller holds the lock, request checked. */
    private Booking createChecked(BookingRequest request, Cabin cabin) {
        checkNoOverlap(request.cabinId(), request.checkIn(), request.checkOut(), null);
        Booking saved = bookings.save(pricedBooking(null, request, cabin));
        record(BookingEventType.CREATED, saved);
        log.info("Created booking {}: cabin {}, {} to {}", saved.getId(), saved.getCabinId(),
                saved.getCheckIn(), saved.getCheckOut());
        return saved;
    }

    /** A confirmed booking built from the request, priced at today's rates. {@code id} is null for a new booking. */
    private Booking pricedBooking(Long id, BookingRequest request, Cabin cabin) {
        Booking booking = new Booking(id, request.cabinId(), request.checkIn(), request.checkOut(),
                request.guests(), request.guestName(), request.phone());
        return booking.priced(pricing.quote(cabin, request.checkIn(), request.checkOut()));
    }

    /**
     * Identifies the request a key was first used for: cabin plus every body field. Each part is length-prefixed,
     * so no guest name, however odd, can make two different requests look the same.
     */
    private static String fingerprint(BookingRequest request) {
        StringBuilder fp = new StringBuilder();
        List<Object> parts = List.of(request.cabinId(), request.checkIn(), request.checkOut(),
                request.guests(), request.guestName(), request.phone());
        for (Object part : parts) {
            String text = String.valueOf(part);
            fp.append(text.length()).append(':').append(text).append(';');
        }
        return fp.toString();
    }

    public BookingResponse update(Long id, BookingRequest request) {
        return underWriteLock(() -> {
            find(id);
            Cabin cabin = checkRequest(request);
            checkNoOverlap(request.cabinId(), request.checkIn(), request.checkOut(), id);
            // New dates or cabin mean a new price. The UPDATED event keeps the old price in the previous snapshot.
            Booking saved = bookings.save(pricedBooking(id, request, cabin));
            record(BookingEventType.UPDATED, saved);
            log.info("Updated booking {}: cabin {}, {} to {}", id, saved.getCabinId(),
                    saved.getCheckIn(), saved.getCheckOut());
            return toResponse(saved);
        });
    }

    /** DELETE cancels: the record is kept for history, but to callers it is gone (hidden from the list, 404 on get). */
    public void delete(Long id) {
        underWriteLock(() -> {
            Booking cancelled = bookings.save(find(id).cancelled());
            record(BookingEventType.CANCELLED, cancelled);
            log.info("Cancelled booking {}", id);
            return null;
        });
    }

    /**
     * Every write runs under one lock, so "check for a clash, then save, then record the event" happens as one step.
     * Without it, two guests could both pass the overlap check for the same nights before either had saved.
     */
    private <T> T underWriteLock(Supplier<T> write) {
        writeLock.lock();
        try {
            return write.get();
        } finally {
            writeLock.unlock();
        }
    }

    /**
     * 409 if a confirmed booking for this cabin overlaps the dates. {@code ignoreId} is the booking being changed,
     * so moving a stay within its own dates doesn't clash with itself. The error lists dates only, never who holds
     * them.
     */
    private void checkNoOverlap(Long cabinId, LocalDate checkIn, LocalDate checkOut, Long ignoreId) {
        List<DateRange> clashes = bookedRanges(cabinId, checkIn, checkOut, ignoreId);
        if (!clashes.isEmpty()) {
            log.info("Refused cabin {} for {} to {}: overlaps {} confirmed booking(s)",
                    cabinId, checkIn, checkOut, clashes.size());
            throw new ConflictException("Cabin " + cabinId + " is already booked for some of those dates", clashes);
        }
    }

    /** The confirmed stays in this cabin that overlap {@code [checkIn, checkOut)}, earliest first, as dates only. */
    private List<DateRange> bookedRanges(Long cabinId, LocalDate checkIn, LocalDate checkOut, Long ignoreId) {
        return bookings.findByCabinId(cabinId).stream()
                .filter(b -> !b.getId().equals(ignoreId))
                .filter(b -> b.blocks(cabinId, checkIn, checkOut))
                .sorted(Comparator.comparing(Booking::getCheckIn))
                .map(b -> new DateRange(b.getCheckIn(), b.getCheckOut()))
                .toList();
    }

    /**
     * Is the cabin free for {@code [from, to)}, what's already booked in that period, and what would it cost.
     * Uses the same overlap rule and pricing policy as booking, so "available" here means a booking would succeed.
     */
    public AvailabilityResponse availability(Long cabinId, LocalDate from, LocalDate to) {
        Cabin cabin = cabins.findById(cabinId)
                .orElseThrow(() -> new NotFoundException("Cabin " + cabinId + " not found"));
        if (!to.isAfter(from)) {
            throw new BadRequestException("'to' must be after 'from'");
        }
        if (ChronoUnit.DAYS.between(from, to) > MAX_AVAILABILITY_NIGHTS) {
            throw new BadRequestException("Ask about at most " + MAX_AVAILABILITY_NIGHTS + " nights at a time");
        }
        List<DateRange> booked = bookedRanges(cabinId, from, to, null);
        return new AvailabilityResponse(booked.isEmpty(), booked, toQuoteResponse(pricing.quote(cabin, from, to)));
    }

    /** Every event for a booking, oldest first, including after it was cancelled. 404 only if it never existed. */
    public List<BookingEventResponse> history(Long id) {
        if (bookings.findById(id).isEmpty()) {
            throw new NotFoundException("Booking " + id + " not found");
        }
        return events.findByBookingId(id).stream()
                .map(e -> new BookingEventResponse(e.getType(), e.getAt(), toResponse(e.getSnapshot())))
                .toList();
    }

    private void record(BookingEventType type, Booking snapshot) {
        events.append(new BookingEvent(snapshot.getId(), type, Instant.now(), snapshot));
    }

    /** Checks the request and returns its cabin, so the caller can price the stay without a second lookup. */
    private Cabin checkRequest(BookingRequest request) {
        Cabin cabin = cabins.findById(request.cabinId())
                .orElseThrow(() -> new NotFoundException("Cabin " + request.cabinId() + " not found"));
        if (!request.checkOut().isAfter(request.checkIn())) {
            throw new BadRequestException("Check-out must be after check-in");
        }
        return cabin;
    }

    private Quote quote(Booking b) {
        Cabin cabin = cabins.findById(b.getCabinId()).orElseThrow();
        return pricing.quote(cabin, b.getCheckIn(), b.getCheckOut());
    }

    /** A live booking. A cancelled one counts as not found, exactly as it did when DELETE removed it. */
    private Booking find(Long id) {
        return bookings.findById(id).filter(Booking::isConfirmed)
                .orElseThrow(() -> new NotFoundException("Booking " + id + " not found"));
    }

    static BookingResponse toResponse(Booking b) {
        QuoteResponse price = toQuoteResponse(b.getQuote());
        return new BookingResponse(b.getId(), b.getCabinId(), b.getCheckIn(), b.getCheckOut(),
                b.getGuests(), b.getGuestName(), b.getPhone(), b.getStatus(),
                price.nightlyPrices(), price.totalPrice());
    }

    private static QuoteResponse toQuoteResponse(Quote q) {
        return new QuoteResponse(
                q.nightlyPrices().stream().map(n -> new NightlyPriceResponse(n.night(), n.price())).toList(),
                q.total());
    }
}
