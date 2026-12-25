package moodtrace.consent;

import jakarta.validation.constraints.NotNull;

import java.time.Instant;

public final class ConsentDtos {

    private ConsentDtos() {}

    public record ConsentResponse(ConsentType type, boolean granted, Instant changedAt) {
        public static ConsentResponse of(Consent c) {
            return new ConsentResponse(c.getType(), c.isGranted(), c.getChangedAt());
        }
    }

    public record ConsentUpdateRequest(@NotNull ConsentType type, @NotNull Boolean granted) {}
}