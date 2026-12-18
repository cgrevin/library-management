package com.example.library.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.endsWith;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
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
import com.example.library.policy.ProgressiveFineCalculator;
import com.example.library.policy.StandardFineCalculator;
import com.example.library.support.Fixtures;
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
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
    // Rappels d'échéance (sendDueReminders)
    // =====================================================================

    /** Échéance d'un emprunt fait le jour de référence (2026-01-05 + 14 jours). */
    private static final LocalDate DUE = TODAY.plusDays(14);

    private static String returnReminder(String title, LocalDate dueDate) {
        return "\"" + title + "\" est à rendre au plus tard le " + dueDate + ".";
    }

    private static String overdueNotice(String title, LocalDate dueDate, long daysLate, String amount) {
        return "\"" + title + "\" devait être rendu le " + dueDate + " : retard de " + daysLate
                + " jour(s). Amende due à ce jour : " + amount + " €.";
    }

    /** Montant de « Amende due à ce jour : 2,00 €. », virgule remplacée par un point. */
    private static BigDecimal announcedAmount(String message) {
        Matcher matcher = Pattern.compile("Amende due à ce jour : (\\d+,\\d{2}) €\\.$").matcher(message);
        assertTrue(matcher.find(), () -> "Montant absent du message : " + message);
        return new BigDecimal(matcher.group(1).replace(',', '.'));
    }

    @Test
    void reminderWindowIsThreeDays() {
        assertEquals(3, Library.REMINDER_DAYS_BEFORE_DUE);
    }

    @Test
    void sendDueRemindersWithoutLoansReturnsZeroAndSendsNothing() {
        int sent = library.sendDueReminders();

        assertEquals(0, sent);
        verifyNoInteractions(notifier);
    }

    @ParameterizedTest(name = "échéance dans {0} jour(s) : aucun message")
    @ValueSource(ints = {14, 5, 4})
    void noReminderWhenDueInFourDaysOrMore(int daysBeforeDue) {
        library.borrow("111", "M1");
        clock.advanceDays(14 - daysBeforeDue);

        int sent = library.sendDueReminders();

        assertEquals(0, sent);
        verifyNoInteractions(notifier);
    }

    @ParameterizedTest(name = "échéance dans {0} jour(s) : un rappel")
    @ValueSource(ints = {3, 2, 1, 0})
    void reminderWhenDueWithinThreeDaysOrToday(int daysBeforeDue) {
        library.borrow("111", "M1");
        clock.advanceDays(14 - daysBeforeDue);

        int sent = library.sendDueReminders();

        assertEquals(1, sent);
        verify(notifier).send(same(alice), eq(returnReminder("Le Petit Prince", DUE)));
        verifyNoMoreInteractions(notifier);
    }

    @ParameterizedTest(name = "{0} jour(s) de retard : avis de retard, {1} €")
    @CsvSource({
        "1,   '0,20'",
        "10,  '2,00'",
        "45,  '9,00'",
        "49,  '9,80'",
        "50,  '10,00'",   // plafond atteint
        "51,  '10,00'",
        "100, '10,00'",
    })
    void overdueNoticeAnnouncesFineDueToday(long daysLate, String amount) {
        library.borrow("111", "M1");
        clock.advanceDays(14 + daysLate);

        int sent = library.sendDueReminders();

        assertEquals(1, sent);
        verify(notifier).send(same(alice), eq(overdueNotice("Le Petit Prince", DUE, daysLate, amount)));
        verifyNoMoreInteractions(notifier);
    }

    @ParameterizedTest(name = "{0} jour(s) de retard : montant annoncé = amende du retour le même jour")
    @ValueSource(longs = {1, 10, 45, 49, 50, 51})
    void announcedAmountEqualsFineOfReturnOnSameDay(long daysLate) {
        Loan loan = library.borrow("111", "M1");
        clock.advanceDays(14 + daysLate);
        ArgumentCaptor<String> message = ArgumentCaptor.forClass(String.class);

        library.sendDueReminders();
        Fine fine = library.giveBack(loan.getCopy().getCopyId()).orElseThrow();

        verify(notifier).send(same(alice), message.capture());
        assertEquals(fine.getAmount(), announcedAmount(message.getValue()));
    }

    @Test
    void overdueNoticeIsSentEvenWhenFineCalculatorChargesNothing() {
        Library free = new Library(new LoanPolicy(), days -> new BigDecimal("0.00"), notifier, clock);
        Book chute = new Book("555", "La Chute", 1956, roman, camus);
        chute.addCopy("K1");
        free.addBook(chute);
        Member zoe = new RegularMember("M9", "Zoé", "zoe@example.com");
        free.registerMember(zoe);
        free.borrow("555", "M9");
        clock.advanceDays(20);

        int sent = free.sendDueReminders();

        assertEquals(1, sent);
        verify(notifier).send(same(zoe), eq(overdueNotice("La Chute", DUE, 6, "0,00")));
    }

    @ParameterizedTest(name = "rendu {0} jour(s) après l'emprunt : aucun message")
    @ValueSource(ints = {12, 14, 15, 30})
    void returnedLoanReceivesNoMessage(int daysAfterBorrowing) {
        Loan loan = library.borrow("111", "M1");
        clock.advanceDays(daysAfterBorrowing);
        library.giveBack(loan.getCopy().getCopyId());

        int sent = library.sendDueReminders();

        assertEquals(0, sent);
        assertEquals(LoanStatus.RETURNED, loan.getStatus());
        verifyNoInteractions(notifier);
    }

    @ParameterizedTest(name = "exemplaire perdu, {0} jour(s) après l'emprunt : aucun message")
    @ValueSource(ints = {12, 14, 15, 30})
    void activeLoanWithLostCopyReceivesNoMessage(int daysAfterBorrowing) {
        Loan loan = library.borrow("111", "M1");
        loan.getCopy().markLost();
        clock.advanceDays(daysAfterBorrowing);

        int sent = library.sendDueReminders();

        assertEquals(0, sent);
        assertEquals(LoanStatus.ACTIVE, loan.getStatus());
        verifyNoInteractions(notifier);
    }

    @Test
    void renewedLoanIsRemindedAgainstNewDueDate() {
        Loan loan = library.borrow("111", "M1");
        clock.advanceDays(12);
        library.renew(loan.getCopy().getCopyId());   // échéance repoussée au 2026-02-02
        assertEquals(0, library.sendDueReminders());

        clock.advanceDays(13);                       // 2026-01-30 : échéance dans 3 jours
        int sent = library.sendDueReminders();

        assertEquals(1, sent);
        verify(notifier).send(same(alice), eq(returnReminder("Le Petit Prince", LocalDate.of(2026, 2, 2))));
        verifyNoMoreInteractions(notifier);
    }

    @Test
    void twoLoansOfSameMemberGiveTwoSeparateMessages() {
        library.borrow("111", "M1");
        library.borrow("222", "M1");
        clock.advanceDays(13);

        int sent = library.sendDueReminders();

        assertEquals(2, sent);
        verify(notifier).send(same(alice), eq(returnReminder("Le Petit Prince", DUE)));
        verify(notifier).send(same(alice), eq(returnReminder("Vol de nuit", DUE)));
        verifyNoMoreInteractions(notifier);
    }

    @Test
    void twoCopiesOfSameBookBorrowedBySameMemberGiveTwoMessages() {
        library.borrow("111", "M1");
        library.borrow("111", "M1");
        clock.advanceDays(16);

        int sent = library.sendDueReminders();

        assertEquals(2, sent);
        verify(notifier, times(2)).send(same(alice), eq(overdueNotice("Le Petit Prince", DUE, 2, "0,40")));
        verifyNoMoreInteractions(notifier);
    }

    @Test
    void mixedLoansCountOnlyMessagesActuallySent() {
        library.borrow("111", "M1");                          // en retard
        Loan returned = library.borrow("333", "M2");          // rendu en retard
        Loan lost = library.borrow("222", "M3");              // exemplaire perdu
        lost.getCopy().markLost();
        clock.advanceDays(3);
        String livre0 = addBooks(1, 1).getFirst();
        library.borrow(livre0, "M3");                         // échéance dans 1 jour au moment de l'envoi
        clock.advanceDays(10);
        library.borrow("111", "M2");                          // hors fenêtre
        clock.advanceDays(3);                                 // 2026-01-21
        library.giveBack(returned.getCopy().getCopyId());

        int sent = library.sendDueReminders();

        assertEquals(2, sent);
        verify(notifier, times(sent)).send(any(), anyString());
        verify(notifier).send(same(alice), eq(overdueNotice("Le Petit Prince", DUE, 2, "0,40")));
        verify(notifier).send(same(chloe), eq(returnReminder("Livre 0", TODAY.plusDays(17))));
        verify(notifier, never()).send(same(bob), anyString());
        verifyNoMoreInteractions(notifier);
    }

    @Test
    void twoCallsOnSameDaySendSameMessagesTwice() {
        library.borrow("111", "M1");
        clock.advanceDays(3);
        library.borrow("222", "M2");
        clock.advanceDays(14);   // Le Petit Prince : 3 jours de retard ; Vol de nuit : échéance aujourd'hui

        int first = library.sendDueReminders();
        int second = library.sendDueReminders();

        assertEquals(2, first);
        assertEquals(first, second);
        verify(notifier, times(2)).send(same(alice), eq(overdueNotice("Le Petit Prince", DUE, 3, "0,60")));
        verify(notifier, times(2)).send(same(bob), eq(returnReminder("Vol de nuit", TODAY.plusDays(17))));
        verifyNoMoreInteractions(notifier);
    }

    @Test
    void dueTodayReminderBecomesOverdueNoticeNextDay() {
        library.borrow("111", "M1");
        clock.advanceDays(14);
        assertEquals(1, library.sendDueReminders());

        clock.advanceDays(1);
        assertEquals(1, library.sendDueReminders());

        InOrder order = inOrder(notifier);
        order.verify(notifier).send(same(alice), eq(returnReminder("Le Petit Prince", DUE)));
        order.verify(notifier).send(same(alice), eq(overdueNotice("Le Petit Prince", DUE, 1, "0,20")));
        verifyNoMoreInteractions(notifier);
    }

    @Test
    void messagesContainNeitherNameNorEmailNorIdOfMember() {
        library.borrow("111", "M1");
        clock.advanceDays(5);
        library.borrow("222", "M3");
        clock.advanceDays(12);   // Alice : 3 jours de retard ; Chloé : échéance dans 2 jours
        ArgumentCaptor<String> messages = ArgumentCaptor.forClass(String.class);

        assertEquals(2, library.sendDueReminders());

        verify(notifier).send(same(alice), anyString());
        verify(notifier).send(same(chloe), anyString());
        verify(notifier, times(2)).send(any(), messages.capture());
        for (String message : messages.getAllValues()) {
            for (Member member : List.of(alice, bob, chloe)) {
                assertFalse(message.contains(member.getName()), message);
                assertFalse(message.contains(member.getEmail()), message);
                assertFalse(message.contains(member.getId()), message);
            }
        }
    }

    @Test
    void sendDueRemindersChangesNoLoanCopyNorFine() {
        Loan late = library.borrow("111", "M1");
        clock.advanceDays(5);
        Loan soon = library.borrow("222", "M2");
        clock.advanceDays(12);   // late : 3 jours de retard ; soon : échéance dans 2 jours

        assertEquals(2, library.sendDueReminders());

        for (Loan loan : List.of(late, soon)) {
            assertEquals(LoanStatus.ACTIVE, loan.getStatus());
            assertEquals(CopyStatus.BORROWED, loan.getCopy().getStatus());
            assertEquals(Optional.empty(), loan.getFine());
            assertEquals(0, loan.getRenewalCount());
        }
        assertEquals(DUE, late.getDueDate());
        assertEquals(TODAY.plusDays(19), soon.getDueDate());
        assertEquals(new BigDecimal("0.00"), alice.unpaidFines());
        assertEquals(new BigDecimal("0.00"), bob.unpaidFines());
        assertEquals(List.of(late), library.getOverdueLoans());
        // L'amende annoncée n'est qu'une estimation : elle ne bloque pas l'emprunt.
        assertSame(alice, library.borrow("333", "M1").getMember());
    }

    @ParameterizedTest(name = "échec d'envoi pour l'emprunt n°{0} sur 3 : les deux autres sont prévenus")
    @ValueSource(ints = {0, 1, 2})
    void notifierFailureForOneLoanDoesNotStopTheOthers(int failingIndex) {
        library.borrow("111", "M1");
        library.borrow("222", "M2");
        library.borrow("333", "M3");
        clock.advanceDays(14);
        Member failing = List.of(alice, bob, chloe).get(failingIndex);
        // lenient : en mode strict, un appel avec d'autres arguments avant l'emprunt en échec lèverait
        // PotentialStubbingProblem, que sendDueReminders intercepterait comme un échec d'envoi.
        lenient().doThrow(new RuntimeException("SMTP indisponible")).when(notifier).send(same(failing), anyString());

        int sent = assertDoesNotThrow(() -> library.sendDueReminders());

        assertEquals(2, sent);
        verify(notifier).send(same(alice), eq(returnReminder("Le Petit Prince", DUE)));
        verify(notifier).send(same(bob), eq(returnReminder("Vol de nuit", DUE)));
        verify(notifier).send(same(chloe), eq(returnReminder("L'Étranger", DUE)));
        verifyNoMoreInteractions(notifier);
    }

    @Test
    void notifierFailureIsNeitherPropagatedNorWrittenToConsole() {
        library.borrow("111", "M1");
        clock.advanceDays(20);
        doThrow(new IllegalStateException("Échec d'envoi à alice@example.com"))
                .when(notifier).send(same(alice), anyString());
        ByteArrayOutputStream console = new ByteArrayOutputStream();
        PrintStream capture = new PrintStream(console, true, StandardCharsets.UTF_8);
        PrintStream out = System.out;
        PrintStream err = System.err;
        int sent;
        System.setOut(capture);
        System.setErr(capture);
        try {
            sent = assertDoesNotThrow(() -> library.sendDueReminders());
        } finally {
            System.setOut(out);
            System.setErr(err);
        }

        assertEquals(0, sent);
        assertEquals("", console.toString(StandardCharsets.UTF_8));
    }

    @Test
    void fineCalculatorFailureIsNotTreatedAsSendFailureAndPropagates() {
        ArithmeticException failure = new ArithmeticException("calcul impossible");
        Library broken = new Library(new LoanPolicy(), days -> { throw failure; }, notifier, clock);
        Book chute = new Book("555", "La Chute", 1956, roman, camus);
        chute.addCopy("K1");
        broken.addBook(chute);
        broken.registerMember(new RegularMember("M9", "Zoé", "zoe@example.com"));
        broken.borrow("555", "M9");
        clock.advanceDays(20);

        ArithmeticException thrown = assertThrows(ArithmeticException.class, broken::sendDueReminders);

        assertSame(failure, thrown);
        verifyNoInteractions(notifier);
    }

    @Test
    void remindersAreSentThroughLibraryNotifierToLoanMember() {
        library.borrow("111", "M1");
        clock.advanceDays(12);

        library.sendDueReminders();

        verify(notifier).send(same(alice), eq(returnReminder("Le Petit Prince", DUE)));
        verifyNoMoreInteractions(notifier);
    }

    // =====================================================================
    // Amende progressive (docs/specs/amende-progressive.md, CA 11 à 14)
    // =====================================================================

    /**
     * Bibliothèque au calcul progressif, partageant le mock {@code notifier} et l'horloge {@code clock} de la
     * classe : un livre « La Chute » (exemplaire K1) et le membre {@code member} inscrit.
     */
    private Library progressiveLibraryWith(Member member) {
        Library progressive = new Library(new LoanPolicy(), new ProgressiveFineCalculator(), notifier, clock);
        Book chute = new Book("555", "La Chute", 1956, roman, camus);
        chute.addCopy("K1");
        progressive.addBook(chute);
        progressive.registerMember(member);
        return progressive;
    }

    // CA 11 et CA 12, avec les bornes de part et d'autre du seuil et du plafond
    @ParameterizedTest(name = "rendu {0} jours après l'emprunt : {1} jour(s) de retard -> amende {2}")
    @CsvSource({
        "21,  7,  1.40",    // dernier jour au premier tarif
        "22,  8,  1.90",    // CA 11 : 2026-01-27, premier jour à 0,50
        "38,  24, 9.90",    // dernier jour sous le plafond
        "39,  25, 10.00",   // CA 12 : premier jour plafonné
        "114, 100, 10.00",
    })
    void progressiveLibraryChargesProgressiveFineOnGiveBack(long daysAfterBorrowing, long daysLate,
            String expected) {
        Member zoe = new RegularMember("M9", "Zoé", "zoe@example.com");
        Library progressive = progressiveLibraryWith(zoe);
        Loan loan = progressive.borrow("555", "M9");
        assertEquals(LocalDate.of(2026, 1, 19), loan.getDueDate());
        clock.advanceDays(daysAfterBorrowing);

        Fine fine = progressive.giveBack("K1").orElseThrow();

        assertEquals(daysLate, fine.getDaysLate());
        assertEquals(new BigDecimal(expected), fine.getAmount());
        verifyNoInteractions(notifier);
    }

    // CA 11 : date de retour explicite
    @Test
    void progressiveFineForReturnOnJanuaryTwentySeventhIsOneNinety() {
        Member zoe = new RegularMember("M9", "Zoé", "zoe@example.com");
        Library progressive = progressiveLibraryWith(zoe);
        progressive.borrow("555", "M9");
        clock.advanceDays(22);
        assertEquals(LocalDate.of(2026, 1, 27), progressive.today());

        Fine fine = progressive.giveBack("K1").orElseThrow();

        assertEquals(8, fine.getDaysLate());
        assertEquals(new BigDecimal("1.90"), fine.getAmount());
    }

    // CA 13 : montant estimé avant le retour = amende du retour le même jour
    @ParameterizedTest(name = "{0} jour(s) de retard : accruedFine = amende de giveBack")
    @ValueSource(longs = {0, 1, 7, 8, 24, 25, 26})
    void progressiveAccruedFineEqualsFineOfReturnOnSameDay(long daysLate) {
        Member zoe = new RegularMember("M9", "Zoé", "zoe@example.com");
        Library progressive = progressiveLibraryWith(zoe);
        Loan loan = progressive.borrow("555", "M9");
        clock.advanceDays(14 + daysLate);

        BigDecimal accrued = loan.accruedFine(progressive.today());
        Optional<Fine> fine = progressive.giveBack("K1");

        assertEquals(new ProgressiveFineCalculator().compute(daysLate), accrued);
        assertEquals(accrued, fine.map(Fine::getAmount).orElse(new BigDecimal("0.00")));
    }

    // CA 13 : avis de retard au tarif progressif
    @Test
    void progressiveOverdueNoticeAnnouncesProgressiveFine() {
        Member zoe = new RegularMember("M9", "Zoé", "zoe@example.com");
        Library progressive = progressiveLibraryWith(zoe);
        Loan loan = progressive.borrow("555", "M9");
        clock.advanceDays(22);
        BigDecimal accrued = loan.accruedFine(progressive.today());

        int sent = progressive.sendDueReminders();
        Fine fine = progressive.giveBack("K1").orElseThrow();

        assertEquals(1, sent);
        verify(notifier).send(same(zoe), endsWith("retard de 8 jour(s). Amende due à ce jour : 1,90 €."));
        verifyNoMoreInteractions(notifier);
        assertEquals(new BigDecimal("1.90"), accrued);
        assertEquals(accrued, fine.getAmount());
    }

    // CA 14 : l'amende progressive impayée bloque l'emprunt (règle existante)
    @Test
    void unpaidProgressiveFineBlocksBorrowing() {
        Member zoe = new RegularMember("M9", "Zoé", "zoe@example.com");
        Library progressive = progressiveLibraryWith(zoe);
        progressive.borrow("555", "M9");
        clock.advanceDays(22);
        progressive.giveBack("K1");

        IllegalStateException refused = assertThrows(IllegalStateException.class,
                () -> progressive.borrow("555", "M9"));

        assertEquals(new BigDecimal("1.90"), zoe.unpaidFines());
        assertTrue(refused.getMessage().contains("1.90"), refused.getMessage());
        assertTrue(zoe.getActiveLoans().isEmpty());
        assertEquals(1, progressive.findByIsbn("555").availableCopies());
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
