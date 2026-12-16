package com.example.library.policy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.library.model.Author;
import com.example.library.model.Book;
import com.example.library.model.Category;
import com.example.library.model.Loan;
import com.example.library.model.Member;
import com.example.library.model.RegularMember;
import com.example.library.support.RecordingNotifier;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class LoanPolicyTest {

    private final LoanPolicy policy = new LoanPolicy();

    @Test
    void defaultPolicyIsFourteenDaysAndTwoRenewals() {
        assertEquals(14, policy.getLoanDays());
        assertEquals(2, policy.getMaxRenewals());
    }

    @ParameterizedTest(name = "{0} + 14 jours = {1}")
    @CsvSource({
        "2026-01-01, 2026-01-15",
        "2026-02-20, 2026-03-06",
        "2028-02-20, 2028-03-05",   // année bissextile
        "2026-12-25, 2027-01-08",
    })
    void dueDateAddsLoanDays(LocalDate from, LocalDate expected) {
        assertEquals(expected, policy.dueDate(from));
    }

    @Test
    void dueDateWithNullThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> policy.dueDate(null));
    }

    @ParameterizedTest(name = "durée {0}, renouvellements {1} refusés")
    @CsvSource({
        "0,  2",
        "-1, 2",
        "14, -1",
    })
    void invalidPolicyThrowsIllegalArgumentException(int loanDays, int maxRenewals) {
        assertThrows(IllegalArgumentException.class, () -> new LoanPolicy(loanDays, maxRenewals));
    }

    @Test
    void customPolicy() {
        LoanPolicy custom = new LoanPolicy(21, 0);

        assertEquals(LocalDate.of(2026, 1, 22), custom.dueDate(LocalDate.of(2026, 1, 1)));
        assertEquals(0, custom.getMaxRenewals());
    }

    @Test
    void canBorrowFollowsMemberLimit() {
        Member member = new RegularMember("M1", "Alice", "alice@example.com");
        Book book = new Book("111", "Livre", 2000, new Category("ROM", "Roman"), new Author("A1", "Auteur", 1950));
        for (int i = 0; i < member.maxLoans(); i++) {
            assertTrue(policy.canBorrow(member));
            new Loan("L" + i, member, book.addCopy("C" + i), LocalDate.of(2026, 1, 1),
                    policy, new StandardFineCalculator(), new RecordingNotifier());
        }

        assertFalse(policy.canBorrow(member));
    }

    @Test
    void canBorrowWithNullMemberThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> policy.canBorrow(null));
    }
}
