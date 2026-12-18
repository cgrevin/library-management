package com.example.library.model;

import com.example.library.notification.Notifier;
import com.example.library.policy.FineCalculator;
import com.example.library.policy.LoanPolicy;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

/**
 * L'emprunt d'un exemplaire par un membre. La création marque l'exemplaire emprunté,
 * {@link #close(LocalDate)} le rend et génère une {@link Fine} en cas de retard (0..1, composition).
 */
public class Loan {

    private final String id;
    private final Member member;
    private final BookCopy copy;
    private final LoanPolicy policy;
    private final FineCalculator fineCalculator;
    private final Notifier notifier;
    private final LocalDate borrowedAt;
    private LocalDate dueDate;
    private LocalDate returnedAt;
    private LoanStatus status = LoanStatus.ACTIVE;
    private int renewalCount;
    private Fine fine;

    /**
     * @throws IllegalArgumentException si une donnée est absente
     * @throws IllegalStateException    si l'exemplaire n'est pas disponible
     */
    public Loan(String id, Member member, BookCopy copy, LocalDate borrowedAt,
            LoanPolicy policy, FineCalculator fineCalculator, Notifier notifier) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("L'identifiant de l'emprunt est obligatoire.");
        }
        if (member == null) {
            throw new IllegalArgumentException("Le membre est obligatoire.");
        }
        if (copy == null) {
            throw new IllegalArgumentException("L'exemplaire est obligatoire.");
        }
        if (borrowedAt == null) {
            throw new IllegalArgumentException("La date d'emprunt est obligatoire.");
        }
        if (policy == null) {
            throw new IllegalArgumentException("La politique de prêt est obligatoire.");
        }
        if (fineCalculator == null) {
            throw new IllegalArgumentException("Le calculateur d'amende est obligatoire.");
        }
        if (notifier == null) {
            throw new IllegalArgumentException("Le service de notification est obligatoire.");
        }
        copy.markBorrowed();
        this.id = id;
        this.member = member;
        this.copy = copy;
        this.policy = policy;
        this.fineCalculator = fineCalculator;
        this.notifier = notifier;
        this.borrowedAt = borrowedAt;
        this.dueDate = policy.dueDate(borrowedAt);
        member.addLoan(this);
    }

    public String getId() {
        return id;
    }

    public Member getMember() {
        return member;
    }

    public BookCopy getCopy() {
        return copy;
    }

    public LocalDate getBorrowedAt() {
        return borrowedAt;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    /** Date de retour, vide tant que l'emprunt n'est pas clos. */
    public Optional<LocalDate> getReturnedAt() {
        return Optional.ofNullable(returnedAt);
    }

    public LoanStatus getStatus() {
        return status;
    }

    public int getRenewalCount() {
        return renewalCount;
    }

    /** Amende générée au retour, vide si l'exemplaire a été rendu à temps ou pas encore rendu. */
    public Optional<Fine> getFine() {
        return Optional.ofNullable(fine);
    }

    /** Vrai si l'emprunt n'est pas clos et que {@code date} est postérieure à l'échéance. */
    public boolean isOverdue(LocalDate date) {
        if (date == null) {
            throw new IllegalArgumentException("La date est obligatoire.");
        }
        return status == LoanStatus.ACTIVE && date.isAfter(dueDate);
    }

    /**
     * Amende accumulée à {@code date} si l'exemplaire était rendu ce jour-là, calculée par le
     * {@link FineCalculator} (0 jour de retard si l'échéance n'est pas dépassée). Ne crée aucune {@link Fine}.
     *
     * @param date date à laquelle l'amende est estimée
     * @return le montant calculé par le {@link FineCalculator} pour les jours de retard à {@code date}
     * @throws IllegalArgumentException si la date est absente
     * @throws IllegalStateException    si l'emprunt est clos
     */
    public BigDecimal accruedFine(LocalDate date) {
        if (date == null) {
            throw new IllegalArgumentException("La date est obligatoire.");
        }
        if (status != LoanStatus.ACTIVE) {
            throw new IllegalStateException("L'emprunt " + id + " est clos (statut " + status + ").");
        }
        long daysLate = Math.max(0, ChronoUnit.DAYS.between(dueDate, date));
        return fineCalculator.compute(daysLate);
    }

    /**
     * Texte du rappel d'échéance, sans l'envoyer : date de retour attendue, ou, si l'échéance est
     * dépassée à {@code today}, nombre de jours de retard et amende due à ce jour
     * ({@link #accruedFine(LocalDate)}, au format {@code 2,00 €}). Le texte ne contient aucune donnée
     * personnelle du membre.
     *
     * @param today date du jour
     * @return le message à envoyer au membre
     * @throws IllegalArgumentException si la date est absente
     * @throws IllegalStateException    si l'emprunt est clos
     */
    public String dueReminderMessage(LocalDate today) {
        if (today == null) {
            throw new IllegalArgumentException("La date est obligatoire.");
        }
        if (status != LoanStatus.ACTIVE) {
            throw new IllegalStateException("L'emprunt " + id + " est clos : aucun rappel à envoyer.");
        }
        String title = copy.getBook().getTitle();
        return isOverdue(today)
                ? "\"" + title + "\" devait être rendu le " + dueDate + " : retard de "
                        + ChronoUnit.DAYS.between(dueDate, today) + " jour(s). Amende due à ce jour : "
                        + accruedFine(today).toPlainString().replace('.', ',') + " €."
                : "\"" + title + "\" est à rendre au plus tard le " + dueDate + ".";
    }

    /**
     * Envoie au membre, par le {@link Notifier} injecté, le rappel d'échéance
     * {@link #dueReminderMessage(LocalDate)}. Une exception du {@code Notifier} est propagée.
     *
     * @param today date du jour
     * @throws IllegalArgumentException si la date est absente
     * @throws IllegalStateException    si l'emprunt est clos
     */
    public void sendDueReminder(LocalDate today) {
        notifier.send(member, dueReminderMessage(today));
    }

    /**
     * Prolonge l'échéance de la durée de prêt de la politique (14 jours par défaut).
     *
     * @throws IllegalStateException si l'emprunt est clos, en retard à {@code today},
     *                               ou si le nombre maximal de renouvellements est atteint
     */
    public void renew(LocalDate today) {
        if (today == null) {
            throw new IllegalArgumentException("La date est obligatoire.");
        }
        if (status != LoanStatus.ACTIVE) {
            throw new IllegalStateException("L'emprunt " + id + " est clos (statut " + status + ").");
        }
        if (isOverdue(today)) {
            throw new IllegalStateException(
                    "L'emprunt " + id + " est en retard depuis le " + dueDate + " : renouvellement refusé.");
        }
        if (renewalCount >= policy.getMaxRenewals()) {
            throw new IllegalStateException(
                    "L'emprunt " + id + " a déjà été renouvelé " + renewalCount + " fois (maximum "
                            + policy.getMaxRenewals() + ").");
        }
        dueDate = policy.dueDate(dueDate);
        renewalCount++;
    }

    /**
     * Enregistre le retour : l'exemplaire redevient disponible et, en cas de retard,
     * une amende est générée.
     *
     * @return l'amende générée, vide si le retour est à temps
     * @throws IllegalArgumentException si la date est absente ou antérieure à l'emprunt
     * @throws IllegalStateException    si l'emprunt est déjà clos
     */
    public Optional<Fine> close(LocalDate returnDate) {
        if (returnDate == null) {
            throw new IllegalArgumentException("La date de retour est obligatoire.");
        }
        if (status != LoanStatus.ACTIVE) {
            throw new IllegalStateException("L'emprunt " + id + " est déjà clos (statut " + status + ").");
        }
        if (returnDate.isBefore(borrowedAt)) {
            throw new IllegalArgumentException(
                    "La date de retour " + returnDate + " précède la date d'emprunt " + borrowedAt + ".");
        }
        long daysLate = ChronoUnit.DAYS.between(dueDate, returnDate);
        Fine generated = daysLate > 0 ? new Fine(id + "-F", daysLate, fineCalculator) : null;
        copy.markReturned();
        returnedAt = returnDate;
        status = LoanStatus.RETURNED;
        fine = generated;
        return getFine();
    }

    @Override
    public String toString() {
        return "Loan{id='" + id + "', member='" + member.getId() + "', copy='" + copy.getCopyId()
                + "', borrowedAt=" + borrowedAt + ", dueDate=" + dueDate + ", returnedAt=" + returnedAt
                + ", status=" + status + ", renewals=" + renewalCount + '}';
    }
}
