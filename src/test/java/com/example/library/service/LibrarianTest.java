package com.example.library.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.library.model.Author;
import com.example.library.model.Book;
import com.example.library.model.BookCopy;
import com.example.library.model.Category;
import com.example.library.model.CopyStatus;
import com.example.library.model.Fine;
import com.example.library.model.Loan;
import com.example.library.model.RegularMember;
import com.example.library.policy.LoanPolicy;
import com.example.library.policy.StandardFineCalculator;
import com.example.library.support.MutableClock;
import com.example.library.support.RecordingNotifier;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class LibrarianTest {

    private static final Clock FIXED = Clock.fixed(Instant.parse("2026-01-05T10:00:00Z"), ZoneOffset.UTC);

    private MutableClock clock;
    private Library library;
    private Librarian librarian;
    private Book book;

    private Library newLibrary(Clock withClock) {
        return new Library(new LoanPolicy(), new StandardFineCalculator(), new RecordingNotifier(), withClock);
    }

    @BeforeEach
    void setUp() {
        clock = new MutableClock(FIXED);
        library = newLibrary(clock);
        librarian = new Librarian("B1", "Claire", library);
        book = new Book("111", "Le Petit Prince", 1943,
                new Category("ROM", "Roman"), new Author("A1", "Antoine de Saint-Exupéry", 1900));
        library.addBook(book);
        library.registerMember(new RegularMember("M1", "Alice", "alice@example.com"));
    }

    /** Alice emprunte un exemplaire et le rend avec 6 jours de retard : amende de 1,20. */
    private Fine lateFine(Library in, MutableClock inClock, Librarian by) {
        by.addCopy(in.findByIsbn("111"));
        Loan loan = in.borrow("111", "M1");
        inClock.advanceDays(20);
        return in.giveBack(loan.getCopy().getCopyId()).orElseThrow();
    }

    // --- Création ---

    @Test
    void librarianWorksInLibrary() {
        assertEquals("B1", librarian.getId());
        assertEquals("Claire", librarian.getName());
        assertSame(library, librarian.getLibrary());
        assertEquals(List.of(librarian), library.getLibrarians());
    }

    @ParameterizedTest(name = "id [{0}], nom [{1}] refusés")
    @CsvSource(value = {
        "NULL, Claire",
        "'',   Claire",
        "B2,   NULL",
        "B2,   '  '",
    }, nullValues = "NULL")
    void invalidIdOrNameThrowsIllegalArgumentException(String id, String name) {
        assertThrows(IllegalArgumentException.class, () -> new Librarian(id, name, library));
        assertEquals(1, library.getLibrarians().size());
    }

    @Test
    void missingLibraryThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> new Librarian("B2", "Paul", null));
    }

    // --- Exemplaires ---

    @Test
    void addCopyCreatesAvailableCopiesWithUniqueIds() {
        BookCopy first = librarian.addCopy(book);
        BookCopy second = librarian.addCopy(book);

        assertEquals("C1", first.getCopyId());
        assertEquals("C2", second.getCopyId());
        assertEquals(2, book.availableCopies());
        assertSame(first, library.findCopy("C1"));
    }

    @Test
    void addCopySkipsIdsAlreadyUsedInCatalog() {
        Book other = new Book("222", "Vol de nuit", 1931, book.getCategory(), book.getAuthors().getFirst());
        other.addCopy("C1");
        library.addBook(other);

        assertEquals("C2", librarian.addCopy(book).getCopyId());
    }

    @Test
    void addCopyOfBookOutsideCatalogThrowsIllegalArgumentException() {
        Book outside = new Book("999", "Hors catalogue", 2000, book.getCategory(), book.getAuthors().getFirst());

        assertThrows(IllegalArgumentException.class, () -> librarian.addCopy(outside));
        assertThrows(IllegalArgumentException.class, () -> librarian.addCopy(null));
        assertTrue(outside.getCopies().isEmpty());
    }

    @Test
    void removeAvailableCopy() {
        BookCopy copy = librarian.addCopy(book);

        assertSame(copy, librarian.removeCopy(copy.getCopyId()));

        assertTrue(book.getCopies().isEmpty());
        assertThrows(IllegalArgumentException.class, () -> library.findCopy(copy.getCopyId()));
    }

    @Test
    void removeBorrowedCopyThrowsIllegalStateException() {
        BookCopy copy = librarian.addCopy(book);
        library.borrow("111", "M1");

        assertThrows(IllegalStateException.class, () -> librarian.removeCopy(copy.getCopyId()));
        assertEquals(1, book.getCopies().size());
    }

    @Test
    void removeCopySetAsideForReservationThrowsIllegalStateException() {
        BookCopy copy = librarian.addCopy(book);
        library.registerMember(new RegularMember("M2", "Bob", "bob@example.com"));
        library.borrow("111", "M1");
        library.reserve("111", "M2");
        library.giveBack(copy.getCopyId());
        assertEquals(CopyStatus.RESERVED, copy.getStatus());

        assertThrows(IllegalStateException.class, () -> librarian.removeCopy(copy.getCopyId()));
    }

    @Test
    void removeUnknownCopyThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> librarian.removeCopy("C99"));
    }

    // --- Amendes ---

    @Test
    void collectFineMarksItPaidAndReturnsAmount() {
        Fine fine = lateFine(library, clock, librarian);

        BigDecimal collected = librarian.collectFine(fine);

        assertEquals(new BigDecimal("1.20"), collected);
        assertTrue(fine.isPaid());
        assertEquals(new BigDecimal("0.00"), library.findMember("M1").unpaidFines());
    }

    @Test
    void collectFineTwiceThrowsIllegalStateException() {
        Fine fine = lateFine(library, clock, librarian);
        librarian.collectFine(fine);

        assertThrows(IllegalStateException.class, () -> librarian.collectFine(fine));
    }

    /** Amende de 1,20 générée dans une autre bibliothèque, avec son propre catalogue et ses membres. */
    private Fine foreignFine() {
        MutableClock otherClock = new MutableClock(FIXED);
        Library other = newLibrary(otherClock);
        Librarian otherLibrarian = new Librarian("B9", "Paul", other);
        other.addBook(new Book("111", "Le Petit Prince", 1943, book.getCategory(), book.getAuthors().getFirst()));
        other.registerMember(new RegularMember("M1", "Alice", "alice@example.com"));
        return lateFine(other, otherClock, otherLibrarian);
    }

    @Test
    void collectFineOfAnotherLibraryThrowsIllegalArgumentException() {
        Fine foreign = foreignFine();

        assertThrows(IllegalArgumentException.class, () -> librarian.collectFine(foreign));
        assertFalse(foreign.isPaid());
    }

    @Test
    void collectFineRefusedForForeignFineEvenWhenLibraryHasOwnFines() {
        Fine own = lateFine(library, clock, librarian);
        Fine foreign = foreignFine();

        assertThrows(IllegalArgumentException.class, () -> librarian.collectFine(foreign));

        assertFalse(foreign.isPaid());
        assertFalse(own.isPaid());
    }

    @Test
    void collectFineFindsTheRightFineAmongSeveral() {
        library.registerMember(new RegularMember("M2", "Bob", "bob@example.com"));
        librarian.addCopy(book);
        librarian.addCopy(book);
        Loan aliceLoan = library.borrow("111", "M1");
        Loan bobLoan = library.borrow("111", "M2");
        clock.advanceDays(20);
        Fine aliceFine = library.giveBack(aliceLoan.getCopy().getCopyId()).orElseThrow();   // 6 jours : 1,20
        clock.advanceDays(5);
        Fine bobFine = library.giveBack(bobLoan.getCopy().getCopyId()).orElseThrow();       // 11 jours : 2,20

        BigDecimal collected = librarian.collectFine(bobFine);

        assertEquals(new BigDecimal("2.20"), collected);
        assertTrue(bobFine.isPaid());
        assertFalse(aliceFine.isPaid());
        assertEquals(new BigDecimal("1.20"), library.findMember("M1").unpaidFines());
        assertEquals(new BigDecimal("0.00"), library.findMember("M2").unpaidFines());
    }

    @Test
    void collectNullFineThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> librarian.collectFine(null));
    }
}
