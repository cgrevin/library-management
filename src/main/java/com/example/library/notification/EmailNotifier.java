package com.example.library.notification;

import com.example.library.model.Member;
import java.io.PrintStream;

/**
 * Notification par e-mail <strong>simulée</strong> : le message est affiché sur un flux de sortie,
 * aucun e-mail n'est envoyé et aucune connexion au serveur SMTP n'est ouverte.
 * <p>
 * Le destinataire est affiché par son identifiant et son adresse masquée ({@link #maskEmail(String)}),
 * jamais par son nom ni son adresse complète : la sortie peut finir dans des journaux.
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

    /**
     * Affiche l'e-mail simulé : {@code [E-mail simulé via <smtpHost>] À : <id> <adresse masquée> | <message>}.
     *
     * @throws IllegalArgumentException si le destinataire est absent ou le message vide
     */
    @Override
    public void send(Member member, String message) {
        if (member == null) {
            throw new IllegalArgumentException("Le destinataire est obligatoire.");
        }
        if (message == null || message.isBlank()) {
            throw new IllegalArgumentException("Le message ne peut pas être vide.");
        }
        out.println("[E-mail simulé via " + smtpHost + "] À : " + member.getId()
                + " <" + maskEmail(member.getEmail()) + "> | " + message);
    }

    /**
     * Masque la partie locale d'une adresse : seul son premier caractère est gardé, suivi de {@code ***},
     * puis le domaine ({@code alice@example.com} devient {@code a***@example.com}). Une adresse sans
     * partie locale ou sans {@code @} est entièrement masquée ({@code ***}).
     *
     * @param email adresse à masquer
     * @return l'adresse masquée
     */
    public static String maskEmail(String email) {
        int at = email == null ? -1 : email.lastIndexOf('@');
        if (at <= 0) {
            return "***";
        }
        return email.charAt(0) + "***" + email.substring(at);
    }
}
