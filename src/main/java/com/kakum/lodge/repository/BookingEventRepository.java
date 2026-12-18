package com.kakum.lodge.repository;

import com.kakum.lodge.model.BookingEvent;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/** Append-only: there is deliberately no way to change or remove an event. */
@Repository
public class BookingEventRepository {

    private final Map<Long, List<BookingEvent>> store = new ConcurrentHashMap<>();

    public void append(BookingEvent event) {
        store.computeIfAbsent(event.getBookingId(), id -> new CopyOnWriteArrayList<>()).add(event);
    }

    /** Oldest first. A read-only copy, so callers can't alter the log. */
    public List<BookingEvent> findByBookingId(Long bookingId) {
        return List.copyOf(store.getOrDefault(bookingId, List.of()));
    }
}
