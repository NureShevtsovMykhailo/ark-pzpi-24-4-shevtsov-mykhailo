package moodtrace.privacy;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Журнал доступу: фіксується лише факт дії (без вмісту). */
@Service
@RequiredArgsConstructor
public class AccessLogService {

    public record AccessLogResponse(String action, Instant at) {}

    private final AccessLogRepository repo;

    @Transactional
    public void log(UUID userId, String action) {
        AccessLog entry = new AccessLog();
        entry.setUserId(userId);
        entry.setAction(action);
        repo.save(entry);
    }

    @Transactional(readOnly = true)
    public List<AccessLogResponse> latest(UUID userId) {
        return repo.findTop100ByUserIdOrderByAtDesc(userId).stream()
                .map(e -> new AccessLogResponse(e.getAction(), e.getAt()))
                .toList();
    }
}
