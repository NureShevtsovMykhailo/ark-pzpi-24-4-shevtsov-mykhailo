package moodtrace.summary;

/** Виклик мовної моделі. Реалізації: ClaudeLlmClient (app.llm.provider=claude) та MockLlmClient (за замовчуванням). */
public interface LlmClient {

    /** Повертає текст відповіді моделі. */
    String complete(String system, String user);

    String modelName();
}
