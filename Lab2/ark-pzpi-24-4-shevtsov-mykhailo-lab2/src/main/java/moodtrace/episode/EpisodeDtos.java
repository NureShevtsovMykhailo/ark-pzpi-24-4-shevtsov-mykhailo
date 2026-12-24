package moodtrace.episode;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public final class EpisodeDtos {

    private EpisodeDtos() {}

    public record AnswerRequest(@NotNull EpisodeCategory category,
                                @Size(max = 200) String freeText) {}

    public record AnswerResponse(EpisodeCategory category, String freeText, Instant answeredAt) {
        static AnswerResponse of(EpisodeAnswer a) {
            return a == null ? null : new AnswerResponse(a.getCategory(), a.getFreeText(), a.getAnsweredAt());
        }
    }

    public record EpisodeResponse(UUID id, Instant startedAt, Instant endedAt,
                                  double avgHr, double baselineHr, AnswerResponse answer) {
        static EpisodeResponse of(PulseEpisode e, EpisodeAnswer a) {
            return new EpisodeResponse(e.getId(), e.getStartedAt(), e.getEndedAt(),
                    e.getAvgHr(), e.getBaselineHr(), AnswerResponse.of(a));
        }
    }
}
