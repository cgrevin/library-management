package com.example.library.support;

import com.example.library.model.Member;
import com.example.library.notification.Notifier;
import java.util.ArrayList;
import java.util.List;

/** Faux {@link Notifier} pour les tests : enregistre les messages au lieu de les envoyer. */
public class RecordingNotifier implements Notifier {

    public record Sent(Member member, String message) {
    }

    private final List<Sent> sent = new ArrayList<>();

    @Override
    public void send(Member member, String message) {
        sent.add(new Sent(member, message));
    }

    public List<Sent> sent() {
        return List.copyOf(sent);
    }

    public Sent last() {
        return sent.getLast();
    }
}
