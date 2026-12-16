package com.example.library.model;

import com.example.library.policy.FineCalculator;
import java.math.BigDecimal;

/**
 * Amende générée par un {@link Loan} rendu en retard (composition : seul {@code Loan} la crée).
 * Son montant est calculé une fois pour toutes par un {@link FineCalculator}.
 */
public class Fine {

    private final String id;
    private final long daysLate;
    private final BigDecimal amount;
    private boolean paid;

    /** @throws IllegalArgumentException si une donnée est absente, si le retard n'est pas positif ou si le montant calculé est invalide */
    Fine(String id, long daysLate, FineCalculator calculator) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("L'identifiant de l'amende est obligatoire.");
        }
        if (daysLate <= 0) {
            throw new IllegalArgumentException("Une amende suppose au moins un jour de retard.");
        }
        if (calculator == null) {
            throw new IllegalArgumentException("Le calculateur d'amende est obligatoire.");
        }
        BigDecimal computed = calculator.compute(daysLate);
        if (computed == null || computed.signum() < 0) {
            throw new IllegalArgumentException("Montant d'amende invalide : " + computed);
        }
        this.id = id;
        this.daysLate = daysLate;
        this.amount = computed;
    }

    public String getId() {
        return id;
    }

    public long getDaysLate() {
        return daysLate;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public boolean isPaid() {
        return paid;
    }

    /** @throws IllegalStateException si l'amende est déjà payée */
    public void pay() {
        if (paid) {
            throw new IllegalStateException("L'amende " + id + " est déjà payée.");
        }
        paid = true;
    }

    @Override
    public String toString() {
        return "Fine{id='" + id + "', daysLate=" + daysLate + ", amount=" + amount + ", paid=" + paid + '}';
    }
}
