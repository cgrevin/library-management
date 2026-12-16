package com.example.library.model;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Un membre de la bibliothèque. Il connaît ses emprunts ({@link Loan}, association « emprunte »)
 * et ses réservations ({@link Reservation}, association « réserve ») : ceux-ci s'enregistrent
 * auprès de lui à leur création.
 * <p>
 * Emprunts en cours et réservations en attente partagent la même limite, {@link #maxLoans()},
 * fixée par chaque sous-classe avec le type d'adhésion.
 */
public abstract class Member {

    private final String id;
    private final String name;
    private final String email;
    private final List<Loan> loans = new ArrayList<>();
    private final List<Reservation> reservations = new ArrayList<>();

    /** @throws IllegalArgumentException si le nom est vide ou si l'e-mail est vide ou sans {@code @} */
    protected Member(String id, String name, String email) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Le nom du membre est obligatoire.");
        }
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("L'e-mail du membre est obligatoire.");
        }
        if (!email.contains("@")) {
            throw new IllegalArgumentException("L'e-mail \"" + email + "\" doit contenir un @.");
        }
        this.id = id;
        this.name = name;
        this.email = email;
    }

    /** Nombre maximal d'emprunts en cours et de réservations en attente cumulés. */
    public abstract int maxLoans();

    /** Type d'adhésion, toujours cohérent avec la sous-classe. */
    public abstract MembershipType getType();

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }

    /** Tous les emprunts du membre, en cours et clos. */
    public List<Loan> getLoans() {
        return List.copyOf(loans);
    }

    public List<Loan> getActiveLoans() {
        return loans.stream().filter(loan -> loan.getStatus() == LoanStatus.ACTIVE).toList();
    }

    /** Toutes les réservations du membre, quel que soit leur état. */
    public List<Reservation> getReservations() {
        return List.copyOf(reservations);
    }

    /** Réservations en attente d'un exemplaire ou dont l'exemplaire mis de côté n'est pas encore retiré. */
    public List<Reservation> getPendingReservations() {
        return reservations.stream().filter(Reservation::isPending).toList();
    }

    /** Nombre de livres que le membre peut encore emprunter ou réserver. */
    public int getRemainingCapacity() {
        return maxLoans() - getActiveLoans().size() - getPendingReservations().size();
    }

    /** Indique si le membre peut emprunter un livre qu'il n'a pas réservé. */
    public boolean canBorrow() {
        return getRemainingCapacity() > 0;
    }

    /** Somme des amendes non payées de tous ses emprunts, à 2 décimales. */
    public BigDecimal unpaidFines() {
        return loans.stream()
                .flatMap(loan -> loan.getFine().stream())
                .filter(fine -> !fine.isPaid())
                .map(Fine::getAmount)
                .reduce(new BigDecimal("0.00"), BigDecimal::add);
    }

    /** Appelé par le constructeur de {@link Loan}. */
    void addLoan(Loan loan) {
        loans.add(loan);
    }

    /** Appelé par le constructeur de {@link Reservation}. */
    void addReservation(Reservation reservation) {
        reservations.add(reservation);
    }

    @Override
    public String toString() {
        return getClass().getSimpleName() + "{"
                + "id='" + id + '\''
                + ", name='" + name + '\''
                + ", email='" + email + '\''
                + ", type=" + getType()
                + ", maxLoans=" + maxLoans()
                + ", activeLoans=" + getActiveLoans().size()
                + ", pendingReservations=" + getPendingReservations().size()
                + '}';
    }
}
