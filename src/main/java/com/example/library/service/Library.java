package com.example.library.service;

import com.example.library.model.Book;
import com.example.library.model.BookCopy;
import com.example.library.model.CopyStatus;
import com.example.library.model.Fine;
import com.example.library.model.Loan;
import com.example.library.model.LoanStatus;
import com.example.library.model.Member;
import com.example.library.model.Reservation;
import com.example.library.notification.Notifier;
import com.example.library.policy.FineCalculator;
import com.example.library.policy.LoanPolicy;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Point d'entrée de la bibliothèque : catalogue (agrégation de {@link Book}), membres (agrégation
 * de {@link Member}), emprunts et réservations. Elle applique la {@link LoanPolicy} et transmet
 * le {@link FineCalculator} et le {@link Notifier} aux emprunts et réservations qu'elle crée.
 * La date du jour vient de l'horloge injectée ({@link Clock}).
 * <p>
 * Règles appliquées :
 * <ul>
 *   <li>un membre ayant des amendes impayées ne peut ni emprunter ni réserver ;</li>
 *   <li>emprunts en cours + réservations en attente ne dépassent pas {@link Member#maxLoans()} ;</li>
 *   <li>un membre peut emprunter plusieurs exemplaires d'un même livre (chacun compte dans sa limite),
 *       mais ne peut pas réserver un livre qu'il emprunte déjà, ni réserver deux fois le même ;</li>
 *   <li>on ne réserve qu'un livre dont aucun exemplaire n'est disponible (sinon, on l'emprunte) ;</li>
 *   <li>l'exemplaire mis de côté pour un membre n'est empruntable que par lui, même s'il a atteint sa limite ;</li>
 *   <li>un exemplaire qui devient disponible (retour, ajout) est attribué à la plus ancienne réservation en attente
 *       du livre, et le membre est prévenu ;</li>
 *   <li>un emprunt ne peut pas être renouvelé si une réservation attend ce livre.</li>
 * </ul>
 */
public class Library {

    /** Nombre de jours avant l'échéance à partir duquel un rappel est envoyé. */
    public static final int REMINDER_DAYS_BEFORE_DUE = 3;

    private final LoanPolicy policy;
    private final FineCalculator fineCalculator;
    private final Notifier notifier;
    private final Clock clock;

    private final List<Book> books = new ArrayList<>();
    private final Map<String, Member> members = new LinkedHashMap<>();
    private final List<Loan> loans = new ArrayList<>();
    private final List<Reservation> reservations = new ArrayList<>();
    private final List<Librarian> librarians = new ArrayList<>();
    private int loanSequence;
    private int reservationSequence;
    private int copySequence;

    /** @throws IllegalArgumentException si une dépendance est absente */
    public Library(LoanPolicy policy, FineCalculator fineCalculator, Notifier notifier, Clock clock) {
        if (policy == null) {
            throw new IllegalArgumentException("La politique de prêt est obligatoire.");
        }
        if (fineCalculator == null) {
            throw new IllegalArgumentException("Le calculateur d'amende est obligatoire.");
        }
        if (notifier == null) {
            throw new IllegalArgumentException("Le service de notification est obligatoire.");
        }
        if (clock == null) {
            throw new IllegalArgumentException("L'horloge est obligatoire.");
        }
        this.policy = policy;
        this.fineCalculator = fineCalculator;
        this.notifier = notifier;
        this.clock = clock;
    }

    /** Date du jour selon l'horloge injectée. */
    public LocalDate today() {
        return LocalDate.now(clock);
    }

    // --- Catalogue ---

    /**
     * @throws IllegalArgumentException si le livre est absent, si son ISBN est déjà au catalogue
     *                                  ou si l'un de ses exemplaires a un identifiant déjà utilisé
     */
    public void addBook(Book book) {
        if (book == null) {
            throw new IllegalArgumentException("Le livre ne peut pas être null.");
        }
        if (books.stream().anyMatch(b -> b.getIsbn().equals(book.getIsbn()))) {
            throw new IllegalArgumentException("Un livre d'ISBN " + book.getIsbn() + " est déjà au catalogue.");
        }
        for (BookCopy copy : book.getCopies()) {
            if (findCopyOrEmpty(copy.getCopyId()).isPresent()) {
                throw new IllegalArgumentException("L'exemplaire " + copy.getCopyId() + " existe déjà au catalogue.");
            }
        }
        books.add(book);
    }

    /** @throws IllegalArgumentException si aucun livre n'a cet ISBN */
    public Book findByIsbn(String isbn) {
        return books.stream()
                .filter(book -> book.getIsbn().equals(isbn))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Aucun livre avec l'ISBN " + isbn + "."));
    }

    /** @throws IllegalArgumentException si aucun exemplaire du catalogue n'a cet identifiant */
    public BookCopy findCopy(String copyId) {
        return findCopyOrEmpty(copyId)
                .orElseThrow(() -> new IllegalArgumentException("Aucun exemplaire " + copyId + " au catalogue."));
    }

    /** Livres répondant à tous les critères renseignés, dans l'ordre du catalogue. */
    public List<Book> search(SearchCriteria criteria) {
        if (criteria == null) {
            throw new IllegalArgumentException("Les critères de recherche sont obligatoires.");
        }
        return books.stream().filter(criteria::matches).toList();
    }

    public List<Book> getBooks() {
        return List.copyOf(books);
    }

    public int getTotalBooks() {
        return books.size();
    }

    /** Livres ayant au moins un exemplaire disponible. */
    public List<Book> getAvailableBooks() {
        return search(SearchCriteria.all().onlyAvailable());
    }

    // --- Membres ---

    /** @throws IllegalArgumentException si le membre est absent, sans identifiant ou déjà inscrit */
    public void registerMember(Member member) {
        if (member == null) {
            throw new IllegalArgumentException("Le membre ne peut pas être null.");
        }
        if (member.getId() == null || member.getId().isBlank()) {
            throw new IllegalArgumentException("Le membre doit avoir un identifiant.");
        }
        if (members.containsKey(member.getId())) {
            throw new IllegalArgumentException("Un membre d'identifiant " + member.getId() + " est déjà inscrit.");
        }
        members.put(member.getId(), member);
    }

    /** @throws IllegalArgumentException si aucun membre inscrit n'a cet identifiant */
    public Member findMember(String memberId) {
        Member member = memberId == null ? null : members.get(memberId);
        if (member == null) {
            throw new IllegalArgumentException("Aucun membre inscrit avec l'identifiant " + memberId + ".");
        }
        return member;
    }

    public List<Member> getMembers() {
        return List.copyOf(members.values());
    }

    public List<Librarian> getLibrarians() {
        return List.copyOf(librarians);
    }

    // --- Emprunts ---

    /**
     * Prête au membre un exemplaire du livre : celui mis de côté pour lui s'il en a un,
     * sinon le premier exemplaire disponible. L'échéance suit la {@link LoanPolicy}.
     *
     * @throws IllegalArgumentException si le livre ou le membre est inconnu
     * @throws IllegalStateException    si le membre a des amendes impayées, a atteint sa limite,
     *                                  ou si aucun exemplaire n'est disponible
     */
    public Loan borrow(String isbn, String memberId) {
        Book book = findByIsbn(isbn);
        Member member = findMember(memberId);
        requireNoUnpaidFines(member);

        Optional<Reservation> setAside = member.getPendingReservations().stream()
                .filter(r -> r.getBook() == book && r.isFulfilled())
                .findFirst();
        if (setAside.isPresent()) {
            // La réservation devient un emprunt : pas de place supplémentaire consommée.
            return createLoan(member, setAside.get().collect());
        }

        if (member.getPendingReservations().stream().anyMatch(r -> r.getBook() == book)) {
            throw new IllegalStateException("La réservation de " + member.getName() + " pour \""
                    + book.getTitle() + "\" attend encore un exemplaire.");
        }
        if (!policy.canBorrow(member)) {
            throw new IllegalStateException(member.getName() + " a atteint sa limite de " + member.maxLoans()
                    + " emprunt(s) et réservation(s).");
        }
        BookCopy copy = book.getCopies().stream()
                .filter(c -> c.getStatus() == CopyStatus.AVAILABLE)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "Aucun exemplaire de \"" + book.getTitle() + "\" n'est disponible : il peut être réservé."));
        return createLoan(member, copy);
    }

    /**
     * Enregistre le retour d'un exemplaire à la date du jour. L'exemplaire est ensuite attribué
     * à la plus ancienne réservation en attente du livre, s'il y en a une.
     *
     * @return l'amende générée si le retour est en retard
     * @throws IllegalArgumentException si l'exemplaire est inconnu
     * @throws IllegalStateException    si l'exemplaire n'est pas emprunté
     */
    public Optional<Fine> giveBack(String copyId) {
        BookCopy copy = findCopy(copyId);
        Loan loan = activeLoanOf(copy);
        Optional<Fine> fine = loan.close(today());
        offerToWaitingReservation(copy);
        return fine;
    }

    /**
     * Renouvelle l'emprunt en cours de l'exemplaire, à la date du jour.
     *
     * @return l'emprunt renouvelé
     * @throws IllegalArgumentException si l'exemplaire est inconnu
     * @throws IllegalStateException    si l'exemplaire n'est pas emprunté, si une réservation attend ce livre,
     *                                  ou si {@link Loan#renew(LocalDate)} le refuse (retard, maximum atteint)
     */
    public Loan renew(String copyId) {
        BookCopy copy = findCopy(copyId);
        Loan loan = activeLoanOf(copy);
        if (reservations.stream().anyMatch(r -> r.isActive() && r.getBook() == copy.getBook())) {
            throw new IllegalStateException("\"" + copy.getBook().getTitle()
                    + "\" est réservé par un autre membre : renouvellement refusé.");
        }
        loan.renew(today());
        return loan;
    }

    public List<Loan> getLoans() {
        return List.copyOf(loans);
    }

    public List<Loan> getActiveLoans() {
        return loans.stream().filter(loan -> loan.getStatus() == LoanStatus.ACTIVE).toList();
    }

    /** Emprunts en cours dont l'échéance est dépassée à la date du jour. */
    public List<Loan> getOverdueLoans() {
        LocalDate today = today();
        return loans.stream().filter(loan -> loan.isOverdue(today)).toList();
    }

    /**
     * Envoie, pour chaque emprunt actif dont l'exemplaire n'est pas perdu, un rappel si l'échéance tombe
     * dans 0 à {@value #REMINDER_DAYS_BEFORE_DUE} jours, ou un avis de retard avec l'amende due à ce jour.
     * Sans mémoire entre les appels. Un envoi qui échoue (exception du {@link Notifier}) n'interrompt pas
     * les suivants et n'est pas compté. Une erreur de construction du message (par exemple du
     * {@link FineCalculator}) n'est pas un échec d'envoi : elle est propagée.
     *
     * @return le nombre de messages envoyés avec succès
     */
    public int sendDueReminders() {
        LocalDate today = today();
        int sent = 0;
        for (Loan loan : loans) {
            if (loan.getStatus() != LoanStatus.ACTIVE || loan.getCopy().getStatus() == CopyStatus.LOST) {
                continue;
            }
            long daysLeft = ChronoUnit.DAYS.between(today, loan.getDueDate());
            boolean dueSoon = daysLeft >= 0 && daysLeft <= REMINDER_DAYS_BEFORE_DUE;
            if (!dueSoon && !loan.isOverdue(today)) {
                continue;
            }
            // Construit hors du try : une erreur de calcul ou d'état n'est pas un échec d'envoi.
            String message = loan.dueReminderMessage(today);
            try {
                notifier.send(loan.getMember(), message);
                sent++;
            } catch (RuntimeException e) {
                // Échec d'envoi : emprunt non compté, on passe au suivant sans rien journaliser.
            }
        }
        return sent;
    }

    // --- Réservations ---

    /**
     * Réserve un livre dont aucun exemplaire n'est disponible. La réservation attend un retour
     * ou un ajout d'exemplaire ; le membre sera alors prévenu.
     *
     * @throws IllegalArgumentException si le livre ou le membre est inconnu
     * @throws IllegalStateException    si un exemplaire est disponible, si le membre a des amendes impayées,
     *                                  a atteint sa limite, emprunte déjà ce livre ou l'a déjà réservé
     */
    public Reservation reserve(String isbn, String memberId) {
        Book book = findByIsbn(isbn);
        Member member = findMember(memberId);
        requireNoUnpaidFines(member);
        requireNotBorrowing(member, book);
        if (member.getPendingReservations().stream().anyMatch(r -> r.getBook() == book)) {
            throw new IllegalStateException(member.getName() + " a déjà réservé \"" + book.getTitle() + "\".");
        }
        if (book.availableCopies() > 0) {
            throw new IllegalStateException("Un exemplaire de \"" + book.getTitle()
                    + "\" est disponible : il peut être emprunté directement.");
        }
        if (member.getRemainingCapacity() <= 0) {
            throw new IllegalStateException(member.getName() + " a atteint sa limite de " + member.maxLoans()
                    + " emprunt(s) et réservation(s).");
        }
        Reservation reservation = new Reservation(
                "R" + (++reservationSequence), member, book, today(), notifier);
        reservations.add(reservation);
        return reservation;
    }

    public List<Reservation> getReservations() {
        return List.copyOf(reservations);
    }

    // --- Opérations des bibliothécaires ---

    void addLibrarian(Librarian librarian) {
        librarians.add(librarian);
    }

    /** Crée un exemplaire d'identifiant unique dans le catalogue, puis le propose aux réservations en attente. */
    BookCopy addCopy(Book book) {
        requireInCatalog(book);
        String copyId;
        do {
            copyId = "C" + (++copySequence);
        } while (findCopyOrEmpty(copyId).isPresent());
        BookCopy copy = book.addCopy(copyId);
        offerToWaitingReservation(copy);
        return copy;
    }

    BookCopy removeCopy(String copyId) {
        return findCopy(copyId).getBook().removeCopy(copyId);
    }

    boolean ownsFine(Fine fine) {
        return loans.stream().anyMatch(loan -> loan.getFine().filter(f -> f == fine).isPresent());
    }

    // --- Outils internes ---

    private Loan createLoan(Member member, BookCopy copy) {
        Loan loan = new Loan("L" + (++loanSequence), member, copy, today(), policy, fineCalculator, notifier);
        loans.add(loan);
        return loan;
    }

    private Loan activeLoanOf(BookCopy copy) {
        return loans.stream()
                .filter(l -> l.getCopy() == copy && l.getStatus() == LoanStatus.ACTIVE)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "L'exemplaire " + copy.getCopyId() + " n'est pas emprunté."));
    }

    private void offerToWaitingReservation(BookCopy copy) {
        if (copy.getStatus() != CopyStatus.AVAILABLE) {
            return;
        }
        reservations.stream()
                .filter(r -> r.isActive() && r.getBook() == copy.getBook())
                .findFirst()
                .ifPresent(r -> r.fulfill(copy));
    }

    private void requireInCatalog(Book book) {
        if (book == null || !books.contains(book)) {
            throw new IllegalArgumentException("Le livre n'est pas au catalogue de la bibliothèque.");
        }
    }

    private static void requireNoUnpaidFines(Member member) {
        if (member.unpaidFines().signum() > 0) {
            throw new IllegalStateException(member.getName() + " a " + member.unpaidFines()
                    + " d'amende(s) impayée(s).");
        }
    }

    private static void requireNotBorrowing(Member member, Book book) {
        if (member.getActiveLoans().stream().anyMatch(loan -> loan.getCopy().getBook() == book)) {
            throw new IllegalStateException(member.getName() + " emprunte déjà \"" + book.getTitle() + "\".");
        }
    }

    private Optional<BookCopy> findCopyOrEmpty(String copyId) {
        return books.stream()
                .flatMap(book -> book.getCopies().stream())
                .filter(copy -> copy.getCopyId().equals(copyId))
                .findFirst();
    }
}
