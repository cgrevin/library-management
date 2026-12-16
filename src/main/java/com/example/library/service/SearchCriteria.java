package com.example.library.service;

import com.example.library.model.Book;
import java.util.Locale;

/**
 * Critères de recherche dans le catalogue. Chaque critère vide ({@code null} ou blanc) est ignoré ;
 * les critères renseignés se cumulent (ET). Titre et auteur : recherche partielle, sans tenir compte
 * de la casse. Catégorie : code exact, sans tenir compte de la casse.
 *
 * <pre>{@code
 * SearchCriteria.all().withAuthor("camus").onlyAvailable()
 * }</pre>
 */
public record SearchCriteria(String title, String author, String categoryCode, boolean availableOnly) {

    /** Aucun filtre : tout le catalogue. */
    public static SearchCriteria all() {
        return new SearchCriteria(null, null, null, false);
    }

    public SearchCriteria withTitle(String title) {
        return new SearchCriteria(title, author, categoryCode, availableOnly);
    }

    public SearchCriteria withAuthor(String author) {
        return new SearchCriteria(title, author, categoryCode, availableOnly);
    }

    public SearchCriteria withCategory(String categoryCode) {
        return new SearchCriteria(title, author, categoryCode, availableOnly);
    }

    /** Seulement les livres ayant au moins un exemplaire disponible. */
    public SearchCriteria onlyAvailable() {
        return new SearchCriteria(title, author, categoryCode, true);
    }

    boolean matches(Book book) {
        return (isEmpty(title) || normalize(book.getTitle()).contains(normalize(title)))
                && (isEmpty(author) || book.getAuthors().stream()
                        .anyMatch(a -> normalize(a.getName()).contains(normalize(author))))
                && (isEmpty(categoryCode) || book.getCategory().getCode().equalsIgnoreCase(categoryCode.strip()))
                && (!availableOnly || book.availableCopies() > 0);
    }

    private static boolean isEmpty(String value) {
        return value == null || value.isBlank();
    }

    private static String normalize(String value) {
        return value.strip().toLowerCase(Locale.ROOT);
    }
}
