package com.example.library.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.example.library.notification.EmailNotifier;
import com.example.library.notification.Notifier;
import com.example.library.policy.LoanPolicy;
import com.example.library.policy.StandardFineCalculator;
import com.example.library.support.Fixtures;
import com.example.library.support.RecordingNotifier;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

class ReservationTest {

    private static final LocalDate CREATED_AT = LocalDate.of(2026, 1, 5);

    private final RecordingNotifier notifier = new RecordingNotifier();
    private Member member;
    private Book book;
    private BookCopy copy;
    private Reservation reservation;

    @BeforeEach
    void setUp() {
        member = new StudentMember("M1", "Bob", "bob@example.com", "INSA");
        book = new Book("111", "Le Petit Prince", 1943,
                new Category("ROM", "Roman"), new Author("A1", "Antoine de Saint-Exupéry", 1900));
        copy = book.addCopy("C1");
        reservation = new Reservation("R1", member, book, CREATED_AT, notifier);
    }

    // --- Création ---

    @Test
    void newReservationIsActiveAndNotFulfilled() {
        assertEquals("R1", reservation.getId());
        assertSame(member, reservation.getMember());
        assertSame(book, reservation.getBook());
        assertEquals(CREATED_AT, reservation.getCreatedAt());
        assertTrue(reservation.isActive());
        assertFalse(reservation.isFulfilled());
        assertEquals(Optional.empty(), reservation.getFulfilledBy());
        assertTrue(notifier.sent().isEmpty());
    }

    @Test
    void creationWithMissingDataThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> new Reservation(null, member, book, CREATED_AT, notifier));
        assertThrows(IllegalArgumentException.class, () -> new Reservation(" ", member, book, CREATED_AT, notifier));
        assertThrows(IllegalArgumentException.class, () -> new Reservation("R2", null, book, CREATED_AT, notifier));
        assertThrows(IllegalArgumentException.class, () -> new Reservation("R2", member, null, CREATED_AT, notifier));
        assertThrows(IllegalArgumentException.class, () -> new Reservation("R2", member, book, null, notifier));
        assertThrows(IllegalArgumentException.class, () -> new Reservation("R2", member, book, CREATED_AT, null));
    }

    // --- Annulation ---

    @Test
    void cancelDeactivatesReservationWithoutNotification() {
        reservation.cancel();

        assertFalse(reservation.isActive());
        assertFalse(reservation.isFulfilled());
        assertTrue(notifier.sent().isEmpty());
    }

    @Test
    void cancelTwiceThrowsIllegalStateException() {
        reservation.cancel();

        assertThrows(IllegalStateException.class, reservation::cancel);
    }

    @Test
    void cancelFulfilledReservationThrowsIllegalStateException() {
        reservation.fulfill(copy);

        assertThrows(IllegalStateException.class, reservation::cancel);
        assertTrue(reservation.isFulfilled());
    }

    // --- Satisfaction par un exemplaire ---

    @Test
    void fulfillSetsCopyAsideAndEndsReservation() {
        reservation.fulfill(copy);

        assertEquals(CopyStatus.RESERVED, copy.getStatus());
        assertEquals(Optional.of(copy), reservation.getFulfilledBy());
        assertTrue(reservation.isFulfilled());
        assertFalse(reservation.isActive());
        assertEquals(0, book.availableCopies());
    }

    @Test
    void fulfillNotifiesMemberThroughInjectedNotifier() {
        reservation.fulfill(copy);

        assertEquals(1, notifier.sent().size());
        assertSame(member, notifier.last().member());
        assertEquals("\"Le Petit Prince\" est disponible : l'exemplaire C1 vous est réservé.",
                notifier.last().message());
    }

    @Test
    void fulfillWithEmailNotifierPrintsSimulatedEmail() {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        Notifier email = new EmailNotifier("smtp.example.com",
                new PrintStream(output, true, StandardCharsets.UTF_8));
        Reservation withEmail = new Reservation("R2", member, book, CREATED_AT, email);

        withEmail.fulfill(copy);

        String printed = output.toString(StandardCharsets.UTF_8);
        assertTrue(printed.contains("b***@example.com"));
        assertFalse(printed.contains("bob@example.com"));
    }

    @Test
    void fulfillWithCopyOfAnotherBookThrowsIllegalArgumentException() {
        Book other = new Book("222", "Vol de nuit", 1931, book.getCategory(), book.getAuthors().getFirst());
        BookCopy otherCopy = other.addCopy("C9");

        assertThrows(IllegalArgumentException.class, () -> reservation.fulfill(otherCopy));
        assertTrue(reservation.isActive());
        assertEquals(CopyStatus.AVAILABLE, otherCopy.getStatus());
        assertTrue(notifier.sent().isEmpty());
    }

    @Test
    void fulfillWithNullCopyThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> reservation.fulfill(null));
        assertTrue(reservation.isActive());
    }

    @ParameterizedTest(name = "exemplaire {0} : satisfaction refusée")
    @EnumSource(value = CopyStatus.class, mode = EnumSource.Mode.EXCLUDE, names = "AVAILABLE")
    void fulfillWithUnavailableCopyThrowsIllegalStateException(CopyStatus status) {
        Fixtures.inStatus(copy, status);

        assertThrows(IllegalStateException.class, () -> reservation.fulfill(copy));
        assertTrue(reservation.isActive());
        assertEquals(status, copy.getStatus());
        assertTrue(notifier.sent().isEmpty());
    }

    @Test
    void fulfillCancelledReservationThrowsIllegalStateException() {
        reservation.cancel();

        assertThrows(IllegalStateException.class, () -> reservation.fulfill(copy));
        assertEquals(CopyStatus.AVAILABLE, copy.getStatus());
        assertTrue(notifier.sent().isEmpty());
    }

    @Test
    void fulfillTwiceThrowsIllegalStateException() {
        reservation.fulfill(copy);
        BookCopy second = book.addCopy("C2");

        assertThrows(IllegalStateException.class, () -> reservation.fulfill(second));
        assertEquals(CopyStatus.AVAILABLE, second.getStatus());
        assertEquals(1, notifier.sent().size());
    }

    // --- Lien avec le membre et retrait de l'exemplaire ---

    @Test
    void creationRegistersReservationWithMember() {
        assertEquals(List.of(reservation), member.getReservations());
        assertEquals(List.of(reservation), member.getPendingReservations());
    }

    @Test
    void reservationIsPendingWhileWaitingOrSetAside() {
        assertTrue(reservation.isPending());

        reservation.fulfill(copy);
        assertTrue(reservation.isPending());

        reservation.collect();
        assertFalse(reservation.isPending());
        assertTrue(reservation.isCollected());
    }

    @Test
    void cancelledReservationIsNotPending() {
        reservation.cancel();

        assertFalse(reservation.isPending());
    }

    @Test
    void collectReleasesCopyForBorrowing() {
        reservation.fulfill(copy);

        BookCopy collected = reservation.collect();
        Loan loan = new Loan("L1", member, collected, LocalDate.of(2026, 1, 8),
                new LoanPolicy(), new StandardFineCalculator(), notifier);

        assertSame(copy, collected);
        assertEquals(CopyStatus.BORROWED, copy.getStatus());
        assertSame(member, loan.getMember());
    }

    @Test
    void collectBeforeFulfillThrowsIllegalStateException() {
        assertThrows(IllegalStateException.class, reservation::collect);
    }

    @Test
    void collectCancelledReservationThrowsIllegalStateException() {
        reservation.cancel();

        assertThrows(IllegalStateException.class, reservation::collect);
    }

    @Test
    void collectTwiceThrowsIllegalStateException() {
        reservation.fulfill(copy);
        reservation.collect();

        assertThrows(IllegalStateException.class, reservation::collect);
        assertEquals(CopyStatus.AVAILABLE, copy.getStatus());
    }

    /**
     * Le {@link Notifier} est un mock : il doit être appelé exactement une fois, avec le membre
     * de la réservation, quand celle-ci est satisfaite, et jamais dans les autres cas.
     */
    @Nested
    @ExtendWith(MockitoExtension.class)
    class Notifications {

        @Mock
        private Notifier notifier;

        @Mock
        private Member member;

        @Mock
        private Member otherMember;

        @Mock
        private BookCopy mockedCopy;

        private Book book;
        private BookCopy copy;
        private Reservation reservation;

        @BeforeEach
        void setUp() {
            book = new Book("111", "Le Petit Prince", 1943,
                    new Category("ROM", "Roman"), new Author("A1", "Antoine de Saint-Exupéry", 1900));
            copy = book.addCopy("C1");
            reservation = new Reservation("R1", member, book, CREATED_AT, notifier);
        }

        // --- Réservation satisfaite : un seul appel, au bon membre ---

        @Test
        void fulfillNotifiesReservingMemberExactlyOnce() {
            reservation.fulfill(copy);

            verify(notifier, times(1)).send(same(member),
                    eq("\"Le Petit Prince\" est disponible : l'exemplaire C1 vous est réservé."));
            verifyNoMoreInteractions(notifier);
        }

        @Test
        void fulfillNeverNotifiesAnotherMember() {
            Reservation otherReservation = new Reservation("R2", otherMember, book, CREATED_AT, notifier);
            BookCopy secondCopy = book.addCopy("C2");

            reservation.fulfill(copy);

            verify(notifier).send(same(member), contains("C1"));
            verify(notifier, never()).send(same(otherMember), anyString());

            otherReservation.fulfill(secondCopy);

            verify(notifier).send(same(otherMember), contains("C2"));
            verify(notifier, times(2)).send(any(), anyString());
        }

        @Test
        void notificationMessageNamesBookAndCopy() {
            ArgumentCaptor<String> message = ArgumentCaptor.forClass(String.class);

            reservation.fulfill(copy);

            verify(notifier).send(same(member), message.capture());
            assertEquals("\"Le Petit Prince\" est disponible : l'exemplaire C1 vous est réservé.", message.getValue());
        }

        @Test
        void fulfillWithMockedCopySetsItAsideBeforeNotifying() {
            when(mockedCopy.getBook()).thenReturn(book);
            when(mockedCopy.getCopyId()).thenReturn("C42");

            reservation.fulfill(mockedCopy);

            InOrder order = inOrder(mockedCopy, notifier);
            order.verify(mockedCopy).markReserved();
            order.verify(notifier).send(same(member), contains("l'exemplaire C42"));
            verifyNoMoreInteractions(notifier);
        }

        @Test
        void secondFulfillDoesNotNotifyAgain() {
            reservation.fulfill(copy);
            BookCopy secondCopy = book.addCopy("C2");

            assertThrows(IllegalStateException.class, () -> reservation.fulfill(secondCopy));

            verify(notifier, times(1)).send(same(member), anyString());
            verifyNoMoreInteractions(notifier);
        }

        // --- Autres cas : le notifier n'est jamais appelé ---

        @Test
        void creatingReservationDoesNotNotify() {
            new Reservation("R2", otherMember, book, CREATED_AT, notifier);

            verifyNoInteractions(notifier);
        }

        @Test
        void cancelDoesNotNotify() {
            reservation.cancel();

            verifyNoInteractions(notifier);
        }

        @Test
        void fulfillAfterCancelDoesNotNotify() {
            reservation.cancel();

            assertThrows(IllegalStateException.class, () -> reservation.fulfill(copy));

            verifyNoInteractions(notifier);
        }

        @Test
        void fulfillWithNullCopyDoesNotNotify() {
            assertThrows(IllegalArgumentException.class, () -> reservation.fulfill(null));

            verifyNoInteractions(notifier);
        }

        @Test
        void fulfillWithCopyOfAnotherBookDoesNotNotify() {
            Book otherBook = new Book("222", "Vol de nuit", 1931, book.getCategory(), book.getAuthors().getFirst());
            when(mockedCopy.getBook()).thenReturn(otherBook);
            when(mockedCopy.getCopyId()).thenReturn("C9");

            assertThrows(IllegalArgumentException.class, () -> reservation.fulfill(mockedCopy));

            verify(mockedCopy, never()).markReserved();
            verifyNoInteractions(notifier);
        }

        @Test
        void fulfillDoesNotNotifyWhenCopyCannotBeSetAside() {
            when(mockedCopy.getBook()).thenReturn(book);
            doThrow(new IllegalStateException("déjà empruntée")).when(mockedCopy).markReserved();

            assertThrows(IllegalStateException.class, () -> reservation.fulfill(mockedCopy));

            verifyNoInteractions(notifier);
        }

        @ParameterizedTest(name = "exemplaire {0} : aucune notification")
        @EnumSource(value = CopyStatus.class, mode = EnumSource.Mode.EXCLUDE, names = "AVAILABLE")
        void fulfillWithUnavailableCopyDoesNotNotify(CopyStatus status) {
            Fixtures.inStatus(copy, status);

            assertThrows(IllegalStateException.class, () -> reservation.fulfill(copy));

            verifyNoInteractions(notifier);
        }

        @Test
        void loanLifecycleWithoutReminderDoesNotNotify() {
            Loan loan = new Loan("L1", member, copy, LocalDate.of(2026, 1, 1),
                    new LoanPolicy(), new StandardFineCalculator(), notifier);

            loan.renew(LocalDate.of(2026, 1, 10));
            loan.isOverdue(LocalDate.of(2026, 3, 1));
            loan.close(LocalDate.of(2026, 3, 1));

            verifyNoInteractions(notifier);
        }
    }
}
