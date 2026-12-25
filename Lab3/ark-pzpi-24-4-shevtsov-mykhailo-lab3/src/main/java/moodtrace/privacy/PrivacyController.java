package moodtrace.privacy;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import moodtrace.privacy.AccessLogService.AccessLogResponse;
import moodtrace.privacy.PrivacyService.DeletionResponse;
import moodtrace.settings.SettingsDtos.FcmTokenRequest;
import moodtrace.settings.SettingsDtos.SettingsRequest;
import moodtrace.settings.SettingsDtos.SettingsResponse;
import moodtrace.settings.SettingsService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class PrivacyController {

    private final PrivacyService privacyService;
    private final SettingsService settingsService;

    @GetMapping("/api/export")
    public Map<String, Object> export(@AuthenticationPrincipal UUID userId) {
        return privacyService.export(userId);
    }

    @GetMapping("/api/access-log")
    public List<AccessLogResponse> accessLog(@AuthenticationPrincipal UUID userId) {
        return privacyService.accessLog(userId);
    }

    @DeleteMapping("/api/me/data")
    public DeletionResponse deleteAll(@AuthenticationPrincipal UUID userId) {
        return privacyService.deleteAllData(userId);
    }

    @GetMapping("/api/me/settings")
    public SettingsResponse settings(@AuthenticationPrincipal UUID userId) {
        return settingsService.getResponse(userId);
    }

    @PutMapping("/api/me/settings")
    public SettingsResponse updateSettings(@AuthenticationPrincipal UUID userId,
                                           @Valid @RequestBody SettingsRequest req) {
        return settingsService.update(userId, req);
    }

    @PutMapping("/api/me/fcm-token")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void fcmToken(@AuthenticationPrincipal UUID userId, @Valid @RequestBody FcmTokenRequest req) {
        settingsService.registerFcmToken(userId, req.token());
    }
}
