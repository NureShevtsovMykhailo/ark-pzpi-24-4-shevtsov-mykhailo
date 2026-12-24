package moodtrace.summary;

import com.fasterxml.jackson.databind.ObjectMapper;
import moodtrace.common.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SummaryGeneratorTest {

    /** Клієнт, що по черзі повертає задані відповіді та рахує виклики. */
    private static final class StubLlm implements LlmClient {
        final Deque<String> replies;
        int calls;

        StubLlm(String... replies) {
            this.replies = new ArrayDeque<>(List.of(replies));
        }

        @Override
        public String complete(String system, String user) {
            calls++;
            return replies.size() > 1 ? replies.poll() : replies.peek();
        }

        @Override
        public String modelName() {
            return "stub";
        }
    }

    private static final String GOOD = "{\"selfReport\":\"Ви писали про роботу.\",\"sensorData\":\"Дані сенсора не використовувались.\"}";

    private static SummaryGenerator generator(StubLlm llm) {
        return new SummaryGenerator(llm, new ObjectMapper());
    }

    @Test
    void validAnswerIsAcceptedAtOnce() {
        StubLlm llm = new StubLlm(GOOD);
        SummaryGenerator.Generated g = generator(llm).generate("{}");
        assertEquals(1, llm.calls);
        assertTrue(g.selfReport().contains("роботу"));
    }

    @Test
    void markdownFencesAreStripped() {
        StubLlm llm = new StubLlm("```json\n" + GOOD + "\n```");
        assertEquals(1, generator(llm).generate("{}") != null ? 1 : 0);
        assertEquals(1, llm.calls);
    }

    @Test
    void invalidAnswerIsRetriedThenAccepted() {
        StubLlm llm = new StubLlm("це не JSON", "{\"selfReport\":\"x\"}", GOOD);
        generator(llm).generate("{}");
        assertEquals(3, llm.calls); // перша спроба + 2 повтори
    }

    @Test
    void failsWithBadGatewayAfterTwoRetries() {
        StubLlm llm = new StubLlm("це не JSON");
        ApiException e = assertThrows(ApiException.class, () -> generator(llm).generate("{}"));
        assertEquals(HttpStatus.BAD_GATEWAY, e.getStatus());
        assertEquals(3, llm.calls);
    }

    @Test
    void forbiddenWordsAreRejected() throws Exception {
        ObjectMapper m = new ObjectMapper();
        assertTrue(SummaryValidator.validate(m.readTree(
                "{\"selfReport\":\"У вас депресія.\",\"sensorData\":\"ок\"}")).isPresent());
        assertTrue(SummaryValidator.validate(m.readTree(
                "{\"selfReport\":\"ок\",\"sensorData\":\"Стрес за даними сенсора високий\"}")).isPresent());
        assertTrue(SummaryValidator.validate(m.readTree(
                "{\"selfReport\":\"ок\",\"sensorData\":\"ок\"}")).isEmpty());
    }

    @Test
    void bothBlocksAreRequired() throws Exception {
        ObjectMapper m = new ObjectMapper();
        assertTrue(SummaryValidator.validate(m.readTree("{\"selfReport\":\"ок\"}")).isPresent());
        assertTrue(SummaryValidator.validate(m.readTree("{\"selfReport\":\"\",\"sensorData\":\"ок\"}")).isPresent());
        assertTrue(SummaryValidator.validate(m.readTree("[1]")).isPresent());
    }
}
