package com.example.library;

import java.util.ArrayList;
import java.util.List;

public class Library {

    private final List<Book> books = new ArrayList<>();

    public void addBook(Book book) {
        if (book == null) {
            throw new IllegalArgumentException("Le livre ne peut pas être null.");
        }
        books.add(book);
    }

    public Book findByIsbn(String isbn) {
        return books.stream()
                .filter(book -> book.getIsbn().equals(isbn))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Aucun livre avec l'ISBN " + isbn + "."));
    }

    public List<Book> findByAuthor(String author) {
        return books.stream()
                .filter(book -> book.getAuthor().equals(author))
                .toList();
    }

    public void borrowBook(String isbn) {
        findByIsbn(isbn).borrow();
    }

    public void returnBook(String isbn) {
        findByIsbn(isbn).returnBook();
    }

    public int getTotalBooks() {
        return books.size();
    }

    public List<Book> getAvailableBooks() {
        return books.stream()
                .filter(book -> !book.isBorrowed() && !book.isReserved())
                .toList();
    }
}
