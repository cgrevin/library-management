package com.example.library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MemberTest {

    private Member member;
    private Book book1;
    private Book book2;
    private Book book3;

    @BeforeEach
    void setUp() {
        member = new Member("M001", "Alice Martin", 2);
        book1 = new Book("978-2070612758", "Le Petit Prince", "Antoine de Saint-Exupéry", 1943);
        book2 = new Book("978-2070360024", "La Peste", "Albert Camus", 1947);
        book3 = new Book("978-2070368228", "L'Étranger", "Albert Camus", 1942);
    }

    @Test
    void constructorSetsAllFields() {
        assertEquals("M001", member.getId());
        assertEquals("Alice Martin", member.getName());
        assertEquals(2, member.getMaxLoans());
        assertTrue(member.getBorrowedBooks().isEmpty());
    }

    @Test
    void constructorWithZeroLimitThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> new Member("M002", "Bob", 0));
    }

    @Test
    void constructorWithNegativeLimitThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> new Member("M002", "Bob", -1));
    }

    @Test
    void borrowAddsBookAndMarksItBorrowed() {
        member.borrow(book1);

        assertEquals(1, member.getBorrowedBooks().size());
        assertTrue(member.getBorrowedBooks().contains(book1));
        assertTrue(book1.isBorrowed());
    }

    @Test
    void borrowUpToLimitIsAllowed() {
        member.borrow(book1);
        member.borrow(book2);

        assertEquals(2, member.getBorrowedBooks().size());
        assertFalse(member.canBorrow());
    }

    @Test
    void borrowBeyondLimitThrowsIllegalStateException() {
        member.borrow(book1);
        member.borrow(book2);

        assertThrows(IllegalStateException.class, () -> member.borrow(book3));
        assertFalse(book3.isBorrowed());
        assertEquals(2, member.getBorrowedBooks().size());
    }

    @Test
    void borrowAlreadyBorrowedBookThrowsAndDoesNotCountAsLoan() {
        book1.borrow();

        assertThrows(IllegalStateException.class, () -> member.borrow(book1));
        assertTrue(member.getBorrowedBooks().isEmpty());
    }

    @Test
    void borrowNullThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> member.borrow(null));
    }

    @Test
    void returnBookRemovesItAndMarksItAvailable() {
        member.borrow(book1);

        member.returnBook(book1);

        assertTrue(member.getBorrowedBooks().isEmpty());
        assertFalse(book1.isBorrowed());
    }

    @Test
    void returnFreesASlotForANewLoan() {
        member.borrow(book1);
        member.borrow(book2);
        member.returnBook(book1);

        member.borrow(book3);

        assertTrue(member.getBorrowedBooks().contains(book3));
    }

    @Test
    void returnBookNotBorrowedByMemberThrowsIllegalStateException() {
        book1.borrow();

        assertThrows(IllegalStateException.class, () -> member.returnBook(book1));
        assertTrue(book1.isBorrowed());
    }

    @Test
    void borrowedBooksListCannotBeModifiedFromOutside() {
        member.borrow(book1);

        assertThrows(UnsupportedOperationException.class, () -> member.getBorrowedBooks().clear());
    }

    // --- Réservations ---

    @Test
    void reserveOneBookMarksItReserved() {
        member.reserve(book1);

        assertEquals(List.of(book1), member.getReservedBooks());
        assertTrue(book1.isReserved());
        assertEquals(1, member.getRemainingCapacity());
    }

    @Test
    void reserveSeveralBooksAtOnce() {
        member.reserve(book1, book2);

        assertEquals(List.of(book1, book2), member.getReservedBooks());
        assertEquals(0, member.getRemainingCapacity());
    }

    @Test
    void reserveCapacityDependsOnCurrentLoans() {
        member.borrow(book1);

        assertThrows(IllegalStateException.class, () -> member.reserve(book2, book3));
        member.reserve(book2);

        assertEquals(0, member.getRemainingCapacity());
    }

    @Test
    void reserveWhenAllSlotsBorrowedThrowsIllegalStateException() {
        member.borrow(book1);
        member.borrow(book2);

        assertThrows(IllegalStateException.class, () -> member.reserve(book3));
        assertFalse(book3.isReserved());
    }

    @Test
    void reserveBeyondCapacityReservesNothing() {
        assertThrows(IllegalStateException.class, () -> member.reserve(book1, book2, book3));

        assertTrue(member.getReservedBooks().isEmpty());
        assertFalse(book1.isReserved());
        assertFalse(book2.isReserved());
        assertFalse(book3.isReserved());
    }

    @Test
    void reserveWithOneInvalidBookReservesNothing() {
        book2.reserve();

        assertThrows(IllegalStateException.class, () -> member.reserve(book1, book2));
        assertTrue(member.getReservedBooks().isEmpty());
        assertFalse(book1.isReserved());
    }

    @Test
    void reserveBookBorrowedBySomeoneElseIsAllowed() {
        Member other = new Member("M002", "Bob", 1);
        other.borrow(book1);

        member.reserve(book1);

        assertTrue(book1.isReserved());
    }

    @Test
    void reserveBookAlreadyBorrowedByMemberThrowsIllegalStateException() {
        member.borrow(book1);

        assertThrows(IllegalStateException.class, () -> member.reserve(book1));
    }

    @Test
    void reserveSameBookTwiceInOneRequestThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> member.reserve(book1, book1));
        assertFalse(book1.isReserved());
    }

    @Test
    void reserveWithNoBookThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> member.reserve());
    }

    @Test
    void reserveNullThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> member.reserve(book1, null));
        assertFalse(book1.isReserved());
    }

    @Test
    void reservationsCountAgainstBorrowLimit() {
        member.reserve(book1, book2);

        assertFalse(member.canBorrow());
        assertThrows(IllegalStateException.class, () -> member.borrow(book3));
    }

    @Test
    void borrowReservedBookTurnsReservationIntoLoan() {
        member.reserve(book1);

        member.borrow(book1);

        assertTrue(member.getReservedBooks().isEmpty());
        assertEquals(List.of(book1), member.getBorrowedBooks());
        assertTrue(book1.isBorrowed());
        assertFalse(book1.isReserved());
        assertEquals(1, member.getRemainingCapacity());
    }

    @Test
    void borrowReservedBookAtFullCapacityIsAllowed() {
        member.reserve(book1, book2);

        member.borrow(book1);

        assertTrue(book1.isBorrowed());
    }

    @Test
    void borrowReservedBookNotYetReturnedKeepsReservation() {
        Member other = new Member("M002", "Bob", 1);
        other.borrow(book1);
        member.reserve(book1);

        assertThrows(IllegalStateException.class, () -> member.borrow(book1));
        assertTrue(book1.isReserved());
        assertEquals(List.of(book1), member.getReservedBooks());

        other.returnBook(book1);
        member.borrow(book1);

        assertEquals(List.of(book1), member.getBorrowedBooks());
    }

    @Test
    void borrowBookReservedBySomeoneElseThrowsIllegalStateException() {
        Member other = new Member("M002", "Bob", 1);
        other.reserve(book1);

        assertThrows(IllegalStateException.class, () -> member.borrow(book1));
        assertTrue(member.getBorrowedBooks().isEmpty());
    }

    @Test
    void cancelReservationFreesASlot() {
        member.reserve(book1, book2);

        member.cancelReservation(book1);

        assertEquals(List.of(book2), member.getReservedBooks());
        assertFalse(book1.isReserved());
        assertTrue(member.canBorrow());
    }

    @Test
    void cancelReservationNotMadeByMemberThrowsIllegalStateException() {
        book1.reserve();

        assertThrows(IllegalStateException.class, () -> member.cancelReservation(book1));
        assertTrue(book1.isReserved());
    }

    @Test
    void reservedBooksListCannotBeModifiedFromOutside() {
        member.reserve(book1);

        assertThrows(UnsupportedOperationException.class, () -> member.getReservedBooks().clear());
    }

    @Test
    void toStringContainsMainFields() {
        String text = member.toString();

        assertTrue(text.contains("M001"));
        assertTrue(text.contains("Alice Martin"));
        assertTrue(text.contains("maxLoans=2"));
    }
}
