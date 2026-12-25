package moodtrace.admin;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import moodtrace.aggregation.DailyAggregateRepository;
import moodtrace.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SystemSettingsService {
    private final SystemSettingRepository repo;
    private final DailyAggregateRepository daily;

    public int get(SystemSettingKey key) {
        return repo.findById(key.name()).map(SystemSetting::getValue).orElse(key.defaultValue());
    }

    public Map<String, Integer> all() {
        Map<String, Integer> result = new LinkedHashMap<>();
        for (SystemSettingKey k : SystemSettingKey.values()) {
            result.put(k.name(), get(k));
        }
        return result;
    }

    /** Спочатку перевіряються всі значення; якщо хоч одне хибне — нічого не змінюється. */
    @Transactional
    public Map<String, Integer> update(Map<String, Integer> changes) {
        Map<SystemSettingKey, Integer> valid = new LinkedHashMap<>();
        changes.forEach((name, value) -> {
            SystemSettingKey key;
            try {
                key = SystemSettingKey.valueOf(name);
            } catch (IllegalArgumentException e) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Unknown setting: " + name);
            }
            if (value == null || !key.accepts(value)) {
                throw new ApiException(HttpStatus.BAD_REQUEST,
                        name + " must be between " + key.min() + " and " + key.max());
            }
            valid.put(key, value);
        });
        valid.forEach((key, value) -> {
            SystemSetting s = repo.findById(key.name()).orElseGet(() -> {
                SystemSetting created = new SystemSetting();
                created.setKey(key.name());
                return created;
            });
            s.setValue(value);
            s.setUpdatedAt(Instant.now());
            repo.save(s);
        });
        if (valid.containsKey(SystemSettingKey.MIN_QUALITY_WINDOWS)) {
            repo.flush();
            daily.revalidate(valid.get(SystemSettingKey.MIN_QUALITY_WINDOWS));
        }
        return all();
    }
}
