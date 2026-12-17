package com.kakum.lodge.service;

import com.kakum.lodge.dto.BookingEventResponse;
import com.kakum.lodge.dto.BookingRequest;
import com.kakum.lodge.dto.BookingResponse;
import com.kakum.lodge.dto.DateRange;
import com.kakum.lodge.dto.NightlyPriceResponse;
import com.kakum.lodge.exception.BadRequestException;
import com.kakum.lodge.exception.ConflictException;
import com.kakum.lodge.exception.NotFoundException;
import com.kakum.lodge.model.Booking;
import com.kakum.lodge.model.BookingEvent;
import com.kakum.lodge.model.BookingEventType;
import com.kakum.lodge.model.Cabin;
import com.kakum.lodge.model.Quote;
import com.kakum.lodge.repository.BookingEventRepository;
import com.kakum.lodge.repository.BookingRepository;
import com.kakum.lodge.repository.CabinRepository;
import com.kakum.lodge.service.pricing.PricingPolicy;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

@Service
public class BookingService {

    private final BookingRepository bookings;
    private final CabinRepository cabins;
    private final BookingEventRepository events;
    private final PricingPolicy pricing;
    private final ReentrantLock writeLock = new ReentrantLock();

    public BookingService(BookingRepository bookings, CabinRepository cabins, BookingEventRepository events,
                          PricingPolicy pricing) {
        this.bookings = bookings;
        this.cabins = cabins;
        this.events = events;
        this.pricing = pricing;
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

    public BookingResponse create(BookingRequest r) {
        return underWriteLock(() -> {
            Cabin cabin = checkRequest(r);
            checkNoOverlap(r.cabinId(), r.checkIn(), r.checkOut(), null);
            Booking saved = bookings.save(new Booking(null, r.cabinId(), r.checkIn(), r.checkOut(),
                    r.guests(), r.guestName(), r.phone()).priced(pricing.quote(cabin, r.checkIn(), r.checkOut())));
            record(BookingEventType.CREATED, saved);
            return toResponse(saved);
        });
    }

    public BookingResponse update(Long id, BookingRequest r) {
        return underWriteLock(() -> {
            find(id);
            Cabin cabin = checkRequest(r);
            checkNoOverlap(r.cabinId(), r.checkIn(), r.checkOut(), id);
            // New dates or cabin mean a new price. The UPDATED event keeps the old price in the previous snapshot.
            Booking saved = bookings.save(new Booking(id, r.cabinId(), r.checkIn(), r.checkOut(),
                    r.guests(), r.guestName(), r.phone()).priced(pricing.quote(cabin, r.checkIn(), r.checkOut())));
            record(BookingEventType.UPDATED, saved);
            return toResponse(saved);
        });
    }

    /** DELETE cancels: the record is kept for history, but to callers it is gone (hidden from the list, 404 on get). */
    public void delete(Long id) {
        underWriteLock(() -> {
            Booking cancelled = bookings.save(find(id).cancelled());
            record(BookingEventType.CANCELLED, cancelled);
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
     * so moving a stay within its own dates doesn't clash with itself. The error lists dates only, never who holds them.
     */
    private void checkNoOverlap(Long cabinId, LocalDate checkIn, LocalDate checkOut, Long ignoreId) {
        List<DateRange> clashes = bookings.findByCabinId(cabinId).stream()
                .filter(b -> !b.getId().equals(ignoreId))
                .filter(b -> b.blocks(cabinId, checkIn, checkOut))
                .map(b -> new DateRange(b.getCheckIn(), b.getCheckOut()))
                .toList();
        if (!clashes.isEmpty()) {
            throw new ConflictException("Cabin " + cabinId + " is already booked for some of those dates", clashes);
        }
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
    private Cabin checkRequest(BookingRequest r) {
        Cabin cabin = cabins.findById(r.cabinId())
                .orElseThrow(() -> new NotFoundException("Cabin " + r.cabinId() + " not found"));
        if (!r.checkOut().isAfter(r.checkIn())) {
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
        return new BookingResponse(b.getId(), b.getCabinId(), b.getCheckIn(), b.getCheckOut(),
                b.getGuests(), b.getGuestName(), b.getPhone(), b.getStatus(),
                b.getQuote().nightlyPrices().stream()
                        .map(n -> new NightlyPriceResponse(n.night(), n.price())).toList(),
                b.getQuote().total());
    }
}
