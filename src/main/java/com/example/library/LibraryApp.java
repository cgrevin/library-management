package com.example.library;

import java.util.List;

public class LibraryApp {

    public static void main(String[] args) {
        Library library = new Library();

        library.addBook(new Book("978-2-07-036822-8", "L'Étranger", "Albert Camus", 1942));
        library.addBook(new Book("978-2-07-036002-4", "La Peste", "Albert Camus", 1947));
        library.addBook(new Book("978-2-07-040850-4", "Le Petit Prince", "Antoine de Saint-Exupéry", 1943));
        System.out.println("Livres ajoutés : " + library.getTotalBooks());

        String isbn = "978-2-07-036822-8";
        library.borrowBook(isbn);
        System.out.println("Emprunté : " + library.findByIsbn(isbn));
        System.out.println("Livres disponibles : " + library.getAvailableBooks().size());

        library.returnBook(isbn);
        System.out.println("Retourné : " + library.findByIsbn(isbn));
        System.out.println("Livres disponibles : " + library.getAvailableBooks().size());

        String author = "Albert Camus";
        List<Book> booksByAuthor = library.findByAuthor(author);
        System.out.println("Livres de " + author + " (" + booksByAuthor.size() + ") :");
        booksByAuthor.forEach(book -> System.out.println("  - " + book));
    }
}
