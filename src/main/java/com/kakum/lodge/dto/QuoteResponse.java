package com.kakum.lodge.dto;

import java.math.BigDecimal;
import java.util.List;

/** What a stay would cost at today's rates: one price per night, and their total. */
public record QuoteResponse(List<NightlyPriceResponse> nightlyPrices, BigDecimal totalPrice) {}
