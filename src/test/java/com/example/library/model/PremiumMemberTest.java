package com.example.library.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class PremiumMemberTest {

    @Test
    void constructorSetsSubscriptionEndTypeAndLimitOfTen() {
        LocalDate end = LocalDate.of(2027, 12, 31);

        PremiumMember member = new PremiumMember("M001", "Chloé", "chloe@example.com", end);

        assertEquals(end, member.getSubscriptionEnd());
        assertEquals(MembershipType.PREMIUM, member.getType());
        assertEquals(10, member.maxLoans());
    }

    @Test
    void missingSubscriptionEndThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class,
                () -> new PremiumMember("M001", "Chloé", "chloe@example.com", null));
    }
}
