package com.kakum.lodge.service.pricing;

import com.kakum.lodge.model.Cabin;
import com.kakum.lodge.model.NightlyPrice;
import com.kakum.lodge.model.Quote;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/** Today's pricing: every night costs the cabin's nightly rate. */
@Component
public class FlatRatePricingPolicy implements PricingPolicy {

    @Override
    public Quote quote(Cabin cabin, LocalDate checkIn, LocalDate checkOut) {
        return Quote.of(checkIn.datesUntil(checkOut)
                .map(night -> new NightlyPrice(night, cabin.getNightlyRate()))
                .toList());
    }
}
