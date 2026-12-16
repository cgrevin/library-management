package com.example.library.notification;

import com.example.library.model.Member;

/** Envoie un message à un membre (e-mail, SMS...). Injecté dans les classes qui notifient. */
@FunctionalInterface
public interface Notifier {

    /**
     * @throws IllegalArgumentException si le membre est absent ou le message vide
     */
    void send(Member member, String message);
}
