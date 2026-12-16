package com.example.library.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.library.policy.FineCalculator;
import com.example.library.policy.StandardFineCalculator;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class FineTest {

    private final FineCalculator calculator = new StandardFineCalculator();

    @Test
    void amountComesFromCalculator() {
        Fine fine = new Fine("F1", 4, calculator);

        assertEquals("F1", fine.getId());
        assertEquals(4, fine.getDaysLate());
        assertEquals(new BigDecimal("0.80"), fine.getAmount());
        assertFalse(fine.isPaid());
    }

    @Test
    void amountUsesAnyFineCalculator() {
        Fine fine = new Fine("F1", 3, days -> new BigDecimal("1.50").multiply(BigDecimal.valueOf(days)));

        assertEquals(new BigDecimal("4.50"), fine.getAmount());
    }

    @Test
    void payMarksFineAsPaid() {
        Fine fine = new Fine("F1", 1, calculator);

        fine.pay();

        assertTrue(fine.isPaid());
    }

    @Test
    void payTwiceThrowsIllegalStateException() {
        Fine fine = new Fine("F1", 1, calculator);
        fine.pay();

        assertThrows(IllegalStateException.class, fine::pay);
    }

    @ParameterizedTest(name = "retard de {0} jour(s) refusé")
    @CsvSource({"0", "-1"})
    void nonPositiveDaysLateThrowsIllegalArgumentException(long daysLate) {
        assertThrows(IllegalArgumentException.class, () -> new Fine("F1", daysLate, calculator));
    }

    @ParameterizedTest(name = "identifiant [{0}] refusé")
    @CsvSource(value = {"NULL", "''", "'   '"}, nullValues = "NULL")
    void blankIdThrowsIllegalArgumentException(String id) {
        assertThrows(IllegalArgumentException.class, () -> new Fine(id, 1, calculator));
    }

    @Test
    void missingCalculatorThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> new Fine("F1", 1, null));
    }

    @Test
    void invalidComputedAmountThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> new Fine("F1", 1, days -> null));
        assertThrows(IllegalArgumentException.class, () -> new Fine("F1", 1, days -> new BigDecimal("-1.00")));
    }
}
