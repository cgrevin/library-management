package com.example.library.policy;

import java.math.BigDecimal;

/** Calcule le montant d'une amende à partir du nombre de jours de retard. */
@FunctionalInterface
public interface FineCalculator {

    /**
     * @param daysLate nombre de jours de retard, positif ou nul
     * @return le montant de l'amende, à 2 décimales
     * @throws IllegalArgumentException si {@code daysLate} est négatif
     */
    BigDecimal compute(long daysLate);
}
