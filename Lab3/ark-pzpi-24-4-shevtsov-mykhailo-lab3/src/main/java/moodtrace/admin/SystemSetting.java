package moodtrace.admin;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.*;

@Entity
@Table(name = "system_settings")
@Getter @Setter @NoArgsConstructor
public class SystemSetting {
    @Id
    @Column(name = "key", length = 60)
    private String key;

    @Column(nullable = false)
    private int value;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();
}
