package moodtrace.device;

import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public final class SessionDtos {

    private SessionDtos() {}

    public record StartSessionRequest(@Size(max = 100) String deviceName) {}

    public record SessionResponse(UUID id, SessionStatus status, Instant startedAt,
                                  Instant endedAt, String deviceName) {
        public static SessionResponse of(WearSession s) {
            String deviceName = s.getDevice() != null ? s.getDevice().getName() : null;
            return new SessionResponse(s.getId(), s.getStatus(), s.getStartedAt(),
                    s.getEndedAt(), deviceName);
        }
    }
}