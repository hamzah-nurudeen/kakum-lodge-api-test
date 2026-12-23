package com.kakum.lodge.apitest.support;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Booking request bodies, dated from today so the suite never expires. They are plain maps, so a test can change or
 * remove any field, including into something the API must refuse.
 */
public final class Stays {

    /** Day D of the test plan. Fixed once, so a run that crosses midnight still agrees with itself. */
    private static final LocalDate D = LocalDate.now().plusDays(30);

    private Stays() {}

    /** The date {@code offset} days after D, as the API writes it: {@code YYYY-MM-DD}. */
    public static String day(int offset) { return D.plusDays(offset).toString(); }

    /** The test plan's standard stay: three nights from D for two guests. */
    public static Map<String, Object> standardStay() { return stay(0, 3); }

    /** The standard stay on other dates, given as days after D. */
    public static Map<String, Object> stay(int checkIn, int checkOut) {
        Map<String, Object> stay = new LinkedHashMap<>();
        stay.put("checkIn", day(checkIn));
        stay.put("checkOut", day(checkOut));
        stay.put("guests", 2);
        stay.put("guestName", "Ama Mensah");
        stay.put("phone", "0241234567");
        return stay;
    }

    /** The same stay as a body for {@code /api/bookings}, where the cabin is a field and not in the path. */
    public static Map<String, Object> inCabin(long cabinId, Map<String, Object> stay) {
        Map<String, Object> body = new LinkedHashMap<>(stay);
        body.put("cabinId", cabinId);
        return body;
    }
}
