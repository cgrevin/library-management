package com.example.library.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.library.support.Fixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class BookCopyTest {

    /** Les méthodes de changement de statut de {@link BookCopy}. */
    enum Action {
        BORROW, RETURN, LOSE, RESERVE, RELEASE;

        void applyTo(BookCopy copy) {
            switch (this) {
                case BORROW -> copy.markBorrowed();
                case RETURN -> copy.markReturned();
                case LOSE -> copy.markLost();
                case RESERVE -> copy.markReserved();
                case RELEASE -> copy.releaseReservation();
            }
        }
    }

    private Book book;
    private BookCopy copy;

    @BeforeEach
    void setUp() {
        book = new Book("111", "Le Petit Prince", 1943,
                new Category("ROM", "Roman"), new Author("A001", "Antoine de Saint-Exupéry", 1900));
        copy = book.addCopy("C1");
    }

    // --- Création ---

    @Test
    void newCopyIsAvailableAndBelongsToItsBook() {
        assertEquals("C1", copy.getCopyId());
        assertEquals(CopyStatus.AVAILABLE, copy.getStatus());
        assertSame(book, copy.getBook());
    }

    @ParameterizedTest(name = "identifiant [{0}] refusé")
    @CsvSource(value = {"NULL", "''", "'   '"}, nullValues = "NULL")
    void creationWithBlankIdThrowsIllegalArgumentException(String copyId) {
        assertThrows(IllegalArgumentException.class, () -> book.addCopy(copyId));
        assertEquals(1, book.getCopies().size());
    }

    // --- Transitions autorisées ---

    @ParameterizedTest(name = "{0} --{1}--> {2}")
    @CsvSource({
        "AVAILABLE, BORROW, BORROWED",
        "BORROWED,  RETURN, AVAILABLE",
        "AVAILABLE, LOSE,   LOST",
        "BORROWED,  LOSE,   LOST",
        "AVAILABLE, RESERVE, RESERVED",
        "RESERVED,  RELEASE, AVAILABLE",
        "RESERVED,  LOSE,    LOST",
    })
    void allowedTransition(CopyStatus from, Action action, CopyStatus expected) {
        Fixtures.inStatus(copy, from);

        action.applyTo(copy);

        assertEquals(expected, copy.getStatus());
    }

    // --- Transitions interdites ---

    @ParameterizedTest(name = "{1} refusé depuis {0}")
    @CsvSource({
        "BORROWED,  BORROW",
        "LOST,      BORROW",
        "AVAILABLE, RETURN",
        "LOST,      RETURN",
        "LOST,      LOSE",
        "RESERVED,  BORROW",
        "RESERVED,  RETURN",
        "RESERVED,  RESERVE",
        "BORROWED,  RESERVE",
        "LOST,      RESERVE",
        "AVAILABLE, RELEASE",
        "BORROWED,  RELEASE",
        "LOST,      RELEASE",
    })
    void forbiddenTransitionThrowsAndKeepsStatus(CopyStatus from, Action action) {
        Fixtures.inStatus(copy, from);

        assertThrows(IllegalStateException.class, () -> action.applyTo(copy));
        assertEquals(from, copy.getStatus());
    }

    // --- Mêmes règles, statut par statut ---

    @ParameterizedTest(name = "emprunt refusé depuis {0}")
    @EnumSource(value = CopyStatus.class, mode = EnumSource.Mode.EXCLUDE, names = "AVAILABLE")
    void markBorrowedRefusedUnlessAvailable(CopyStatus status) {
        Fixtures.inStatus(copy, status);

        assertThrows(IllegalStateException.class, copy::markBorrowed);
        assertEquals(status, copy.getStatus());
    }

    @ParameterizedTest(name = "retour refusé depuis {0}")
    @EnumSource(value = CopyStatus.class, mode = EnumSource.Mode.EXCLUDE, names = "BORROWED")
    void markReturnedRefusedUnlessBorrowed(CopyStatus status) {
        Fixtures.inStatus(copy, status);

        assertThrows(IllegalStateException.class, copy::markReturned);
        assertEquals(status, copy.getStatus());
    }

    @ParameterizedTest(name = "mise de côté refusée depuis {0}")
    @EnumSource(value = CopyStatus.class, mode = EnumSource.Mode.EXCLUDE, names = "AVAILABLE")
    void markReservedRefusedUnlessAvailable(CopyStatus status) {
        Fixtures.inStatus(copy, status);

        assertThrows(IllegalStateException.class, copy::markReserved);
        assertEquals(status, copy.getStatus());
    }

    @ParameterizedTest(name = "libération refusée depuis {0}")
    @EnumSource(value = CopyStatus.class, mode = EnumSource.Mode.EXCLUDE, names = "RESERVED")
    void releaseReservationRefusedUnlessReserved(CopyStatus status) {
        Fixtures.inStatus(copy, status);

        assertThrows(IllegalStateException.class, copy::releaseReservation);
        assertEquals(status, copy.getStatus());
    }

    @ParameterizedTest(name = "perte acceptée depuis {0}")
    @EnumSource(value = CopyStatus.class, mode = EnumSource.Mode.EXCLUDE, names = "LOST")
    void markLostAllowedFromAnyStatusButLost(CopyStatus status) {
        Fixtures.inStatus(copy, status);

        copy.markLost();

        assertEquals(CopyStatus.LOST, copy.getStatus());
    }

    @Test
    void copyCanBeBorrowedAgainAfterReturn() {
        copy.markBorrowed();
        copy.markReturned();

        copy.markBorrowed();

        assertEquals(CopyStatus.BORROWED, copy.getStatus());
    }

    @ParameterizedTest(name = "toString en statut {0}")
    @EnumSource(CopyStatus.class)
    void toStringContainsIdIsbnAndStatus(CopyStatus status) {
        String text = Fixtures.inStatus(copy, status).toString();

        assertTrue(text.contains("C1"));
        assertTrue(text.contains("111"));
        assertTrue(text.contains(status.name()));
    }
}
