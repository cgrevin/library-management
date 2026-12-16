package com.example.library.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class StudentMemberTest {

    @Test
    void constructorSetsSchoolTypeAndLimitOfFive() {
        StudentMember member = new StudentMember("M001", "Bob", "bob@example.com", "Université de Lyon");

        assertEquals("Université de Lyon", member.getSchool());
        assertEquals(MembershipType.STUDENT, member.getType());
        assertEquals(5, member.maxLoans());
    }

    @ParameterizedTest(name = "établissement [{0}] refusé")
    @CsvSource(value = {"NULL", "''", "'   '"}, nullValues = "NULL")
    void blankSchoolThrowsIllegalArgumentException(String school) {
        assertThrows(IllegalArgumentException.class,
                () -> new StudentMember("M001", "Bob", "bob@example.com", school));
    }
}
