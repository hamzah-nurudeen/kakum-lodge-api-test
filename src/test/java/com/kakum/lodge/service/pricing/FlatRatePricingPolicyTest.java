package com.kakum.lodge.service.pricing;

import com.kakum.lodge.model.Cabin;
import com.kakum.lodge.model.NightlyPrice;
import com.kakum.lodge.model.Quote;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

// A plain unit test: no Spring, just the pricing rule.
class FlatRatePricingPolicyTest {

    private final PricingPolicy policy = new FlatRatePricingPolicy();
    private final Cabin canopy = new Cabin(1L, "Canopy", 2, new BigDecimal("650.00"));

    @Test
    void chargesTheNightlyRateForEachNightButNotTheCheckOutDay() {
        Quote quote = policy.quote(canopy, LocalDate.parse("2027-01-08"), LocalDate.parse("2027-01-11"));

        assertThat(quote.nightlyPrices()).containsExactly(
                new NightlyPrice(LocalDate.parse("2027-01-08"), new BigDecimal("650.00")),
                new NightlyPrice(LocalDate.parse("2027-01-09"), new BigDecimal("650.00")),
                new NightlyPrice(LocalDate.parse("2027-01-10"), new BigDecimal("650.00")));
        assertThat(quote.total()).isEqualByComparingTo("1950.00");
    }

    @Test
    void aOneNightStayIsOneRate() {
        Quote quote = policy.quote(canopy, LocalDate.parse("2027-01-08"), LocalDate.parse("2027-01-09"));

        assertThat(quote.nightlyPrices()).hasSize(1);
        assertThat(quote.total()).isEqualByComparingTo("650.00");
    }

    @Test
    void aStayAcrossTheYearEndIsPricedNightByNight() {
        Quote quote = policy.quote(canopy, LocalDate.parse("2026-12-30"), LocalDate.parse("2027-01-02"));

        assertThat(quote.nightlyPrices()).extracting(NightlyPrice::night).containsExactly(
                LocalDate.parse("2026-12-30"), LocalDate.parse("2026-12-31"), LocalDate.parse("2027-01-01"));
        assertThat(quote.total()).isEqualByComparingTo("1950.00");
    }
}
