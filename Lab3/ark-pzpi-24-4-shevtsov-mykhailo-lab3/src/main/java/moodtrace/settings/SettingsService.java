package moodtrace.settings;

import lombok.RequiredArgsConstructor;
import moodtrace.auth.UserRepository;
import moodtrace.common.ApiException;
import moodtrace.settings.SettingsDtos.SettingsRequest;
import moodtrace.settings.SettingsDtos.SettingsResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.UUID;

/** Налаштування користувача: час вечірнього запитання, часовий пояс, FCM-токен. */
@Service
@RequiredArgsConstructor
public class SettingsService {

    public static final ZoneId DEFAULT_ZONE = ZoneId.of("Europe/Kyiv");

    private final UserSettingsRepository repo;
    private final FcmTokenRepository tokens;
    private final UserRepository users;

    /** Часовий пояс користувача; якщо налаштувань немає або пояс некоректний — Europe/Kyiv. */
    public ZoneId zone(UUID userId) {
        return repo.findById(userId)
                .map(s -> {
                    try {
                        return ZoneId.of(s.getTimezone());
                    } catch (DateTimeException e) {
                        return DEFAULT_ZONE;
                    }
                })
                .orElse(DEFAULT_ZONE);
    }

    public UserSettings get(UUID userId) {
        return repo.findById(userId).orElseGet(() -> {
            UserSettings s = new UserSettings();
            s.setUserId(userId);
            return s;
        });
    }

    public SettingsResponse getResponse(UUID userId) {
        UserSettings s = get(userId);
        return new SettingsResponse(s.getEveningTime(), s.getTimezone());
    }

    @Transactional
    public SettingsResponse update(UUID userId, SettingsRequest req) {
        try {
            ZoneId.of(req.timezone());
        } catch (DateTimeException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Unknown timezone: " + req.timezone());
        }
        UserSettings s = get(userId);
        s.setEveningTime(req.eveningTime());
        s.setTimezone(req.timezone());
        repo.save(s);
        return new SettingsResponse(s.getEveningTime(), s.getTimezone());
    }

    @Transactional
    public void registerFcmToken(UUID userId, String token) {
        if (!tokens.existsByUserIdAndToken(userId, token)) {
            FcmToken t = new FcmToken();
            t.setUserId(userId);
            t.setToken(token);
            tokens.save(t);
        }
    }
}
