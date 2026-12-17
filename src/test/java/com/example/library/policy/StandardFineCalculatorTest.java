package com.example.library.policy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.library.support.ReferenceDelay;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class StandardFineCalculatorTest {

    private final StandardFineCalculator calculator = new StandardFineCalculator();

    @Test
    void defaultRateAndCap() {
        assertEquals(new BigDecimal("0.20"), calculator.getRatePerDay());
        assertEquals(new BigDecimal("10.00"), calculator.getCap());
    }

    @ParameterizedTest(name = "{0} jour(s) de retard -> {1}")
    @CsvSource({
        "0,   0.00",
        "1,   0.20",
        "3,   0.60",
        "7,   1.40",
        "49,  9.80",
        "50,  10.00",
        "51,  10.00",
        "365, 10.00",
    })
    void computeIsRatePerDayCappedAtTen(long daysLate, String expected) {
        // assertEquals sur BigDecimal compare aussi l'échelle : le résultat est toujours à 2 décimales.
        assertEquals(new BigDecimal(expected), calculator.compute(daysLate));
    }

    @ParameterizedTest(name = "{0} jour(s) de retard -> {1}")
    @CsvSource({
        "0,   0.00",
        "1,   0.20",
        "10,  2.00",
        "100, 10.00",   // 20,00 sans plafond
    })
    void computeForReferenceDelays(long daysLate, BigDecimal expected) {
        assertEquals(expected, calculator.compute(daysLate));
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(ReferenceDelay.class)
    void computeForEachReferenceDelay(ReferenceDelay delay) {
        assertEquals(delay.expectedFine(), calculator.compute(delay.days()));
    }

    @ParameterizedTest(name = "{0} : jamais au-dessus du plafond")
    @EnumSource(ReferenceDelay.class)
    void computeNeverExceedsCap(ReferenceDelay delay) {
        BigDecimal amount = calculator.compute(delay.days());

        assertTrue(amount.compareTo(calculator.getCap()) <= 0);
        assertEquals(2, amount.scale());
    }

    @Test
    void sumOfManyAmountsHasNoRoundingError() {
        BigDecimal total = BigDecimal.ZERO;
        for (int i = 0; i < 10; i++) {
            total = total.add(calculator.compute(1));
        }

        // Avec des double, 0.2 additionné dix fois ne donne pas exactement 2.0.
        assertEquals(new BigDecimal("2.00"), total);
    }

    @Test
    void negativeDaysThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> calculator.compute(-1));
    }

    @ParameterizedTest(name = "tarif {0}, plafond {1}, {2} jours -> {3}")
    @CsvSource({
        "0.15,  5.00, 3,  0.45",
        "0.125, 100,  3,  0.38",   // 0.375 -> 0.38 (le pair est au-dessus : même résultat qu'avec HALF_UP)
        "0.125, 100,  1,  0.12",   // 0.125 -> 0.12 (le pair est au-dessous : HALF_UP donnerait 0.13)
        "1,     2.5,  10, 2.50",
        "0,     10,   30, 0.00",
    })
    void customRateAndCapAreRoundedToTwoDecimals(String rate, String cap, long days, String expected) {
        FineCalculator custom = new StandardFineCalculator(new BigDecimal(rate), new BigDecimal(cap));

        assertEquals(new BigDecimal(expected), custom.compute(days));
    }

    @ParameterizedTest(name = "tarif {0}, plafond {1}, {2} jours -> {3} (HALF_UP donnerait {4})")
    @CsvSource({
        "0.125, 100,   1,  0.12, 0.13",   // 0.125
        "0.125, 100,   5,  0.62, 0.63",   // 0.625
        "1,     2.345, 10, 2.34, 2.35",   // plafond 2.345 atteint, arrondi après plafonnement
    })
    void computeRoundsHalfToEvenNotHalfUp(String rate, String cap, long days, String expected, String halfUp) {
        FineCalculator custom = new StandardFineCalculator(new BigDecimal(rate), new BigDecimal(cap));

        BigDecimal amount = custom.compute(days);

        assertEquals(new BigDecimal(expected), amount);
        assertNotEquals(new BigDecimal(halfUp), amount);
    }

    @ParameterizedTest(name = "tarif [{0}], plafond [{1}] refusés")
    @CsvSource(value = {
        "NULL,  10.00",
        "-0.01, 10.00",
        "0.20,  NULL",
        "0.20,  -1",
    }, nullValues = "NULL")
    void invalidRateOrCapThrowsIllegalArgumentException(String rate, String cap) {
        BigDecimal ratePerDay = rate == null ? null : new BigDecimal(rate);
        BigDecimal capValue = cap == null ? null : new BigDecimal(cap);

        assertThrows(IllegalArgumentException.class, () -> new StandardFineCalculator(ratePerDay, capValue));
    }
}
