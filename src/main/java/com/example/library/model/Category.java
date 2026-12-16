package com.example.library.model;

import java.util.ArrayList;
import java.util.List;

/** Une catégorie de livres. Elle connaît les livres qui y sont classés. */
public class Category {

    private final String code;
    private final String label;
    private final List<Book> books = new ArrayList<>();

    public Category(String code, String label) {
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("Le code de la catégorie est obligatoire.");
        }
        if (label == null || label.isBlank()) {
            throw new IllegalArgumentException("Le libellé de la catégorie est obligatoire.");
        }
        this.code = code;
        this.label = label;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public List<Book> getBooks() {
        return List.copyOf(books);
    }

    /** Appelé par {@link Book} à sa création pour garder l'association « classé dans » cohérente. */
    void addBook(Book book) {
        if (!books.contains(book)) {
            books.add(book);
        }
    }

    @Override
    public String toString() {
        return "Category{code='" + code + "', label='" + label + "'}";
    }
}
