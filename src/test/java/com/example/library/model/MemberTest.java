package com.example.library.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.library.policy.FineCalculator;
import com.example.library.policy.LoanPolicy;
import com.example.library.policy.StandardFineCalculator;
import com.example.library.support.Fixtures;
import com.example.library.support.RecordingNotifier;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * Comportement commun à tous les membres : identité, polymorphisme de la limite, et suivi des
 * emprunts, réservations et amendes. L'application des limites lors d'un emprunt est testée
 * dans {@link LibraryTest}.
 */
class MemberTest {

    private static final LocalDate DAY = LocalDate.of(2026, 1, 1);

    private final LoanPolicy policy = new LoanPolicy();
    private final FineCalculator calculator = new StandardFineCalculator();
    private final RecordingNotifier notifier = new RecordingNotifier();
    private Member member;
    private int sequence;

    /** Un livre neuf, avec un exemplaire disponible. */
    private BookCopy newCopy() {
        int n = ++sequence;
        Book book = new Book("ISBN-" + n, "Livre " + n, 2000,
                new Category("TST", "Test"), new Author("A" + n, "Auteur " + n, 1950));
        return book.addCopy("C" + n);
    }

    private Loan loan(Member borrower) {
        return new Loan("L" + (++sequence), borrower, newCopy(), DAY, policy, calculator, notifier);
    }

    private Reservation reservation(Member reserver) {
        BookCopy copy = newCopy();
        return new Reservation("R" + (++sequence), reserver, copy.getBook(), DAY, notifier);
    }

    @BeforeEach
    void setUp() {
        member = new RegularMember("M001", "Alice Martin", "alice@example.com");
    }

    // --- Création et polymorphisme ---

    @Test
    void constructorSetsAllFields() {
        assertEquals("M001", member.getId());
        assertEquals("Alice Martin", member.getName());
        assertEquals("alice@example.com", member.getEmail());
        assertTrue(member.getLoans().isEmpty());
        assertTrue(member.getReservations().isEmpty());
        assertEquals(new BigDecimal("0.00"), member.unpaidFines());
    }

    @ParameterizedTest(name = "{0} : maxLoans = {1}")
    @CsvSource({
        "REGULAR, 3",
        "STUDENT, 5",
        "PREMIUM, 10",
    })
    void maxLoansDependsOnMembershipType(MembershipType type, int expectedMaxLoans) {
        Member created = Fixtures.memberOfType(type, "Alice Martin", "alice@example.com");

        assertEquals(expectedMaxLoans, created.maxLoans());
        assertEquals(expectedMaxLoans, created.getRemainingCapacity());
    }

    @ParameterizedTest(name = "le type d'un membre {0} est cohérent avec sa classe")
    @EnumSource(MembershipType.class)
    void typeMatchesSubclass(MembershipType type) {
        Member created = Fixtures.memberOfType(type, "Alice Martin", "alice@example.com");

        assertEquals(type, created.getType());
        Class<? extends Member> expectedClass = switch (type) {
            case REGULAR -> RegularMember.class;
            case STUDENT -> StudentMember.class;
            case PREMIUM -> PremiumMember.class;
        };
        assertEquals(expectedClass, created.getClass());
    }

    // --- Capacité : emprunts en cours + réservations en attente ---

    @ParameterizedTest(name = "{0} : bloqué après {1} emprunts")
    @CsvSource({
        "REGULAR, 3",
        "STUDENT, 5",
        "PREMIUM, 10",
    })
    void activeLoansUseUpCapacityOfEachSubclass(MembershipType type, int limit) {
        Member created = Fixtures.memberOfType(type, "Alice Martin", "alice@example.com");

        for (int i = 0; i < limit; i++) {
            assertTrue(created.canBorrow(), "emprunt n°" + (i + 1) + " refusé à tort");
            loan(created);
        }

        assertEquals(limit, created.getActiveLoans().size());
        assertEquals(0, created.getRemainingCapacity());
        assertFalse(created.canBorrow());
    }

    @ParameterizedTest(name = "{0} : réservations et emprunts partagent la limite")
    @EnumSource(MembershipType.class)
    void reservationsAndLoansShareTheLimitOfEachSubclass(MembershipType type) {
        Member created = Fixtures.memberOfType(type, "Alice Martin", "alice@example.com");
        int limit = created.maxLoans();
        int reserved = limit / 2;

        IntStream.range(0, reserved).forEach(i -> reservation(created));
        IntStream.range(reserved, limit).forEach(i -> loan(created));

        assertEquals(reserved, created.getPendingReservations().size());
        assertEquals(limit - reserved, created.getActiveLoans().size());
        assertEquals(0, created.getRemainingCapacity());
        assertFalse(created.canBorrow());
    }

    @Test
    void closedLoanFreesCapacityButStaysInHistory() {
        Loan first = loan(member);
        loan(member);

        first.close(DAY.plusDays(3));

        assertEquals(2, member.getLoans().size());
        assertEquals(1, member.getActiveLoans().size());
        assertEquals(2, member.getRemainingCapacity());
    }

    @Test
    void cancelledReservationFreesCapacity() {
        Reservation reservation = reservation(member);
        assertEquals(2, member.getRemainingCapacity());

        reservation.cancel();

        assertTrue(member.getPendingReservations().isEmpty());
        assertEquals(1, member.getReservations().size());
        assertEquals(3, member.getRemainingCapacity());
    }

    @Test
    void fulfilledReservationCountsUntilCollected() {
        Reservation reservation = reservation(member);
        BookCopy copy = reservation.getBook().getCopies().getFirst();

        reservation.fulfill(copy);
        assertEquals(List.of(reservation), member.getPendingReservations());
        assertEquals(2, member.getRemainingCapacity());

        reservation.collect();
        assertTrue(member.getPendingReservations().isEmpty());
        assertEquals(3, member.getRemainingCapacity());
    }

    // --- Amendes impayées ---

    @Test
    void unpaidFinesSumsFinesOfLateLoans() {
        Loan late = loan(member);
        Loan veryLate = loan(member);
        Loan onTime = loan(member);

        late.close(late.getDueDate().plusDays(3));        // 0.60
        veryLate.close(veryLate.getDueDate().plusDays(100)); // 10.00 (plafond)
        onTime.close(onTime.getDueDate());

        assertEquals(new BigDecimal("10.60"), member.unpaidFines());
    }

    @Test
    void paidFinesAreNoLongerCounted() {
        Loan late = loan(member);
        Loan other = loan(member);
        late.close(late.getDueDate().plusDays(5));    // 1.00
        other.close(other.getDueDate().plusDays(1));  // 0.20

        late.getFine().orElseThrow().pay();

        assertEquals(new BigDecimal("0.20"), member.unpaidFines());
    }

    @Test
    void activeOverdueLoanHasNoFineYet() {
        loan(member);

        assertEquals(new BigDecimal("0.00"), member.unpaidFines());
    }

    @Test
    void listsCannotBeModifiedFromOutside() {
        loan(member);
        reservation(member);

        assertThrows(UnsupportedOperationException.class, () -> member.getLoans().clear());
        assertThrows(UnsupportedOperationException.class, () -> member.getActiveLoans().clear());
        assertThrows(UnsupportedOperationException.class, () -> member.getReservations().clear());
        assertThrows(UnsupportedOperationException.class, () -> member.getPendingReservations().clear());
    }

    // --- Polymorphisme ---

    @Test
    void listOfMixedMembersIsHandledThroughMemberType() {
        List<Member> members = List.of(
                new RegularMember("M1", "Alice", "alice@example.com"),
                new StudentMember("M2", "Bob", "bob@example.com", "Université de Lyon"),
                new PremiumMember("M3", "Chloé", "chloe@example.com", LocalDate.of(2027, 12, 31)),
                new StudentMember("M4", "David", "david@example.com", "INSA"));

        // Chaque membre emprunte jusqu'à sa propre limite, sans que le code connaisse sa classe.
        int total = 0;
        for (Member m : members) {
            while (m.canBorrow()) {
                loan(m);
                total++;
            }
        }

        assertEquals(List.of(3, 5, 10, 5), members.stream().map(m -> m.getActiveLoans().size()).toList());
        assertEquals(List.of(MembershipType.REGULAR, MembershipType.STUDENT, MembershipType.PREMIUM,
                MembershipType.STUDENT), members.stream().map(Member::getType).toList());
        assertEquals(23, total);
        assertTrue(members.stream().allMatch(m -> m.getRemainingCapacity() == 0));
    }

    @Test
    void mixedMembersCanBeGroupedAndCountedByType() {
        List<Member> members = List.of(
                new RegularMember("M1", "Alice", "alice@example.com"),
                new PremiumMember("M2", "Bob", "bob@example.com", LocalDate.of(2027, 1, 1)),
                new RegularMember("M3", "Chloé", "chloe@example.com"),
                new StudentMember("M4", "David", "david@example.com", "INSA"));

        Map<MembershipType, Long> countByType = members.stream()
                .collect(Collectors.groupingBy(Member::getType, Collectors.counting()));
        int totalCapacity = members.stream().mapToInt(Member::getRemainingCapacity).sum();

        assertEquals(2L, countByType.get(MembershipType.REGULAR));
        assertEquals(1L, countByType.get(MembershipType.STUDENT));
        assertEquals(1L, countByType.get(MembershipType.PREMIUM));
        assertEquals(3 + 10 + 3 + 5, totalCapacity);
    }

    // --- Validation du nom et de l'e-mail ---

    @ParameterizedTest(name = "e-mail valide : {0}")
    @CsvSource({
        "alice@example.com",
        "a@b",
        "prenom.nom+tag@univ-lyon.fr",
    })
    void validEmailIsAccepted(String email) {
        for (MembershipType type : MembershipType.values()) {
            assertEquals(email, Fixtures.memberOfType(type, "Alice", email).getEmail());
        }
    }

    @ParameterizedTest(name = "{0} : nom [{1}] refusé")
    @CsvSource(value = {
        "REGULAR, NULL",
        "REGULAR, ''",
        "REGULAR, '   '",
        "STUDENT, NULL",
        "STUDENT, ''",
        "STUDENT, '   '",
        "PREMIUM, NULL",
        "PREMIUM, ''",
        "PREMIUM, '   '",
    }, nullValues = "NULL")
    void invalidNameThrowsIllegalArgumentException(MembershipType type, String name) {
        assertThrows(IllegalArgumentException.class, () -> Fixtures.memberOfType(type, name, "alice@example.com"));
    }

    @ParameterizedTest(name = "{0} : e-mail [{1}] refusé")
    @CsvSource(value = {
        "REGULAR, NULL",
        "REGULAR, ''",
        "REGULAR, '   '",
        "REGULAR, alice.example.com",
        "STUDENT, NULL",
        "STUDENT, ''",
        "STUDENT, '   '",
        "STUDENT, alice.example.com",
        "PREMIUM, NULL",
        "PREMIUM, ''",
        "PREMIUM, '   '",
        "PREMIUM, alice.example.com",
    }, nullValues = "NULL")
    void invalidEmailThrowsIllegalArgumentException(MembershipType type, String email) {
        assertThrows(IllegalArgumentException.class, () -> Fixtures.memberOfType(type, "Alice", email));
    }

    @Test
    void toStringContainsMainFields() {
        loan(member);

        String text = member.toString();

        assertTrue(text.startsWith("RegularMember{"));
        assertTrue(text.contains("M001"));
        assertTrue(text.contains("Alice Martin"));
        assertTrue(text.contains("alice@example.com"));
        assertTrue(text.contains("type=REGULAR"));
        assertTrue(text.contains("maxLoans=3"));
        assertTrue(text.contains("activeLoans=1"));
    }
}
