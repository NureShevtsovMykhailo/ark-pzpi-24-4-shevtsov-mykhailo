package moodtrace.episode;

import lombok.RequiredArgsConstructor;
import moodtrace.consent.ConsentService;
import moodtrace.consent.ConsentType;
import moodtrace.settings.FcmToken;
import moodtrace.settings.FcmTokenRepository;
import moodtrace.settings.SettingsService;
import moodtrace.settings.UserSettings;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Вечірнє запитання: кожні 5 хвилин вибираємо користувачів, у яких саме настав вечірній час
 * (вікно 5 хвилин, тому сповіщення за добу одне) і є епізоди без відповіді.
 */
@Service
@RequiredArgsConstructor
public class EveningQuestionService {

    public static final int WINDOW_MINUTES = 5;

    private final FcmTokenRepository tokens;
    private final SettingsService settings;
    private final ConsentService consents;
    private final PulseEpisodeRepository episodes;
    private final PushSender push;

    /** Повертає кількість користувачів, яким надіслано запитання. */
    @Transactional(readOnly = true)
    public int run(Instant now) {
        Map<UUID, List<FcmToken>> byUser = tokens.findAll().stream()
                .collect(Collectors.groupingBy(FcmToken::getUserId));
        int notified = 0;
        for (Map.Entry<UUID, List<FcmToken>> entry : byUser.entrySet()) {
            UUID userId = entry.getKey();
            UserSettings s = settings.get(userId);
            ZoneId zone = settings.zone(userId);
            ZonedDateTime local = now.atZone(zone);
            LocalTime time = local.toLocalTime();
            LocalTime start = s.getEveningTime();
            if (time.isBefore(start) || !time.isBefore(start.plusMinutes(WINDOW_MINUTES))) {
                continue;
            }
            if (!consents.isGranted(userId, ConsentType.PULSE)) {
                continue;
            }
            LocalDate day = local.toLocalDate();
            long unanswered = episodes.countUnanswered(userId,
                    day.atStartOfDay(zone).toInstant(), day.plusDays(1).atStartOfDay(zone).toInstant());
            if (unanswered == 0) {
                continue;
            }
            for (FcmToken t : entry.getValue()) {
                push.send(t.getToken(), "MoodTrace",
                        "Сьогодні було епізодів підвищеного пульсу: " + unanswered + ". Що це було?");
            }
            notified++;
        }
        return notified;
    }
}
