package com.example.library.support;

import java.math.BigDecimal;

/** Retards de référence et amende attendue avec le tarif standard (0,20 par jour, plafond 10,00). */
public enum ReferenceDelay {
    NONE(0, "0.00"),
    ONE_DAY(1, "0.20"),
    TEN_DAYS(10, "2.00"),
    HUNDRED_DAYS(100, "10.00");

    private final long days;
    private final BigDecimal expectedFine;

    ReferenceDelay(long days, String expectedFine) {
        this.days = days;
        this.expectedFine = new BigDecimal(expectedFine);
    }

    public long days() {
        return days;
    }

    public BigDecimal expectedFine() {
        return expectedFine;
    }
}
