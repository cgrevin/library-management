package com.example.library.model;

import java.time.LocalDate;

/** Adhésion premium : 10 emprunts et réservations cumulés. */
public class PremiumMember extends Member {

    static final int MAX_LOANS = 10;

    private final LocalDate subscriptionEnd;

    /** @throws IllegalArgumentException si la fin d'abonnement est absente, ou si le nom ou l'e-mail est invalide */
    public PremiumMember(String id, String name, String email, LocalDate subscriptionEnd) {
        super(id, name, email);
        if (subscriptionEnd == null) {
            throw new IllegalArgumentException("La date de fin d'abonnement est obligatoire.");
        }
        this.subscriptionEnd = subscriptionEnd;
    }

    public LocalDate getSubscriptionEnd() {
        return subscriptionEnd;
    }

    @Override
    public int maxLoans() {
        return MAX_LOANS;
    }

    @Override
    public MembershipType getType() {
        return MembershipType.PREMIUM;
    }
}
