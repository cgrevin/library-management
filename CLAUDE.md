# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project state

Early-stage Maven project (`com.example:library-management`), standard Maven layout. The code implements the model in `docs/diagramme_classes_bibliotheque.png`. Invalid or unknown data throws `IllegalArgumentException`; an operation not allowed in the current state throws `IllegalStateException`.

Packages under `com.example.library` (main and test mirror each other):

- `model`: `Author`, `Category`, `Book`, `BookCopy`, `Member` and its subclasses, `Loan`, `Reservation`, `Fine` and the enums.
- `policy`: `LoanPolicy`, `FineCalculator`, `StandardFineCalculator`.
- `notification`: `Notifier`, `EmailNotifier`.
- `service`: `Library`, `Librarian`, `SearchCriteria`.
- root package: only `LibraryApp` (the `exec:java` main class).

Package-private members are used only inside their own package (e.g. `Fine`'s constructor by `Loan`, `Library.addCopy` by `Librarian`), so keep collaborating classes together. Tests live in the same package as the class they test, one `<Class>Test` per class (interfaces, enums and `LibraryApp` excepted), plus `service/LibraryScenarioTest` for end-to-end scenarios. Shared test helpers are in the test package `support`: `Fixtures` (`memberOfType`, `inStatus`), `ReferenceDelay`, `RecordingNotifier` (fake `Notifier`) and `MutableClock`.

Catalog: a `Book` has one or more `Author`s and one `Category`, and keeps both sides of these links in step (`Author.getBooks()`, `Category.getBooks()`). Its copies are created only through `Book.addCopy(copyId)` (composition) and removed by `removeCopy(copyId)` (refused if `BORROWED` or `RESERVED`); `availableCopies()` counts the `AVAILABLE` ones. Copy status is the only borrowed/reserved state: `BookCopy.markBorrowed()` requires `AVAILABLE`, `markReturned()` requires `BORROWED`, `markReserved()` requires `AVAILABLE`, `releaseReservation()` requires `RESERVED`, and `markLost()` works from any status except `LOST`.

Members: `Member` is abstract, with `RegularMember`, `StudentMember` (adds `school`) and `PremiumMember` (adds `subscriptionEnd`). Each subclass fixes its `maxLoans()` (3, 5 and 10) and its `getType()` (`MembershipType`). The constructor rejects a blank name and a blank email or one without `@`. A member knows its loans and reservations: `Loan` and `Reservation` register themselves with it in their constructors. Active loans plus pending reservations never exceed `maxLoans()` (`getRemainingCapacity()`, `canBorrow()`), and `unpaidFines()` sums the unpaid fines of its loans.

Loans: `LoanPolicy` (14 days, 2 renewals by default) computes due dates; `canBorrow(member)` defers to the member's own limit. A `Loan` marks its `BookCopy` borrowed when created. `renew(today)` adds the loan period to the due date and is refused (`IllegalStateException`) if the loan is closed, overdue or already renewed the maximum number of times. `isOverdue(date)` is true only for an active loan after its due date. `close(returnDate)` records the return, frees the copy and, if late, creates the loan's `Fine` (composition, 0..1). Methods that depend on the date take it as a parameter, never `LocalDate.now()`. Money is `BigDecimal` with 2 decimals (`RoundingMode.HALF_EVEN`), never `double`. `FineCalculator.compute(daysLate)` is the strategy; `StandardFineCalculator` charges 0.20 per day, capped at 10.00. `LoanStatus.OVERDUE` and `LOST` are not used yet.

Notifications and reservations: `Notifier.send(member, message)` is injected through the constructor of the classes that notify (`Loan.sendDueReminder(today)`, `Reservation.fulfill(copy)`), never created inside them. `EmailNotifier` only prints a simulated email to a `PrintStream` (`System.out` by default) and sends nothing. Tests use the fake `support.RecordingNotifier` or a Mockito mock. A `Reservation` targets a `Book`; it is active until `cancel()` or `fulfill(copy)`, both refused once it is no longer active. `fulfill` requires an `AVAILABLE` copy of that book, moves it to `RESERVED` and notifies the member; `collect()` then releases the copy so the member can borrow it. A reservation is pending (counts against the member's limit) while it waits for a copy or its copy is set aside and not yet collected.

Library: `Library` is constructed with a `LoanPolicy`, a `FineCalculator`, a `Notifier` and a `java.time.Clock` (`today()` = `LocalDate.now(clock)`; tests use `Clock.fixed(...)`, or `support.MutableClock` to move time forward). It aggregates books (unique ISBN, unique copy ids across the catalog) and members (unique id), and owns the loans and reservations it creates, with generated ids `L1`, `R1`, `C1`. `borrow(isbn, memberId)` lends the copy set aside for this member if there is one (even at full capacity, since the reservation becomes the loan), otherwise the first `AVAILABLE` copy. `giveBack(copyId)` closes the loan at today's date, returns the fine if late, and gives the copy to the oldest waiting reservation of that book. `reserve(isbn, memberId)` is only for a book with no `AVAILABLE` copy (otherwise it is refused: borrow it instead); the reservation then waits. `renew(copyId)` renews the active loan of that copy at today's date, and is refused while a reservation is waiting for the book. Borrowing and reserving are refused when the member has unpaid fines or has reached the limit. A member may borrow several copies of the same book (each counts against the limit), but may not reserve a book they already borrow, nor reserve the same book twice. `search(SearchCriteria)` filters by partial title or author (case-insensitive), category code and availability. `Librarian` works in one library: `addCopy(book)` (unique id, then offered to waiting reservations), `removeCopy(copyId)` and `collectFine(fine)` (only fines of its library).

## Stack

- Java 25 (set via `maven.compiler.release`). A JDK 25 or later is required to build. Do not use APIs newer than JDK 25.
- JUnit Jupiter 5.10.1 (test scope), run by maven-surefire-plugin 3.2.2.
- Mockito 5.20.0 (`mockito-junit-jupiter`, test scope) for mocks (`@ExtendWith(MockitoExtension.class)`, `@Mock`). Surefire loads `mockito-core` as a Java agent (`-javaagent` in `argLine`, path supplied by `maven-dependency-plugin:properties`): this avoids the self-attach warning on recent JDKs. Keep this setup when changing the Surefire configuration.
- There are no other dependencies and no linter or formatter is configured.

## Commands

```bash
mvn compile                                   # compile main sources
mvn test                                      # run all tests
mvn test -Dtest=ClassNameTest                 # run one test class
mvn test -Dtest=ClassNameTest#methodName      # run one test method
mvn package                                   # build the jar into target/
mvn clean                                     # delete target/
mvn clean test                                # delete target/ and run all tests
mvn compile exec:java                         # run LibraryApp (exec-maven-plugin)
```

### Accented characters in console output (Windows)

On Windows, the accents printed by `exec:java` come out garbled (`ajout�s`). The code is not at fault: Java writes stdout in the system code page. `chcp 65001` alone does not fix it. In PowerShell, set both the console and the JVM to UTF-8 before running:

```powershell
[Console]::OutputEncoding = [Text.Encoding]::UTF8
$env:MAVEN_OPTS = '-Dstdout.encoding=UTF-8'
mvn compile exec:java
```

`stdout.encoding` is supported by the JDK 25 this project targets.

## Commits

Commit messages follow the [Conventional Commits](https://www.conventionalcommits.org/) format:

```
<type>(<scope>): <description>

<optional body>

<optional footers>
```

- `type` is one of `feat`, `fix`, `docs`, `style`, `refactor`, `perf`, `test`, `build`, `ci`, `chore`, `revert`.
- `scope` is optional and names the area changed, e.g. `book`, `library`, `member`, `pom`.
- The description is in French, in the present tense (`ajoute`, `corrige`), starts with a lowercase letter and has no final period, e.g. `feat(member): ajoute la réservation de livres`.
- A breaking change adds `!` after the type or scope (`feat(book)!: ...`) and a `BREAKING CHANGE:` footer explaining it.
- One commit per logical change: do not mix, for example, a feature and an unrelated documentation fix.
