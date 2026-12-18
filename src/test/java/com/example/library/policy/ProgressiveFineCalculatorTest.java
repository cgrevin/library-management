package com.example.library.policy;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Tests de {@link ProgressiveFineCalculator} (spécification {@code docs/specs/amende-progressive.md}).
 * {@code support.ReferenceDelay} n'est pas utilisé : ses montants sont ceux du tarif standard.
 */
class ProgressiveFineCalculatorTest {

    private final ProgressiveFineCalculator calculator = new ProgressiveFineCalculator();

    // CA 1
    @Test
    void defaultThresholdRatesAndCap() {
        assertEquals(7, calculator.getThresholdDays());
        assertEquals(new BigDecimal("0.20"), calculator.getFirstRatePerDay());
        assertEquals(new BigDecimal("0.50"), calculator.getSecondRatePerDay());
        assertEquals(new BigDecimal("10.00"), calculator.getCap());
    }

    // CA 1
    @Test
    void defaultConstantsMatchSpecification() {
        assertEquals(7, ProgressiveFineCalculator.DEFAULT_THRESHOLD_DAYS);
        assertEquals(new BigDecimal("0.20"), ProgressiveFineCalculator.DEFAULT_FIRST_RATE_PER_DAY);
        assertEquals(new BigDecimal("0.50"), ProgressiveFineCalculator.DEFAULT_SECOND_RATE_PER_DAY);
        assertEquals(new BigDecimal("10.00"), ProgressiveFineCalculator.DEFAULT_CAP);
    }

    // CA 2 et CA 6
    @ParameterizedTest(name = "{0} jour(s) de retard -> {1}")
    @CsvSource({
        "0,                   0.00",
        "1,                   0.20",
        "7,                   1.40",    // dernier jour au premier tarif
        "8,                   1.90",    // premier jour au second tarif
        "9,                   2.40",
        "10,                  2.90",
        "24,                  9.90",    // dernier jour sous le plafond
        "25,                  10.00",   // premier jour plafonné (10,40 brut)
        "26,                  10.00",
        "100,                 10.00",   // 47,90 brut
        "9223372036854775807, 10.00",   // Long.MAX_VALUE : pas de débordement
    })
    void computeIsProgressiveAndCappedAtTen(long daysLate, String expected) {
        // assertEquals sur BigDecimal compare aussi l'échelle : 1.9 ou 1.900 échoueraient.
        assertEquals(new BigDecimal(expected), calculator.compute(daysLate));
    }

    // CA 3
    @Test
    void eighthDayCostsSecondRateAndSeventhDayFirstRate() {
        assertEquals(new BigDecimal("0.50"), calculator.compute(8).subtract(calculator.compute(7)));
        assertEquals(new BigDecimal("0.20"), calculator.compute(7).subtract(calculator.compute(6)));
    }

    // CA 4
    @Test
    void capIsReachedForFirstTimeOnTwentyFifthDay() {
        BigDecimal cap = new BigDecimal("10.00");

        assertTrue(calculator.compute(24).compareTo(cap) < 0, "24 jours : sous le plafond");
        assertEquals(cap, calculator.compute(25));
    }

    // CA 5
    @Test
    void amountHasTwoDecimalsStaysWithinBoundsAndNeverDecreasesFromZeroToHundredDays() {
        BigDecimal previous = BigDecimal.ZERO;
        for (long days = 0; days <= 100; days++) {
            BigDecimal amount = calculator.compute(days);

            assertEquals(2, amount.scale(), "échelle à " + days + " jour(s)");
            assertTrue(amount.signum() >= 0, "négatif à " + days + " jour(s)");
            assertTrue(amount.compareTo(calculator.getCap()) <= 0, "au-dessus du plafond à " + days + " jour(s)");
            assertTrue(amount.compareTo(previous) >= 0, "décroît à " + days + " jour(s)");
            previous = amount;
        }
    }

    // CA 6
    @Test
    void computeLongMaxValueReturnsCapWithoutException() {
        BigDecimal amount = assertDoesNotThrow(() -> calculator.compute(Long.MAX_VALUE));

        assertEquals(new BigDecimal("10.00"), amount);
    }

    // CA 6 (R6) : pas de débordement quel que soit le seuil
    @ParameterizedTest(name = "seuil {0} : Long.MAX_VALUE jours -> {1}")
    @CsvSource({
        "0,                   10.00",
        "7,                   10.00",
        "9223372036854775807, 10.00",   // tout au premier tarif
    })
    void computeLongMaxValueDoesNotOverflowWhateverThreshold(long threshold, String expected) {
        ProgressiveFineCalculator custom = new ProgressiveFineCalculator(threshold,
                new BigDecimal("0.20"), new BigDecimal("0.50"), new BigDecimal("10.00"));

        assertEquals(new BigDecimal(expected), custom.compute(Long.MAX_VALUE));
    }

    // CA 7
    @ParameterizedTest(name = "{0} jour(s) de retard refusé(s)")
    @CsvSource({
        "-1",
        "-9223372036854775808",   // Long.MIN_VALUE
    })
    void negativeDaysThrowsIllegalArgumentException(long daysLate) {
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> calculator.compute(daysLate));

        assertTrue(refused.getMessage().contains("négatif"), refused.getMessage());
    }

    // CA 8
    @ParameterizedTest(name = "seuil {0}, tarifs {1}/{2}, plafond {3}, {4} jour(s) -> {5}")
    @CsvSource({
        "0, 0.20,  0.50,  10.00, 3,  1.50",   // seuil 0 : tout au tarif 2
        "7, 0.20,  0.50,  0,     10, 0.00",   // plafond nul
        "7, 0,     0,     10.00, 30, 0.00",   // tarifs nuls
        "1, 0.125, 0.125, 100,   1,  0.12",   // 0,125 arrondi HALF_EVEN
        "1, 0.125, 0.125, 100,   2,  0.25",   // arrondi unique du total 0,250
        "7, 0.20,  0.50,  2.345, 10, 2.34",   // plafond atteint, arrondi après plafonnement
    })
    void customParametersAreAppliedAndRoundedOnce(long threshold, String firstRate, String secondRate,
            String cap, long days, String expected) {
        ProgressiveFineCalculator custom = new ProgressiveFineCalculator(threshold,
                new BigDecimal(firstRate), new BigDecimal(secondRate), new BigDecimal(cap));

        assertEquals(new BigDecimal(expected), custom.compute(days));
    }

    // CA 8
    @ParameterizedTest(name = "seuil {0}, tarifs {1}/{2}, plafond {3}, {4} jour(s) -> {5} et non {6}")
    @CsvSource({
        "1, 0.125, 0.125, 100,   1,  0.12, 0.13",   // HALF_UP donnerait 0,13
        "1, 0.125, 0.125, 100,   2,  0.25, 0.24",   // arrondir chaque tranche donnerait 0,12 + 0,12
        "7, 0.20,  0.50,  2.345, 10, 2.34, 2.35",   // HALF_UP sur le plafond donnerait 2,35
    })
    void roundingIsHalfEvenAppliedOnceAfterCapping(long threshold, String firstRate, String secondRate,
            String cap, long days, String expected, String wrong) {
        ProgressiveFineCalculator custom = new ProgressiveFineCalculator(threshold,
                new BigDecimal(firstRate), new BigDecimal(secondRate), new BigDecimal(cap));

        BigDecimal amount = custom.compute(days);

        assertEquals(new BigDecimal(expected), amount);
        assertNotEquals(new BigDecimal(wrong), amount);
    }

    // CA 8 : bornes valides des paramètres (l'autre côté des cas refusés du CA 9)
    @Test
    void zeroThresholdRatesAndCapAreAccepted() {
        ProgressiveFineCalculator zero = new ProgressiveFineCalculator(0,
                new BigDecimal("0"), new BigDecimal("0"), new BigDecimal("0"));

        assertEquals(0, zero.getThresholdDays());
        assertEquals(new BigDecimal("0"), zero.getFirstRatePerDay());
        assertEquals(new BigDecimal("0"), zero.getSecondRatePerDay());
        assertEquals(new BigDecimal("0"), zero.getCap());
        assertEquals(new BigDecimal("0.00"), zero.compute(10));
    }

    // CA 8 (§ 2, décision 3) : T2 < T1 n'est pas refusé
    @Test
    void secondRateLowerThanFirstRateIsAccepted() {
        ProgressiveFineCalculator decreasing = new ProgressiveFineCalculator(2,
                new BigDecimal("0.50"), new BigDecimal("0.20"), new BigDecimal("10.00"));

        assertEquals(new BigDecimal("1.40"), decreasing.compute(4));   // 2 × 0,50 + 2 × 0,20
    }

    // CA 9
    @ParameterizedTest(name = "seuil [{0}], tarifs [{1}]/[{2}], plafond [{3}] refusés")
    @CsvSource(value = {
        "-1,                   0.20,  0.50,  10.00, seuil",
        "-9223372036854775808, 0.20,  0.50,  10.00, seuil",
        "7,                    NULL,  0.50,  10.00, premier tarif",
        "7,                    -0.01, 0.50,  10.00, premier tarif",
        "7,                    0.20,  NULL,  10.00, second tarif",
        "7,                    0.20,  -0.01, 10.00, second tarif",
        "7,                    0.20,  0.50,  NULL,  plafond",
        "7,                    0.20,  0.50,  -1,    plafond",
    }, nullValues = "NULL")
    void invalidParametersThrowIllegalArgumentException(long threshold, String firstRate, String secondRate,
            String cap, String messagePart) {
        BigDecimal first = firstRate == null ? null : new BigDecimal(firstRate);
        BigDecimal second = secondRate == null ? null : new BigDecimal(secondRate);
        BigDecimal capValue = cap == null ? null : new BigDecimal(cap);

        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> new ProgressiveFineCalculator(threshold, first, second, capValue));

        assertTrue(refused.getMessage().contains(messagePart), refused.getMessage());
    }

    // CA 10
    @ParameterizedTest(name = "{0} jour(s) : même montant qu'en standard")
    @ValueSource(longs = {0, 1, 2, 3, 4, 5, 6, 7})
    void sameAmountAsStandardCalculatorUpToSevenDays(long daysLate) {
        assertEquals(new StandardFineCalculator().compute(daysLate), calculator.compute(daysLate));
    }

    // § 3 / point d'attention 3 : comparaison avec le calcul standard au-delà du 7e jour
    @ParameterizedTest(name = "{0} jour(s) : progressif {1}, standard {2}")
    @CsvSource({
        "8,   1.90,  1.60",
        "10,  2.90,  2.00",
        "24,  9.90,  4.80",
        "25,  10.00, 5.00",
        "49,  10.00, 9.80",
        "50,  10.00, 10.00",
        "100, 10.00, 10.00",
    })
    void progressiveAmountIsAtLeastStandardAmount(long daysLate, String progressive, String standard) {
        BigDecimal standardAmount = new StandardFineCalculator().compute(daysLate);

        assertEquals(new BigDecimal(standard), standardAmount);
        assertEquals(new BigDecimal(progressive), calculator.compute(daysLate));
        assertTrue(calculator.compute(daysLate).compareTo(standardAmount) >= 0);
    }
}
