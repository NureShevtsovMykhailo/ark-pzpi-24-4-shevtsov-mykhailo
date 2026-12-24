package moodtrace.summary;

import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class SummaryDtos {

    private SummaryDtos() {}

    public record SummaryRequest(@NotNull LocalDate from, @NotNull LocalDate to) {}

    /** Два окремі блоки: що написав користувач і що показали дані сенсора. */
    public record SummaryResponse(UUID id, LocalDate periodFrom, LocalDate periodTo,
                                  String selfReport, String sensorData,
                                  List<String> entryIds, String model, Instant createdAt, String note) {

        static final String NOTE = "Підсумок згенеровано автоматично. Це не діагноз і не медична порада.";

        @SuppressWarnings("unchecked")
        public static SummaryResponse of(Summary s) {
            Map<String, Object> c = s.getContent();
            List<String> ids = c.get("entryIds") instanceof List<?> l
                    ? l.stream().map(String::valueOf).toList() : List.of();
            return new SummaryResponse(s.getId(), s.getPeriodFrom(), s.getPeriodTo(),
                    String.valueOf(c.get("selfReport")), String.valueOf(c.get("sensorData")),
                    ids, c.get("model") == null ? null : String.valueOf(c.get("model")),
                    s.getCreatedAt(), NOTE);
        }
    }
}
