package com.example.library.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.library.model.Member;
import com.example.library.model.RegularMember;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class EmailNotifierTest {

    private final Member alice = new RegularMember("M1", "Alice Martin", "alice@example.com");
    private ByteArrayOutputStream output;
    private EmailNotifier notifier;

    @BeforeEach
    void setUp() {
        output = new ByteArrayOutputStream();
        notifier = new EmailNotifier("smtp.example.com", new PrintStream(output, true, StandardCharsets.UTF_8));
    }

    private String printed() {
        return output.toString(StandardCharsets.UTF_8);
    }

    @Test
    void sendPrintsSimulatedEmailWithRecipientIdMaskedAddressAndMessage() {
        notifier.send(alice, "Votre livre est disponible.");

        assertEquals("[E-mail simulé via smtp.example.com] À : M1 <a***@example.com>"
                + " | Votre livre est disponible." + System.lineSeparator(), printed());
    }

    @Test
    void sendPrintsNeitherNameNorFullAddress() {
        notifier.send(alice, "Rappel");

        assertFalse(printed().contains("Alice"));
        assertFalse(printed().contains("Martin"));
        assertFalse(printed().contains("alice@example.com"));
    }

    @ParameterizedTest(name = "[{0}] masquée en [{1}]")
    @CsvSource(value = {
        "alice@example.com, a***@example.com",
        "a@example.com, a***@example.com",
        "jean.dupont@mail.example.org, j***@mail.example.org",
        "x@y@example.com, x***@example.com",
        "@example.com, ***",
        "sans-arobase, ***",
        "'', ***",
        "NULL, ***"
    }, nullValues = "NULL")
    void maskEmailKeepsFirstCharacterAndDomainOnly(String email, String expected) {
        assertEquals(expected, EmailNotifier.maskEmail(email));
    }

    @Test
    void eachSendPrintsOneLine() {
        notifier.send(alice, "Premier message");
        notifier.send(alice, "Second message");

        assertEquals(2, printed().lines().count());
    }

    @Test
    void isUsableThroughNotifierInterface() {
        Notifier asInterface = notifier;

        asInterface.send(alice, "Rappel");

        assertTrue(printed().contains("Rappel"));
    }

    @Test
    void sendToNullMemberThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> notifier.send(null, "Message"));
        assertEquals("", printed());
    }

    @ParameterizedTest(name = "message [{0}] refusé")
    @CsvSource(value = {"NULL", "''", "'   '"}, nullValues = "NULL")
    void sendBlankMessageThrowsIllegalArgumentException(String message) {
        assertThrows(IllegalArgumentException.class, () -> notifier.send(alice, message));
        assertEquals("", printed());
    }

    @ParameterizedTest(name = "serveur SMTP [{0}] refusé")
    @CsvSource(value = {"NULL", "''", "'   '"}, nullValues = "NULL")
    void blankSmtpHostThrowsIllegalArgumentException(String smtpHost) {
        assertThrows(IllegalArgumentException.class, () -> new EmailNotifier(smtpHost));
    }

    @Test
    void nullOutputThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> new EmailNotifier("smtp.example.com", null));
    }

    @Test
    void defaultConstructorKeepsSmtpHost() {
        assertEquals("smtp.example.com", new EmailNotifier("smtp.example.com").getSmtpHost());
    }
}
