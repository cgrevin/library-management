# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project state

Early-stage Maven project (`com.example:library-management`). Code lives in the `com.example.library` package, using the standard Maven layout (`src/main/java`, `src/test/java`). `Book` holds a book's data and its borrowed state; `Library` manages a list of books. `Book.borrow()`/`returnBook()` throw `IllegalStateException` on invalid state changes, and `Library` delegates to them, adding `IllegalArgumentException` when an ISBN is not found. `Member` has a limit (`maxLoans`, strictly positive) shared by loans and reservations: borrowed + reserved books never exceed `maxLoans`, so the number of books a member can still reserve is `getRemainingCapacity()`. `Member.reserve(Book...)` is all-or-nothing. A book carries only a reserved flag (`Book.reserve()`/`cancelReservation()`), and `Book.borrow()` refuses a reserved book; `Member.borrow()` turns the member's own reservation into a loan. A book can be reserved while borrowed by someone else, and `Library.getAvailableBooks()` excludes reserved books. `Member` is not yet linked to `Library`. Each class has a matching JUnit 5 test class (`BookTest`, `LibraryTest`).

## Stack

- Java 25 (set via `maven.compiler.release`). A JDK 25 or later is required to build. Do not use APIs newer than JDK 25.
- JUnit Jupiter 5.10.1 (test scope), run by maven-surefire-plugin 3.2.2.
- There are no other dependencies and no linter or formatter is configured.

## Commands

Maven is not on the `PATH`. Call it by its full path: `C:\dev\apache-maven-3.10.3\bin\mvn.cmd` (in Git Bash: `/c/dev/apache-maven-3.10.3/bin/mvn`). The commands below write `mvn` for short.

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
& "C:\dev\apache-maven-3.10.3\bin\mvn.cmd" compile exec:java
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
