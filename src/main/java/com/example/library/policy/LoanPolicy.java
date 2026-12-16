package com.example.library.policy;

import com.example.library.model.Member;
import java.time.LocalDate;

/**
 * Règles de prêt : durée d'un prêt et nombre de renouvellements autorisés.
 * La limite d'emprunts reste propre à chaque type de membre ({@link Member#maxLoans()}).
 */
public class LoanPolicy {

    public static final int DEFAULT_LOAN_DAYS = 14;
    public static final int DEFAULT_MAX_RENEWALS = 2;

    private final int loanDays;
    private final int maxRenewals;

    /** Politique par défaut : 14 jours, 2 renouvellements. */
    public LoanPolicy() {
        this(DEFAULT_LOAN_DAYS, DEFAULT_MAX_RENEWALS);
    }

    /** @throws IllegalArgumentException si la durée n'est pas strictement positive ou si le nombre de renouvellements est négatif */
    public LoanPolicy(int loanDays, int maxRenewals) {
        if (loanDays <= 0) {
            throw new IllegalArgumentException("La durée de prêt doit être strictement positive.");
        }
        if (maxRenewals < 0) {
            throw new IllegalArgumentException("Le nombre de renouvellements ne peut pas être négatif.");
        }
        this.loanDays = loanDays;
        this.maxRenewals = maxRenewals;
    }

    public int getLoanDays() {
        return loanDays;
    }

    public int getMaxRenewals() {
        return maxRenewals;
    }

    /** Indique si le membre peut emprunter un livre de plus, selon sa propre limite. */
    public boolean canBorrow(Member member) {
        if (member == null) {
            throw new IllegalArgumentException("Le membre ne peut pas être null.");
        }
        return member.canBorrow();
    }

    /** Échéance d'un prêt (ou d'un renouvellement) commençant à {@code from}. */
    public LocalDate dueDate(LocalDate from) {
        if (from == null) {
            throw new IllegalArgumentException("La date de départ est obligatoire.");
        }
        return from.plusDays(loanDays);
    }
}
