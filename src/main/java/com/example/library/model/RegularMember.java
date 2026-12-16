package com.example.library.model;

/** Adhésion standard : 3 emprunts et réservations cumulés. */
public class RegularMember extends Member {

    static final int MAX_LOANS = 3;

    public RegularMember(String id, String name, String email) {
        super(id, name, email);
    }

    @Override
    public int maxLoans() {
        return MAX_LOANS;
    }

    @Override
    public MembershipType getType() {
        return MembershipType.REGULAR;
    }
}
