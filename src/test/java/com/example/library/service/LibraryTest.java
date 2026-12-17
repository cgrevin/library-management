package com.example.library.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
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
import com.example.library.model.MembershipType;
import com.example.library.model.PremiumMember;
import com.example.library.model.RegularMember;
import com.example.library.model.Reservation;
import com.example.library.model.StudentMember;
import com.example.library.notification.Notifier;
import com.example.library.policy.FineCalculator;
import com.example.library.policy.LoanPolicy;
import com.example.library.policy.StandardFineCalculator;
import com.example.library.support.Fixtures;
import com.example.library.support.MutableClock;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Tests de {@link Library}. Le {@link Notifier} est un mock Mockito ; la date du jour vient d'un
 * {@link MutableClock} parti d'un {@link Clock#fixed}, que l'on avance pour simuler le temps qui passe.
 */
@ExtendWith(MockitoExtension.class)
class LibraryTest {

    private static final Clock FIXED = Clock.fixed(Instant.parse("2026-01-05T10:00:00Z"), ZoneOffset.UTC);
    private static final LocalDate TODAY = LocalDate.of(2026, 1, 5);

    @Mock
    private Notifier notifier;

    private MutableClock clock;
    private Library library;
    private Librarian librarian;
    private Category roman;
    private Author camus;
    private Book petitPrince;   // 2 exemplaires
    private Book volDeNuit;     // 1 exemplaire
    private Book etranger;      // 1 exemplaire
    private Book sisyphe;       // aucun exemplaire
    private Member alice;       // Regular, limite 3
    private Member bob;         // Student, limite 5
    private Member chloe;       // Premium, limite 10

    @BeforeEach
    void setUp() {
        clock = new MutableClock(FIXED);
        library = new Library(new LoanPolicy(), new StandardFineCalculator(), notifier, clock);
        librarian = new Librarian("B1", "Claire", library);

        roman = new Category("ROM", "Roman");
        Category essai = new Category("ESS", "Essai");
        camus = new Author("A1", "Albert Camus", 1913);
        Author saintExupery = new Author("A2", "Antoine de Saint-Exupéry", 1900);
        petitPrince = new Book("111", "Le Petit Prince", 1943, roman, saintExupery);
        volDeNuit = new Book("222", "Vol de nuit", 1931, roman, saintExupery);
        etranger = new Book("333", "L'Étranger", 1942, roman, camus);
        sisyphe = new Book("444", "Le Mythe de Sisyphe", 1942, essai, camus);
        for (Book book : List.of(petitPrince, volDeNuit, etranger, sisyphe)) {
            library.addBook(book);
        }
        librarian.addCopy(petitPrince);
        librarian.addCopy(petitPrince);
        librarian.addCopy(volDeNuit);
        librarian.addCopy(etranger);

        alice = new RegularMember("M1", "Alice", "alice@example.com");
        bob = new StudentMember("M2", "Bob", "bob@example.com", "INSA");
        chloe = new PremiumMember("M3", "Chloé", "chloe@example.com", LocalDate.of(2027, 1, 1));
        library.registerMember(alice);
        library.registerMember(bob);
        library.registerMember(chloe);
    }

    /** Ajoute {@code count} livres ayant chacun {@code copies} exemplaire(s) ; renvoie leurs ISBN. */
    private List<String> addBooks(int count, int copies) {
        return IntStream.range(0, count).mapToObj(i -> {
            Book book = new Book("X-" + copies + "-" + i, "Livre " + i, 2000, roman, camus);
            library.addBook(book);
            IntStream.range(0, copies).forEach(c -> librarian.addCopy(book));
            return book.getIsbn();
        }).toList();
    }

    /** Alice emprunte L'Étranger et le rend avec {@code daysLate} jours de retard : renvoie l'amende. */
    private Fine lateReturnByAlice(long daysLate) {
        Loan loan = library.borrow("333", "M1");
        clock.advanceDays(14 + daysLate);
        return library.giveBack(loan.getCopy().getCopyId()).orElseThrow();
    }

    private String copyIdOf(Book book) {
        return book.getCopies().getFirst().getCopyId();
    }

    // =====================================================================
    // Emprunt
    // =====================================================================

    @Test
    void validBorrowLendsAvailableCopyForFourteenDays() {
        Loan loan = library.borrow("111", "M1");

        assertSame(alice, loan.getMember());
        assertSame(petitPrince, loan.getCopy().getBook());
        assertEquals(CopyStatus.BORROWED, loan.getCopy().getStatus());
        assertEquals(TODAY, loan.getBorrowedAt());
        assertEquals(TODAY.plusDays(14), loan.getDueDate());
        assertEquals(LoanStatus.ACTIVE, loan.getStatus());
        assertEquals(List.of(loan), alice.getActiveLoans());
        assertEquals(List.of(loan), library.getActiveLoans());
        assertEquals(1, petitPrince.availableCopies());
        verifyNoInteractions(notifier);
    }

    @Test
    void borrowDateFollowsClock() {
        clock.advanceDays(10);

        Loan loan = library.borrow("111", "M1");

        assertEquals(TODAY.plusDays(10), loan.getBorrowedAt());
        assertEquals(TODAY.plusDays(24), loan.getDueDate());
    }

    @ParameterizedTest(name = "ISBN [{0}] inconnu")
    @CsvSource({"999", "''", "111-X"})
    void borrowUnknownBookThrowsIllegalArgumentException(String isbn) {
        assertThrows(IllegalArgumentException.class, () -> library.borrow(isbn, "M1"));

        assertTrue(library.getLoans().isEmpty());
        assertTrue(alice.getLoans().isEmpty());
    }

    @Test
    void borrowByUnknownMemberThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> library.borrow("111", "M9"));

        assertEquals(2, petitPrince.availableCopies());
    }

    @Test
    void borrowWhenAllCopiesAreBorrowedThrowsIllegalStateException() {
        library.borrow("333", "M2");

        IllegalStateException refused = assertThrows(IllegalStateException.class,
                () -> library.borrow("333", "M1"));

        assertTrue(refused.getMessage().contains("réservé"));
        assertTrue(alice.getLoans().isEmpty());
    }

    @Test
    void borrowBookWithoutAnyCopyThrowsIllegalStateException() {
        assertThrows(IllegalStateException.class, () -> library.borrow("444", "M1"));
    }

    @Test
    void borrowWhenLastCopyIsSetAsideForSomeoneElseThrowsIllegalStateException() {
        Loan bobLoan = library.borrow("333", "M2");
        library.reserve("333", "M1");
        library.giveBack(bobLoan.getCopy().getCopyId());

        assertThrows(IllegalStateException.class, () -> library.borrow("333", "M3"));
        assertEquals(CopyStatus.RESERVED, bobLoan.getCopy().getStatus());
    }

    @Test
    void borrowWhileOwnReservationStillWaitingThrowsIllegalStateException() {
        Reservation reservation = library.reserve("444", "M1");
        // Exemplaire créé directement sur le livre : la bibliothèque ne l'a pas proposé à la réservation.
        BookCopy copy = sisyphe.addCopy("X1");

        IllegalStateException refused = assertThrows(IllegalStateException.class,
                () -> library.borrow("444", "M1"));

        assertTrue(refused.getMessage().contains("attend encore"));
        assertTrue(reservation.isActive());
        assertFalse(reservation.isFulfilled());
        assertEquals(CopyStatus.AVAILABLE, copy.getStatus());
        assertTrue(alice.getLoans().isEmpty());
        verifyNoInteractions(notifier);
    }

    @ParameterizedTest(name = "{0} : {1} emprunts puis refus")
    @CsvSource({
        "REGULAR, 3",
        "STUDENT, 5",
        "PREMIUM, 10",
    })
    void borrowBeyondLimitThrowsIllegalStateException(MembershipType type, int limit) {
        Member member = Fixtures.memberOfType(type, "Zoé", "zoe@example.com");
        library.registerMember(member);
        List<String> isbns = addBooks(limit + 1, 1);

        for (int i = 0; i < limit; i++) {
            library.borrow(isbns.get(i), member.getId());
        }

        assertThrows(IllegalStateException.class, () -> library.borrow(isbns.get(limit), member.getId()));
        assertEquals(limit, member.getActiveLoans().size());
        assertEquals(1, library.findByIsbn(isbns.get(limit)).availableCopies());
    }

    @ParameterizedTest(name = "{0} : réservations et emprunts partagent la limite")
    @EnumSource(MembershipType.class)
    void reservationsCountAgainstBorrowLimit(MembershipType type) {
        Member member = Fixtures.memberOfType(type, "Zoé", "zoe@example.com");
        library.registerMember(member);
        int limit = member.maxLoans();
        int reserved = limit / 2;
        List<String> withoutCopy = addBooks(reserved, 0);
        List<String> withCopy = addBooks(limit - reserved + 1, 1);

        withoutCopy.forEach(isbn -> library.reserve(isbn, member.getId()));
        withCopy.subList(0, limit - reserved).forEach(isbn -> library.borrow(isbn, member.getId()));

        assertEquals(0, member.getRemainingCapacity());
        assertThrows(IllegalStateException.class, () -> library.borrow(withCopy.getLast(), member.getId()));
    }

    @Test
    void memberCanBorrowSeveralCopiesOfSameBookEachCountingAgainstLimit() {
        Loan first = library.borrow("111", "M1");

        Loan second = library.borrow("111", "M1");

        assertTrue(first.getCopy() != second.getCopy());
        assertEquals(0, petitPrince.availableCopies());
        assertEquals(2, alice.getActiveLoans().size());
        assertEquals(1, alice.getRemainingCapacity());
        assertThrows(IllegalStateException.class, () -> library.borrow("111", "M1"));
    }

    @Test
    void unpaidFineBlocksBorrowingUntilPaid() {
        Fine fine = lateReturnByAlice(6);

        IllegalStateException refused = assertThrows(IllegalStateException.class,
                () -> library.borrow("111", "M1"));
        assertTrue(refused.getMessage().contains("1.20"));
        assertEquals(2, petitPrince.availableCopies());

        librarian.collectFine(fine);
        Loan loan = library.borrow("111", "M1");

        assertSame(alice, loan.getMember());
    }

    @Test
    void unpaidFineOfOneMemberDoesNotBlockOthers() {
        lateReturnByAlice(3);

        Loan loan = library.borrow("111", "M2");

        assertSame(bob, loan.getMember());
    }

    // =====================================================================
    // Retour
    // =====================================================================

    @ParameterizedTest(name = "retour {0} jour(s) après l'emprunt : pas d'amende")
    @CsvSource({"0", "1", "13", "14"})
    void giveBackOnTimeClosesLoanWithoutFine(long days) {
        Loan loan = library.borrow("111", "M1");
        clock.advanceDays(days);

        Optional<Fine> fine = library.giveBack(loan.getCopy().getCopyId());

        assertEquals(Optional.empty(), fine);
        assertEquals(LoanStatus.RETURNED, loan.getStatus());
        assertEquals(Optional.of(TODAY.plusDays(days)), loan.getReturnedAt());
        assertEquals(CopyStatus.AVAILABLE, loan.getCopy().getStatus());
        assertTrue(alice.getActiveLoans().isEmpty());
        assertEquals(new BigDecimal("0.00"), alice.unpaidFines());
        verifyNoInteractions(notifier);
    }

    @ParameterizedTest(name = "retour avec {0} jour(s) de retard -> amende {1}")
    @CsvSource({
        "1,   0.20",
        "6,   1.20",
        "10,  2.00",
        "100, 10.00",
    })
    void lateGiveBackGeneratesFine(long daysLate, BigDecimal expected) {
        Fine fine = lateReturnByAlice(daysLate);

        assertEquals(expected, fine.getAmount());
        assertEquals(daysLate, fine.getDaysLate());
        assertFalse(fine.isPaid());
        assertEquals(expected, alice.unpaidFines());
        assertEquals(CopyStatus.AVAILABLE, etranger.getCopies().getFirst().getStatus());
        verifyNoInteractions(notifier);
    }

    @Test
    void giveBackWithActiveReservationSetsCopyAsideAndNotifiesReservingMember() {
        Loan bobLoan = library.borrow("333", "M2");
        Reservation reservation = library.reserve("333", "M1");
        verifyNoInteractions(notifier);

        library.giveBack(bobLoan.getCopy().getCopyId());

        String copyId = bobLoan.getCopy().getCopyId();
        verify(notifier, times(1)).send(same(alice),
                eq("\"L'Étranger\" est disponible : l'exemplaire " + copyId + " vous est réservé."));
        verify(notifier, never()).send(same(bob), anyString());
        verifyNoMoreInteractions(notifier);
        assertEquals(Optional.of(bobLoan.getCopy()), reservation.getFulfilledBy());
        assertEquals(CopyStatus.RESERVED, bobLoan.getCopy().getStatus());
    }

    @Test
    void lateGiveBackWithActiveReservationGivesBothFineAndNotification() {
        Loan bobLoan = library.borrow("333", "M2");
        library.reserve("333", "M1");
        clock.advanceDays(20);

        Fine fine = library.giveBack(bobLoan.getCopy().getCopyId()).orElseThrow();

        assertEquals(new BigDecimal("1.20"), fine.getAmount());
        assertEquals(fine.getAmount(), bob.unpaidFines());
        verify(notifier).send(same(alice), anyString());
    }

    @Test
    void returnedCopyGoesToOldestReservationOnly() {
        Loan bobLoan = library.borrow("333", "M2");
        Reservation first = library.reserve("333", "M1");
        Reservation second = library.reserve("333", "M3");

        library.giveBack(bobLoan.getCopy().getCopyId());

        assertTrue(first.isFulfilled());
        assertTrue(second.isActive());
        verify(notifier).send(same(alice), anyString());
        verify(notifier, never()).send(same(chloe), anyString());
    }

    @Test
    void reservingMemberCanThenBorrowTheCopySetAside() {
        Loan bobLoan = library.borrow("333", "M2");
        Reservation reservation = library.reserve("333", "M1");
        library.giveBack(bobLoan.getCopy().getCopyId());

        Loan aliceLoan = library.borrow("333", "M1");

        assertSame(bobLoan.getCopy(), aliceLoan.getCopy());
        assertTrue(reservation.isCollected());
        assertTrue(alice.getPendingReservations().isEmpty());
    }

    @Test
    void reservedBookCanBeBorrowedAtFullCapacity() {
        Loan bobLoan = library.borrow("333", "M2");
        library.reserve("333", "M1");
        library.borrow("111", "M1");
        library.borrow("222", "M1");
        library.giveBack(bobLoan.getCopy().getCopyId());
        assertEquals(0, alice.getRemainingCapacity());

        library.borrow("333", "M1");

        assertEquals(3, alice.getActiveLoans().size());
    }

    @Test
    void giveBackWithReservationOnAnotherBookLeavesCopyAvailable() {
        Reservation reservation = library.reserve("444", "M1");
        Loan bobLoan = library.borrow("333", "M2");

        library.giveBack(bobLoan.getCopy().getCopyId());

        assertEquals(CopyStatus.AVAILABLE, bobLoan.getCopy().getStatus());
        assertEquals(1, etranger.availableCopies());
        assertTrue(reservation.isActive());
        assertFalse(reservation.isFulfilled());
        verifyNoInteractions(notifier);
    }

    @Test
    void giveBackUnknownCopyThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> library.giveBack("C999"));
    }

    @Test
    void giveBackCopyNotBorrowedThrowsIllegalStateException() {
        assertThrows(IllegalStateException.class, () -> library.giveBack(copyIdOf(petitPrince)));
    }

    @Test
    void giveBackTwiceThrowsIllegalStateException() {
        Loan loan = library.borrow("111", "M1");
        library.giveBack(loan.getCopy().getCopyId());

        assertThrows(IllegalStateException.class, () -> library.giveBack(loan.getCopy().getCopyId()));
    }

    @Test
    void overdueLoansDependOnClock() {
        Loan loan = library.borrow("111", "M1");
        clock.advanceDays(14);
        assertTrue(library.getOverdueLoans().isEmpty());

        clock.advanceDays(1);

        assertEquals(List.of(loan), library.getOverdueLoans());
    }

    // =====================================================================
    // Renouvellement
    // =====================================================================

    @Test
    void renewWithoutReservationExtendsDueDate() {
        Loan loan = library.borrow("333", "M1");
        clock.advanceDays(10);

        assertSame(loan, library.renew(loan.getCopy().getCopyId()));

        assertEquals(TODAY.plusDays(28), loan.getDueDate());
        assertEquals(1, loan.getRenewalCount());
    }

    @Test
    void renewRefusedWhenReservationExists() {
        Loan loan = library.borrow("333", "M1");
        library.reserve("333", "M2");

        IllegalStateException refused = assertThrows(IllegalStateException.class,
                () -> library.renew(loan.getCopy().getCopyId()));

        assertTrue(refused.getMessage().contains("réservé"));
        assertEquals(TODAY.plusDays(14), loan.getDueDate());
        assertEquals(0, loan.getRenewalCount());
        verifyNoInteractions(notifier);
    }

    @Test
    void renewAllowedAgainOnceReservationIsCancelled() {
        Loan loan = library.borrow("333", "M1");
        Reservation reservation = library.reserve("333", "M2");
        reservation.cancel();

        library.renew(loan.getCopy().getCopyId());

        assertEquals(TODAY.plusDays(28), loan.getDueDate());
    }

    @Test
    void renewAllowedOnceWaitingReservationIsFulfilledByAnotherCopy() {
        Loan aliceLoan = library.borrow("111", "M1");
        Loan bobLoan = library.borrow("111", "M2");
        Reservation chloeReservation = library.reserve("111", "M3");
        assertThrows(IllegalStateException.class, () -> library.renew(aliceLoan.getCopy().getCopyId()));

        library.giveBack(bobLoan.getCopy().getCopyId());
        library.renew(aliceLoan.getCopy().getCopyId());

        assertEquals(Optional.of(bobLoan.getCopy()), chloeReservation.getFulfilledBy());
        assertTrue(chloeReservation.isPending());
        assertEquals(TODAY.plusDays(28), aliceLoan.getDueDate());
        assertEquals(1, aliceLoan.getRenewalCount());
    }

    @Test
    void reservationOnAnotherBookDoesNotBlockRenewal() {
        Loan loan = library.borrow("111", "M1");
        library.reserve("444", "M2");

        library.renew(loan.getCopy().getCopyId());

        assertEquals(1, loan.getRenewalCount());
    }

    @Test
    void renewOverdueLoanOrThirdTimeThrowsIllegalStateException() {
        Loan loan = library.borrow("111", "M1");
        library.renew(loan.getCopy().getCopyId());
        library.renew(loan.getCopy().getCopyId());

        assertThrows(IllegalStateException.class, () -> library.renew(loan.getCopy().getCopyId()));

        Loan late = library.borrow("222", "M2");
        clock.advanceDays(15);
        assertThrows(IllegalStateException.class, () -> library.renew(late.getCopy().getCopyId()));
    }

    @Test
    void renewUnknownOrNotBorrowedCopyIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> library.renew("C999"));
        assertThrows(IllegalStateException.class, () -> library.renew(copyIdOf(petitPrince)));
    }

    // =====================================================================
    // Réservation
    // =====================================================================

    @Test
    void reserveBookWithoutAvailableCopyWaitsWithoutNotification() {
        library.borrow("333", "M2");

        Reservation reservation = library.reserve("333", "M1");

        assertTrue(reservation.isActive());
        assertFalse(reservation.isFulfilled());
        assertEquals(TODAY, reservation.getCreatedAt());
        assertEquals(List.of(reservation), alice.getPendingReservations());
        assertEquals(List.of(reservation), library.getReservations());
        verifyNoInteractions(notifier);
    }

    @Test
    void reserveBookWithoutAnyCopyIsAllowed() {
        Reservation reservation = library.reserve("444", "M1");

        assertTrue(reservation.isActive());
    }

    @ParameterizedTest(name = "{0} : réservation refusée, un exemplaire est disponible")
    @CsvSource({"111", "222", "333"})
    void reserveRefusedWhenCopyIsAvailable(String isbn) {
        IllegalStateException refused = assertThrows(IllegalStateException.class,
                () -> library.reserve(isbn, "M1"));

        assertTrue(refused.getMessage().contains("disponible"));
        assertTrue(alice.getReservations().isEmpty());
        assertTrue(library.getReservations().isEmpty());
        verifyNoInteractions(notifier);
    }

    @Test
    void reserveRefusedWhileOneOfSeveralCopiesIsAvailable() {
        library.borrow("111", "M2");

        assertThrows(IllegalStateException.class, () -> library.reserve("111", "M1"));
    }

    @Test
    void reserveRefusedWhenMemberAlreadyHasActiveReservationOnBook() {
        library.borrow("333", "M2");
        library.reserve("333", "M1");

        IllegalStateException refused = assertThrows(IllegalStateException.class,
                () -> library.reserve("333", "M1"));

        assertTrue(refused.getMessage().contains("déjà réservé"));
        assertEquals(1, alice.getReservations().size());
        assertEquals(1, library.getReservations().size());
    }

    @Test
    void reserveRefusedWhenCopyIsAlreadySetAsideForMember() {
        Loan bobLoan = library.borrow("333", "M2");
        library.reserve("333", "M1");
        library.giveBack(bobLoan.getCopy().getCopyId());

        assertThrows(IllegalStateException.class, () -> library.reserve("333", "M1"));
    }

    @Test
    void reserveAgainAfterCancellingIsAllowed() {
        library.borrow("333", "M2");
        library.reserve("333", "M1").cancel();

        Reservation again = library.reserve("333", "M1");

        assertTrue(again.isActive());
    }

    @Test
    void sameBookCanBeReservedByDifferentMembers() {
        library.borrow("333", "M2");

        library.reserve("333", "M1");
        library.reserve("333", "M3");

        assertEquals(2, library.getReservations().size());
    }

    @Test
    void reserveUnknownBookOrMemberThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> library.reserve("999", "M1"));
        assertThrows(IllegalArgumentException.class, () -> library.reserve("444", "M9"));
    }

    @Test
    void reserveBookAlreadyBorrowedByMemberThrowsIllegalStateException() {
        library.borrow("333", "M1");

        assertThrows(IllegalStateException.class, () -> library.reserve("333", "M1"));
    }

    @Test
    void reserveAtFullCapacityThrowsIllegalStateException() {
        library.borrow("111", "M1");
        library.borrow("222", "M1");
        library.borrow("333", "M1");

        assertThrows(IllegalStateException.class, () -> library.reserve("444", "M1"));
    }

    @Test
    void unpaidFineBlocksReserving() {
        lateReturnByAlice(2);

        assertThrows(IllegalStateException.class, () -> library.reserve("444", "M1"));
    }

    @Test
    void addedCopyGoesToWaitingReservationAndNotifiesMember() {
        Reservation reservation = library.reserve("444", "M1");

        BookCopy copy = librarian.addCopy(sisyphe);

        assertEquals(Optional.of(copy), reservation.getFulfilledBy());
        verify(notifier, times(1)).send(same(alice), any());
    }

    // =====================================================================
    // Construction, catalogue, membres, recherche
    // =====================================================================

    @Test
    void constructorWithMissingDependencyThrowsIllegalArgumentException() {
        LoanPolicy policy = new LoanPolicy();
        FineCalculator calculator = new StandardFineCalculator();

        assertThrows(IllegalArgumentException.class, () -> new Library(null, calculator, notifier, FIXED));
        assertThrows(IllegalArgumentException.class, () -> new Library(policy, null, notifier, FIXED));
        assertThrows(IllegalArgumentException.class, () -> new Library(policy, calculator, null, FIXED));
        assertThrows(IllegalArgumentException.class, () -> new Library(policy, calculator, notifier, null));
    }

    @Test
    void generatedLoanAndReservationIdsAreSequential() {
        Loan first = library.borrow("111", "M1");
        Loan second = library.borrow("333", "M2");
        Reservation reservation = library.reserve("333", "M1");
        clock.advanceDays(15);

        Fine fine = library.giveBack(second.getCopy().getCopyId()).orElseThrow();

        assertEquals("L1", first.getId());
        assertEquals("L2", second.getId());
        assertEquals("R1", reservation.getId());
        assertEquals("L2-F", fine.getId());
    }

    @Test
    void libraryUsesInjectedLoanPolicyAndFineCalculator() {
        FineCalculator euroPerDay = days -> new BigDecimal("1.00").multiply(BigDecimal.valueOf(days));
        Library custom = new Library(new LoanPolicy(7, 0), euroPerDay, notifier, clock);
        Book chute = new Book("555", "La Chute", 1956, roman, camus);
        chute.addCopy("K1");
        custom.addBook(chute);
        custom.registerMember(new RegularMember("M1", "Alice", "alice@example.com"));

        Loan loan = custom.borrow("555", "M1");

        assertEquals(TODAY.plusDays(7), loan.getDueDate());
        assertThrows(IllegalStateException.class, () -> custom.renew("K1"));
        assertEquals(0, loan.getRenewalCount());

        clock.advanceDays(10);
        Fine fine = custom.giveBack("K1").orElseThrow();

        assertEquals(3, fine.getDaysLate());
        assertEquals(new BigDecimal("3.00"), fine.getAmount());
    }

    @Test
    void todayComesFromInjectedClock() {
        assertEquals(TODAY, new Library(new LoanPolicy(), new StandardFineCalculator(), notifier, FIXED).today());
        clock.advanceDays(3);
        assertEquals(TODAY.plusDays(3), library.today());
    }

    @Test
    void catalogContainsAddedBooks() {
        assertEquals(4, library.getTotalBooks());
        assertSame(volDeNuit, library.findByIsbn("222"));
        assertSame(etranger, library.findCopy(copyIdOf(etranger)).getBook());
        assertEquals(List.of(petitPrince, volDeNuit, etranger), library.getAvailableBooks());
    }

    @Test
    void addBookRejectsNullDuplicateIsbnAndDuplicateCopyId() {
        Book sameCopyId = new Book("555", "La Chute", 1956, roman, camus);
        sameCopyId.addCopy(copyIdOf(etranger));

        assertThrows(IllegalArgumentException.class, () -> library.addBook(null));
        assertThrows(IllegalArgumentException.class,
                () -> library.addBook(new Book("111", "Doublon", 2000, roman, camus)));
        assertThrows(IllegalArgumentException.class, () -> library.addBook(sameCopyId));
        assertEquals(4, library.getTotalBooks());
    }

    @Test
    void registerMemberRejectsNullBlankIdAndDuplicates() {
        assertThrows(IllegalArgumentException.class, () -> library.registerMember(null));
        assertThrows(IllegalArgumentException.class,
                () -> library.registerMember(new RegularMember(null, "Sans id", "x@example.com")));
        assertThrows(IllegalArgumentException.class,
                () -> library.registerMember(new RegularMember("M1", "Autre Alice", "x@example.com")));
        assertEquals(List.of(alice, bob, chloe), library.getMembers());
    }

    @ParameterizedTest(name = "titre [{0}] -> {1} résultat(s)")
    @CsvSource({
        "prince,       1",
        "LE,           2",   // Le Petit Prince, Le Mythe de Sisyphe
        "'  nuit  ',   1",
        "introuvable,  0",
        "'',           4",   // critère vide : ignoré
    })
    void searchByTitleIsPartialAndCaseInsensitive(String title, int expected) {
        assertEquals(expected, library.search(SearchCriteria.all().withTitle(title)).size());
    }

    @Test
    void searchByAuthorCategoryAndAvailabilityCombined() {
        library.borrow("333", "M1");

        assertEquals(List.of(etranger, sisyphe), library.search(SearchCriteria.all().withAuthor("CAMUS")));
        assertEquals(List.of(sisyphe), library.search(SearchCriteria.all().withCategory("ess")));
        assertEquals(List.of(petitPrince, volDeNuit), library.search(SearchCriteria.all().onlyAvailable()));
        assertEquals(List.of(volDeNuit),
                library.search(SearchCriteria.all().withAuthor("exupéry").withCategory("ROM").withTitle("vol")));
        assertThrows(IllegalArgumentException.class, () -> library.search(null));
    }
}
