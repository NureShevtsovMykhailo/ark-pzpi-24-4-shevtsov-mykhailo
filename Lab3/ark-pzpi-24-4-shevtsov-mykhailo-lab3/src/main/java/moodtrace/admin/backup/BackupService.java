package moodtrace.admin.backup;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import moodtrace.admin.AdminAuditRepository;
import moodtrace.admin.SystemSettingKey;
import moodtrace.admin.SystemSettingsService;
import moodtrace.common.ApiException;
import moodtrace.privacy.DataEraser;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Зашифровані резервні копії даних і налаштувань.
 * Сирі сенсорні пакети не копіюються (мінімізація даних).
 */
@Service
public class BackupService {
    /** Порядок важливий: спочатку батьківські таблиці. */
    static final List<String> TABLES = List.of(
            "users", "user_settings", "consents", "consent_history", "diary_entries", "tags",
            "diary_entry_tags", "devices", "wear_sessions", "minute_windows", "daily_aggregates",
            "pulse_episodes", "episode_answers", "fcm_tokens", "summaries", "access_log",
            "deletion_requests", "system_settings", "admin_audit");
    private static final List<String> IDENTITY = List.of("consent_history", "access_log", "admin_audit");
    private static final Pattern NAME = Pattern.compile("backup-\\d{8}-\\d{6}-\\d{3}\\.mtb");
    private static final DateTimeFormatter STAMP =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS").withZone(ZoneOffset.UTC);

    public record BackupInfo(String name, long size, Instant createdAt) {}
    public record RestoreResult(String name, int rowsAdded) {}
    record Document(int version, Instant createdAt, Map<String, List<Map<String, Object>>> tables) {}

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final DataEraser eraser;
    private final AdminAuditRepository audit;
    private final SystemSettingsService settings;
    private final Path dir;
    private final String key;

    public BackupService(JdbcTemplate jdbc, ObjectMapper mapper, DataEraser eraser,
                         AdminAuditRepository audit, SystemSettingsService settings,
                         @Value("${app.backup.dir:backups}") String dir,
                         @Value("${app.backup.key}") String key) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.eraser = eraser;
        this.audit = audit;
        this.settings = settings;
        this.dir = Path.of(dir);
        this.key = key;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public BackupInfo create() {
        Map<String, List<Map<String, Object>>> tables = new LinkedHashMap<>();
        for (String t : TABLES) {
            String json = jdbc.queryForObject(
                    "SELECT coalesce(json_agg(x), '[]')::text FROM " + t + " x", String.class);
            tables.put(t, read(json, new TypeReference<>() {}));
        }
        Document doc = new Document(1, Instant.now(), tables);
        try {
            return store(doc.createdAt(), BackupCrypto.encrypt(mapper.writeValueAsBytes(doc), key));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public List<BackupInfo> list() {
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(dir)) {
            return files.filter(p -> NAME.matcher(p.getFileName().toString()).matches())
                    .map(this::info)
                    .sorted(Comparator.comparing(BackupInfo::name).reversed())
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public byte[] download(String name) {
        try {
            return Files.readAllBytes(resolve(name));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Імпорт раніше завантаженого файла: приймається лише копія, зашифрована ключем сервера. */
    public BackupInfo upload(byte[] data) {
        Document doc = parse(data);
        try {
            return store(doc.createdAt(), data);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public void delete(String name) {
        try {
            Files.delete(resolve(name));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Відновлення додає відсутні рядки й не перезаписує наявні. Користувачі, які після створення копії
     * видалили дані чи відкликали згоду або були видалені адміністратором, пропускаються.
     * Окремо видалені записи щоденника можуть повернутися з копії.
     */
    @Transactional
    public RestoreResult restore(String name) {
        Document doc = parse(download(name));
        Set<String> excluded = new HashSet<>(jdbc.queryForList(
                "SELECT user_id::text FROM deletion_requests WHERE requested_at > ? "
                        + "UNION SELECT user_id::text FROM consent_history "
                        + "WHERE NOT granted AND changed_at > ?",
                String.class, Timestamp.from(doc.createdAt()), Timestamp.from(doc.createdAt())));
        audit.findByActionAndAtAfter("USER_DELETED", doc.createdAt())
                .forEach(a -> excluded.add(a.getTarget()));
        Map<String, List<Map<String, Object>>> tables = BackupFilter.exclude(doc.tables(), excluded);
        int added = 0;
        for (String t : TABLES) {
            List<Map<String, Object>> rows = tables.getOrDefault(t, List.of());
            if (rows.isEmpty()) {
                continue;
            }
            added += jdbc.update("INSERT INTO " + t + " OVERRIDING SYSTEM VALUE SELECT * FROM "
                    + "json_populate_recordset(null::" + t + ", ?::json) ON CONFLICT DO NOTHING",
                    write(rows));
        }
        for (String t : IDENTITY) {
            jdbc.queryForObject("SELECT setval(pg_get_serial_sequence('" + t + "', 'id'), "
                    + "coalesce((SELECT max(id) FROM " + t + "), 0) + 1, false)", Long.class);
        }
        enforceConsents();
        return new RestoreResult(name, added);
    }

    public int prune() {
        Instant border = Instant.now().minus(
                settings.get(SystemSettingKey.BACKUP_RETENTION_DAYS), ChronoUnit.DAYS);
        List<BackupInfo> old = list().stream().filter(b -> b.createdAt().isBefore(border)).toList();
        old.forEach(b -> delete(b.name()));
        return old.size();
    }

    private void enforceConsents() {
        List<Map<String, Object>> revoked =
                jdbc.queryForList("SELECT user_id, type FROM consents WHERE NOT granted");
        for (Map<String, Object> row : revoked) {
            UUID userId = (UUID) row.get("user_id");
            switch ((String) row.get("type")) {
                case "DIARY" -> eraser.eraseDiary(userId);
                case "MOTION" -> eraser.eraseMotion(userId);
                case "PULSE" -> eraser.erasePulse(userId);
                case "LLM" -> eraser.eraseSummaries(userId);
                default -> { }
            }
        }
    }

    private BackupInfo store(Instant createdAt, byte[] data) throws IOException {
        Files.createDirectories(dir);
        Path file = dir.resolve("backup-" + STAMP.format(createdAt) + ".mtb");
        Files.write(file, data);
        return info(file);
    }

    private BackupInfo info(Path p) {
        String name = p.getFileName().toString();
        try {
            Instant created = STAMP.parse(name.substring(7, name.length() - 4), Instant::from);
            return new BackupInfo(name, Files.size(p), created);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private Path resolve(String name) {
        // суворий шаблон імені захищає від виходу за межі каталогу копій
        if (!NAME.matcher(name).matches() || !Files.isRegularFile(dir.resolve(name))) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Backup not found");
        }
        return dir.resolve(name);
    }

    private Document parse(byte[] data) {
        try {
            Document doc = mapper.readValue(BackupCrypto.decrypt(data, key), Document.class);
            if (doc.version() != 1 || doc.createdAt() == null || doc.tables() == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Unsupported backup format");
            }
            return doc;
        } catch (IllegalArgumentException | IOException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid backup file");
        }
    }

    private <T> T read(String json, TypeReference<T> type) {
        try {
            return mapper.readValue(json, type);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private String write(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
