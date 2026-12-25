package moodtrace.admin;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import moodtrace.aggregation.AggregationService;
import moodtrace.auth.UserRepository;
import moodtrace.common.ApiException;
import moodtrace.device.WearSessionRepository;
import moodtrace.ingest.SensorPacketRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Технічне обслуговування (роль ADMIN), без доступу до змісту нотаток. */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {
    public record AdminStats(long users, long sessions, long packets, Map<String, Long> tables) {}
    public record SettingsDocument(int version, @NotEmpty Map<String, Integer> settings) {}
    public record CleanupResult(int rawPacketsDeleted) {}
    public record PemRequest(@NotBlank @Size(max = 20000) String pem) {}

    private final UserRepository users;
    private final WearSessionRepository sessions;
    private final SensorPacketRepository packets;
    private final SystemSettingsService settings;
    private final AdminAuditService audit;
    private final AdminAuditRepository auditRepo;
    private final AggregationService aggregation;
    private final JdbcTemplate jdbc;

    @Value("${server.ssl.key-store:}")
    private String keyStore;
    @Value("${server.ssl.key-store-password:}")
    private String keyStorePassword;

    @GetMapping("/stats")
    public AdminStats stats() {
        Map<String, Long> tables = new java.util.LinkedHashMap<>();
        for (String t : List.of("diary_entries", "minute_windows", "daily_aggregates",
                "pulse_episodes", "summaries", "access_log")) {
            tables.put(t, jdbc.queryForObject("SELECT count(*) FROM " + t, Long.class));
        }
        return new AdminStats(users.count(), sessions.count(), packets.count(), tables);
    }

    @GetMapping("/settings")
    public SettingsDocument getSettings() {
        return new SettingsDocument(1, settings.all());
    }

    @PutMapping("/settings")
    public SettingsDocument updateSettings(@AuthenticationPrincipal UUID adminId,
                                           @RequestBody Map<String, Integer> changes) {
        Map<String, Integer> result = settings.update(changes);
        audit.log(adminId, "SETTINGS_CHANGED", String.join(",", changes.keySet()));
        return new SettingsDocument(1, result);
    }

    /** Імпорт файла, отриманого з GET /api/admin/settings. */
    @PostMapping("/settings/import")
    public SettingsDocument importSettings(@AuthenticationPrincipal UUID adminId,
                                           @Valid @RequestBody SettingsDocument doc) {
        if (doc.version() != 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Unsupported settings version");
        }
        Map<String, Integer> result = settings.update(doc.settings());
        audit.log(adminId, "SETTINGS_IMPORTED", null);
        return new SettingsDocument(1, result);
    }

    @PostMapping("/maintenance/cleanup")
    public CleanupResult cleanup(@AuthenticationPrincipal UUID adminId) {
        Instant border = Instant.now().minus(
                settings.get(SystemSettingKey.RAW_RETENTION_DAYS), ChronoUnit.DAYS);
        int deleted = jdbc.update("DELETE FROM sensor_packets WHERE start_ts < ?",
                java.sql.Timestamp.from(border));
        audit.log(adminId, "CLEANUP", "packets=" + deleted);
        return new CleanupResult(deleted);
    }

    @PostMapping("/maintenance/reaggregate")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reaggregate(@AuthenticationPrincipal UUID adminId) {
        aggregation.rebuildRecentDays();
        audit.log(adminId, "REAGGREGATE", null);
    }

    @GetMapping("/certificates")
    public List<CertificateInspector.Info> certificates() {
        if (keyStore.isBlank()) {
            return List.of();
        }
        try {
            return CertificateInspector.fromKeyStore(Path.of(keyStore.replaceFirst("^file:", "")),
                    keyStorePassword.toCharArray(), Instant.now());
        } catch (IOException | GeneralSecurityException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Cannot read key store");
        }
    }

    @PostMapping("/certificates/inspect")
    public CertificateInspector.Info inspect(@Valid @RequestBody PemRequest req) {
        try {
            return CertificateInspector.fromPem(req.pem(), Instant.now());
        } catch (GeneralSecurityException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid PEM certificate");
        }
    }

    @GetMapping("/audit")
    public List<AdminAudit> auditLog() {
        return auditRepo.findTop200ByOrderByAtDesc();
    }
}
