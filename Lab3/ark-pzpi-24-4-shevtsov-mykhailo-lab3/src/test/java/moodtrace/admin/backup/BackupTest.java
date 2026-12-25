package moodtrace.admin.backup;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class BackupTest {
    private static final byte[] DATA = "{\"note\":\"секрет\"}".getBytes(StandardCharsets.UTF_8);

    @Test
    void roundTrip() {
        byte[] enc = BackupCrypto.encrypt(DATA, "key-1");
        assertArrayEquals(DATA, BackupCrypto.decrypt(enc, "key-1"));
    }

    @Test
    void rejectsWrongKeyAndTampering() {
        byte[] enc = BackupCrypto.encrypt(DATA, "key-1");
        assertThrows(IllegalArgumentException.class, () -> BackupCrypto.decrypt(enc, "key-2"));
        enc[enc.length - 1] ^= 1;
        assertThrows(IllegalArgumentException.class, () -> BackupCrypto.decrypt(enc, "key-1"));
    }

    @Test
    void dropsDeletedUsersWithChildRows() {
        Map<String, List<Map<String, Object>>> tables = Map.of(
                "diary_entries", List.of(Map.of("id", "e1", "user_id", "u1"),
                        Map.of("id", "e2", "user_id", "u2")),
                "diary_entry_tags", List.of(Map.of("diary_entry_id", "e1"),
                        Map.of("diary_entry_id", "e2")));
        var result = BackupFilter.exclude(new java.util.LinkedHashMap<>(tables), Set.of("u1"));
        assertEquals(1, result.get("diary_entries").size());
        assertEquals("e2", result.get("diary_entry_tags").get(0).get("diary_entry_id"));
    }
}
