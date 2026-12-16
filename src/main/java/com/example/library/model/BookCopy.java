package com.example.library.model;

/**
 * Un exemplaire physique d'un {@link Book}. Il n'est créé que par {@link Book#addCopy(String)}
 * (composition) et ne peut changer de livre.
 */
public class BookCopy {

    private final String copyId;
    private final Book book;
    private CopyStatus status = CopyStatus.AVAILABLE;

    BookCopy(String copyId, Book book) {
        if (copyId == null || copyId.isBlank()) {
            throw new IllegalArgumentException("L'identifiant de l'exemplaire est obligatoire.");
        }
        this.copyId = copyId;
        this.book = book;
    }

    public String getCopyId() {
        return copyId;
    }

    public Book getBook() {
        return book;
    }

    public CopyStatus getStatus() {
        return status;
    }

    /** AVAILABLE → BORROWED. */
    public void markBorrowed() {
        if (status != CopyStatus.AVAILABLE) {
            throw new IllegalStateException(
                    "L'exemplaire " + copyId + " n'est pas disponible (statut " + status + ").");
        }
        status = CopyStatus.BORROWED;
    }

    /** BORROWED → AVAILABLE. */
    public void markReturned() {
        if (status != CopyStatus.BORROWED) {
            throw new IllegalStateException(
                    "L'exemplaire " + copyId + " n'est pas emprunté (statut " + status + ").");
        }
        status = CopyStatus.AVAILABLE;
    }

    /** AVAILABLE → RESERVED : l'exemplaire est mis de côté pour une réservation. */
    public void markReserved() {
        if (status != CopyStatus.AVAILABLE) {
            throw new IllegalStateException(
                    "L'exemplaire " + copyId + " ne peut pas être mis de côté (statut " + status + ").");
        }
        status = CopyStatus.RESERVED;
    }

    /** RESERVED → AVAILABLE : l'exemplaire mis de côté est libéré (retrait ou abandon). */
    public void releaseReservation() {
        if (status != CopyStatus.RESERVED) {
            throw new IllegalStateException(
                    "L'exemplaire " + copyId + " n'est pas mis de côté (statut " + status + ").");
        }
        status = CopyStatus.AVAILABLE;
    }

    /** Tout statut sauf LOST → LOST. */
    public void markLost() {
        if (status == CopyStatus.LOST) {
            throw new IllegalStateException("L'exemplaire " + copyId + " est déjà perdu.");
        }
        status = CopyStatus.LOST;
    }

    @Override
    public String toString() {
        return "BookCopy{copyId='" + copyId + "', isbn='" + book.getIsbn() + "', status=" + status + '}';
    }
}
