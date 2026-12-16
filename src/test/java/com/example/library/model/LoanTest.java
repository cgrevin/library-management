package com.example.library.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.library.policy.FineCalculator;
import com.example.library.policy.LoanPolicy;
import com.example.library.policy.StandardFineCalculator;
import com.example.library.support.RecordingNotifier;
import com.example.library.support.ReferenceDelay;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class LoanTest {

    private static final LocalDate BORROWED_AT = LocalDate.of(2026, 1, 1);
    private static final LocalDate DUE_DATE = LocalDate.of(2026, 1, 15);

    private final LoanPolicy policy = new LoanPolicy();
    private final FineCalculator calculator = new StandardFineCalculator();
    private final RecordingNotifier notifier = new RecordingNotifier();
    private Member member;
    private BookCopy copy;
    private Loan loan;

    @BeforeEach
    void setUp() {
        member = new RegularMember("M1", "Alice", "alice@example.com");
        Book book = new Book("111", "Le Petit Prince", 1943,
                new Category("ROM", "Roman"), new Author("A1", "Antoine de Saint-Exupéry", 1900));
        copy = book.addCopy("C1");
        loan = new Loan("L1", member, copy, BORROWED_AT, policy, calculator, notifier);
    }

    // --- Création ---

    @Test
    void newLoanIsActiveAndDueInFourteenDays() {
        assertEquals("L1", loan.getId());
        assertSame(member, loan.getMember());
        assertSame(copy, loan.getCopy());
        assertEquals(BORROWED_AT, loan.getBorrowedAt());
        assertEquals(DUE_DATE, loan.getDueDate());
        assertEquals(Optional.empty(), loan.getReturnedAt());
        assertEquals(LoanStatus.ACTIVE, loan.getStatus());
        assertEquals(0, loan.getRenewalCount());
        assertEquals(Optional.empty(), loan.getFine());
    }

    @Test
    void creationRegistersLoanWithMember() {
        assertEquals(List.of(loan), member.getLoans());
        assertEquals(List.of(loan), member.getActiveLoans());
    }

    @Test
    void closedLoanStaysInMemberHistory() {
        loan.close(DUE_DATE);

        assertEquals(List.of(loan), member.getLoans());
        assertTrue(member.getActiveLoans().isEmpty());
    }

    @Test
    void failedCreationIsNotRegisteredWithMember() {
        assertThrows(IllegalStateException.class,
                () -> new Loan("L2", member, copy, BORROWED_AT, policy, calculator, notifier));

        assertEquals(List.of(loan), member.getLoans());
    }

    @Test
    void creationMarksCopyBorrowed() {
        assertEquals(CopyStatus.BORROWED, copy.getStatus());
    }

    @Test
    void creationWithUnavailableCopyThrowsIllegalStateException() {
        assertThrows(IllegalStateException.class,
                () -> new Loan("L2", member, copy, BORROWED_AT, policy, calculator, notifier));
    }

    @Test
    void creationWithMissingDataThrowsIllegalArgumentExceptionAndLeavesCopyUntouched() {
        BookCopy other = copy.getBook().addCopy("C2");

        assertThrows(IllegalArgumentException.class, () -> new Loan(null, member, other, BORROWED_AT, policy, calculator, notifier));
        assertThrows(IllegalArgumentException.class, () -> new Loan(" ", member, other, BORROWED_AT, policy, calculator, notifier));
        assertThrows(IllegalArgumentException.class, () -> new Loan("L2", null, other, BORROWED_AT, policy, calculator, notifier));
        assertThrows(IllegalArgumentException.class, () -> new Loan("L2", member, null, BORROWED_AT, policy, calculator, notifier));
        assertThrows(IllegalArgumentException.class, () -> new Loan("L2", member, other, null, policy, calculator, notifier));
        assertThrows(IllegalArgumentException.class, () -> new Loan("L2", member, other, BORROWED_AT, null, calculator, notifier));
        assertThrows(IllegalArgumentException.class, () -> new Loan("L2", member, other, BORROWED_AT, policy, null, notifier));
        assertThrows(IllegalArgumentException.class, () -> new Loan("L2", member, other, BORROWED_AT, policy, calculator, null));
        assertEquals(CopyStatus.AVAILABLE, other.getStatus());
    }

    // --- isOverdue ---

    @ParameterizedTest(name = "le {0}, en retard : {1}")
    @CsvSource({
        "2026-01-01, false",
        "2026-01-14, false",
        "2026-01-15, false",   // le jour de l'échéance n'est pas un retard
        "2026-01-16, true",
        "2026-06-01, true",
    })
    void isOverdueComparesDueDateWithGivenDate(LocalDate date, boolean expected) {
        assertEquals(expected, loan.isOverdue(date));
    }

    @Test
    void closedLoanIsNeverOverdue() {
        loan.close(LocalDate.of(2026, 1, 20));

        assertFalse(loan.isOverdue(LocalDate.of(2026, 6, 1)));
    }

    @Test
    void isOverdueWithNullDateThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> loan.isOverdue(null));
    }

    // --- renew ---

    @ParameterizedTest(name = "{0} renouvellement(s) -> échéance {1}")
    @CsvSource({
        "1, 2026-01-29",
        "2, 2026-02-12",
    })
    void renewExtendsDueDateByFourteenDays(int renewals, LocalDate expectedDueDate) {
        for (int i = 0; i < renewals; i++) {
            loan.renew(LocalDate.of(2026, 1, 10));
        }

        assertEquals(expectedDueDate, loan.getDueDate());
        assertEquals(renewals, loan.getRenewalCount());
    }

    @Test
    void renewOnDueDateIsAllowed() {
        loan.renew(DUE_DATE);

        assertEquals(LocalDate.of(2026, 1, 29), loan.getDueDate());
    }

    @Test
    void thirdRenewalThrowsIllegalStateException() {
        loan.renew(LocalDate.of(2026, 1, 10));
        loan.renew(LocalDate.of(2026, 1, 20));

        assertThrows(IllegalStateException.class, () -> loan.renew(LocalDate.of(2026, 2, 1)));
        assertEquals(LocalDate.of(2026, 2, 12), loan.getDueDate());
        assertEquals(2, loan.getRenewalCount());
    }

    @ParameterizedTest(name = "renouvellement refusé le {0}")
    @ValueSource(strings = {"2026-01-16", "2026-03-01"})
    void renewWhenOverdueThrowsIllegalStateException(LocalDate today) {
        assertThrows(IllegalStateException.class, () -> loan.renew(today));
        assertEquals(DUE_DATE, loan.getDueDate());
        assertEquals(0, loan.getRenewalCount());
    }

    @Test
    void renewClosedLoanThrowsIllegalStateException() {
        loan.close(LocalDate.of(2026, 1, 10));

        assertThrows(IllegalStateException.class, () -> loan.renew(LocalDate.of(2026, 1, 10)));
    }

    @Test
    void renewWithoutRenewalsAllowedByPolicyThrowsIllegalStateException() {
        BookCopy other = copy.getBook().addCopy("C2");
        Loan strict = new Loan("L2", member, other, BORROWED_AT, new LoanPolicy(14, 0), calculator, notifier);

        assertThrows(IllegalStateException.class, () -> strict.renew(BORROWED_AT));
    }

    @Test
    void renewWithNullDateThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> loan.renew(null));
    }

    // --- close ---

    @ParameterizedTest(name = "retour le {0} : pas d'amende")
    @ValueSource(strings = {"2026-01-01", "2026-01-10", "2026-01-15"})
    void closeOnTimeRecordsReturnWithoutFine(LocalDate returnDate) {
        Optional<Fine> fine = loan.close(returnDate);

        assertEquals(Optional.empty(), fine);
        assertEquals(Optional.of(returnDate), loan.getReturnedAt());
        assertEquals(LoanStatus.RETURNED, loan.getStatus());
        assertEquals(CopyStatus.AVAILABLE, copy.getStatus());
    }

    @ParameterizedTest(name = "retour le {0} : {1} jour(s) de retard, amende {2}")
    @CsvSource({
        "2026-01-16, 1,   0.20",
        "2026-01-20, 5,   1.00",
        "2026-01-25, 10,  2.00",
        "2026-03-06, 50,  10.00",
        "2026-06-01, 137, 10.00",
    })
    void lateCloseGeneratesFine(LocalDate returnDate, long daysLate, String amount) {
        Fine fine = loan.close(returnDate).orElseThrow();

        assertEquals(daysLate, fine.getDaysLate());
        assertEquals(new BigDecimal(amount), fine.getAmount());
        assertFalse(fine.isPaid());
        assertEquals(Optional.of(fine), loan.getFine());
        assertEquals(LoanStatus.RETURNED, loan.getStatus());
        assertEquals(CopyStatus.AVAILABLE, copy.getStatus());
    }

    @Test
    void lateDaysAreCountedFromRenewedDueDate() {
        loan.renew(LocalDate.of(2026, 1, 10));

        Fine fine = loan.close(LocalDate.of(2026, 2, 2)).orElseThrow();

        assertEquals(4, fine.getDaysLate());
        assertEquals(new BigDecimal("0.80"), fine.getAmount());
    }

    @Test
    void closeUsesInjectedFineCalculator() {
        BookCopy other = copy.getBook().addCopy("C2");
        Loan custom = new Loan("L2", member, other, BORROWED_AT, policy, days -> new BigDecimal("5.00"), notifier);

        Fine fine = custom.close(LocalDate.of(2026, 1, 16)).orElseThrow();

        assertEquals(new BigDecimal("5.00"), fine.getAmount());
    }

    @Test
    void closeTwiceThrowsIllegalStateException() {
        loan.close(LocalDate.of(2026, 1, 10));

        assertThrows(IllegalStateException.class, () -> loan.close(LocalDate.of(2026, 1, 11)));
        assertEquals(Optional.of(LocalDate.of(2026, 1, 10)), loan.getReturnedAt());
    }

    @Test
    void closeBeforeBorrowDateThrowsIllegalArgumentExceptionAndKeepsLoanActive() {
        assertThrows(IllegalArgumentException.class, () -> loan.close(LocalDate.of(2025, 12, 31)));

        assertEquals(LoanStatus.ACTIVE, loan.getStatus());
        assertEquals(CopyStatus.BORROWED, copy.getStatus());
    }

    @Test
    void closeWithNullDateThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> loan.close(null));
        assertEquals(LoanStatus.ACTIVE, loan.getStatus());
    }

    // --- Rappel d'échéance (Notifier injecté) ---

    @Test
    void creatingAndClosingLoanSendsNoNotification() {
        loan.close(DUE_DATE.plusDays(3));

        assertTrue(notifier.sent().isEmpty());
    }

    @ParameterizedTest(name = "rappel le {0}")
    @ValueSource(strings = {"2026-01-10", "2026-01-15"})
    void dueReminderBeforeDueDateGivesReturnDate(LocalDate today) {
        loan.sendDueReminder(today);

        assertEquals(1, notifier.sent().size());
        assertSame(member, notifier.last().member());
        assertEquals("\"Le Petit Prince\" est à rendre au plus tard le 2026-01-15.", notifier.last().message());
    }

    @Test
    void dueReminderWhenOverdueGivesDaysLate() {
        loan.sendDueReminder(LocalDate.of(2026, 1, 25));

        assertEquals("\"Le Petit Prince\" devait être rendu le 2026-01-15 : retard de 10 jour(s).",
                notifier.last().message());
    }

    @Test
    void dueReminderFollowsRenewedDueDate() {
        loan.renew(LocalDate.of(2026, 1, 10));

        loan.sendDueReminder(LocalDate.of(2026, 1, 20));

        assertTrue(notifier.last().message().endsWith("2026-01-29."));
    }

    @Test
    void dueReminderOnClosedLoanThrowsIllegalStateException() {
        loan.close(LocalDate.of(2026, 1, 10));

        assertThrows(IllegalStateException.class, () -> loan.sendDueReminder(LocalDate.of(2026, 1, 10)));
        assertTrue(notifier.sent().isEmpty());
    }

    @Test
    void dueReminderWithNullDateThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> loan.sendDueReminder(null));
    }

    // --- Scénarios de bout en bout ---

    @ParameterizedTest(name = "emprunt le {0} -> échéance le {1}")
    @CsvSource({
        "2026-01-01, 2026-01-15",
        "2026-02-28, 2026-03-14",
        "2026-12-20, 2027-01-03",
    })
    void dueDateIsFourteenDaysAfterBorrowing(LocalDate borrowedAt, LocalDate expectedDueDate) {
        BookCopy other = copy.getBook().addCopy("C-" + borrowedAt);

        Loan created = new Loan("L-" + borrowedAt, member, other, borrowedAt, policy, calculator, notifier);

        assertEquals(expectedDueDate, created.getDueDate());
        assertEquals(14, ChronoUnit.DAYS.between(borrowedAt, created.getDueDate()));
    }

    @Test
    void renewalAllowedTwiceThenRefusedOnThird() {
        loan.renew(LocalDate.of(2026, 1, 14));
        assertEquals(LocalDate.of(2026, 1, 29), loan.getDueDate());
        assertEquals(1, loan.getRenewalCount());

        loan.renew(LocalDate.of(2026, 1, 28));
        assertEquals(LocalDate.of(2026, 2, 12), loan.getDueDate());
        assertEquals(2, loan.getRenewalCount());

        IllegalStateException refused = assertThrows(IllegalStateException.class,
                () -> loan.renew(LocalDate.of(2026, 2, 10)));
        assertTrue(refused.getMessage().contains("2 fois"));
        assertEquals(LocalDate.of(2026, 2, 12), loan.getDueDate());
        assertEquals(2, loan.getRenewalCount());
        assertEquals(LoanStatus.ACTIVE, loan.getStatus());
    }

    @Test
    void overdueLoanCannotBeRenewedAndIsFinedOnReturn() {
        LocalDate today = LocalDate.of(2026, 1, 25);

        assertTrue(loan.isOverdue(today));
        assertThrows(IllegalStateException.class, () -> loan.renew(today));

        Fine fine = loan.close(today).orElseThrow();

        assertEquals(10, fine.getDaysLate());
        assertEquals(new BigDecimal("2.00"), fine.getAmount());
        assertFalse(loan.isOverdue(today));
    }

    @ParameterizedTest(name = "retour avec {0}")
    @EnumSource(ReferenceDelay.class)
    void returnAfterReferenceDelayGeneratesExpectedFine(ReferenceDelay delay) {
        LocalDate returnDate = DUE_DATE.plusDays(delay.days());

        Optional<Fine> fine = loan.close(returnDate);

        assertEquals(delay.days() > 0, loan.getFine().isPresent());
        BigDecimal charged = fine.map(Fine::getAmount).orElse(new BigDecimal("0.00"));
        assertEquals(delay.expectedFine(), charged);
    }

    @ParameterizedTest(name = "retour {0} jour(s) après l'échéance -> amende {1}")
    @CsvSource({
        "0,   0.00",
        "1,   0.20",
        "10,  2.00",
        "100, 10.00",
    })
    void returnAfterDaysLateGeneratesExpectedFine(long daysLate, BigDecimal expected) {
        Optional<Fine> fine = loan.close(DUE_DATE.plusDays(daysLate));

        assertEquals(expected, fine.map(Fine::getAmount).orElse(new BigDecimal("0.00")));
    }

    @Test
    void fineFromLateReturnCanBePaidOnce() {
        Fine fine = loan.close(DUE_DATE.plusDays(10)).orElseThrow();
        assertFalse(fine.isPaid());

        fine.pay();

        assertTrue(fine.isPaid());
        assertTrue(loan.getFine().orElseThrow().isPaid());
        assertEquals(new BigDecimal("2.00"), fine.getAmount());
        assertThrows(IllegalStateException.class, fine::pay);
    }

    @Test
    void copyCanBeBorrowedAgainAfterClose() {
        loan.close(LocalDate.of(2026, 1, 10));

        Loan next = new Loan("L2", member, copy, LocalDate.of(2026, 1, 11), policy, calculator, notifier);

        assertEquals(LocalDate.of(2026, 1, 25), next.getDueDate());
    }
}
