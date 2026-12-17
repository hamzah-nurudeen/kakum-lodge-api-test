package com.kakum.lodge.service.pricing;

import com.kakum.lodge.model.Cabin;
import com.kakum.lodge.model.Quote;

import java.time.LocalDate;

/**
 * How a stay is priced. Seasonal pricing is a new implementation of this interface:
 * the booking flow, the controllers and the API shape stay as they are,
 * because a quote already carries one rate per night.
 */
public interface PricingPolicy {

    /** Prices the nights from checkIn up to, but not including, checkOut. */
    Quote quote(Cabin cabin, LocalDate checkIn, LocalDate checkOut);
}
