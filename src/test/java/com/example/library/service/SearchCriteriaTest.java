package com.example.library.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.library.model.Author;
import com.example.library.model.Book;
import com.example.library.model.Category;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SearchCriteriaTest {

    private Book etranger;

    @BeforeEach
    void setUp() {
        etranger = new Book("333", "L'Étranger", 1942,
                new Category("ROM", "Roman"), new Author("A1", "Albert Camus", 1913));
    }

    @Test
    void allMatchesAnyBook() {
        assertEquals(new SearchCriteria(null, null, null, false), SearchCriteria.all());
        assertTrue(SearchCriteria.all().matches(etranger));
    }

    @Test
    void withersReturnNewCriteriaAndKeepOtherFields() {
        SearchCriteria base = SearchCriteria.all().withAuthor("camus");

        SearchCriteria combined = base.withTitle("étranger").withCategory("ROM").onlyAvailable();

        assertEquals(new SearchCriteria(null, "camus", null, false), base);
        assertEquals(new SearchCriteria("étranger", "camus", "ROM", true), combined);
    }

    @ParameterizedTest(name = "titre [{0}] -> {1}")
    @CsvSource({
        "Étranger,      true",
        "étranger,      true",
        "'  ÉTRANG  ',  true",
        "Peste,         false",
        "'',            true",   // critère vide ignoré
        "'   ',         true",
    })
    void titleIsPartialTrimmedAndCaseInsensitive(String title, boolean expected) {
        assertEquals(expected, SearchCriteria.all().withTitle(title).matches(etranger));
    }

    @ParameterizedTest(name = "auteur [{0}] -> {1}")
    @CsvSource({
        "Camus,         true",
        "albert,        true",
        "BERT CA,       true",
        "Sartre,        false",
    })
    void authorIsPartialAndCaseInsensitive(String author, boolean expected) {
        assertEquals(expected, SearchCriteria.all().withAuthor(author).matches(etranger));
    }

    @Test
    void authorMatchesAnyOfSeveralAuthors() {
        etranger.addAuthor(new Author("A2", "Co Auteur", 1950));

        assertTrue(SearchCriteria.all().withAuthor("co auteur").matches(etranger));
        assertTrue(SearchCriteria.all().withAuthor("camus").matches(etranger));
    }

    @ParameterizedTest(name = "catégorie [{0}] -> {1}")
    @CsvSource({
        "ROM,     true",
        "rom,     true",
        "' ROM ', true",
        "RO,      false",   // code exact, pas partiel
        "ESS,     false",
    })
    void categoryCodeIsExactButCaseInsensitive(String code, boolean expected) {
        assertEquals(expected, SearchCriteria.all().withCategory(code).matches(etranger));
    }

    @Test
    void onlyAvailableRequiresAnAvailableCopy() {
        SearchCriteria available = SearchCriteria.all().onlyAvailable();
        assertFalse(available.matches(etranger));

        etranger.addCopy("C1").markBorrowed();
        assertFalse(available.matches(etranger));

        etranger.addCopy("C2");
        assertTrue(available.matches(etranger));
    }

    @Test
    void allCriteriaMustMatch() {
        etranger.addCopy("C1");

        assertTrue(SearchCriteria.all().withTitle("étranger").withAuthor("camus").withCategory("ROM")
                .onlyAvailable().matches(etranger));
        assertFalse(SearchCriteria.all().withTitle("étranger").withAuthor("sartre").matches(etranger));
    }
}
