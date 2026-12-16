package com.example.library.service;

import com.example.library.model.Book;
import com.example.library.model.BookCopy;
import com.example.library.model.Fine;
import java.math.BigDecimal;

/**
 * Un bibliothécaire, qui travaille dans une {@link Library} : il ajoute et retire des exemplaires
 * et encaisse les amendes.
 */
public class Librarian {

    private final String id;
    private final String name;
    private final Library library;

    /** @throws IllegalArgumentException si l'identifiant ou le nom est vide, ou la bibliothèque absente */
    public Librarian(String id, String name, Library library) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("L'identifiant du bibliothécaire est obligatoire.");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Le nom du bibliothécaire est obligatoire.");
        }
        if (library == null) {
            throw new IllegalArgumentException("La bibliothèque est obligatoire.");
        }
        this.id = id;
        this.name = name;
        this.library = library;
        library.addLibrarian(this);
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public Library getLibrary() {
        return library;
    }

    /**
     * Ajoute un exemplaire, d'identifiant unique dans la bibliothèque. S'il est attendu par une
     * réservation, il est aussitôt mis de côté et le membre est prévenu.
     *
     * @throws IllegalArgumentException si le livre n'est pas au catalogue
     */
    public BookCopy addCopy(Book book) {
        return library.addCopy(book);
    }

    /**
     * @throws IllegalArgumentException si l'exemplaire est inconnu
     * @throws IllegalStateException    si l'exemplaire est emprunté ou mis de côté
     */
    public BookCopy removeCopy(String copyId) {
        return library.removeCopy(copyId);
    }

    /**
     * Encaisse une amende de la bibliothèque.
     *
     * @return le montant encaissé
     * @throws IllegalArgumentException si l'amende est absente ou n'appartient pas à cette bibliothèque
     * @throws IllegalStateException    si l'amende est déjà payée
     */
    public BigDecimal collectFine(Fine fine) {
        if (fine == null) {
            throw new IllegalArgumentException("L'amende est obligatoire.");
        }
        if (!library.ownsFine(fine)) {
            throw new IllegalArgumentException("L'amende " + fine.getId() + " ne provient pas de cette bibliothèque.");
        }
        fine.pay();
        return fine.getAmount();
    }

    @Override
    public String toString() {
        return "Librarian{id='" + id + "', name='" + name + "'}";
    }
}
