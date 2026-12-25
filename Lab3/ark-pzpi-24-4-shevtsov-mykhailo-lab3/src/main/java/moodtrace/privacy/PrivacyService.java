package moodtrace.privacy;

import lombok.RequiredArgsConstructor;
import moodtrace.aggregation.DailyAggregateRepository;
import moodtrace.auth.User;
import moodtrace.auth.UserRepository;
import moodtrace.common.ApiException;
import moodtrace.consent.ConsentHistoryRepository;
import moodtrace.consent.ConsentService;
import moodtrace.consent.ConsentType;
import moodtrace.device.SessionDtos.SessionResponse;
import moodtrace.device.WearSessionRepository;
import moodtrace.diary.DiaryDtos.EntryResponse;
import moodtrace.diary.DiaryEntryRepository;
import moodtrace.episode.EpisodeService;
import moodtrace.settings.SettingsService;
import moodtrace.stats.StatsDtos.DailyStat;
import moodtrace.summary.SummaryDtos.SummaryResponse;
import moodtrace.summary.SummaryRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** MF-9: експорт даних, журнал доступу, запит на повне видалення. */
@Service
@RequiredArgsConstructor
public class PrivacyService {

    public record DeletionResponse(String scope, Instant requestedAt) {}

    private final UserRepository users;
    private final ConsentService consents;
    private final ConsentHistoryRepository history;
    private final DiaryEntryRepository diary;
    private final WearSessionRepository sessions;
    private final DailyAggregateRepository daily;
    private final SummaryRepository summaries;
    private final EpisodeService episodes;
    private final SettingsService settings;
    private final DataEraser eraser;
    private final DeletionRequestRepository deletions;
    private final AccessLogService accessLog;

    /** Експорт усіх даних користувача (сирі пакети та хвилинні вікна не входять: вони похідні й тимчасові). */
    @Transactional
    public Map<String, Object> export(UUID userId) {
        User user = users.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("exportedAt", Instant.now());
        Map<String, Object> u = new LinkedHashMap<>();
        u.put("id", user.getId());
        u.put("email", user.getEmail());
        u.put("role", user.getRole());
        u.put("createdAt", user.getCreatedAt());
        out.put("user", u);
        out.put("settings", settings.getResponse(userId));
        out.put("consents", consents.list(userId));
        out.put("consentHistory", history.findByUserIdOrderByChangedAtDesc(userId).stream()
                .map(h -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("type", h.getType());
                    m.put("granted", h.isGranted());
                    m.put("changedAt", h.getChangedAt());
                    return m;
                }).toList());
        out.put("diaryEntries", diary.findByUserIdAndEntryDateBetweenOrderByEntryDateDesc(
                        userId, LocalDate.of(1900, 1, 1), LocalDate.of(2999, 12, 31)).stream()
                .map(EntryResponse::of).toList());
        out.put("sessions", sessions.findByUserIdOrderByStartedAtDesc(userId).stream()
                .map(SessionResponse::of).toList());
        out.put("dailyAggregates", daily.findByIdUserIdOrderByIdDay(userId).stream()
                .map(DailyStat::of).toList());
        out.put("pulseEpisodes", episodes.listAll(userId));
        out.put("summaries", summaries.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(SummaryResponse::of).toList());
        accessLog.log(userId, "EXPORT");
        return out;
    }

    @Transactional(readOnly = true)
    public List<AccessLogService.AccessLogResponse> accessLog(UUID userId) {
        return accessLog.latest(userId);
    }

    /**
     * Повне видалення даних: усі згоди відкликаються (з історією), дані стираються.
     * Обліковий запис, журнал доступу та факт запиту лишаються (без вмісту).
     */
    @Transactional
    public DeletionResponse deleteAllData(UUID userId) {
        for (ConsentType type : ConsentType.values()) {
            if (consents.isGranted(userId, type)) {
                consents.update(userId, type, false);
            }
        }
        eraser.eraseAll(userId);

        DeletionRequest req = new DeletionRequest();
        req.setUserId(userId);
        req.setScope("ALL");
        deletions.save(req);
        accessLog.log(userId, "DATA_DELETED");
        return new DeletionResponse(req.getScope(), req.getRequestedAt());
    }
}
