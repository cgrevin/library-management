package com.example.library.model;

import java.util.ArrayList;
import java.util.List;

/** Un auteur. Il connaît les livres qu'il a écrits (lien tenu à jour par {@link Book#addAuthor}). */
public class Author {

    private final String id;
    private final String name;
    private final int birthYear;
    private final List<Book> books = new ArrayList<>();

    public Author(String id, String name, int birthYear) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("L'identifiant de l'auteur est obligatoire.");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Le nom de l'auteur est obligatoire.");
        }
        this.id = id;
        this.name = name;
        this.birthYear = birthYear;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public int getBirthYear() {
        return birthYear;
    }

    public List<Book> getBooks() {
        return List.copyOf(books);
    }

    /** Appelé par {@link Book} pour garder l'association « écrit » cohérente des deux côtés. */
    void addBook(Book book) {
        if (!books.contains(book)) {
            books.add(book);
        }
    }

    @Override
    public String toString() {
        return "Author{id='" + id + "', name='" + name + "', birthYear=" + birthYear + '}';
    }
}
