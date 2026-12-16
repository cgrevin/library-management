package com.example.library.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.library.support.Fixtures;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class BookTest {

    private Category roman;
    private Author saintExupery;
    private Book book;

    @BeforeEach
    void setUp() {
        roman = new Category("ROM", "Roman");
        saintExupery = new Author("A001", "Antoine de Saint-Exupéry", 1900);
        book = new Book("978-2070612758", "Le Petit Prince", 1943, roman, saintExupery);
    }

    // --- Construction ---

    @Test
    void constructorSetsAllFields() {
        assertEquals("978-2070612758", book.getIsbn());
        assertEquals("Le Petit Prince", book.getTitle());
        assertEquals(1943, book.getPublicationYear());
        assertSame(roman, book.getCategory());
        assertEquals(List.of(saintExupery), book.getAuthors());
        assertTrue(book.getCopies().isEmpty());
    }

    @Test
    void constructorRegistersBookWithAuthorsAndCategory() {
        assertEquals(List.of(book), saintExupery.getBooks());
        assertEquals(List.of(book), roman.getBooks());
    }

    @Test
    void constructorAcceptsSeveralAuthors() {
        Author other = new Author("A002", "Autre Auteur", 1950);

        Book coWritten = new Book("111", "Collectif", 2000, roman, saintExupery, other);

        assertEquals(List.of(saintExupery, other), coWritten.getAuthors());
        assertTrue(other.getBooks().contains(coWritten));
    }

    @Test
    void constructorWithoutAuthorThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> new Book("111", "Titre", 2000, roman));
    }

    @Test
    void constructorWithNullAuthorThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class,
                () -> new Book("111", "Titre", 2000, roman, saintExupery, null));
    }

    @Test
    void constructorWithDuplicateAuthorThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class,
                () -> new Book("111", "Titre", 2000, roman, saintExupery, saintExupery));
    }

    @Test
    void constructorWithNullCategoryThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> new Book("111", "Titre", 2000, null, saintExupery));
    }

    @ParameterizedTest(name = "création valide : {0} / {1} / {2}")
    @CsvSource({
        "978-2070612758, Le Petit Prince,            1943",
        "111,            'Guerre et paix, tome 1',   1869",
        "X,              A,                          0",
    })
    void constructorAcceptsValidData(String isbn, String title, int year) {
        Book created = new Book(isbn, title, year, roman, saintExupery);

        assertEquals(isbn, created.getIsbn());
        assertEquals(title, created.getTitle());
        assertEquals(year, created.getPublicationYear());
        assertEquals(0, created.availableCopies());
    }

    @ParameterizedTest(name = "création refusée : isbn [{0}], titre [{1}]")
    @CsvSource(value = {
        "NULL,  Titre",
        "'',    Titre",
        "'   ', Titre",
        "111,   NULL",
        "111,   ''",
        "111,   '   '",
    }, nullValues = "NULL")
    void constructorWithBlankIsbnOrTitleThrowsIllegalArgumentException(String isbn, String title) {
        assertThrows(IllegalArgumentException.class, () -> new Book(isbn, title, 2000, roman, saintExupery));
        assertEquals(List.of(book), roman.getBooks());
    }

    @Test
    void invalidBookIsNotRegisteredWithAuthorOrCategory() {
        assertThrows(IllegalArgumentException.class,
                () -> new Book("", "Titre", 2000, roman, saintExupery));

        assertEquals(List.of(book), saintExupery.getBooks());
        assertEquals(List.of(book), roman.getBooks());
    }

    // --- Auteurs ---

    @Test
    void addAuthorLinksBothSides() {
        Author other = new Author("A002", "Autre Auteur", 1950);

        book.addAuthor(other);

        assertEquals(List.of(saintExupery, other), book.getAuthors());
        assertEquals(List.of(book), other.getBooks());
    }

    @Test
    void addNullAuthorThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> book.addAuthor(null));
    }

    @Test
    void addSameAuthorTwiceThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> book.addAuthor(saintExupery));
        assertEquals(1, book.getAuthors().size());
    }

    @Test
    void authorsListCannotBeModifiedFromOutside() {
        assertThrows(UnsupportedOperationException.class, () -> book.getAuthors().clear());
    }

    // --- Exemplaires ---

    @Test
    void addCopyCreatesAvailableCopyOfThisBook() {
        BookCopy copy = book.addCopy("C1");

        assertSame(book, copy.getBook());
        assertEquals(CopyStatus.AVAILABLE, copy.getStatus());
        assertEquals(List.of(copy), book.getCopies());
    }

    @Test
    void addCopyWithDuplicateIdThrowsIllegalArgumentException() {
        book.addCopy("C1");

        assertThrows(IllegalArgumentException.class, () -> book.addCopy("C1"));
        assertEquals(1, book.getCopies().size());
    }


    @Test
    void getCopyReturnsMatchingCopy() {
        book.addCopy("C1");
        BookCopy c2 = book.addCopy("C2");

        assertSame(c2, book.getCopy("C2"));
    }

    @Test
    void getCopyUnknownThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> book.getCopy("C9"));
    }

    @Test
    void copiesListCannotBeModifiedFromOutside() {
        book.addCopy("C1");

        assertThrows(UnsupportedOperationException.class, () -> book.getCopies().clear());
    }

    @ParameterizedTest(name = "{0} exemplaire(s), {1} emprunté(s), {2} perdu(s) -> {3} disponible(s)")
    @CsvSource({
        "0, 0, 0, 0",
        "1, 0, 0, 1",
        "1, 1, 0, 0",
        "1, 0, 1, 0",
        "3, 0, 0, 3",
        "3, 1, 0, 2",
        "4, 1, 1, 2",
        "4, 2, 2, 0",
    })
    void availableCopiesCountsOnlyAvailableOnes(int total, int borrowed, int lost, int expected) {
        for (int i = 0; i < total; i++) {
            BookCopy copy = book.addCopy("C" + i);
            if (i < borrowed) {
                copy.markBorrowed();
            } else if (i < borrowed + lost) {
                copy.markLost();
            }
        }

        assertEquals(total, book.getCopies().size());
        assertEquals(expected, book.availableCopies());
    }

    @ParameterizedTest(name = "un exemplaire {0} n'est pas compté")
    @EnumSource(value = CopyStatus.class, mode = EnumSource.Mode.EXCLUDE, names = "AVAILABLE")
    void availableCopiesIgnoresCopyInStatus(CopyStatus status) {
        book.addCopy("C1");
        Fixtures.inStatus(book.addCopy("C2"), status);

        assertEquals(1, book.availableCopies());
    }

    @Test
    void availableCopiesIncreasesWhenCopyIsReturned() {
        BookCopy copy = book.addCopy("C1");
        copy.markBorrowed();

        copy.markReturned();

        assertEquals(1, book.availableCopies());
    }

    @Test
    void toStringContainsMainFields() {
        book.addCopy("C1");

        String text = book.toString();

        assertTrue(text.contains("978-2070612758"));
        assertTrue(text.contains("Le Petit Prince"));
        assertTrue(text.contains("Antoine de Saint-Exupéry"));
        assertTrue(text.contains("Roman"));
        assertTrue(text.contains("1943"));
        assertTrue(text.contains("availableCopies=1"));
    }

    // --- Retrait d'exemplaires ---

    @ParameterizedTest(name = "exemplaire {0} retiré")
    @EnumSource(value = CopyStatus.class, names = {"AVAILABLE", "LOST"})
    void removeCopyAllowedWhenAvailableOrLost(CopyStatus status) {
        BookCopy copy = Fixtures.inStatus(book.addCopy("C1"), status);
        book.addCopy("C2");

        assertSame(copy, book.removeCopy("C1"));

        assertEquals(List.of("C2"), book.getCopies().stream().map(BookCopy::getCopyId).toList());
    }

    @ParameterizedTest(name = "exemplaire {0} : retrait refusé")
    @EnumSource(value = CopyStatus.class, names = {"BORROWED", "RESERVED"})
    void removeCopyRefusedWhenBorrowedOrReserved(CopyStatus status) {
        Fixtures.inStatus(book.addCopy("C1"), status);

        assertThrows(IllegalStateException.class, () -> book.removeCopy("C1"));
        assertEquals(1, book.getCopies().size());
    }

    @Test
    void removeUnknownCopyThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> book.removeCopy("C9"));
    }
}
