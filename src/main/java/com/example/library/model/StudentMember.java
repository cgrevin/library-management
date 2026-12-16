package com.example.library.model;

/** Adhésion étudiante : 5 emprunts et réservations cumulés. */
public class StudentMember extends Member {

    static final int MAX_LOANS = 5;

    private final String school;

    /** @throws IllegalArgumentException si l'établissement est vide, ou si le nom ou l'e-mail est invalide */
    public StudentMember(String id, String name, String email, String school) {
        super(id, name, email);
        if (school == null || school.isBlank()) {
            throw new IllegalArgumentException("L'établissement de l'étudiant est obligatoire.");
        }
        this.school = school;
    }

    public String getSchool() {
        return school;
    }

    @Override
    public int maxLoans() {
        return MAX_LOANS;
    }

    @Override
    public MembershipType getType() {
        return MembershipType.STUDENT;
    }
}
