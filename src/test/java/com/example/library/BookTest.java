package com.example.library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BookTest {

    private Book book;

    @BeforeEach
    void setUp() {
        book = new Book("978-2070612758", "Le Petit Prince", "Antoine de Saint-Exupéry", 1943);
    }

    @Test
    void constructorSetsAllFields() {
        assertEquals("978-2070612758", book.getIsbn());
        assertEquals("Le Petit Prince", book.getTitle());
        assertEquals("Antoine de Saint-Exupéry", book.getAuthor());
        assertEquals(1943, book.getPublicationYear());
    }

    @Test
    void newBookIsNotBorrowed() {
        assertFalse(book.isBorrowed());
    }

    @Test
    void borrowMarksBookAsBorrowed() {
        book.borrow();

        assertTrue(book.isBorrowed());
    }

    @Test
    void borrowTwiceThrowsIllegalStateException() {
        book.borrow();

        assertThrows(IllegalStateException.class, book::borrow);
    }

    @Test
    void returnBookMarksBookAsAvailable() {
        book.borrow();

        book.returnBook();

        assertFalse(book.isBorrowed());
    }

    @Test
    void returnBookNotBorrowedThrowsIllegalStateException() {
        assertThrows(IllegalStateException.class, book::returnBook);
    }

    @Test
    void bookCanBeBorrowedAgainAfterReturn() {
        book.borrow();
        book.returnBook();

        book.borrow();

        assertTrue(book.isBorrowed());
    }

    @Test
    void newBookIsNotReserved() {
        assertFalse(book.isReserved());
    }

    @Test
    void reserveMarksBookAsReserved() {
        book.reserve();

        assertTrue(book.isReserved());
    }

    @Test
    void reserveTwiceThrowsIllegalStateException() {
        book.reserve();

        assertThrows(IllegalStateException.class, book::reserve);
    }

    @Test
    void borrowedBookCanBeReserved() {
        book.borrow();

        book.reserve();

        assertTrue(book.isBorrowed());
        assertTrue(book.isReserved());
    }

    @Test
    void borrowReservedBookThrowsIllegalStateException() {
        book.reserve();

        assertThrows(IllegalStateException.class, book::borrow);
        assertFalse(book.isBorrowed());
    }

    @Test
    void cancelReservationMarksBookAsNotReserved() {
        book.reserve();

        book.cancelReservation();

        assertFalse(book.isReserved());
    }

    @Test
    void cancelReservationNotReservedThrowsIllegalStateException() {
        assertThrows(IllegalStateException.class, book::cancelReservation);
    }

    @Test
    void toStringContainsAllFields() {
        String text = book.toString();

        assertTrue(text.contains("978-2070612758"));
        assertTrue(text.contains("Le Petit Prince"));
        assertTrue(text.contains("Antoine de Saint-Exupéry"));
        assertTrue(text.contains("1943"));
        assertTrue(text.contains("isBorrowed=false"));
        assertTrue(text.contains("isReserved=false"));
    }
}
