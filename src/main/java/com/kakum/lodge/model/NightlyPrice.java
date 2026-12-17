package com.kakum.lodge.model;

import java.math.BigDecimal;
import java.time.LocalDate;

/** The rate charged for one night, named by the date the guest sleeps there. */
public record NightlyPrice(LocalDate night, BigDecimal price) {}
