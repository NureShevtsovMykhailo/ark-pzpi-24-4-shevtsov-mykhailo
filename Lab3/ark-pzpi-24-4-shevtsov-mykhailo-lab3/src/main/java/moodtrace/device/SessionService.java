package moodtrace.device;

import lombok.RequiredArgsConstructor;
import moodtrace.auth.UserRepository;
import moodtrace.common.ApiException;
import moodtrace.consent.ConsentService;
import moodtrace.consent.ConsentType;
import moodtrace.device.SessionDtos.SessionResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SessionService {

    private final WearSessionRepository sessions;
    private final DeviceRepository devices;
    private final UserRepository users;
    private final ConsentService consents;

    @Transactional
    public SessionResponse start(UUID userId, String deviceName) {
        consents.require(userId, ConsentType.MOTION);

        if (sessions.findFirstByUserIdAndStatus(userId, SessionStatus.ACTIVE).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "An active session already exists");
        }

        WearSession session = new WearSession();
        session.setUser(users.getReferenceById(userId));
        if (deviceName != null && !deviceName.isBlank()) {
            session.setDevice(findOrCreateDevice(userId, deviceName.trim()));
        }
        return SessionResponse.of(sessions.save(session));
    }

    @Transactional
    public SessionResponse stop(UUID userId, UUID sessionId) {
        WearSession session = sessions.findByIdAndUserId(sessionId, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Session not found"));
        if (session.getStatus() == SessionStatus.STOPPED) {
            throw new ApiException(HttpStatus.CONFLICT, "Session is already stopped");
        }
        session.setStatus(SessionStatus.STOPPED);
        session.setEndedAt(Instant.now());
        return SessionResponse.of(session);
    }

    private Device findOrCreateDevice(UUID userId, String name) {
        return devices.findByUserIdAndName(userId, name).orElseGet(() -> {
            Device d = new Device();
            d.setUser(users.getReferenceById(userId));
            d.setName(name);
            return devices.save(d);
        });
    }
}