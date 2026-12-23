package api.utils;

import api.models.BookingRequest;

import java.time.LocalDate;

/** Dates and bookings the tests use. Dates count from today, so the tests never expire. */
public class TestData {

    /** Day 0 is 30 days from today; day(3) is three days after that. Written as YYYY-MM-DD. */
    public static String day(int number) {
        return LocalDate.now().plusDays(30 + number).toString();
    }

    /** The standard stay from the test plan: three nights for two guests, 300.00 in total. */
    public static BookingRequest standardStay() {
        return stay(0, 3);
    }

    /** The standard stay on other dates. */
    public static BookingRequest stay(int checkInDay, int checkOutDay) {
        return new BookingRequest(null, day(checkInDay), day(checkOutDay), 2, "Ama Mensah", "0241234567");
    }
}
