package com.example.library.service;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import com.example.library.model.Author;
import com.example.library.model.Book;
import com.example.library.model.BookCopy;
import com.example.library.model.Category;
import com.example.library.model.CopyStatus;
import com.example.library.model.Fine;
import com.example.library.model.Loan;
import com.example.library.model.LoanStatus;
import com.example.library.model.Member;
import com.example.library.model.PremiumMember;
import com.example.library.model.RegularMember;
import com.example.library.model.Reservation;
import com.example.library.model.StudentMember;
import com.example.library.notification.EmailNotifier;
import com.example.library.notification.Notifier;
import com.example.library.policy.LoanPolicy;
import com.example.library.policy.StandardFineCalculator;
import com.example.library.support.MutableClock;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Scénarios de bout en bout sur plusieurs semaines : {@link Library}, {@link Librarian}, emprunts,
 * réservations, amendes et notifications ensemble. Le temps avance avec un {@link MutableClock}.
 */
@ExtendWith(MockitoExtension.class)
class LibraryScenarioTest {

    private static final Clock FIXED = Clock.fixed(Instant.parse("2026-01-05T10:00:00Z"), ZoneOffset.UTC);
    private static final LocalDate DAY_0 = LocalDate.of(2026, 1, 5);

    @Mock
    private Notifier notifier;

    private MutableClock clock;
    private Library library;
    private Librarian librarian;
    private Category roman;
    private Author camus;
    private Book etranger;
    private Member alice;
    private Member bob;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(FIXED);
        library = newLibrary(notifier);
        librarian = new Librarian("B1", "Claire", library);
        roman = new Category("ROM", "Roman");
        camus = new Author("A1", "Albert Camus", 1913);
        etranger = new Book("333", "L'Étranger", 1942, roman, camus);
        library.addBook(etranger);
        librarian.addCopy(etranger);
        alice = new RegularMember("M1", "Alice", "alice@example.com");
        bob = new StudentMember("M2", "Bob", "bob@example.com", "INSA");
        library.registerMember(alice);
        library.registerMember(bob);
    }

    private Library newLibrary(Notifier withNotifier) {
        return new Library(new LoanPolicy(), new StandardFineCalculator(), withNotifier, clock);
    }

    /**
     * 3 livres, dont un en 2 exemplaires ; un membre Student et un Premium. Le Student emprunte les
     * 2 exemplaires, le Premium réserve, le Student rend un exemplaire avec 5 jours de retard
     * (amende 1,00), le Premium est notifié puis emprunte l'exemplaire mis de côté.
     */
    @Test
    void studentBorrowsBothCopiesPremiumReservesLateReturnNotifiesPremiumWhoThenBorrows() {
        // --- Étape 0 : la bibliothèque ---
        Library lib = newLibrary(notifier);
        Librarian clerk = new Librarian("B9", "Claire", lib);
        Author saintExupery = new Author("A2", "Antoine de Saint-Exupéry", 1900);
        Book petitPrince = new Book("111", "Le Petit Prince", 1943, roman, saintExupery);
        Book volDeNuit = new Book("222", "Vol de nuit", 1931, roman, saintExupery);
        Book peste = new Book("444", "La Peste", 1947, roman, camus);
        lib.addBook(petitPrince);
        lib.addBook(volDeNuit);
        lib.addBook(peste);
        BookCopy copy1 = clerk.addCopy(petitPrince);
        BookCopy copy2 = clerk.addCopy(petitPrince);
        clerk.addCopy(volDeNuit);
        clerk.addCopy(peste);
        Member student = new StudentMember("S1", "Sam", "sam@example.com", "INSA");
        Member premium = new PremiumMember("P1", "Paula", "paula@example.com", LocalDate.of(2027, 6, 30));
        lib.registerMember(student);
        lib.registerMember(premium);

        assertAll("état initial",
                () -> assertEquals(3, lib.getTotalBooks()),
                () -> assertEquals(2, petitPrince.availableCopies()),
                () -> assertEquals(1, volDeNuit.availableCopies()),
                () -> assertEquals(1, peste.availableCopies()),
                () -> assertEquals(List.of(petitPrince, volDeNuit, peste), lib.getAvailableBooks()),
                () -> assertEquals(5, student.getRemainingCapacity()),
                () -> assertEquals(10, premium.getRemainingCapacity()));

        // --- Étape 1 : le Student emprunte les deux exemplaires (jour 0) ---
        Loan loan1 = lib.borrow("111", "S1");
        Loan loan2 = lib.borrow("111", "S1");

        assertAll("après les deux emprunts du Student",
                () -> assertSame(copy1, loan1.getCopy()),
                () -> assertSame(copy2, loan2.getCopy()),
                () -> assertEquals(LoanStatus.ACTIVE, loan1.getStatus()),
                () -> assertEquals(LoanStatus.ACTIVE, loan2.getStatus()),
                () -> assertEquals(DAY_0.plusDays(14), loan1.getDueDate()),
                () -> assertEquals(CopyStatus.BORROWED, copy1.getStatus()),
                () -> assertEquals(CopyStatus.BORROWED, copy2.getStatus()),
                () -> assertEquals(0, petitPrince.availableCopies()),
                () -> assertEquals(List.of(volDeNuit, peste), lib.getAvailableBooks()),
                () -> assertEquals(List.of(loan1, loan2), student.getActiveLoans()),
                () -> assertEquals(3, student.getRemainingCapacity()),
                () -> assertEquals(new BigDecimal("0.00"), student.unpaidFines()));

        // --- Étape 2 : le Premium ne peut pas emprunter, il réserve ---
        assertThrows(IllegalStateException.class, () -> lib.borrow("111", "P1"));
        Reservation reservation = lib.reserve("111", "P1");

        assertAll("après la réservation du Premium",
                () -> assertTrue(reservation.isActive()),
                () -> assertFalse(reservation.isFulfilled()),
                () -> assertEquals(DAY_0, reservation.getCreatedAt()),
                () -> assertEquals(List.of(reservation), premium.getPendingReservations()),
                () -> assertEquals(9, premium.getRemainingCapacity()),
                () -> assertEquals(0, petitPrince.availableCopies()),
                () -> assertTrue(premium.getActiveLoans().isEmpty()));
        verifyNoInteractions(notifier);

        // --- Étape 3 : le Student rend un exemplaire avec 5 jours de retard (jour 19) ---
        clock.advanceDays(19);
        assertEquals(List.of(loan1, loan2), lib.getOverdueLoans());

        Fine fine = lib.giveBack(copy1.getCopyId()).orElseThrow();

        assertAll("après le retour en retard",
                () -> assertEquals(5, fine.getDaysLate()),
                () -> assertEquals(new BigDecimal("1.00"), fine.getAmount()),
                () -> assertFalse(fine.isPaid()),
                () -> assertEquals(Optional.of(fine), loan1.getFine()),
                () -> assertEquals(LoanStatus.RETURNED, loan1.getStatus()),
                () -> assertEquals(Optional.of(DAY_0.plusDays(19)), loan1.getReturnedAt()),
                () -> assertEquals(LoanStatus.ACTIVE, loan2.getStatus()),
                () -> assertEquals(List.of(loan2), lib.getOverdueLoans()),
                () -> assertEquals(new BigDecimal("1.00"), student.unpaidFines()),
                () -> assertEquals(List.of(loan2), student.getActiveLoans()),
                // L'exemplaire rendu est aussitôt mis de côté pour le Premium : il n'est pas disponible.
                () -> assertEquals(CopyStatus.RESERVED, copy1.getStatus()),
                () -> assertEquals(CopyStatus.BORROWED, copy2.getStatus()),
                () -> assertEquals(0, petitPrince.availableCopies()),
                () -> assertTrue(reservation.isFulfilled()),
                () -> assertEquals(Optional.of(copy1), reservation.getFulfilledBy()),
                () -> assertEquals(9, premium.getRemainingCapacity()));

        // --- Étape 4 : le Premium est notifié, une seule fois ---
        verify(notifier, times(1)).send(same(premium),
                eq("\"Le Petit Prince\" est disponible : l'exemplaire " + copy1.getCopyId() + " vous est réservé."));
        verify(notifier, never()).send(same(student), anyString());
        verifyNoMoreInteractions(notifier);

        // Le Student, avec une amende impayée, ne peut plus emprunter.
        assertThrows(IllegalStateException.class, () -> lib.borrow("222", "S1"));

        // --- Étape 5 : le Premium emprunte l'exemplaire mis de côté (jour 19) ---
        Loan premiumLoan = lib.borrow("111", "P1");

        assertAll("après l'emprunt du Premium",
                () -> assertSame(copy1, premiumLoan.getCopy()),
                () -> assertEquals(LoanStatus.ACTIVE, premiumLoan.getStatus()),
                () -> assertEquals(DAY_0.plusDays(19), premiumLoan.getBorrowedAt()),
                () -> assertEquals(DAY_0.plusDays(33), premiumLoan.getDueDate()),
                () -> assertEquals(CopyStatus.BORROWED, copy1.getStatus()),
                () -> assertEquals(0, petitPrince.availableCopies()),
                () -> assertTrue(reservation.isCollected()),
                () -> assertFalse(reservation.isPending()),
                () -> assertTrue(premium.getPendingReservations().isEmpty()),
                () -> assertEquals(List.of(premiumLoan), premium.getActiveLoans()),
                () -> assertEquals(9, premium.getRemainingCapacity()),
                () -> assertEquals(new BigDecimal("0.00"), premium.unpaidFines()),
                () -> assertEquals(new BigDecimal("1.00"), student.unpaidFines()),
                () -> assertEquals(List.of(volDeNuit, peste), lib.getAvailableBooks()),
                () -> assertEquals(List.of(loan2, premiumLoan), lib.getActiveLoans()));
        verifyNoMoreInteractions(notifier);
    }

    @Test
    void borrowReserveRenewRefusedLateReturnFineAndPickup() {
        Loan aliceLoan = library.borrow("333", "M1");
        Reservation bobReservation = library.reserve("333", "M2");

        clock.advanceDays(10);
        assertThrows(IllegalStateException.class, () -> library.renew(aliceLoan.getCopy().getCopyId()));

        clock.advanceDays(10);
        Fine fine = library.giveBack(aliceLoan.getCopy().getCopyId()).orElseThrow();
        assertEquals(new BigDecimal("1.20"), fine.getAmount());
        assertTrue(bobReservation.isFulfilled());
        verify(notifier, times(1)).send(same(bob), anyString());

        Loan bobLoan = library.borrow("333", "M2");
        assertEquals(DAY_0.plusDays(20), bobLoan.getBorrowedAt());
        assertEquals(DAY_0.plusDays(34), bobLoan.getDueDate());

        Book peste = new Book("444", "La Peste", 1947, roman, camus);
        library.addBook(peste);
        librarian.addCopy(peste);
        assertThrows(IllegalStateException.class, () -> library.borrow("444", "M1"));

        assertEquals(new BigDecimal("1.20"), librarian.collectFine(fine));
        library.borrow("444", "M1");
        verifyNoMoreInteractions(notifier);
    }

    @Test
    void waitingListIsServedInOrderAsCopiesComeBack() {
        Member chloe = new RegularMember("M3", "Chloé", "chloe@example.com");
        library.registerMember(chloe);
        Book sisyphe = new Book("555", "Le Mythe de Sisyphe", 1942, new Category("ESS", "Essai"), camus);
        library.addBook(sisyphe);

        Reservation first = library.reserve("555", "M1");
        clock.advanceDays(1);
        Reservation second = library.reserve("555", "M3");
        verifyNoInteractions(notifier);

        BookCopy copy = librarian.addCopy(sisyphe);
        assertEquals(Optional.of(copy), first.getFulfilledBy());
        assertTrue(second.isActive());

        Loan aliceLoan = library.borrow("555", "M1");
        clock.advanceDays(7);
        library.giveBack(aliceLoan.getCopy().getCopyId());
        assertEquals(Optional.of(copy), second.getFulfilledBy());

        Loan chloeLoan = library.borrow("555", "M3");
        assertEquals(copy, chloeLoan.getCopy());

        InOrder order = inOrder(notifier);
        order.verify(notifier).send(same(alice), contains("Le Mythe de Sisyphe"));
        order.verify(notifier).send(same(chloe), contains("Le Mythe de Sisyphe"));
        verifyNoMoreInteractions(notifier);
    }

    @Test
    void twoRenewalsThenOnTimeReturnWithoutFine() {
        Loan loan = library.borrow("333", "M1");

        clock.advanceDays(10);
        library.renew(loan.getCopy().getCopyId());
        clock.advanceDays(14);
        library.renew(loan.getCopy().getCopyId());
        assertEquals(DAY_0.plusDays(42), loan.getDueDate());

        clock.advanceDays(10);
        assertThrows(IllegalStateException.class, () -> library.renew(loan.getCopy().getCopyId()));

        clock.advanceDays(8);
        assertEquals(Optional.empty(), library.giveBack(loan.getCopy().getCopyId()));
        assertEquals(new BigDecimal("0.00"), alice.unpaidFines());
        verifyNoInteractions(notifier);
    }

    @Test
    void studentAtLimitWithLateReturnMustPayBeforeBorrowingAgain() {
        List<String> isbns = List.of("A", "B", "C", "D", "E", "F").stream().map(suffix -> {
            Book book = new Book("ISBN-" + suffix, "Livre " + suffix, 2000, roman, camus);
            library.addBook(book);
            librarian.addCopy(book);
            return book.getIsbn();
        }).toList();
        List<Loan> loans = isbns.subList(0, 5).stream().map(isbn -> library.borrow(isbn, "M2")).toList();
        assertThrows(IllegalStateException.class, () -> library.borrow(isbns.get(5), "M2"));

        clock.advanceDays(30);
        Fine fine = library.giveBack(loans.getFirst().getCopy().getCopyId()).orElseThrow();
        assertEquals(new BigDecimal("3.20"), fine.getAmount());
        assertEquals(1, bob.getRemainingCapacity());
        assertThrows(IllegalStateException.class, () -> library.borrow(isbns.get(5), "M2"));

        librarian.collectFine(fine);
        library.borrow(isbns.get(5), "M2");
        assertEquals(5, bob.getActiveLoans().size());
        assertEquals(loans.subList(1, 5), library.getOverdueLoans());
    }

    /**
     * Rappels d'échéance au fil des jours : rien tant que l'échéance est à plus de 3 jours, un rappel
     * ensuite jusqu'au jour même, puis un avis de retard dont le montant est celui de l'amende du retour.
     */
    @Test
    void dueRemindersAcrossLoanLifeUntilLateReturn() {
        Loan loan = library.borrow("333", "M1");          // échéance le 2026-01-19
        String reminder = "\"L'Étranger\" est à rendre au plus tard le 2026-01-19.";

        clock.advanceDays(10);                            // échéance dans 4 jours
        assertEquals(0, library.sendDueReminders());
        verifyNoInteractions(notifier);

        clock.advanceDays(1);                             // échéance dans 3 jours
        assertEquals(1, library.sendDueReminders());
        clock.advanceDays(3);                             // échéance aujourd'hui
        assertEquals(1, library.sendDueReminders());
        verify(notifier, times(2)).send(same(alice), eq(reminder));

        clock.advanceDays(10);                            // 10 jours de retard
        assertEquals(1, library.sendDueReminders());
        verify(notifier).send(same(alice), eq("\"L'Étranger\" devait être rendu le 2026-01-19 : retard de 10 jour(s)."
                + " Amende due à ce jour : 2,00 €."));
        assertEquals(new BigDecimal("0.00"), alice.unpaidFines());

        Fine fine = library.giveBack(loan.getCopy().getCopyId()).orElseThrow();

        assertEquals(new BigDecimal("2.00"), fine.getAmount());
        assertEquals(fine.getAmount(), alice.unpaidFines());
        assertEquals(0, library.sendDueReminders());
        verifyNoMoreInteractions(notifier);
    }

    @Test
    void reservingMemberReceivesSimulatedEmail() {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        Library withEmail = newLibrary(new EmailNotifier("smtp.example.com",
                new PrintStream(output, true, StandardCharsets.UTF_8)));
        Librarian clerk = new Librarian("B2", "Paul", withEmail);
        Book book = new Book("777", "La Chute", 1956, roman, camus);
        withEmail.addBook(book);
        clerk.addCopy(book);
        withEmail.registerMember(new RegularMember("M1", "Alice", "alice@example.com"));
        withEmail.registerMember(new StudentMember("M2", "Bob", "bob@example.com", "INSA"));

        Loan loan = withEmail.borrow("777", "M1");
        withEmail.reserve("777", "M2");
        withEmail.giveBack(loan.getCopy().getCopyId());

        assertEquals("[E-mail simulé via smtp.example.com] À : M2 <b***@example.com> | \"La Chute\" est disponible : "
                + "l'exemplaire " + loan.getCopy().getCopyId() + " vous est réservé." + System.lineSeparator(),
                output.toString(StandardCharsets.UTF_8));
    }
}
