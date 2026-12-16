package com.example.library.notification;

import com.example.library.model.Member;
import java.io.PrintStream;

/**
 * Notification par e-mail <strong>simulée</strong> : le message est affiché sur un flux de sortie,
 * aucun e-mail n'est envoyé et aucune connexion au serveur SMTP n'est ouverte.
 */
public class EmailNotifier implements Notifier {

    private final String smtpHost;
    private final PrintStream out;

    /** Affiche les e-mails simulés sur la sortie standard. */
    public EmailNotifier(String smtpHost) {
        this(smtpHost, System.out);
    }

    /** Affiche les e-mails simulés sur {@code out} (utile pour les tests). */
    public EmailNotifier(String smtpHost, PrintStream out) {
        if (smtpHost == null || smtpHost.isBlank()) {
            throw new IllegalArgumentException("Le serveur SMTP est obligatoire.");
        }
        if (out == null) {
            throw new IllegalArgumentException("Le flux de sortie est obligatoire.");
        }
        this.smtpHost = smtpHost;
        this.out = out;
    }

    public String getSmtpHost() {
        return smtpHost;
    }

    @Override
    public void send(Member member, String message) {
        if (member == null) {
            throw new IllegalArgumentException("Le destinataire est obligatoire.");
        }
        if (message == null || message.isBlank()) {
            throw new IllegalArgumentException("Le message ne peut pas être vide.");
        }
        out.println("[E-mail simulé via " + smtpHost + "] À : " + member.getName()
                + " <" + member.getEmail() + "> | " + message);
    }
}
