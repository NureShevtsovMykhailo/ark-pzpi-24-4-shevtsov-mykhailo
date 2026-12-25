package moodtrace.admin.backup;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Прибирає з копії дані користувачів, які видалили їх уже після створення копії. */
public final class BackupFilter {
    private BackupFilter() {}

    public static Map<String, List<Map<String, Object>>> exclude(
            Map<String, List<Map<String, Object>>> tables, Set<String> userIds) {
        Set<Object> droppedEntries = new HashSet<>();
        Set<Object> droppedEpisodes = new HashSet<>();
        Map<String, List<Map<String, Object>>> result = new LinkedHashMap<>();
        tables.forEach((table, rows) -> {
            String owner = table.equals("users") ? "id" : "user_id";
            List<Map<String, Object>> kept = new ArrayList<>();
            for (Map<String, Object> row : rows) {
                Object user = row.get(owner);
                if (user == null || !userIds.contains(user.toString())) {
                    kept.add(row);
                } else if (table.equals("diary_entries")) {
                    droppedEntries.add(row.get("id"));
                } else if (table.equals("pulse_episodes")) {
                    droppedEpisodes.add(row.get("id"));
                }
            }
            result.put(table, kept);
        });
        result.computeIfPresent("diary_entry_tags", (t, rows) -> rows.stream()
                .filter(r -> !droppedEntries.contains(r.get("diary_entry_id"))).toList());
        result.computeIfPresent("episode_answers", (t, rows) -> rows.stream()
                .filter(r -> !droppedEpisodes.contains(r.get("episode_id"))).toList());
        return result;
    }
}
