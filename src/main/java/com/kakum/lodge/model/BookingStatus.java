package com.kakum.lodge.model;

/** A booking is never removed: cancelling changes its status so the stay can still be reconstructed. */
public enum BookingStatus { CONFIRMED, CANCELLED }
