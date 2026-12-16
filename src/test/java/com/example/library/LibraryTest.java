package com.example.library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class LibraryTest {

    private Library library;
    private Book petitPrince;
    private Book volDeNuit;
    private Book etranger;

    @BeforeEach
    void setUp() {
        library = new Library();
        petitPrince = new Book("111", "Le Petit Prince", "Antoine de Saint-Exupéry", 1943);
        volDeNuit = new Book("222", "Vol de nuit", "Antoine de Saint-Exupéry", 1931);
        etranger = new Book("333", "L'Étranger", "Albert Camus", 1942);
        library.addBook(petitPrince);
        library.addBook(volDeNuit);
        library.addBook(etranger);
    }

    @Test
    void newLibraryIsEmpty() {
        Library empty = new Library();

        assertEquals(0, empty.getTotalBooks());
        assertTrue(empty.getAvailableBooks().isEmpty());
    }

    @Test
    void addBookIncreasesTotal() {
        library.addBook(new Book("444", "La Peste", "Albert Camus", 1947));

        assertEquals(4, library.getTotalBooks());
    }

    @Test
    void addNullBookThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> library.addBook(null));
        assertEquals(3, library.getTotalBooks());
    }

    @Test
    void findByIsbnReturnsMatchingBook() {
        assertSame(volDeNuit, library.findByIsbn("222"));
    }

    @Test
    void findByIsbnUnknownThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> library.findByIsbn("999"));
    }

    @Test
    void findByAuthorReturnsAllBooksOfAuthor() {
        List<Book> result = library.findByAuthor("Antoine de Saint-Exupéry");

        assertEquals(List.of(petitPrince, volDeNuit), result);
    }

    @Test
    void findByAuthorUnknownReturnsEmptyList() {
        assertTrue(library.findByAuthor("Victor Hugo").isEmpty());
    }

    @Test
    void borrowBookMarksBookAsBorrowed() {
        library.borrowBook("111");

        assertTrue(petitPrince.isBorrowed());
    }

    @Test
    void borrowBookUnknownThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> library.borrowBook("999"));
    }

    @Test
    void borrowBookAlreadyBorrowedThrowsIllegalStateException() {
        library.borrowBook("111");

        assertThrows(IllegalStateException.class, () -> library.borrowBook("111"));
    }

    @Test
    void returnBookMarksBookAsAvailable() {
        library.borrowBook("111");

        library.returnBook("111");

        assertFalse(petitPrince.isBorrowed());
    }

    @Test
    void returnBookUnknownThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> library.returnBook("999"));
    }

    @Test
    void returnBookNotBorrowedThrowsIllegalStateException() {
        assertThrows(IllegalStateException.class, () -> library.returnBook("111"));
    }

    @Test
    void allBooksAvailableInitially() {
        assertEquals(3, library.getAvailableBooks().size());
    }

    @Test
    void availableBooksExcludeBorrowedOnes() {
        library.borrowBook("111");
        library.borrowBook("333");

        assertEquals(List.of(volDeNuit), library.getAvailableBooks());
        assertEquals(3, library.getTotalBooks());
    }

    @Test
    void availableBooksExcludeReservedOnes() {
        etranger.reserve();

        assertEquals(List.of(petitPrince, volDeNuit), library.getAvailableBooks());
    }

    @Test
    void borrowBookReservedThrowsIllegalStateException() {
        etranger.reserve();

        assertThrows(IllegalStateException.class, () -> library.borrowBook("333"));
        assertFalse(etranger.isBorrowed());
    }

    @Test
    void returnedBookIsAvailableAgain() {
        library.borrowBook("111");
        library.returnBook("111");

        assertEquals(3, library.getAvailableBooks().size());
    }

    @Test
    void returnedListsCannotBeModified() {
        assertThrows(UnsupportedOperationException.class,
                () -> library.getAvailableBooks().clear());
        assertThrows(UnsupportedOperationException.class,
                () -> library.findByAuthor("Albert Camus").clear());
    }
}
