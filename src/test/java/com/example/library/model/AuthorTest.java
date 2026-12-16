package com.example.library.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class AuthorTest {

    private final Author camus = new Author("A001", "Albert Camus", 1913);

    @Test
    void constructorSetsAllFields() {
        assertEquals("A001", camus.getId());
        assertEquals("Albert Camus", camus.getName());
        assertEquals(1913, camus.getBirthYear());
        assertTrue(camus.getBooks().isEmpty());
    }

    @ParameterizedTest(name = "création valide : {0} / {1} / {2}")
    @CsvSource({
        "A001, Albert Camus,              1913",
        "A002, 'Dumas, Alexandre',        1802",
        "X,    Homère,                    -800",
    })
    void constructorAcceptsValidData(String id, String name, int birthYear) {
        Author author = new Author(id, name, birthYear);

        assertEquals(id, author.getId());
        assertEquals(name, author.getName());
        assertEquals(birthYear, author.getBirthYear());
    }

    @ParameterizedTest(name = "création refusée : id [{0}], nom [{1}]")
    @CsvSource(value = {
        "NULL,  Nom",
        "'',    Nom",
        "'   ', Nom",
        "A002,  NULL",
        "A002,  ''",
        "A002,  '   '",
    }, nullValues = "NULL")
    void constructorWithBlankIdOrNameThrowsIllegalArgumentException(String id, String name) {
        assertThrows(IllegalArgumentException.class, () -> new Author(id, name, 1900));
    }

    @Test
    void getBooksListsBooksWrittenByAuthor() {
        Category roman = new Category("ROM", "Roman");
        Book peste = new Book("111", "La Peste", 1947, roman, camus);
        Book etranger = new Book("222", "L'Étranger", 1942, roman, camus);

        assertEquals(List.of(peste, etranger), camus.getBooks());
    }

    @Test
    void booksListCannotBeModifiedFromOutside() {
        assertThrows(UnsupportedOperationException.class, () -> camus.getBooks().clear());
    }
}
