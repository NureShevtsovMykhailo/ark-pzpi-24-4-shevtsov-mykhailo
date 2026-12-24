package moodtrace.episode;

/** Відправлення push-сповіщень. Поточна реалізація лише логує; для Firebase Admin SDK достатньо замінити бін. */
public interface PushSender {
    void send(String token, String title, String body);
}
