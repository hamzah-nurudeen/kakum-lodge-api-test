package api.utils;

import api.models.BookingRequest;

import java.time.LocalDate;

/** Dates and bookings the tests use. Dates count from today, so the tests never expire. */
public class TestData {

    /** Day 0 is 30 days from today; day(3) is three days after that. Written as YYYY-MM-DD. */
    public static String day(int number) {
        return LocalDate.now().plusDays(30 + number).toString();
    }

    /** The same, for days read from a file: an empty day means the date is left out. */
    public static String dayOrNothing(Integer number) {
        return number == null ? null : day(number);
    }

    /** The standard stay from the test plan: three nights for two guests, 300.00 in total. */
    public static BookingRequest standardStay() {
        return stay(0, 3);
    }

    /** The standard stay on other dates. */
    public static BookingRequest stay(int checkInDay, int checkOutDay) {
        return new BookingRequest(null, day(checkInDay), day(checkOutDay), 2, "Ama Mensah", "0241234567");
    }

    /** The same stay for /api/bookings, where the cabin is part of the body. */
    public static BookingRequest stayInCabin(long cabinId, int checkInDay, int checkOutDay) {
        return new BookingRequest(cabinId, day(checkInDay), day(checkOutDay), 2, "Ama Mensah", "0241234567");
    }
}
