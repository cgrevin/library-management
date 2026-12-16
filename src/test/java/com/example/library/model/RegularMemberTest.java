package com.example.library.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class RegularMemberTest {

    private final RegularMember member = new RegularMember("M001", "Alice Martin", "alice@example.com");

    @Test
    void hasRegularTypeAndLimitOfThree() {
        assertEquals(MembershipType.REGULAR, member.getType());
        assertEquals(3, member.maxLoans());
    }
}
