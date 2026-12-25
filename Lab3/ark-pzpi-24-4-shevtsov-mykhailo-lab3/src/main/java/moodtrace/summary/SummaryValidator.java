package moodtrace.summary;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Перевірка відповіді моделі: структура + заборонені слова (модуль 3, Vision & Scope). */
public final class SummaryValidator {

    public static final int MAX_FIELD_LENGTH = 4000;

    /** Підрядки (у нижньому регістрі): діагнози й висновки про емоції за сенсором. */
    public static final List<String> FORBIDDEN = List.of(
            "депресі", "тривожн", "стрес за даними сенсора", "ви відчуваєте");

    private SummaryValidator() {}

    /** Повертає опис помилки або порожній Optional, якщо відповідь коректна. */
    public static Optional<String> validate(JsonNode node) {
        if (node == null || !node.isObject()) {
            return Optional.of("відповідь не є JSON-об'єктом");
        }
        StringBuilder all = new StringBuilder();
        for (String field : List.of("selfReport", "sensorData")) {
            JsonNode f = node.get(field);
            if (f == null || !f.isTextual() || f.asText().isBlank()) {
                return Optional.of("відсутнє поле " + field);
            }
            if (f.asText().length() > MAX_FIELD_LENGTH) {
                return Optional.of("поле " + field + " задовге");
            }
            all.append(f.asText()).append(' ');
        }
        String text = all.toString().toLowerCase(Locale.ROOT);
        for (String word : FORBIDDEN) {
            if (text.contains(word)) {
                return Optional.of("заборонена фраза: " + word);
            }
        }
        return Optional.empty();
    }
}
