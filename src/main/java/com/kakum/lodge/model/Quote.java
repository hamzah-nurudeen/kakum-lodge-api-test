package com.kakum.lodge.model;

import java.math.BigDecimal;
import java.util.List;

/**
 * The price of a stay: one rate per night, and their sum. A booking stores the quote it was made at,
 * so later rate changes never alter what a past booking cost.
 */
public record Quote(List<NightlyPrice> nightlyPrices, BigDecimal total) {

    public Quote {
        nightlyPrices = List.copyOf(nightlyPrices);
    }

    public static Quote of(List<NightlyPrice> nightlyPrices) {
        BigDecimal total = nightlyPrices.stream().map(NightlyPrice::price).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new Quote(nightlyPrices, total);
    }
}
