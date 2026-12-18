package com.example.library.policy;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Amende progressive, plafonnée : les {@code thresholdDays} premiers jours de retard sont facturés
 * {@code firstRatePerDay}, les jours suivants {@code secondRatePerDay}, et le total est plafonné à {@code cap} :
 * {@code min(min(daysLate, thresholdDays) × firstRatePerDay + max(0, daysLate − thresholdDays) × secondRatePerDay, cap)}.
 * Les montants sont des {@link BigDecimal} à 2 décimales ({@link RoundingMode#HALF_EVEN}), arrondis une seule fois
 * après plafonnement. L'objet est immuable et peut être partagé.
 */
public class ProgressiveFineCalculator implements FineCalculator {

    /** Seuil par défaut : les 7 premiers jours de retard sont facturés au premier tarif. */
    public static final long DEFAULT_THRESHOLD_DAYS = 7;
    /** Premier tarif journalier par défaut : 0,20. */
    public static final BigDecimal DEFAULT_FIRST_RATE_PER_DAY = new BigDecimal("0.20");
    /** Second tarif journalier par défaut, à partir du 8ᵉ jour : 0,50. */
    public static final BigDecimal DEFAULT_SECOND_RATE_PER_DAY = new BigDecimal("0.50");
    /** Plafond par défaut du montant total : 10,00. */
    public static final BigDecimal DEFAULT_CAP = new BigDecimal("10.00");

    private final long thresholdDays;
    private final BigDecimal firstRatePerDay;
    private final BigDecimal secondRatePerDay;
    private final BigDecimal cap;

    /** Tarif par défaut : 7 premiers jours à 0,20, puis 0,50 par jour, plafond 10,00. */
    public ProgressiveFineCalculator() {
        this(DEFAULT_THRESHOLD_DAYS, DEFAULT_FIRST_RATE_PER_DAY, DEFAULT_SECOND_RATE_PER_DAY, DEFAULT_CAP);
    }

    /**
     * @param thresholdDays    nombre de jours facturés au premier tarif, positif ou nul (0 : tout au second tarif)
     * @param firstRatePerDay  tarif journalier des {@code thresholdDays} premiers jours, positif ou nul
     * @param secondRatePerDay tarif journalier des jours suivants, positif ou nul
     * @param cap              plafond du montant total, positif ou nul
     * @throws IllegalArgumentException si le seuil est négatif, ou si un tarif ou le plafond est absent ou négatif
     */
    public ProgressiveFineCalculator(long thresholdDays, BigDecimal firstRatePerDay,
            BigDecimal secondRatePerDay, BigDecimal cap) {
        if (thresholdDays < 0) {
            throw new IllegalArgumentException("Le seuil doit être positif ou nul : " + thresholdDays);
        }
        if (firstRatePerDay == null || firstRatePerDay.signum() < 0) {
            throw new IllegalArgumentException("Le premier tarif journalier doit être positif ou nul.");
        }
        if (secondRatePerDay == null || secondRatePerDay.signum() < 0) {
            throw new IllegalArgumentException("Le second tarif journalier doit être positif ou nul.");
        }
        if (cap == null || cap.signum() < 0) {
            throw new IllegalArgumentException("Le plafond doit être positif ou nul.");
        }
        this.thresholdDays = thresholdDays;
        this.firstRatePerDay = firstRatePerDay;
        this.secondRatePerDay = secondRatePerDay;
        this.cap = cap;
    }

    /** @return le nombre de jours de retard facturés au premier tarif */
    public long getThresholdDays() {
        return thresholdDays;
    }

    /** @return le tarif journalier des premiers jours de retard */
    public BigDecimal getFirstRatePerDay() {
        return firstRatePerDay;
    }

    /** @return le tarif journalier des jours de retard au-delà du seuil */
    public BigDecimal getSecondRatePerDay() {
        return secondRatePerDay;
    }

    /** @return le plafond du montant total */
    public BigDecimal getCap() {
        return cap;
    }

    /**
     * @param daysLate nombre de jours de retard, positif ou nul
     * @return le montant de l'amende, plafonné, à 2 décimales
     * @throws IllegalArgumentException si {@code daysLate} est négatif
     */
    @Override
    public BigDecimal compute(long daysLate) {
        if (daysLate < 0) {
            throw new IllegalArgumentException("Le nombre de jours de retard ne peut pas être négatif : " + daysLate);
        }
        long firstDays = Math.min(daysLate, thresholdDays);
        long secondDays = daysLate - firstDays; // >= 0, sans débordement car 0 <= firstDays <= daysLate
        BigDecimal amount = firstRatePerDay.multiply(BigDecimal.valueOf(firstDays))
                .add(secondRatePerDay.multiply(BigDecimal.valueOf(secondDays)))
                .min(cap);
        return amount.setScale(StandardFineCalculator.SCALE, RoundingMode.HALF_EVEN);
    }
}
