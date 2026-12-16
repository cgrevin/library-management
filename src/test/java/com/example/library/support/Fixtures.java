package com.example.library.support;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.example.library.model.BookCopy;
import com.example.library.model.CopyStatus;
import com.example.library.model.Member;
import com.example.library.model.MembershipType;
import com.example.library.model.PremiumMember;
import com.example.library.model.RegularMember;
import com.example.library.model.StudentMember;
import java.time.LocalDate;

/** Données de test partagées entre les classes de test de plusieurs paquets. */
public final class Fixtures {

    private Fixtures() {
    }

    /** Crée un membre valide du type demandé, d'identifiant {@code M100}. */
    public static Member memberOfType(MembershipType type, String name, String email) {
        return switch (type) {
            case REGULAR -> new RegularMember("M100", name, email);
            case STUDENT -> new StudentMember("M100", name, email, "Université de Lyon");
            case PREMIUM -> new PremiumMember("M100", name, email, LocalDate.of(2027, 12, 31));
        };
    }

    /** Amène un exemplaire disponible dans le statut voulu en passant par l'API publique. */
    public static BookCopy inStatus(BookCopy copy, CopyStatus status) {
        switch (status) {
            case AVAILABLE -> { }
            case BORROWED -> copy.markBorrowed();
            case RESERVED -> copy.markReserved();
            case LOST -> copy.markLost();
        }
        assertEquals(status, copy.getStatus());
        return copy;
    }
}
