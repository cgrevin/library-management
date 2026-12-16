package com.example.library.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CategoryTest {

    private final Category roman = new Category("ROM", "Roman");

    @Test
    void constructorSetsAllFields() {
        assertEquals("ROM", roman.getCode());
        assertEquals("Roman", roman.getLabel());
        assertTrue(roman.getBooks().isEmpty());
    }

    @ParameterizedTest(name = "création valide : {0} / {1}")
    @CsvSource({
        "ROM, Roman",
        "BD,  'Bande dessinée, manga'",
        "X,   Y",
    })
    void constructorAcceptsValidData(String code, String label) {
        Category category = new Category(code, label);

        assertEquals(code, category.getCode());
        assertEquals(label, category.getLabel());
    }

    @ParameterizedTest(name = "création refusée : code [{0}], libellé [{1}]")
    @CsvSource(value = {
        "NULL,  Roman",
        "'',    Roman",
        "'   ', Roman",
        "ROM,   NULL",
        "ROM,   ''",
        "ROM,   '   '",
    }, nullValues = "NULL")
    void constructorWithBlankCodeOrLabelThrowsIllegalArgumentException(String code, String label) {
        assertThrows(IllegalArgumentException.class, () -> new Category(code, label));
    }

    @Test
    void getBooksListsBooksOfCategory() {
        Author camus = new Author("A001", "Albert Camus", 1913);
        Book peste = new Book("111", "La Peste", 1947, roman, camus);
        Book etranger = new Book("222", "L'Étranger", 1942, roman, camus);
        new Book("333", "Essai", 1951, new Category("ESS", "Essai"), camus);

        assertEquals(List.of(peste, etranger), roman.getBooks());
    }

    @Test
    void booksListCannotBeModifiedFromOutside() {
        assertThrows(UnsupportedOperationException.class, () -> roman.getBooks().clear());
    }
}
