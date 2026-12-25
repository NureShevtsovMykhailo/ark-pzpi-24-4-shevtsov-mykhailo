package moodtrace.admin;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.*;

@Entity
@Table(name = "admin_audit")
@Getter @Setter @NoArgsConstructor
public class AdminAudit {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "admin_id", nullable = false)
    private UUID adminId;

    @Column(nullable = false, length = 50)
    private String action;

    private String target;

    @Column(name = "at", nullable = false)
    private Instant at = Instant.now();
}
