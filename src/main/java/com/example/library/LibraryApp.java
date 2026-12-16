package com.example.library;

import com.example.library.model.Author;
import com.example.library.model.Book;
import com.example.library.model.BookCopy;
import com.example.library.model.Category;
import com.example.library.model.Fine;
import com.example.library.model.Loan;
import com.example.library.model.Member;
import com.example.library.model.PremiumMember;
import com.example.library.model.Reservation;
import com.example.library.model.StudentMember;
import com.example.library.notification.EmailNotifier;
import com.example.library.policy.LoanPolicy;
import com.example.library.policy.StandardFineCalculator;
import com.example.library.service.Librarian;
import com.example.library.service.Library;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.function.Supplier;

/**
 * Démonstration du scénario complet : 3 livres, dont « Le Petit Prince » en 2 exemplaires ; un
 * membre Student emprunte les 2 exemplaires, un membre Premium réserve, le Student rend un
 * exemplaire avec 5 jours de retard (amende 1,00), le Premium est notifié puis emprunte.
 * L'état de la bibliothèque est affiché après chaque étape.
 */
public class LibraryApp {

    /** Horloge de démonstration que l'on fait avancer pour simuler le passage du temps. */
    private static final class DemoClock extends Clock {
        private Instant now = Instant.parse("2026-01-05T10:00:00Z");

        void advanceDays(long days) {
            now = now.plus(Duration.ofDays(days));
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(now, zone);
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private final DemoClock clock = new DemoClock();
    private final Library library = new Library(new LoanPolicy(), new StandardFineCalculator(),
            new EmailNotifier("smtp.bibliotheque.example"), clock);
    private final Librarian clerk = new Librarian("B1", "Claire", library);
    private final LocalDate day0 = library.today();
    private final List<Book> books;
    private final List<Member> members;

    private LibraryApp() {
        Category roman = new Category("ROM", "Roman");
        Author saintExupery = new Author("A1", "Antoine de Saint-Exupéry", 1900);
        Author camus = new Author("A2", "Albert Camus", 1913);
        Book petitPrince = new Book("111", "Le Petit Prince", 1943, roman, saintExupery);
        Book volDeNuit = new Book("222", "Vol de nuit", 1931, roman, saintExupery);
        Book peste = new Book("444", "La Peste", 1947, roman, camus);
        books = List.of(petitPrince, volDeNuit, peste);
        for (Book book : books) {
            library.addBook(book);
        }
        clerk.addCopy(petitPrince);
        clerk.addCopy(petitPrince);
        clerk.addCopy(volDeNuit);
        clerk.addCopy(peste);

        members = List.of(
                new StudentMember("S1", "Sam", "sam@example.com", "INSA Lyon"),
                new PremiumMember("P1", "Paula", "paula@example.com", LocalDate.of(2027, 6, 30)));
        for (Member member : members) {
            library.registerMember(member);
        }
    }

    public static void main(String[] args) {
        new LibraryApp().run();
    }

    private void run() {
        step("Étape 0 : la bibliothèque est prête");
        printState();

        step("Étape 1 : Sam (Student) emprunte les deux exemplaires du « Petit Prince »");
        Loan loan1 = library.borrow("111", "S1");
        Loan loan2 = library.borrow("111", "S1");
        say("Sam emprunte " + loan1.getCopy().getCopyId() + ", à rendre le " + loan1.getDueDate());
        say("Sam emprunte " + loan2.getCopy().getCopyId() + ", à rendre le " + loan2.getDueDate());
        printState();

        step("Étape 2 : Paula (Premium) ne peut pas emprunter, elle réserve");
        attempt("Paula tente d'emprunter « Le Petit Prince »", () -> library.borrow("111", "P1"));
        Reservation reservation = library.reserve("111", "P1");
        say("Paula réserve « Le Petit Prince » (" + reservation.getId() + ", en attente)");
        printState();

        clock.advanceDays(19);
        step("Étape 3 : Sam rend un exemplaire avec 5 jours de retard");
        say("Emprunts en retard : " + library.getOverdueLoans().stream().map(Loan::getId).toList());
        say("Sam rend " + loan1.getCopy().getCopyId() + " (échéance " + loan1.getDueDate() + ") :");
        // La notification à Paula est affichée par l'EmailNotifier pendant ce retour.
        Fine fine = library.giveBack(loan1.getCopy().getCopyId()).orElseThrow();
        say("Amende pour Sam : " + fine.getAmount() + " (" + fine.getDaysLate() + " jours de retard, "
                + (fine.isPaid() ? "payée" : "non payée") + ")");
        say("L'exemplaire " + loan1.getCopy().getCopyId() + " est mis de côté pour Paula : "
                + reservation.getFulfilledBy().map(BookCopy::getStatus).orElseThrow());
        printState();

        step("Étape 4 : Paula a été notifiée ; Sam, qui doit une amende, ne peut plus emprunter");
        attempt("Sam tente d'emprunter « Vol de nuit »", () -> library.borrow("222", "S1"));

        step("Étape 5 : Paula emprunte l'exemplaire mis de côté");
        Loan premiumLoan = library.borrow("111", "P1");
        say("Paula emprunte " + premiumLoan.getCopy().getCopyId() + ", à rendre le " + premiumLoan.getDueDate()
                + " (réservation retirée : " + reservation.isCollected() + ")");
        printState();
    }

    private void step(String title) {
        System.out.println();
        System.out.println("=== " + title + " (jour " + (library.today().toEpochDay() - day0.toEpochDay())
                + ", " + library.today() + ") ===");
    }

    private static void say(String line) {
        System.out.println("  " + line);
    }

    private static void attempt(String action, Supplier<?> operation) {
        try {
            operation.get();
            say(action + " : accepté");
        } catch (IllegalStateException | IllegalArgumentException e) {
            say(action + " : refusé (" + e.getMessage() + ")");
        }
    }

    private void printState() {
        say("Livres :");
        for (Book book : books) {
            String copies = book.getCopies().stream()
                    .map(copy -> copy.getCopyId() + "=" + copy.getStatus())
                    .toList().toString();
            say("  " + book.getTitle() + " : " + book.availableCopies() + " disponible(s) " + copies);
        }
        say("Membres :");
        for (Member member : members) {
            say("  " + member.getName() + " (" + member.getType() + ") : "
                    + member.getActiveLoans().size() + " emprunt(s), "
                    + member.getPendingReservations().size() + " réservation(s), "
                    + "capacité restante " + member.getRemainingCapacity() + "/" + member.maxLoans()
                    + ", amendes impayées " + member.unpaidFines());
        }
        say("Emprunts en cours : " + library.getActiveLoans().stream()
                .map(loan -> loan.getId() + " " + loan.getMember().getName() + "/" + loan.getCopy().getCopyId()
                        + " " + loan.getStatus() + (loan.isOverdue(library.today()) ? " EN RETARD" : ""))
                .toList());
    }
}
