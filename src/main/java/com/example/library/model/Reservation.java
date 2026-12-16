package com.example.library.model;

import com.example.library.notification.Notifier;
import java.time.LocalDate;
import java.util.Optional;

/**
 * La réservation d'un livre (pas d'un exemplaire précis) par un membre.
 * Active à sa création, elle se termine soit par {@link #cancel()}, soit par
 * {@link #fulfill(BookCopy)} : un exemplaire disponible du livre est alors mis de côté
 * et le membre est prévenu par le {@link Notifier} injecté. L'exemplaire mis de côté est
 * ensuite libéré par {@link #collect()} quand le membre vient l'emprunter.
 * <p>
 * Tant qu'elle est en attente ({@link #isPending()}), elle compte dans la limite du membre.
 */
public class Reservation {

    private final String id;
    private final Member member;
    private final Book book;
    private final LocalDate createdAt;
    private final Notifier notifier;
    private boolean active = true;
    private BookCopy fulfilledBy;
    private boolean collected;

    /** @throws IllegalArgumentException si une donnée est absente */
    public Reservation(String id, Member member, Book book, LocalDate createdAt, Notifier notifier) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("L'identifiant de la réservation est obligatoire.");
        }
        if (member == null) {
            throw new IllegalArgumentException("Le membre est obligatoire.");
        }
        if (book == null) {
            throw new IllegalArgumentException("Le livre est obligatoire.");
        }
        if (createdAt == null) {
            throw new IllegalArgumentException("La date de réservation est obligatoire.");
        }
        if (notifier == null) {
            throw new IllegalArgumentException("Le service de notification est obligatoire.");
        }
        this.id = id;
        this.member = member;
        this.book = book;
        this.createdAt = createdAt;
        this.notifier = notifier;
        member.addReservation(this);
    }

    public String getId() {
        return id;
    }

    public Member getMember() {
        return member;
    }

    public Book getBook() {
        return book;
    }

    public LocalDate getCreatedAt() {
        return createdAt;
    }

    public boolean isActive() {
        return active;
    }

    public boolean isFulfilled() {
        return fulfilledBy != null;
    }

    public boolean isCollected() {
        return collected;
    }

    /**
     * Vrai tant que la réservation attend un exemplaire, ou que l'exemplaire mis de côté
     * n'a pas été retiré : elle occupe alors une place dans la limite du membre.
     */
    public boolean isPending() {
        return active || (isFulfilled() && !collected);
    }

    /**
     * Le membre retire l'exemplaire mis de côté : il redevient AVAILABLE pour être aussitôt emprunté.
     *
     * @return l'exemplaire libéré
     * @throws IllegalStateException si la réservation n'est pas satisfaite ou a déjà été retirée
     */
    public BookCopy collect() {
        if (!isFulfilled()) {
            throw new IllegalStateException("La réservation " + id + " n'est pas satisfaite : rien à retirer.");
        }
        if (collected) {
            throw new IllegalStateException("L'exemplaire de la réservation " + id + " a déjà été retiré.");
        }
        fulfilledBy.releaseReservation();
        collected = true;
        return fulfilledBy;
    }

    /** Exemplaire mis de côté, vide tant que la réservation n'est pas satisfaite. */
    public Optional<BookCopy> getFulfilledBy() {
        return Optional.ofNullable(fulfilledBy);
    }

    /** @throws IllegalStateException si la réservation n'est plus active (annulée ou satisfaite) */
    public void cancel() {
        requireActive();
        active = false;
    }

    /**
     * Satisfait la réservation : l'exemplaire passe au statut RESERVED et le membre est notifié.
     *
     * @throws IllegalArgumentException si l'exemplaire est absent ou n'appartient pas au livre réservé
     * @throws IllegalStateException    si la réservation n'est plus active ou si l'exemplaire n'est pas disponible
     */
    public void fulfill(BookCopy copy) {
        if (copy == null) {
            throw new IllegalArgumentException("L'exemplaire est obligatoire.");
        }
        if (copy.getBook() != book) {
            throw new IllegalArgumentException("L'exemplaire " + copy.getCopyId()
                    + " n'est pas un exemplaire de \"" + book.getTitle() + "\".");
        }
        requireActive();
        copy.markReserved();
        fulfilledBy = copy;
        active = false;
        notifier.send(member, "\"" + book.getTitle() + "\" est disponible : l'exemplaire "
                + copy.getCopyId() + " vous est réservé.");
    }

    private void requireActive() {
        if (!active) {
            throw new IllegalStateException("La réservation " + id + " n'est plus active"
                    + (isFulfilled() ? " (déjà satisfaite)." : " (annulée)."));
        }
    }

    @Override
    public String toString() {
        return "Reservation{id='" + id + "', member='" + member.getId() + "', isbn='" + book.getIsbn()
                + "', createdAt=" + createdAt + ", active=" + active
                + ", fulfilledBy=" + (fulfilledBy == null ? null : fulfilledBy.getCopyId()) + '}';
    }
}
