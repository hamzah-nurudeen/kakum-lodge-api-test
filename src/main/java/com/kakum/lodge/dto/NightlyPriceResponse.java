package com.kakum.lodge.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record NightlyPriceResponse(LocalDate night, BigDecimal price) {}
