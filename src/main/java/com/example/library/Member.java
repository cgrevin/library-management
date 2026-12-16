package com.example.library;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Un membre de la bibliothèque. Ses emprunts et ses réservations partagent
 * la même limite : emprunts + réservations ne dépassent jamais {@code maxLoans}.
 */
public class Member {

    private final String id;
    private final String name;
    private final int maxLoans;
    private final List<Book> borrowedBooks = new ArrayList<>();
    private final List<Book> reservedBooks = new ArrayList<>();

    public Member(String id, String name, int maxLoans) {
        if (maxLoans <= 0) {
            throw new IllegalArgumentException("La limite d'emprunts doit être strictement positive.");
        }
        this.id = id;
        this.name = name;
        this.maxLoans = maxLoans;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public int getMaxLoans() {
        return maxLoans;
    }

    public List<Book> getBorrowedBooks() {
        return List.copyOf(borrowedBooks);
    }

    public List<Book> getReservedBooks() {
        return List.copyOf(reservedBooks);
    }

    /** Nombre de livres que le membre peut encore emprunter ou réserver. */
    public int getRemainingCapacity() {
        return maxLoans - borrowedBooks.size() - reservedBooks.size();
    }

    /** Indique si le membre peut emprunter un livre qu'il n'a pas réservé. */
    public boolean canBorrow() {
        return getRemainingCapacity() > 0;
    }

    /**
     * Emprunte un livre. Si le membre l'avait réservé, la réservation devient
     * un emprunt sans consommer de place supplémentaire.
     */
    public void borrow(Book book) {
        if (book == null) {
            throw new IllegalArgumentException("Le livre ne peut pas être null.");
        }
        if (reservedBooks.contains(book)) {
            if (book.isBorrowed()) {
                throw new IllegalStateException(
                        "Le livre \"" + book.getTitle() + "\" réservé par " + name + " n'a pas encore été rendu.");
            }
            book.cancelReservation();
            book.borrow();
            reservedBooks.remove(book);
            borrowedBooks.add(book);
            return;
        }
        if (!canBorrow()) {
            throw new IllegalStateException(
                    "Le membre " + name + " a atteint sa limite de " + maxLoans + " emprunt(s) et réservation(s).");
        }
        book.borrow();
        borrowedBooks.add(book);
    }

    public void returnBook(Book book) {
        if (!borrowedBooks.contains(book)) {
            throw new IllegalStateException("Le membre " + name + " n'a pas emprunté ce livre.");
        }
        book.returnBook();
        borrowedBooks.remove(book);
    }

    /**
     * Réserve un ou plusieurs livres. Tout ou rien : si un seul livre ne peut pas
     * être réservé, ou si leur nombre dépasse la capacité restante, aucun ne l'est.
     */
    public void reserve(Book... books) {
        if (books == null || books.length == 0) {
            throw new IllegalArgumentException("Il faut au moins un livre à réserver.");
        }
        Set<Book> requested = new HashSet<>();
        for (Book book : books) {
            if (book == null) {
                throw new IllegalArgumentException("Le livre ne peut pas être null.");
            }
            if (!requested.add(book)) {
                throw new IllegalArgumentException(
                        "Le livre \"" + book.getTitle() + "\" figure plusieurs fois dans la demande.");
            }
            if (borrowedBooks.contains(book)) {
                throw new IllegalStateException(
                        "Le membre " + name + " a déjà emprunté \"" + book.getTitle() + "\".");
            }
            if (book.isReserved()) {
                throw new IllegalStateException("Le livre \"" + book.getTitle() + "\" est déjà réservé.");
            }
        }
        if (books.length > getRemainingCapacity()) {
            throw new IllegalStateException(
                    "Le membre " + name + " ne peut réserver que " + getRemainingCapacity()
                            + " livre(s) de plus (" + borrowedBooks.size() + " emprunté(s), "
                            + reservedBooks.size() + " réservé(s), limite " + maxLoans + ").");
        }
        for (Book book : books) {
            book.reserve();
            reservedBooks.add(book);
        }
    }

    public void cancelReservation(Book book) {
        if (!reservedBooks.contains(book)) {
            throw new IllegalStateException("Le membre " + name + " n'a pas réservé ce livre.");
        }
        book.cancelReservation();
        reservedBooks.remove(book);
    }

    @Override
    public String toString() {
        return "Member{"
                + "id='" + id + '\''
                + ", name='" + name + '\''
                + ", maxLoans=" + maxLoans
                + ", borrowedBooks=" + borrowedBooks.size()
                + ", reservedBooks=" + reservedBooks.size()
                + '}';
    }
}
