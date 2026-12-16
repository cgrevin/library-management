package com.example.library;

public class Book {

    private final String isbn;
    private final String title;
    private final String author;
    private final int publicationYear;
    private boolean isBorrowed;
    private boolean isReserved;

    public Book(String isbn, String title, String author, int publicationYear) {
        this.isbn = isbn;
        this.title = title;
        this.author = author;
        this.publicationYear = publicationYear;
        this.isBorrowed = false;
        this.isReserved = false;
    }

    public String getIsbn() {
        return isbn;
    }

    public String getTitle() {
        return title;
    }

    public String getAuthor() {
        return author;
    }

    public int getPublicationYear() {
        return publicationYear;
    }

    public boolean isBorrowed() {
        return isBorrowed;
    }

    public boolean isReserved() {
        return isReserved;
    }

    public void borrow() {
        if (isBorrowed) {
            throw new IllegalStateException("Le livre \"" + title + "\" est déjà emprunté.");
        }
        if (isReserved) {
            throw new IllegalStateException("Le livre \"" + title + "\" est réservé.");
        }
        isBorrowed = true;
    }

    public void reserve() {
        if (isReserved) {
            throw new IllegalStateException("Le livre \"" + title + "\" est déjà réservé.");
        }
        isReserved = true;
    }

    public void cancelReservation() {
        if (!isReserved) {
            throw new IllegalStateException("Le livre \"" + title + "\" n'est pas réservé.");
        }
        isReserved = false;
    }

    public void returnBook() {
        if (!isBorrowed) {
            throw new IllegalStateException("Le livre \"" + title + "\" n'est pas emprunté.");
        }
        isBorrowed = false;
    }

    @Override
    public String toString() {
        return "Book{"
                + "isbn='" + isbn + '\''
                + ", title='" + title + '\''
                + ", author='" + author + '\''
                + ", publicationYear=" + publicationYear
                + ", isBorrowed=" + isBorrowed
                + ", isReserved=" + isReserved
                + '}';
    }
}
