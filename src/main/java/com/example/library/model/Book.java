package com.example.library.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Un titre du catalogue : un ou plusieurs auteurs, une catégorie et ses exemplaires physiques.
 * Les exemplaires ({@link BookCopy}) appartiennent au livre et ne sont créés que par {@link #addCopy(String)}.
 */
public class Book {

    private final String isbn;
    private final String title;
    private final int publicationYear;
    private final Category category;
    private final List<Author> authors = new ArrayList<>();
    private final List<BookCopy> copies = new ArrayList<>();

    /**
     * @param authors au moins un auteur, sans doublon
     * @throws IllegalArgumentException si une donnée est absente ou invalide
     */
    public Book(String isbn, String title, int publicationYear, Category category, Author... authors) {
        if (isbn == null || isbn.isBlank()) {
            throw new IllegalArgumentException("L'ISBN est obligatoire.");
        }
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("Le titre est obligatoire.");
        }
        if (category == null) {
            throw new IllegalArgumentException("La catégorie est obligatoire.");
        }
        if (authors == null || authors.length == 0) {
            throw new IllegalArgumentException("Un livre a au moins un auteur.");
        }
        for (int i = 0; i < authors.length; i++) {
            if (authors[i] == null) {
                throw new IllegalArgumentException("L'auteur ne peut pas être null.");
            }
            for (int j = 0; j < i; j++) {
                if (authors[j] == authors[i]) {
                    throw new IllegalArgumentException(
                            "L'auteur " + authors[i].getName() + " figure plusieurs fois.");
                }
            }
        }
        this.isbn = isbn;
        this.title = title;
        this.publicationYear = publicationYear;
        this.category = category;
        for (Author author : authors) {
            this.authors.add(author);
            author.addBook(this);
        }
        category.addBook(this);
    }

    public String getIsbn() {
        return isbn;
    }

    public String getTitle() {
        return title;
    }

    public int getPublicationYear() {
        return publicationYear;
    }

    public Category getCategory() {
        return category;
    }

    public List<Author> getAuthors() {
        return List.copyOf(authors);
    }

    public List<BookCopy> getCopies() {
        return List.copyOf(copies);
    }

    /** Ajoute un auteur et enregistre le livre auprès de lui. */
    public void addAuthor(Author author) {
        if (author == null) {
            throw new IllegalArgumentException("L'auteur ne peut pas être null.");
        }
        if (authors.contains(author)) {
            throw new IllegalArgumentException(
                    "L'auteur " + author.getName() + " est déjà associé à \"" + title + "\".");
        }
        authors.add(author);
        author.addBook(this);
    }

    /** Crée un nouvel exemplaire disponible de ce livre. */
    public BookCopy addCopy(String copyId) {
        if (copyId != null && copies.stream().anyMatch(copy -> copy.getCopyId().equals(copyId))) {
            throw new IllegalArgumentException("L'exemplaire " + copyId + " existe déjà.");
        }
        BookCopy copy = new BookCopy(copyId, this);
        copies.add(copy);
        return copy;
    }

    /** @throws IllegalArgumentException si aucun exemplaire de ce livre ne porte cet identifiant */
    public BookCopy getCopy(String copyId) {
        return copies.stream()
                .filter(copy -> copy.getCopyId().equals(copyId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Aucun exemplaire " + copyId + " pour \"" + title + "\"."));
    }

    /** Nombre d'exemplaires au statut AVAILABLE. */
    public int availableCopies() {
        return (int) copies.stream()
                .filter(copy -> copy.getStatus() == CopyStatus.AVAILABLE)
                .count();
    }

    /**
     * Retire un exemplaire du livre (désherbage, perte constatée...).
     *
     * @throws IllegalArgumentException si aucun exemplaire de ce livre ne porte cet identifiant
     * @throws IllegalStateException    si l'exemplaire est emprunté ou mis de côté pour une réservation
     */
    public BookCopy removeCopy(String copyId) {
        BookCopy copy = getCopy(copyId);
        if (copy.getStatus() == CopyStatus.BORROWED || copy.getStatus() == CopyStatus.RESERVED) {
            throw new IllegalStateException(
                    "L'exemplaire " + copyId + " ne peut pas être retiré (statut " + copy.getStatus() + ").");
        }
        copies.remove(copy);
        return copy;
    }

    @Override
    public String toString() {
        return "Book{"
                + "isbn='" + isbn + '\''
                + ", title='" + title + '\''
                + ", authors=" + authors.stream().map(Author::getName).toList()
                + ", category='" + category.getLabel() + '\''
                + ", publicationYear=" + publicationYear
                + ", copies=" + copies.size()
                + ", availableCopies=" + availableCopies()
                + '}';
    }
}
