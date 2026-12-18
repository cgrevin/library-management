package com.example.library.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.endsWith;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import com.example.library.notification.Notifier;
import com.example.library.policy.FineCalculator;
import com.example.library.policy.LoanPolicy;
import com.example.library.policy.StandardFineCalculator;
import com.example.library.support.RecordingNotifier;
import com.example.library.support.ReferenceDelay;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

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

        assertEquals("\"Le Petit Prince\" devait être rendu le 2026-01-15 : retard de 10 jour(s)."
                + " Amende due à ce jour : 2,00 €.", notifier.last().message());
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

    // --- accruedFine (amende accumulée, sans Fine) ---

    @ParameterizedTest(name = "{0} jour(s) par rapport à l'échéance -> amende accumulée {1}")
    @CsvSource({
        "-14, 0.00",   // jour de l'emprunt
        "-1,  0.00",
        "0,   0.00",   // le jour de l'échéance n'est pas un retard
        "1,   0.20",
        "10,  2.00",
        "45,  9.00",
        "49,  9.80",
        "50,  10.00",  // plafond atteint
        "51,  10.00",
        "137, 10.00",
    })
    void accruedFineFollowsDaysLateAtGivenDate(long daysAfterDueDate, String expected) {
        BigDecimal accrued = loan.accruedFine(DUE_DATE.plusDays(daysAfterDueDate));

        assertEquals(new BigDecimal(expected), accrued);
    }

    @ParameterizedTest(name = "{0} : amende accumulée = amende du retour le même jour")
    @EnumSource(ReferenceDelay.class)
    void accruedFineEqualsFineGeneratedByCloseOnSameDay(ReferenceDelay delay) {
        LocalDate date = DUE_DATE.plusDays(delay.days());

        BigDecimal accrued = loan.accruedFine(date);
        Optional<Fine> fine = loan.close(date);

        assertEquals(delay.expectedFine(), accrued);
        assertEquals(fine.map(Fine::getAmount).orElse(new BigDecimal("0.00")), accrued);
    }

    @ParameterizedTest(name = "{0} jour(s) par rapport à l'échéance -> compute({1})")
    @CsvSource({
        "-5, 0",
        "0,  0",
        "1,  1",
        "60, 60",
    })
    void accruedFineDelegatesToInjectedFineCalculator(long daysAfterDueDate, long expectedDaysLate) {
        List<Long> received = new ArrayList<>();
        FineCalculator recording = days -> {
            received.add(days);
            return new BigDecimal("7.77");
        };
        Loan custom = new Loan("L2", member, copy.getBook().addCopy("C2"), BORROWED_AT, policy, recording, notifier);

        BigDecimal accrued = custom.accruedFine(DUE_DATE.plusDays(daysAfterDueDate));

        assertEquals(List.of(expectedDaysLate), received);
        assertEquals(new BigDecimal("7.77"), accrued);
    }

    @Test
    void accruedFineFollowsRenewedDueDate() {
        loan.renew(LocalDate.of(2026, 1, 10));   // échéance repoussée au 2026-01-29

        assertEquals(new BigDecimal("0.00"), loan.accruedFine(LocalDate.of(2026, 1, 29)));
        assertEquals(new BigDecimal("0.80"), loan.accruedFine(LocalDate.of(2026, 2, 2)));
    }

    @Test
    void accruedFineCreatesNoFineAndChangesNothing() {
        loan.accruedFine(DUE_DATE.plusDays(10));

        assertEquals(Optional.empty(), loan.getFine());
        assertEquals(LoanStatus.ACTIVE, loan.getStatus());
        assertEquals(CopyStatus.BORROWED, copy.getStatus());
        assertEquals(new BigDecimal("0.00"), member.unpaidFines());
        assertTrue(notifier.sent().isEmpty());
    }

    @Test
    void accruedFineWithNullDateThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> loan.accruedFine(null));
    }

    @ParameterizedTest(name = "emprunt rendu le {0} : amende accumulée refusée")
    @ValueSource(strings = {"2026-01-10", "2026-01-25"})
    void accruedFineOnClosedLoanThrowsIllegalStateException(LocalDate returnDate) {
        loan.close(returnDate);

        IllegalStateException refused = assertThrows(IllegalStateException.class,
                () -> loan.accruedFine(returnDate));

        assertTrue(refused.getMessage().contains("clos"));
    }

    /**
     * Message du rappel d'échéance envoyé directement par {@link Loan#sendDueReminder(LocalDate)},
     * vérifié sur un mock Mockito du {@link Notifier} (ce {@code notifier} masque le faux de la classe englobante).
     */
    @Nested
    @ExtendWith(MockitoExtension.class)
    class DueReminderMessages {

        private static final String RETURN_REMINDER = "\"Le Petit Prince\" est à rendre au plus tard le 2026-01-15.";

        @Mock
        private Notifier notifier;

        private Loan reminderLoan;

        @BeforeEach
        void setUp() {
            reminderLoan = new Loan("L2", member, copy.getBook().addCopy("C2"), BORROWED_AT, policy, calculator,
                    notifier);
        }

        @ParameterizedTest(name = "{0} jour(s) de retard -> amende annoncée {1} €")
        @CsvSource({
            "1,  '0,20'",
            "10, '2,00'",
            "45, '9,00'",
            "49, '9,80'",
            "50, '10,00'",   // plafond atteint
            "51, '10,00'",
        })
        void overdueReminderAnnouncesAccruedFineWithDecimalComma(long daysLate, String amount) {
            reminderLoan.sendDueReminder(DUE_DATE.plusDays(daysLate));

            verify(notifier).send(same(member), eq("\"Le Petit Prince\" devait être rendu le 2026-01-15 : retard de "
                    + daysLate + " jour(s). Amende due à ce jour : " + amount + " €."));
            verifyNoMoreInteractions(notifier);
        }

        @ParameterizedTest(name = "Locale par défaut {0} : montant au format 2,00 €")
        @ValueSource(strings = {"fr-FR", "en-US", "de-CH"})
        void overdueReminderAmountFormatDoesNotDependOnDefaultLocale(String languageTag) {
            Locale base = Locale.getDefault();
            Locale display = Locale.getDefault(Locale.Category.DISPLAY);
            Locale format = Locale.getDefault(Locale.Category.FORMAT);
            Locale.setDefault(Locale.forLanguageTag(languageTag));
            try {
                reminderLoan.sendDueReminder(DUE_DATE.plusDays(10));
            } finally {
                Locale.setDefault(base);
                Locale.setDefault(Locale.Category.DISPLAY, display);
                Locale.setDefault(Locale.Category.FORMAT, format);
            }

            verify(notifier).send(same(member), endsWith(" Amende due à ce jour : 2,00 €."));
        }

        @Test
        void overdueReminderUsesInjectedFineCalculatorEvenWhenItChargesNothing() {
            Loan free = new Loan("L3", member, copy.getBook().addCopy("C3"), BORROWED_AT, policy,
                    days -> new BigDecimal("0.00"), notifier);

            free.sendDueReminder(DUE_DATE.plusDays(3));

            verify(notifier).send(same(member), endsWith("retard de 3 jour(s). Amende due à ce jour : 0,00 €."));
        }

        @ParameterizedTest(name = "rappel direct le {0} : pas de fenêtre de 3 jours à ce niveau")
        @ValueSource(strings = {"2026-01-01", "2026-01-11"})
        void directReminderLongBeforeDueDateStillGivesReturnDate(LocalDate today) {
            reminderLoan.sendDueReminder(today);

            verify(notifier).send(same(member), eq(RETURN_REMINDER));
            verifyNoMoreInteractions(notifier);
        }

        @Test
        void reminderOnDueDateIsNotAnOverdueNotice() {
            reminderLoan.sendDueReminder(DUE_DATE);

            verify(notifier).send(same(member), eq(RETURN_REMINDER));
            verify(notifier, never()).send(any(), contains("Amende"));
        }

        @Test
        void directReminderPropagatesNotifierFailure() {
            RuntimeException failure = new IllegalStateException("SMTP indisponible");
            doThrow(failure).when(notifier).send(same(member), anyString());

            RuntimeException thrown = assertThrows(RuntimeException.class,
                    () -> reminderLoan.sendDueReminder(DUE_DATE));

            assertSame(failure, thrown);
        }

        @Test
        void directReminderWithNullDateOrOnClosedLoanSendsNothing() {
            assertThrows(IllegalArgumentException.class, () -> reminderLoan.sendDueReminder(null));
            reminderLoan.close(DUE_DATE.plusDays(5));

            assertThrows(IllegalStateException.class, () -> reminderLoan.sendDueReminder(DUE_DATE.plusDays(5)));

            verifyNoInteractions(notifier);
        }

        @ParameterizedTest(name = "le {0}, dueReminderMessage renvoie le texte envoyé par sendDueReminder")
        @ValueSource(strings = {"2026-01-12", "2026-01-15", "2026-01-16", "2026-03-07"})
        void dueReminderMessageIsTheTextSentBySendDueReminder(LocalDate today) {
            String message = reminderLoan.dueReminderMessage(today);
            verifyNoInteractions(notifier);

            reminderLoan.sendDueReminder(today);

            verify(notifier).send(same(member), eq(message));
        }

        @Test
        void dueReminderMessageWithNullDateOrOnClosedLoanThrows() {
            assertThrows(IllegalArgumentException.class, () -> reminderLoan.dueReminderMessage(null));
            reminderLoan.close(DUE_DATE);

            assertThrows(IllegalStateException.class, () -> reminderLoan.dueReminderMessage(DUE_DATE));
        }

        @Test
        void fineCalculatorFailureIsPropagatedAndNothingIsSent() {
            ArithmeticException failure = new ArithmeticException("calcul impossible");
            Loan broken = new Loan("L4", member, copy.getBook().addCopy("C4"), BORROWED_AT, policy,
                    days -> { throw failure; }, notifier);

            ArithmeticException thrown = assertThrows(ArithmeticException.class,
                    () -> broken.sendDueReminder(DUE_DATE.plusDays(1)));

            assertSame(failure, thrown);
            verifyNoInteractions(notifier);
        }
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
