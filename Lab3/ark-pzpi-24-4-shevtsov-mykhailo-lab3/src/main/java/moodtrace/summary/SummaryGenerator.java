package moodtrace.summary;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import moodtrace.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** Виклик моделі з перевіркою відповіді; до 2 повторів, інакше помилка 502. */
@Slf4j
@Component
public class SummaryGenerator {

    public static final int MAX_RETRIES = 2;

    public static final String SYSTEM_PROMPT = """
            Ти допомагаєш підсумувати щоденник самопочуття. Вхідні дані — JSON із полями entries \
            (записи: дата, оцінка 1-10, теги, нотатка), episodes (епізоди підвищеного пульсу у спокої \
            та відповіді користувача, якщо є) і dailyMotion (денні показники руху, якщо є).
            Поверни ЛИШЕ JSON-об'єкт з двома рядковими полями українською мовою:
            "selfReport" — що користувач написав і як оцінював себе (лише його слова й оцінки);
            "sensorData" — що показали дані сенсора (рух, епізоди пульсу й відповіді користувача на них). \
            Якщо даних сенсора немає, напиши, що вони не використовувались.
            Правила: не став діагнозів; не роби висновків про емоції чи стан за сенсором; \
            не вживай слів «депресія», «тривожність», «стрес за даними сенсора», «ви відчуваєте»; \
            не вигадуй фактів, яких немає у вхідних даних; без пояснень поза JSON.""";

    public record Generated(String selfReport, String sensorData) {}

    private final LlmClient llm;
    private final ObjectMapper mapper;

    public SummaryGenerator(LlmClient llm, ObjectMapper mapper) {
        this.llm = llm;
        this.mapper = mapper;
    }

    public Generated generate(String userPayload) {
        String lastError = "невідома помилка";
        for (int attempt = 0; attempt <= MAX_RETRIES; attempt++) {
            String prompt = attempt == 0
                    ? userPayload
                    : userPayload + "\n\nПопередня відповідь не пройшла перевірку (" + lastError
                      + "). Поверни лише коректний JSON.";
            try {
                String raw = llm.complete(SYSTEM_PROMPT, prompt);
                JsonNode node = mapper.readTree(stripFences(raw));
                Optional<String> error = SummaryValidator.validate(node);
                if (error.isEmpty()) {
                    return new Generated(node.get("selfReport").asText().trim(),
                            node.get("sensorData").asText().trim());
                }
                lastError = error.get();
            } catch (ApiException e) {
                throw e; // конфігураційна помилка (немає ключа) — повтор не допоможе
            } catch (Exception e) {
                lastError = String.valueOf(e.getMessage());
            }
            log.warn("Summary attempt {} rejected: {}", attempt + 1, lastError);
        }
        throw new ApiException(HttpStatus.BAD_GATEWAY,
                "Summary generation failed after " + (MAX_RETRIES + 1) + " attempts: " + lastError);
    }

    static String stripFences(String raw) {
        String t = raw == null ? "" : raw.trim();
        if (t.startsWith("```")) {
            int nl = t.indexOf('\n');
            if (nl >= 0) {
                t = t.substring(nl + 1);
            }
            if (t.endsWith("```")) {
                t = t.substring(0, t.length() - 3);
            }
        }
        return t.trim();
    }
}
