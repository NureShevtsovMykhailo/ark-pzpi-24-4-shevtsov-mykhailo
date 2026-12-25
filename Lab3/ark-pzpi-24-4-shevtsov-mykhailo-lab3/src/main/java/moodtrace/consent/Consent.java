package moodtrace.consent;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import moodtrace.auth.User;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "consents")
@Getter @Setter @NoArgsConstructor
public class Consent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ConsentType type;

    @Column(nullable = false)
    private boolean granted;

    @Column(name = "changed_at", nullable = false)
    private Instant changedAt = Instant.now();
}