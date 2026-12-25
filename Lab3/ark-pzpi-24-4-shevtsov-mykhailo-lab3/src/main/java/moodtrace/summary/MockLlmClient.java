package moodtrace.summary;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Детермінований «мовний» клієнт для демонстрації та тестів без ключа API (app.llm.provider=mock, типово). */
@Component
@ConditionalOnProperty(name = "app.llm.provider", havingValue = "mock", matchIfMissing = true)
public class MockLlmClient implements LlmClient {

    private final ObjectMapper mapper;

    public MockLlmClient(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public String complete(String system, String user) {
        try {
            JsonNode root = mapper.readTree(user);
            JsonNode entries = root.path("entries");
            double sum = 0;
            for (JsonNode e : entries) {
                sum += e.path("score").asDouble();
            }
            double avg = entries.size() == 0 ? 0 : sum / entries.size();
            String self = String.format(Locale.ROOT,
                    "За період зроблено записів: %d; середня самооцінка %.1f з 10.", entries.size(), avg);

            JsonNode motion = root.path("dailyMotion");
            JsonNode episodes = root.path("episodes");
            String sensor;
            if (motion.size() == 0 && episodes.size() == 0) {
                sensor = "Дані сенсора за період не використовувались.";
            } else {
                int answered = 0;
                for (JsonNode e : episodes) {
                    if (!e.path("category").isMissingNode() && !e.path("category").isNull()) {
                        answered++;
                    }
                }
                sensor = String.format(Locale.ROOT,
                        "Днів із даними руху: %d; епізодів підвищеного пульсу: %d, із відповіддю користувача: %d.",
                        motion.size(), episodes.size(), answered);
            }
            Map<String, String> out = new LinkedHashMap<>();
            out.put("selfReport", self);
            out.put("sensorData", sensor);
            return mapper.writeValueAsString(out);
        } catch (Exception e) {
            throw new IllegalStateException("Mock LLM failed", e);
        }
    }

    @Override
    public String modelName() {
        return "mock";
    }
}
