package com.example.library.policy;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Amende proportionnelle au retard, plafonnée : {@code min(daysLate × ratePerDay, cap)}.
 * Les montants sont des {@link BigDecimal} à 2 décimales, sans erreur d'arrondi binaire.
 */
public class StandardFineCalculator implements FineCalculator {

    /** Nombre de décimales des montants. */
    static final int SCALE = 2;
    public static final BigDecimal DEFAULT_RATE_PER_DAY = new BigDecimal("0.20");
    public static final BigDecimal DEFAULT_CAP = new BigDecimal("10.00");

    private final BigDecimal ratePerDay;
    private final BigDecimal cap;

    /** Tarif par défaut : 0,20 par jour, plafond 10,00. */
    public StandardFineCalculator() {
        this(DEFAULT_RATE_PER_DAY, DEFAULT_CAP);
    }

    /** @throws IllegalArgumentException si le tarif ou le plafond est absent ou négatif */
    public StandardFineCalculator(BigDecimal ratePerDay, BigDecimal cap) {
        if (ratePerDay == null || ratePerDay.signum() < 0) {
            throw new IllegalArgumentException("Le tarif journalier doit être positif ou nul.");
        }
        if (cap == null || cap.signum() < 0) {
            throw new IllegalArgumentException("Le plafond doit être positif ou nul.");
        }
        this.ratePerDay = ratePerDay;
        this.cap = cap;
    }

    public BigDecimal getRatePerDay() {
        return ratePerDay;
    }

    public BigDecimal getCap() {
        return cap;
    }

    @Override
    public BigDecimal compute(long daysLate) {
        if (daysLate < 0) {
            throw new IllegalArgumentException("Le nombre de jours de retard ne peut pas être négatif : " + daysLate);
        }
        BigDecimal amount = ratePerDay.multiply(BigDecimal.valueOf(daysLate)).min(cap);
        return amount.setScale(SCALE, RoundingMode.HALF_EVEN);
    }
}
