package moodtrace.episode;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "episode_answers")
@Getter @Setter @NoArgsConstructor
public class EpisodeAnswer {

    @Id
    @Column(name = "episode_id")
    private UUID episodeId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EpisodeCategory category;

    @Column(name = "free_text", length = 200)
    private String freeText;

    @Column(name = "answered_at", nullable = false)
    private Instant answeredAt = Instant.now();
}
